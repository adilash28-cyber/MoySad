import * as crypto from "crypto";
import { Firestore, Timestamp, FieldValue } from "firebase-admin/firestore";
import {
  AccessStatus,
  AuditEvent,
  HmacKeyEntry,
  HmacKeyring,
  PlayLineItem,
  PlaySubscriptionState,
  RtdnMessageStatus,
  SubscriptionPurchaseV2,
} from "./types";

/**
 * Все 11 коллекций хозяйства + tombstones (deleted_records),
 * точно совпадают с GardenRepository.kt (v73.1).
 */
export const FARM_DATA_COLLECTIONS = [
  "fields",
  "irrigation",
  "works",
  "treatments",
  "other_expenses",
  "sales",
  "tasks",
  "feed_records",
  "vet_records",
  "product_records",
  "diary_notes",
  "deleted_records",
] as const;

export const TRIAL_DURATION_DAYS = 90;
export const MS_PER_DAY = 24 * 60 * 60 * 1000;
/** Максимум участков/объектов хозяйства на аккаунт (v1.5 APPROVED). */
/** Срок хранения записей audit_logs и блокировок account_deletions (TTL 365 дней). */
export const AUDIT_LOG_TTL_DAYS = 365;
/** Допустимая длина purchaseToken при ранней входной проверке. */
export const MIN_PURCHASE_TOKEN_LENGTH = 10;
export const MAX_PURCHASE_TOKEN_LENGTH = 2048;
/** Минимум 32 байта (UTF-8) для секретов HMAC-SHA256 согласно v1.5 APPROVED. */
export const MIN_HMAC_SECRET_BYTES = 32;
/** Время аренды PROCESSING для RTDN (2 минуты), после чего Pub/Sub может безопасно повторить. */
export const RTDN_LEASE_MS = 2 * 60 * 1000;
/** Максимум повторов Pub/Sub RTDN до постановки токена в очередь pending_rtdn_reconciliations. */
export const MAX_UNKNOWN_TOKEN_RETRIES = 5;
/** Максимум автоматических повторов acknowledge до перевода в ackExhausted. */
export const MAX_ACK_RETRIES = 10;
/** Максимальное время выполнения функций повторного acknowledge (секунды). */
export const ACK_FUNCTION_TIMEOUT_SECONDS = 300;
/** Время аренды обработки одной покупки (360 с = timeoutSeconds 300 с + запас 60 с). */
export const ACK_LEASE_MS = 360 * 1000;
/** Срок хранения временного токена в pending_rtdn_reconciliations (TTL 7 дней). */
export const RECONCILIATION_TTL_DAYS = 7;
/** Размер страницы выборки и batch-операций при очистке purchase_records (< лимита Firestore 500). */
export const PURCHASE_CLEANUP_BATCH_SIZE = 400;

export const RTDN_TERMINAL_STATUSES: ReadonlySet<RtdnMessageStatus> = new Set([
  "PROCESSED",
  "TEST_OK",
  "IGNORED_NO_TOKEN",
  "IGNORED_WRONG_PACKAGE",
  "UNKNOWN_TOKEN_EXHAUSTED",
  "OWNER_DELETED",
]);

/** Известные типы SubscriptionNotification из Google Play Developer API. */
export const KNOWN_RTDN_NOTIFICATION_TYPES: ReadonlySet<number> = new Set([
  1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 17, 19, 20,
]);

export function normalizeEmail(email: string): string {
  return email.trim().toLowerCase();
}

function assertValidSecret(secret: string, label: string): void {
  if (!secret || Buffer.byteLength(secret, "utf8") < MIN_HMAC_SECRET_BYTES) {
    throw new Error(`${label} must be at least ${MIN_HMAC_SECRET_BYTES} bytes.`);
  }
}

/**
 * Безопасный разбор JSON-массива предыдущих версий HMAC-ключей:
 * [{"version":"v1","secret":"..."},{"version":"v2","secret":"..."}]
 */
export function parsePreviousKeysJson(rawJson: string, label: string): HmacKeyEntry[] {
  const trimmed = rawJson.trim();
  if (!trimmed) return [];
  const parsed = JSON.parse(trimmed) as unknown;
  if (!Array.isArray(parsed)) {
    throw new Error(`${label} must be a JSON array of {version, secret}.`);
  }
  return parsed.map((entry, idx) => {
    const item = entry as Partial<HmacKeyEntry>;
    if (!item?.version || !item?.secret) {
      throw new Error(`${label}[${idx}] must contain version and secret.`);
    }
    assertValidSecret(item.secret, `${label}[${idx}].secret`);
    return { version: String(item.version).trim(), secret: item.secret };
  });
}

export function computeEmailHmac(
  email: string,
  serverSecret: string,
  label = "TRIAL_HMAC_SECRET"
): string {
  assertValidSecret(serverSecret, label);
  return crypto
    .createHmac("sha256", serverSecret)
    .update(normalizeEmail(email), "utf8")
    .digest("hex");
}

export function computeUidHmac(
  uid: string,
  serverSecret: string,
  label = "UID_HMAC_SECRET"
): string {
  assertValidSecret(serverSecret, label);
  return crypto
    .createHmac("sha256", serverSecret)
    .update(`uid:${uid.trim()}`, "utf8")
    .digest("hex");
}

/**
 * Возвращает список пар { version, hash } для текущей и ВСЕХ предыдущих версий ключа.
 */
export function computeCandidateEmailHmacs(
  email: string,
  keyring: HmacKeyring
): Array<{ version: string; hash: string }> {
  const result: Array<{ version: string; hash: string }> = [
    {
      version: keyring.currentVersion,
      hash: computeEmailHmac(email, keyring.currentSecret, "TRIAL_HMAC_SECRET"),
    },
  ];
  for (const prev of keyring.previousKeys) {
    result.push({
      version: prev.version,
      hash: computeEmailHmac(email, prev.secret, `TRIAL_HMAC_PREV[${prev.version}]`),
    });
  }
  return result;
}

export function computeCandidateUidHmacs(
  uid: string,
  keyring: HmacKeyring
): Array<{ version: string; hash: string }> {
  const result: Array<{ version: string; hash: string }> = [
    {
      version: keyring.currentVersion,
      hash: computeUidHmac(uid, keyring.currentSecret, "UID_HMAC_SECRET"),
    },
  ];
  for (const prev of keyring.previousKeys) {
    result.push({
      version: prev.version,
      hash: computeUidHmac(uid, prev.secret, `UID_HMAC_PREV[${prev.version}]`),
    });
  }
  return result;
}

export function hashMatchesAnyCandidate(
  storedHash: string,
  candidates: Array<{ version: string; hash: string }>
): boolean {
  return candidates.some((c) => {
    const a = Buffer.from(storedHash, "utf8");
    const b = Buffer.from(c.hash, "utf8");
    return a.length === b.length && crypto.timingSafeEqual(a, b);
  });
}

export function computeObfuscatedAccountId(uid: string): string {
  return crypto
    .createHash("sha256")
    .update(`adilfarm:${uid.trim()}`, "utf8")
    .digest("hex");
}

export function hashPurchaseToken(purchaseToken: string): string {
  return crypto
    .createHash("sha256")
    .update(purchaseToken.trim(), "utf8")
    .digest("hex");
}

/**
 * SHA-256 от IP-адреса для rate-limit без хранения сырого IP в Firestore.
 * Если платформа не передала IP, возвращает null, чтобы все такие запросы
 * не попадали в один общий лимит "unknown".
 */
export function hashIpAddress(rawIp: string | undefined | null): string | null {
  const normalized = (rawIp ?? "").trim().toLowerCase();
  if (!normalized) {
    return null;
  }
  return crypto
    .createHash("sha256")
    .update(`ip:${normalized}`, "utf8")
    .digest("hex");
}


/**
 * Ранняя проверка purchaseToken и packageName ДО обращения к Firestore и Google Play API.
 */
export function validatePurchaseInput(
  rawToken: unknown,
  rawPackageName: unknown,
  expectedPackageName: string
): {
  valid: boolean;
  reason?: string;
  purchaseToken?: string;
  packageName?: string;
} {
  const purchaseToken = String(rawToken ?? "").trim();
  const packageName = String(rawPackageName ?? expectedPackageName).trim();

  if (
    !purchaseToken ||
    purchaseToken.length < MIN_PURCHASE_TOKEN_LENGTH ||
    purchaseToken.length > MAX_PURCHASE_TOKEN_LENGTH
  ) {
    return { valid: false, reason: "INVALID_PURCHASE_TOKEN" };
  }
  if (!packageName || packageName !== expectedPackageName) {
    return { valid: false, reason: "PACKAGE_NAME_MISMATCH" };
  }
  return { valid: true, purchaseToken, packageName };
}


export function chunkArray<T>(
  items: readonly T[],
  chunkSize: number = PURCHASE_CLEANUP_BATCH_SIZE
): T[][] {
  if (chunkSize <= 0) {
    throw new Error("chunkSize must be > 0");
  }
  const chunks: T[][] = [];
  for (let i = 0; i < items.length; i += chunkSize) {
    chunks.push(items.slice(i, i + chunkSize));
  }
  return chunks;
}

export interface ProductValidationResult {
  valid: boolean;
  reason?: string;
  lineItem?: PlayLineItem;
  expiryTimeMs?: number;
  allowExtendAfterTime?: string | null;
}

export function validateProductMatch(
  purchase: SubscriptionPurchaseV2,
  requestPackageName: string,
  expectedPackageName: string,
  expectedProductId: string,
  expectedBasePlanId: string
): ProductValidationResult {
  if (requestPackageName !== expectedPackageName) {
    return { valid: false, reason: "PACKAGE_NAME_MISMATCH" };
  }

  const lineItems = purchase.lineItems ?? [];
  if (lineItems.length === 0) {
    return { valid: false, reason: "MISSING_LINE_ITEMS" };
  }

  for (const item of lineItems) {
    if (
      item.productId !== expectedProductId ||
      item.offerDetails?.basePlanId !== expectedBasePlanId
    ) {
      return { valid: false, reason: "UNEXPECTED_LINE_ITEM" };
    }
    if (!item.prepaidPlan) {
      return { valid: false, reason: "NOT_A_PREPAID_PLAN" };
    }
  }

  if (lineItems.length !== 1) {
    return { valid: false, reason: "MULTIPLE_LINE_ITEMS_NOT_ALLOWED" };
  }

  const singleItem = lineItems[0];
  if (!singleItem.expiryTime) {
    return { valid: false, reason: "MISSING_EXPIRY_TIME" };
  }

  const expiryTimeMs = Date.parse(singleItem.expiryTime);
  if (Number.isNaN(expiryTimeMs)) {
    return { valid: false, reason: "INVALID_EXPIRY_TIME" };
  }

  return {
    valid: true,
    lineItem: singleItem,
    expiryTimeMs,
    allowExtendAfterTime: singleItem.prepaidPlan?.allowExtendAfterTime ?? null,
  };
}

export function verifyExternalAccountId(
  purchase: SubscriptionPurchaseV2,
  uid: string
): boolean {
  const received = purchase.externalAccountIdentifiers?.obfuscatedExternalAccountId;
  if (!received) return false;
  const expected = computeObfuscatedAccountId(uid);
  const a = Buffer.from(received, "utf8");
  const b = Buffer.from(expected, "utf8");
  if (a.length !== b.length) return false;
  return crypto.timingSafeEqual(a, b);
}

export function isAccountLockedForDeletion(
  lock: { status?: string } | null | undefined
): boolean {
  return lock?.status === "DELETING" || lock?.status === "DELETED";
}

/**
 * Экспоненциальная задержка для очереди повторного acknowledge:
 * 1 ч, 2 ч, 4 ч, 8 ч, ... максимум 24 ч.
 */
export function computeNextAckRetryDelayMs(retryCount: number): number {
  const step = Math.max(1, retryCount);
  const hourMs = 60 * 60 * 1000;
  return Math.min(24 * hourMs, Math.pow(2, step - 1) * hourMs);
}

/**
 * Единая серверная проверка активного доступа и отсутствия блокировки удаления
 * (зеркалит isNotDeleting + isActiveAccess из firestore.rules).
 */
export function evaluateFieldOperationAccess(
  deletionLock: { status?: string } | null | undefined,
  access: {
    accessStatus?: string;
    accessEndsAt?: { toMillis: () => number } | null;
    isComplimentary?: boolean;
  } | null | undefined,
  nowMs: number
): { allowed: boolean; code?: "failed-precondition" | "permission-denied"; message?: string } {
  if (isAccountLockedForDeletion(deletionLock)) {
    return {
      allowed: false,
      code: "failed-precondition",
      message: "Account is being deleted or already deleted.",
    };
  }
  if (!access) {
    return {
      allowed: false,
      code: "permission-denied",
      message: "Active access is required for field operations.",
    };
  }
  const isComplimentary = access.isComplimentary === true;
  const isActiveStatus =
    access.accessStatus === "TRIAL_ACCOUNT" || access.accessStatus === "PAID_ACTIVE";
  const notExpired =
    access.accessEndsAt !== null &&
    access.accessEndsAt !== undefined &&
    typeof access.accessEndsAt.toMillis === "function" &&
    nowMs < access.accessEndsAt.toMillis();

  if (!isComplimentary && !(isActiveStatus && notExpired)) {
    return {
      allowed: false,
      code: "permission-denied",
      message: "Active access is required for field operations.",
    };
  }
  return { allowed: true };
}

export function evaluateRtdnDecision(
  existing: { status?: RtdnMessageStatus; finalized?: boolean; processingStartedAtMs?: number } | null,
  nowMs: number,
  leaseMs: number = RTDN_LEASE_MS
): "PROCESS" | "SKIP_DUPLICATE" | "IN_PROGRESS" {
  if (!existing) return "PROCESS";
  if (existing.finalized === true) return "SKIP_DUPLICATE";
  if (existing.status && RTDN_TERMINAL_STATUSES.has(existing.status)) {
    return "SKIP_DUPLICATE";
  }
  if (
    existing.status === "PROCESSING" &&
    typeof existing.processingStartedAtMs === "number" &&
    nowMs - existing.processingStartedAtMs < leaseMs
  ) {
    return "IN_PROGRESS";
  }
  return "PROCESS";
}

export function evaluateUnknownTokenAction(
  previousUnknownAttempts: number,
  maxRetries: number = MAX_UNKNOWN_TOKEN_RETRIES
): {
  nextAttempts: number;
  status: "UNKNOWN_TOKEN_RETRY" | "UNKNOWN_TOKEN_EXHAUSTED";
  httpStatus: 503 | 200;
  queueReconciliation: boolean;
} {
  const nextAttempts = previousUnknownAttempts + 1;
  if (nextAttempts < maxRetries) {
    return {
      nextAttempts,
      status: "UNKNOWN_TOKEN_RETRY",
      httpStatus: 503,
      queueReconciliation: false,
    };
  }
  return {
    nextAttempts,
    status: "UNKNOWN_TOKEN_EXHAUSTED",
    httpStatus: 200,
    queueReconciliation: true,
  };
}

/**
 * Проверка права финализации RTDN:
 * 1) Нельзя перезаписать уже терминальный или finalized статус (даже тем же leaseOwnerId!).
 * 2) Запись разрешена только владельцу активного leaseOwnerId.
 */
export function evaluateRtdnFinalization(
  existing: { status?: RtdnMessageStatus; finalized?: boolean; leaseOwnerId?: string | null } | null | undefined,
  expectedLeaseOwnerId: string
): "ALLOW" | "ALREADY_TERMINAL" | "LEASE_MISMATCH" {
  if (!existing) return "LEASE_MISMATCH";
  if (
    existing.finalized === true ||
    (existing.status && RTDN_TERMINAL_STATUSES.has(existing.status))
  ) {
    return "ALREADY_TERMINAL";
  }
  if (!existing.leaseOwnerId || !expectedLeaseOwnerId || existing.leaseOwnerId !== expectedLeaseOwnerId) {
    return "LEASE_MISMATCH";
  }
  return "ALLOW";
}

export function deriveAccessStatusFromPlay(
  state: PlaySubscriptionState | undefined,
  expiryTimeMs: number | null,
  nowMs: number
): {
  accessStatus: AccessStatus;
  reason: "PAID_VERIFIED" | "EXPIRED" | "PENDING" | "CANCELED";
} {
  if (state === "SUBSCRIPTION_STATE_PENDING") {
    return { accessStatus: "READ_ONLY", reason: "PENDING" };
  }
  if (state === "SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED") {
    return { accessStatus: "READ_ONLY", reason: "CANCELED" };
  }
  if (state === "SUBSCRIPTION_STATE_EXPIRED") {
    return { accessStatus: "READ_ONLY", reason: "EXPIRED" };
  }
  if (state === "SUBSCRIPTION_STATE_ACTIVE") {
    if (expiryTimeMs !== null && nowMs < expiryTimeMs) {
      return { accessStatus: "PAID_ACTIVE", reason: "PAID_VERIFIED" };
    }
    return { accessStatus: "READ_ONLY", reason: "EXPIRED" };
  }
  if (state === "SUBSCRIPTION_STATE_CANCELED") {
    if (expiryTimeMs !== null && nowMs < expiryTimeMs) {
      return { accessStatus: "PAID_ACTIVE", reason: "PAID_VERIFIED" };
    }
    return { accessStatus: "READ_ONLY", reason: "EXPIRED" };
  }
  return { accessStatus: "READ_ONLY", reason: "EXPIRED" };
}

export async function enforceRateLimit(
  db: Firestore,
  key: string,
  maxCalls: number,
  windowMs: number
): Promise<boolean> {
  const ref = db.collection("rate_limits").doc(key);
  const now = Date.now();
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) {
      tx.set(ref, {
        count: 1,
        windowStartMs: now,
        expiresAt: Timestamp.fromMillis(now + windowMs * 2),
      });
      return true;
    }
    const data = snap.data() as { count?: number; windowStartMs?: number };
    const start = data.windowStartMs ?? now;
    const count = data.count ?? 0;
    if (now - start > windowMs) {
      tx.set(ref, {
        count: 1,
        windowStartMs: now,
        expiresAt: Timestamp.fromMillis(now + windowMs * 2),
      });
      return true;
    }
    if (count >= maxCalls) {
      return false;
    }
    tx.update(ref, {
      count: FieldValue.increment(1),
      expiresAt: Timestamp.fromMillis(start + windowMs * 2),
    });
    return true;
  });
}

export async function writeAuditLog(
  db: Firestore,
  event: Omit<AuditEvent, "createdAt" | "expiresAt">
): Promise<void> {
  const nowMs = Date.now();
  await db.collection("audit_logs").add({
    ...event,
    createdAt: Timestamp.fromMillis(nowMs),
    expiresAt: Timestamp.fromMillis(nowMs + AUDIT_LOG_TTL_DAYS * MS_PER_DAY),
  });
}

/**
 * Чистая проверка возможности захвата аренды на подтверждение покупки.
 */
export function evaluateAckLeaseClaim(
  record: {
    ownerDeleted?: boolean;
    ackExhausted?: boolean;
    acknowledgementState?: string;
    ackLeaseId?: string | null;
    ackLeaseExpiresAtMs?: number | null;
    ackLeaseStartedAtMs?: number | null;
  } | null,
  nowMs: number,
  leaseMs: number = ACK_LEASE_MS
):
  | "ALLOW"
  | "NOT_FOUND"
  | "ALREADY_ACKNOWLEDGED"
  | "ACK_EXHAUSTED"
  | "OWNER_DELETED"
  | "LEASE_HELD" {
  if (!record) return "NOT_FOUND";
  if (record.ownerDeleted) return "OWNER_DELETED";
  if (record.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") {
    return "ALREADY_ACKNOWLEDGED";
  }
  if (record.ackExhausted) return "ACK_EXHAUSTED";
  if (record.acknowledgementState !== "ACKNOWLEDGEMENT_STATE_PENDING") {
    return "NOT_FOUND";
  }
  const expiresAtMs =
    typeof record.ackLeaseExpiresAtMs === "number"
      ? record.ackLeaseExpiresAtMs
      : typeof record.ackLeaseStartedAtMs === "number"
        ? record.ackLeaseStartedAtMs + leaseMs
        : null;
  if (record.ackLeaseId && expiresAtMs !== null && nowMs < expiresAtMs) {
    return "LEASE_HELD";
  }
  return "ALLOW";
}

/**
 * Чистая проверка права финализации попытки подтверждения покупки по ackLeaseId.
 */
export function evaluateAckLeaseFinalize(
  current: { ackLeaseId?: string | null } | null,
  expectedLeaseId: string
): "ALLOW" | "NOT_FOUND" | "LEASE_LOST" {
  if (!current) return "NOT_FOUND";
  if (!expectedLeaseId || current.ackLeaseId !== expectedLeaseId) {
    return "LEASE_LOST";
  }
  return "ALLOW";
}

/**
 * Полная проверка согласованности всех 4 полей аренды подтверждения покупки
 * (для requeueExhaustedAcknowledgement).
 */
export function evaluateAckLeaseMetadataConsistency(
  rec: {
    ackLeaseId?: unknown;
    ackLeaseOwnerId?: unknown;
    ackLeaseStartedAtMs?: unknown;
    ackLeaseExpiresAtMs?: unknown;
  },
  nowMs: number
): "NONE" | "INVALID" | "ACTIVE" | "EXPIRED" {
  const isUnset = (v: unknown) => v === null || v === undefined;
  const anySet =
    !isUnset(rec.ackLeaseId) ||
    !isUnset(rec.ackLeaseOwnerId) ||
    !isUnset(rec.ackLeaseStartedAtMs) ||
    !isUnset(rec.ackLeaseExpiresAtMs);

  if (!anySet) {
    return "NONE";
  }

  const validId = typeof rec.ackLeaseId === "string" && rec.ackLeaseId.trim().length > 0;
  const validOwner =
    typeof rec.ackLeaseOwnerId === "string" && rec.ackLeaseOwnerId.trim().length > 0;
  const validStart =
    typeof rec.ackLeaseStartedAtMs === "number" && Number.isFinite(rec.ackLeaseStartedAtMs);
  const validExpires =
    typeof rec.ackLeaseExpiresAtMs === "number" && Number.isFinite(rec.ackLeaseExpiresAtMs);

  if (
    !validId ||
    !validOwner ||
    !validStart ||
    !validExpires ||
    (rec.ackLeaseExpiresAtMs as number) <= (rec.ackLeaseStartedAtMs as number)
  ) {
    return "INVALID";
  }

  return nowMs < (rec.ackLeaseExpiresAtMs as number) ? "ACTIVE" : "EXPIRED";
}
