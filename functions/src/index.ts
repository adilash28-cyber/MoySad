import * as crypto from "crypto";
import * as admin from "firebase-admin";
import { FieldPath, getFirestore, Timestamp } from "firebase-admin/firestore";
import { onCall, onRequest, HttpsError } from "firebase-functions/v2/https";
import { onSchedule } from "firebase-functions/v2/scheduler";
import { defineSecret, defineString } from "firebase-functions/params";
import { google } from "googleapis";
import { OAuth2Client } from "google-auth-library";
import {
  ACK_FUNCTION_TIMEOUT_SECONDS,
  ACK_LEASE_MS,
  AUDIT_LOG_TTL_DAYS,
  computeCandidateEmailHmacs,
  computeNextAckRetryDelayMs,
  computeCandidateUidHmacs,
  deriveAccessStatusFromPlay,
  enforceRateLimit,
  evaluateAckLeaseClaim,
  evaluateAckLeaseFinalize,
  evaluateAckLeaseMetadataConsistency,
  evaluateFieldOperationAccess,
  evaluateRtdnDecision,
  evaluateRtdnFinalization,
  evaluateUnknownTokenAction,
  FARM_DATA_COLLECTIONS,
  hashIpAddress,
  hashMatchesAnyCandidate,
  hashPurchaseToken,
  isAccountLockedForDeletion,
  KNOWN_RTDN_NOTIFICATION_TYPES,
  MAX_ACK_RETRIES,
  MS_PER_DAY,
  parsePreviousKeysJson,
  PURCHASE_CLEANUP_BATCH_SIZE,
  RECONCILIATION_TTL_DAYS,
  RTDN_TERMINAL_STATUSES,
  TRIAL_DURATION_DAYS,
  validateProductMatch,
  validatePurchaseInput,
  verifyExternalAccountId,
  writeAuditLog,
} from "./helpers";
import {
  AccessDocument,
  AckFinalizeOutcome,
  AckLeaseClaimResult,
  AccountDeletionLock,
  HmacKeyring,
  PendingRtdnReconciliation,
  PurchaseRecord,
  PurchaseSyncState,
  RtdnDecodedPayload,
  RtdnMessageStatus,
  SubscriptionPurchaseV2,
  SyncPurchaseResult,
} from "./types";

admin.initializeApp();
const db = getFirestore();
const oidcClient = new OAuth2Client();

// Раздельные версионированные секреты в Firebase Secret Manager.
// *_PREV_KEYS_JSON содержит JSON-массив всех прошлых версий: [{"version":"v1","secret":"..."}, ...]
const TRIAL_HMAC_SECRET = defineSecret("TRIAL_HMAC_SECRET");
const TRIAL_HMAC_PREV_KEYS_JSON = defineSecret("TRIAL_HMAC_PREV_KEYS_JSON");
const UID_HMAC_SECRET = defineSecret("UID_HMAC_SECRET");
const UID_HMAC_PREV_KEYS_JSON = defineSecret("UID_HMAC_PREV_KEYS_JSON");

const TRIAL_HMAC_KEY_VERSION = defineString("TRIAL_HMAC_KEY_VERSION", { default: "v1" });
const UID_HMAC_KEY_VERSION = defineString("UID_HMAC_KEY_VERSION", { default: "v1" });

const PLAY_PACKAGE_NAME = defineString("PLAY_PACKAGE_NAME", {
  default: "com.adilfarm.app",
});
const PLAY_PRODUCT_ID = defineString("PLAY_PRODUCT_ID", {
  default: "adil_farm_annual",
});
const PLAY_BASE_PLAN_ID = defineString("PLAY_BASE_PLAN_ID", {
  default: "annual-prepaid",
});
const RTDN_EXPECTED_AUDIENCE = defineString("RTDN_EXPECTED_AUDIENCE");
const RTDN_SERVICE_ACCOUNT_EMAIL = defineString("RTDN_SERVICE_ACCOUNT_EMAIL");

function getTrialKeyring(): HmacKeyring {
  return {
    currentVersion: TRIAL_HMAC_KEY_VERSION.value(),
    currentSecret: TRIAL_HMAC_SECRET.value(),
    previousKeys: parsePreviousKeysJson(
      TRIAL_HMAC_PREV_KEYS_JSON.value(),
      "TRIAL_HMAC_PREV_KEYS_JSON"
    ),
  };
}

function getUidKeyring(): HmacKeyring {
  return {
    currentVersion: UID_HMAC_KEY_VERSION.value(),
    currentSecret: UID_HMAC_SECRET.value(),
    previousKeys: parsePreviousKeysJson(
      UID_HMAC_PREV_KEYS_JSON.value(),
      "UID_HMAC_PREV_KEYS_JSON"
    ),
  };
}

async function getPlayPublisherClient() {
  const auth = new google.auth.GoogleAuth({
    scopes: ["https://www.googleapis.com/auth/androidpublisher"],
  });
  return google.androidpublisher({ version: "v3", auth });
}

async function fetchPlaySubscriptionV2(
  packageName: string,
  purchaseToken: string
): Promise<SubscriptionPurchaseV2> {
  const publisher = await getPlayPublisherClient();
  const res = await publisher.purchases.subscriptionsv2.get({
    packageName,
    token: purchaseToken,
  });
  return res.data as SubscriptionPurchaseV2;
}

async function acknowledgeIfPending(
  packageName: string,
  productId: string,
  purchaseToken: string,
  purchase: SubscriptionPurchaseV2,
  uid: string
): Promise<"ACKNOWLEDGEMENT_STATE_PENDING" | "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED"> {
  if (purchase.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") {
    return "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED";
  }
  const publisher = await getPlayPublisherClient();
  await publisher.purchases.subscriptions.acknowledge({
    packageName,
    subscriptionId: productId,
    token: purchaseToken,
    requestBody: {},
  });
  await writeAuditLog(db, {
    action: "PURCHASE_ACKNOWLEDGED",
    uid,
    details: { productId, tokenHash: hashPurchaseToken(purchaseToken) },
  }).catch(() => undefined);
  return "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED";
}

/**
 * Транзакционная финализация статуса RTDN:
 * - запрещает перезапись уже терминального или finalized статуса (даже тем же leaseOwnerId);
 * - проверяет совпадение leaseOwnerId;
 * - при терминальном статусе очищает leaseOwnerId (null) и выставляет finalized: true.
 */
async function finalizeRtdnMessage(
  msgRef: FirebaseFirestore.DocumentReference,
  expectedLeaseOwnerId: string,
  status: RtdnMessageStatus,
  extraFields: Record<string, unknown> = {}
): Promise<{
  outcome: "FINALIZED" | "ALREADY_TERMINAL" | "LEASE_MISMATCH";
  supersededByTerminal: boolean;
}> {
  const isTerminal = RTDN_TERMINAL_STATUSES.has(status);
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(msgRef);
    const existing = snap.exists
      ? (snap.data() as {
          status?: RtdnMessageStatus;
          finalized?: boolean;
          leaseOwnerId?: string | null;
        })
      : null;

    const check = evaluateRtdnFinalization(existing, expectedLeaseOwnerId);
    if (check === "ALREADY_TERMINAL") {
      return { outcome: "ALREADY_TERMINAL", supersededByTerminal: true };
    }
    if (check === "LEASE_MISMATCH") {
      const supersededByTerminal = Boolean(
        existing?.finalized === true ||
          (existing?.status && RTDN_TERMINAL_STATUSES.has(existing.status))
      );
      return { outcome: "LEASE_MISMATCH", supersededByTerminal };
    }

    const patch: Record<string, unknown> = {
      status,
      ...extraFields,
      updatedAt: Timestamp.now(),
    };
    if (isTerminal) {
      patch.finalized = true;
      patch.leaseOwnerId = null;
      patch.completedAt = Timestamp.now();
    }

    tx.set(msgRef, patch, { merge: true });
    return { outcome: "FINALIZED", supersededByTerminal: false };
  });
}

/**
 * HIGH RISK 2.2: Транзакционное завершение reconciliation с проверкой актуального lastMessageId.
 * Не очищает новый токен, если другой RTDN успел повторно поставить запись в очередь.
 */
async function markReconciliationDoneIfQueued(
  tokenHash: string,
  uid: string | null,
  playState: SubscriptionPurchaseV2["subscriptionState"] = undefined,
  expectedLastMessageId?: string,
  expectedReconcileLeaseOwnerId?: string
): Promise<"RECONCILED" | "NOT_FOUND" | "ALREADY_RECONCILED" | "SKIPPED_SUPERSEDED" | "LEASE_LOST"> {
  const ref = db.collection("pending_rtdn_reconciliations").doc(tokenHash);
  const nowTs = Timestamp.now();

  const txResult = await db.runTransaction(async (tx) => {
    const snap = await tx.get(ref);
    if (!snap.exists) {
      return { outcome: "NOT_FOUND" as const, lastMessageId: null as string | null };
    }
    const data = snap.data() as PendingRtdnReconciliation;
    if (data.status === "RECONCILED") {
      return { outcome: "ALREADY_RECONCILED" as const, lastMessageId: data.lastMessageId };
    }
    if (expectedLastMessageId && data.lastMessageId !== expectedLastMessageId) {
      return { outcome: "SKIPPED_SUPERSEDED" as const, lastMessageId: data.lastMessageId };
    }
    if (
      expectedReconcileLeaseOwnerId &&
      data.reconcileLeaseOwnerId !== expectedReconcileLeaseOwnerId
    ) {
      return { outcome: "LEASE_LOST" as const, lastMessageId: data.lastMessageId };
    }
    tx.update(ref, {
      status: "RECONCILED",
      purchaseToken: "",
      lastPlayState: playState ?? data.lastPlayState ?? null,
      lastCheckedAt: nowTs,
      reconcileLeaseOwnerId: null,
      reconcileLeaseStartedAtMs: null,
      reconciledAt: nowTs,
    });
    return { outcome: "RECONCILED" as const, lastMessageId: data.lastMessageId };
  });

  if (txResult.outcome === "RECONCILED") {
    await writeAuditLog(db, {
      action: "RTDN_RECONCILED",
      uid,
      details: { tokenHash, lastMessageId: txResult.lastMessageId },
    }).catch(() => undefined);
  }
  return txResult.outcome;
}

/**
 * BLOCKER 1.2: Активная серверная очистка просроченных записей reconciliation
 * как дополнительный слой защиты поверх Firestore TTL policy (expiresAt).
 */
async function cleanupExpiredReconciliations(limit = 50): Promise<number> {
  const nowTs = Timestamp.now();
  const expiredSnap = await db
    .collection("pending_rtdn_reconciliations")
    .where("expiresAt", "<=", nowTs)
    .limit(limit)
    .get();

  if (expiredSnap.empty) return 0;

  const batch = db.batch();
  expiredSnap.docs.forEach((docSnap) => {
    batch.delete(docSnap.ref);
  });
  await batch.commit();
  return expiredSnap.size;
}

/**
 * ЕДИНАЯ атомарная проверка и запись покупки.
 */
async function releaseReconciliationLeaseIfOwned(
  docRef: FirebaseFirestore.DocumentReference,
  workerLeaseId: string,
  extraPatch: Record<string, unknown> = {}
): Promise<boolean> {
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(docRef);
    if (!snap.exists) return false;
    const data = snap.data() as PendingRtdnReconciliation;
    if (data.reconcileLeaseOwnerId !== workerLeaseId) {
      return false;
    }
    tx.update(docRef, {
      ...extraPatch,
      lastCheckedAt: Timestamp.now(),
      reconcileLeaseOwnerId: null,
      reconcileLeaseStartedAtMs: null,
    });
    return true;
  });
}

/**
 * Вспомогательная отметка ошибки поколения (не затирает более новое поколение).
 */
async function markSyncGenerationFailed(
  syncStateRef: FirebaseFirestore.DocumentReference,
  requestGeneration: number,
  reason: string
): Promise<void> {
  await db.runTransaction(async (tx) => {
    const snap = await tx.get(syncStateRef);
    if (!snap.exists) return;
    const data = snap.data() as Partial<PurchaseSyncState>;
    if (data.generation !== requestGeneration || data.generationStatus === "APPLIED") {
      return;
    }
    tx.set(
      syncStateRef,
      {
        generationStatus: "FAILED",
        lastFailureReason: reason.slice(0, 64),
        updatedAt: Timestamp.now(),
      },
      { merge: true }
    );
  });
}

async function allocateSyncGeneration(
  syncStateRef: FirebaseFirestore.DocumentReference,
  deletionLockRef: FirebaseFirestore.DocumentReference,
  ownerUidHash: string
): Promise<number> {
  return db.runTransaction(async (tx) => {
    const [deletionSnap, syncSnap] = await Promise.all([
      tx.get(deletionLockRef),
      tx.get(syncStateRef),
    ]);
    if (
      deletionSnap.exists &&
      isAccountLockedForDeletion(deletionSnap.data() as AccountDeletionLock)
    ) {
      throw new HttpsError(
        "failed-precondition",
        "Account is being deleted or already deleted."
      );
    }
    const prev = syncSnap.exists ? (syncSnap.data() as Partial<PurchaseSyncState>) : null;
    if (prev?.ownerDeleted) {
      throw new HttpsError(
        "permission-denied",
        "Purchase token belonged to a deleted account."
      );
    }
    const nextGen = (prev?.generation ?? 0) + 1;
    tx.set(
      syncStateRef,
      {
        generation: nextGen,
        lastAppliedGeneration: prev?.lastAppliedGeneration ?? 0,
        generationStatus: "PENDING",
        generationStartedAtMs: Date.now(),
        ownerUidHash,
        ownerDeleted: false,
        lastFailureReason: null,
        updatedAt: Timestamp.now(),
      } as PurchaseSyncState,
      { merge: true }
    );
    return nextGen;
  });
}

async function syncPurchaseToFirestore(params: {
  uid: string;
  purchaseToken: string;
  packageName: string;
  source: "VERIFY" | "RESTORE" | "RTDN" | "RECONCILE";
  uidKeyring: HmacKeyring;
  expectedLastMessageId?: string;
  expectedReconcileLeaseOwnerId?: string;
}): Promise<SyncPurchaseResult> {
  const {
    uid,
    purchaseToken,
    packageName,
    source,
    uidKeyring,
    expectedLastMessageId,
    expectedReconcileLeaseOwnerId,
  } = params;
  const expectedPkg = PLAY_PACKAGE_NAME.value();
  const expectedProductId = PLAY_PRODUCT_ID.value();
  const expectedBasePlanId = PLAY_BASE_PLAN_ID.value();

  const tokenHash = hashPurchaseToken(purchaseToken);
  const uidCandidates = computeCandidateUidHmacs(uid, uidKeyring);
  const currentOwnerUidHash = uidCandidates[0].hash;
  const currentOwnerUidHashVersion = uidCandidates[0].version;

  const deletionLockRef = db.collection("account_deletions").doc(uid);
  const tokenRef = db.collection("purchase_records").doc(tokenHash);
  const accessRef = db.collection("users").doc(uid).collection("meta").doc("access");
  const syncStateRef = db.collection("purchase_sync_state").doc(tokenHash);

  // HIGH RISK 1: Для существующей покупки проверяем владельца, ownerDeleted и account_deletions
  // СТРОГО ДО выделения нового поколения. Чужой UID не может испортить поколение владельца.
  const [preDeletionSnap, preTokenSnap] = await Promise.all([
    deletionLockRef.get(),
    tokenRef.get(),
  ]);
  if (
    preDeletionSnap.exists &&
    isAccountLockedForDeletion(preDeletionSnap.data() as AccountDeletionLock)
  ) {
    throw new HttpsError(
      "failed-precondition",
      "Account is being deleted or already deleted."
    );
  }

  let requestGeneration: number | null = null;
  if (preTokenSnap.exists) {
    const existingPre = preTokenSnap.data() as PurchaseRecord;
    if (existingPre.ownerDeleted) {
      throw new HttpsError(
        "permission-denied",
        "Purchase token belonged to a deleted account."
      );
    }
    if (!hashMatchesAnyCandidate(existingPre.ownerUidHash, uidCandidates)) {
      throw new HttpsError(
        "permission-denied",
        "Purchase token is already bound to another account."
      );
    }
    requestGeneration = await allocateSyncGeneration(
      syncStateRef,
      deletionLockRef,
      currentOwnerUidHash
    );
  }

  let purchase: SubscriptionPurchaseV2;
  try {
    purchase = await fetchPlaySubscriptionV2(packageName, purchaseToken);
  } catch (apiErr) {
    if (requestGeneration !== null) {
      await markSyncGenerationFailed(
        syncStateRef,
        requestGeneration,
        "PLAY_API_ERROR"
      ).catch(() => undefined);
    }
    throw apiErr;
  }

  const validation = validateProductMatch(
    purchase,
    packageName,
    expectedPkg,
    expectedProductId,
    expectedBasePlanId
  );

  if (!validation.valid || !validation.expiryTimeMs) {
    if (requestGeneration !== null) {
      await markSyncGenerationFailed(
        syncStateRef,
        requestGeneration,
        validation.reason ?? "VALIDATION_FAILED"
      ).catch(() => undefined);
    }
    await writeAuditLog(db, {
      action: "PURCHASE_REJECTED",
      uid,
      details: {
        source,
        reason: validation.reason ?? "UNKNOWN",
        tokenHash,
      },
    }).catch(() => undefined);
    throw new HttpsError(
      "failed-precondition",
      `Purchase validation failed: ${validation.reason}`
    );
  }

  if (source !== "RTDN" && source !== "RECONCILE" && !verifyExternalAccountId(purchase, uid)) {
    if (requestGeneration !== null) {
      await markSyncGenerationFailed(
        syncStateRef,
        requestGeneration,
        "EXTERNAL_ACCOUNT_ID_MISMATCH"
      ).catch(() => undefined);
    }
    await writeAuditLog(db, {
      action: "PURCHASE_REJECTED",
      uid,
      details: {
        source,
        reason: "EXTERNAL_ACCOUNT_ID_MISMATCH",
        tokenHash,
      },
    }).catch(() => undefined);
    throw new HttpsError(
      "permission-denied",
      "Purchase belongs to a different ADIL FARM account."
    );
  }

  // Первая покупка: поколение выделяется ТОЛЬКО после успешных проверок продукта и владельца.
  if (requestGeneration === null) {
    requestGeneration = await allocateSyncGeneration(
      syncStateRef,
      deletionLockRef,
      currentOwnerUidHash
    );
  }

  const finalGeneration = requestGeneration;
  const linkedHash = purchase.linkedPurchaseToken
    ? hashPurchaseToken(purchase.linkedPurchaseToken)
    : null;
  const nowMs = Date.now();
  const nowTs = Timestamp.fromMillis(nowMs);
  const mapped = deriveAccessStatusFromPlay(
    purchase.subscriptionState,
    validation.expiryTimeMs,
    nowMs
  );
  const initialAckState =
    purchase.acknowledgementState ?? "ACKNOWLEDGEMENT_STATE_PENDING";

  const reconRef =
    source === "RECONCILE" && expectedReconcileLeaseOwnerId
      ? db.collection("pending_rtdn_reconciliations").doc(tokenHash)
      : null;

  // HIGH RISK 2: НИКАКИХ изменяемых внешних переменных — только структурированный return!
  const txResult = await db.runTransaction(async (tx): Promise<{
    outcome: "APPLIED" | "STALE_GENERATION" | "RECONCILED";
    access: AccessDocument;
    staleGenerationIgnored: boolean;
    reconciledInTransaction: boolean;
  }> => {
    const reads: Promise<FirebaseFirestore.DocumentSnapshot>[] = [
      tx.get(deletionLockRef),
      tx.get(tokenRef),
      tx.get(accessRef),
      tx.get(syncStateRef),
    ];
    if (reconRef) {
      reads.push(tx.get(reconRef));
    }
    const snaps = await Promise.all(reads);
    const [deletionSnap, existingTokenSnap, accessSnap, syncStateSnap] = snaps;
    const reconSnap = reconRef ? snaps[4] : null;

    if (
      deletionSnap.exists &&
      isAccountLockedForDeletion(deletionSnap.data() as AccountDeletionLock)
    ) {
      throw new HttpsError(
        "failed-precondition",
        "Account is being deleted or already deleted."
      );
    }

    if (reconRef && expectedReconcileLeaseOwnerId) {
      if (!reconSnap || !reconSnap.exists) {
        throw new HttpsError("aborted", "RECONCILE_LEASE_LOST");
      }
      const reconData = reconSnap.data() as PendingRtdnReconciliation;
      if (
        reconData.status !== "PENDING_RECONCILIATION" ||
        (expectedLastMessageId && reconData.lastMessageId !== expectedLastMessageId) ||
        reconData.reconcileLeaseOwnerId !== expectedReconcileLeaseOwnerId
      ) {
        throw new HttpsError("aborted", "RECONCILE_LEASE_LOST");
      }
    }

    if (existingTokenSnap.exists) {
      const existingData = existingTokenSnap.data() as PurchaseRecord;
      if (existingData.ownerDeleted) {
        throw new HttpsError(
          "permission-denied",
          "Purchase token belonged to a deleted account."
        );
      }
      if (!hashMatchesAnyCandidate(existingData.ownerUidHash, uidCandidates)) {
        throw new HttpsError(
          "permission-denied",
          "Purchase token is already bound to another account."
        );
      }
    }

    const syncState = syncStateSnap.exists
      ? (syncStateSnap.data() as Partial<PurchaseSyncState>)
      : null;
    if (syncState?.ownerDeleted) {
      throw new HttpsError(
        "permission-denied",
        "Purchase token belonged to a deleted account."
      );
    }

    const currentGen = syncState?.generation ?? finalGeneration;
    const lastAppliedGen = syncState?.lastAppliedGeneration ?? 0;
    if (finalGeneration !== currentGen || lastAppliedGen >= finalGeneration) {
      const currentAccess = (accessSnap.data() as AccessDocument) ?? ({
        accessStatus: "READ_ONLY",
        trialStartedAt: null,
        accessEndsAt: null,
        isComplimentary: false,
        lastVerifiedAt: nowTs,
        allowExtendAfterTime: null,
        statusReason: "EXPIRED",
        updatedAt: nowTs,
      } as AccessDocument);
      return {
        outcome: "STALE_GENERATION",
        access: currentAccess,
        staleGenerationIgnored: true,
        reconciledInTransaction: false,
      };
    }

    if (linkedHash) {
      const linkedRef = db.collection("purchase_records").doc(linkedHash);
      const linkedSnap = await tx.get(linkedRef);
      if (linkedSnap.exists) {
        const linkedData = linkedSnap.data() as PurchaseRecord;
        if (linkedData.ownerDeleted) {
          throw new HttpsError(
            "permission-denied",
            "Linked purchase chain belonged to a deleted account."
          );
        }
        if (!hashMatchesAnyCandidate(linkedData.ownerUidHash, uidCandidates)) {
          throw new HttpsError(
            "permission-denied",
            "Linked purchase chain is bound to another account."
          );
        }
      }
    }

    const prev = accessSnap.exists
      ? (accessSnap.data() as Partial<AccessDocument>)
      : {};
    const isComplimentary = prev.isComplimentary === true;

    const record: PurchaseRecord = {
      ownerUid: uid,
      ownerUidHash: currentOwnerUidHash,
      ownerUidHashVersion: currentOwnerUidHashVersion,
      tokenHash,
      purchaseToken,
      linkedPurchaseTokenHash: linkedHash,
      packageName: expectedPkg,
      productId: expectedProductId,
      basePlanId: expectedBasePlanId,
      subscriptionState:
        purchase.subscriptionState ?? "SUBSCRIPTION_STATE_EXPIRED",
      acknowledgementState: initialAckState,
      expiryTimeIso: validation.lineItem?.expiryTime ?? null,
      allowExtendAfterTimeIso: validation.allowExtendAfterTime ?? null,
      lastVerifiedAt: nowTs,
      syncGeneration: finalGeneration,
      ownerDeleted: false,
      ownerDeletedAt: null,
    };

    tx.set(tokenRef, record, { merge: true });

    const nextAccess: AccessDocument = {
      accessStatus: isComplimentary ? "PAID_ACTIVE" : mapped.accessStatus,
      trialStartedAt: prev.trialStartedAt ?? null,
      accessEndsAt: isComplimentary
        ? prev.accessEndsAt ?? null
        : Timestamp.fromMillis(validation.expiryTimeMs!),
      isComplimentary,
      lastVerifiedAt: nowTs,
      allowExtendAfterTime: validation.allowExtendAfterTime ?? null,
      statusReason: isComplimentary ? "COMPLIMENTARY" : mapped.reason,
      updatedAt: nowTs,
    };

    tx.set(accessRef, nextAccess, { merge: true });
    tx.set(
      syncStateRef,
      {
        generation: currentGen,
        lastAppliedGeneration: finalGeneration,
        generationStatus: "APPLIED",
        ownerUidHash: currentOwnerUidHash,
        ownerDeleted: false,
        lastFailureReason: null,
        updatedAt: nowTs,
      } as PurchaseSyncState,
      { merge: true }
    );

    if (reconRef) {
      tx.update(reconRef, {
        status: "RECONCILED",
        purchaseToken: "",
        lastPlayState: purchase.subscriptionState ?? null,
        lastCheckedAt: nowTs,
        reconcileLeaseOwnerId: null,
        reconcileLeaseStartedAtMs: null,
        reconciledAt: nowTs,
      });
      return {
        outcome: "RECONCILED",
        access: nextAccess,
        staleGenerationIgnored: false,
        reconciledInTransaction: true,
      };
    }

    return {
      outcome: "APPLIED",
      access: nextAccess,
      staleGenerationIgnored: false,
      reconciledInTransaction: false,
    };
  });

  if (txResult.staleGenerationIgnored) {
    return {
      access: txResult.access,
      acknowledgementState: initialAckState,
      acknowledgementPending:
        txResult.access.accessStatus === "PAID_ACTIVE" &&
        initialAckState === "ACKNOWLEDGEMENT_STATE_PENDING",
    };
  }

  let finalAckState = initialAckState;
  let acknowledgementPending = false;
  if (
    mapped.accessStatus === "PAID_ACTIVE" &&
    initialAckState === "ACKNOWLEDGEMENT_STATE_PENDING"
  ) {
    // v2.4: Единый путь подтверждения через claimAckLease -> Google Play API -> finalizeAckAttempt.
    const ackResult = await attemptAcknowledgeWithLease(
      tokenRef,
      `sync_${source}_${crypto.randomUUID()}`,
      purchase
    );
    if (ackResult.acknowledgementState) {
      finalAckState = ackResult.acknowledgementState;
    }
    acknowledgementPending = ackResult.acknowledgementPending;
    if (ackResult.outcome === "RESCHEDULED") {
      await writeAuditLog(db, {
        action: "PURCHASE_ACKNOWLEDGE_PENDING",
        uid,
        details: {
          source,
          tokenHash,
          productId: expectedProductId,
        },
      }).catch(() => undefined);
    }
  }

  if (!txResult.reconciledInTransaction) {
    await markReconciliationDoneIfQueued(
      tokenHash,
      uid,
      purchase.subscriptionState,
      expectedLastMessageId,
      expectedReconcileLeaseOwnerId
    ).catch(() => undefined);
  } else {
    await writeAuditLog(db, {
      action: "RTDN_RECONCILED",
      uid,
      details: { tokenHash, lastMessageId: expectedLastMessageId ?? null },
    }).catch(() => undefined);
  }

  await writeAuditLog(db, {
    action: source === "RESTORE" ? "PURCHASE_RESTORED" : "PURCHASE_VERIFIED",
    uid,
    details: {
      source,
      tokenHash,
      syncGeneration: finalGeneration,
      subscriptionState: purchase.subscriptionState ?? "UNKNOWN",
      acknowledgementState: finalAckState,
      accessStatus: txResult.access.accessStatus,
    },
  }).catch(() => undefined);

  return {
    access: txResult.access,
    acknowledgementState: finalAckState,
    acknowledgementPending,
  };
}

/**
 * 1. claimTrial() — атомарная выдача 90 дней с поддержкой произвольного числа прошлых ключей.
 */
export const claimTrial = onCall(
  {
    enforceAppCheck: true,
    secrets: [TRIAL_HMAC_SECRET, TRIAL_HMAC_PREV_KEYS_JSON],
    maxInstances: 10,
  },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const uid = request.auth.uid;
    const email = request.auth.token.email;
    const emailVerified = request.auth.token.email_verified === true;

    if (!email || !emailVerified) {
      throw new HttpsError(
        "failed-precondition",
        "A verified Google email is required to claim the trial."
      );
    }

    const allowed = await enforceRateLimit(db, `claimTrial_${uid}`, 10, 60 * 60 * 1000);
    if (!allowed) {
      throw new HttpsError("resource-exhausted", "Too many requests.");
    }

    const trialCandidates = computeCandidateEmailHmacs(email, getTrialKeyring());
    const currentClaim = trialCandidates[0];
    const currentClaimRef = db.collection("trial_claims").doc(currentClaim.hash);
    const candidateClaimRefs = trialCandidates.map((c) =>
      db.collection("trial_claims").doc(c.hash)
    );
    const deletionLockRef = db.collection("account_deletions").doc(uid);
    const accessRef = db.collection("users").doc(uid).collection("meta").doc("access");

    const nowMs = Date.now();
    const nowTs = Timestamp.fromMillis(nowMs);
    const endsTs = Timestamp.fromMillis(nowMs + TRIAL_DURATION_DAYS * MS_PER_DAY);

    const result = await db.runTransaction(async (tx) => {
      const [deletionSnap, accessSnap, ...claimSnaps] = await Promise.all([
        tx.get(deletionLockRef),
        tx.get(accessRef),
        ...candidateClaimRefs.map((ref) => tx.get(ref)),
      ]);

      if (
        deletionSnap.exists &&
        isAccountLockedForDeletion(deletionSnap.data() as AccountDeletionLock)
      ) {
        throw new HttpsError(
          "failed-precondition",
          "Account is being deleted or already deleted."
        );
      }

      if (accessSnap.exists) {
        return {
          alreadyInitialized: true,
          granted: false,
          access: accessSnap.data() as AccessDocument,
        };
      }

      const trialAlreadyUsed = claimSnaps.some((s) => s.exists);
      if (trialAlreadyUsed) {
        const readOnlyAccess: AccessDocument = {
          accessStatus: "READ_ONLY",
          trialStartedAt: null,
          accessEndsAt: null,
          isComplimentary: false,
          lastVerifiedAt: nowTs,
          allowExtendAfterTime: null,
          statusReason: "TRIAL_ALREADY_USED",
          updatedAt: nowTs,
        };
        tx.set(accessRef, readOnlyAccess);
        return {
          alreadyInitialized: false,
          granted: false,
          access: readOnlyAccess,
        };
      }

      tx.set(currentClaimRef, {
        claimedAt: nowTs,
        hmacKeyVersion: currentClaim.version,
      });
      const trialAccess: AccessDocument = {
        accessStatus: "TRIAL_ACCOUNT",
        trialStartedAt: nowTs,
        accessEndsAt: endsTs,
        isComplimentary: false,
        lastVerifiedAt: nowTs,
        allowExtendAfterTime: null,
        statusReason: "TRIAL_GRANTED",
        updatedAt: nowTs,
      };
      tx.set(accessRef, trialAccess);

      return {
        alreadyInitialized: false,
        granted: true,
        access: trialAccess,
      };
    });

    if (!result.alreadyInitialized) {
      await writeAuditLog(db, {
        action: result.granted ? "TRIAL_GRANTED" : "TRIAL_DENIED_ALREADY_USED",
        uid,
        details: {
          hmacHashPrefix: currentClaim.hash.slice(0, 12),
          hmacKeyVersion: currentClaim.version,
        },
      }).catch(() => undefined);
    }

    return {
      accessStatus: result.access.accessStatus,
      statusReason: result.access.statusReason,
      accessEndsAtMs: result.access.accessEndsAt?.toMillis() ?? null,
      isComplimentary: result.access.isComplimentary,
    };
  }
);

/** 2. verifyPurchase() */
export const verifyPurchase = onCall(
  {
    enforceAppCheck: true,
    secrets: [UID_HMAC_SECRET, UID_HMAC_PREV_KEYS_JSON],
    maxInstances: 10,
  },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const uid = request.auth.uid;
    const inputCheck = validatePurchaseInput(
      request.data?.purchaseToken,
      request.data?.packageName,
      PLAY_PACKAGE_NAME.value()
    );
    if (!inputCheck.valid || !inputCheck.purchaseToken || !inputCheck.packageName) {
      throw new HttpsError(
        "invalid-argument",
        `Invalid purchase request: ${inputCheck.reason}`
      );
    }

    const ipHash = hashIpAddress(request.rawRequest?.ip);
    if (!ipHash) {
      console.warn("verifyPurchase: request.rawRequest.ip missing; skipping shared IP bucket");
    }
    const allowedUid = await enforceRateLimit(db, `verifyPurchase_${uid}`, 20, 60 * 60 * 1000);
    const allowedIp = ipHash
      ? await enforceRateLimit(db, `verifyPurchase_ip_${ipHash}`, 60, 60 * 60 * 1000)
      : true;
    if (!allowedUid || !allowedIp) {
      throw new HttpsError("resource-exhausted", "Too many requests.");
    }

    const syncResult = await syncPurchaseToFirestore({
      uid,
      purchaseToken: inputCheck.purchaseToken,
      packageName: inputCheck.packageName,
      source: "VERIFY",
      uidKeyring: getUidKeyring(),
    });

    return {
      accessStatus: syncResult.access.accessStatus,
      statusReason: syncResult.access.statusReason,
      accessEndsAtMs: syncResult.access.accessEndsAt?.toMillis() ?? null,
      allowExtendAfterTime: syncResult.access.allowExtendAfterTime,
      isComplimentary: syncResult.access.isComplimentary,
      acknowledgementState: syncResult.acknowledgementState,
      acknowledgementPending: syncResult.acknowledgementPending,
    };
  }
);

/** 3. restorePurchase() */
export const restorePurchase = onCall(
  {
    enforceAppCheck: true,
    secrets: [UID_HMAC_SECRET, UID_HMAC_PREV_KEYS_JSON],
    maxInstances: 10,
  },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const uid = request.auth.uid;
    const inputCheck = validatePurchaseInput(
      request.data?.purchaseToken,
      request.data?.packageName,
      PLAY_PACKAGE_NAME.value()
    );
    if (!inputCheck.valid || !inputCheck.purchaseToken || !inputCheck.packageName) {
      throw new HttpsError(
        "invalid-argument",
        `Invalid restore request: ${inputCheck.reason}`
      );
    }

    const ipHash = hashIpAddress(request.rawRequest?.ip);
    if (!ipHash) {
      console.warn("restorePurchase: request.rawRequest.ip missing; skipping shared IP bucket");
    }
    const allowedUid = await enforceRateLimit(db, `restorePurchase_${uid}`, 15, 60 * 60 * 1000);
    const allowedIp = ipHash
      ? await enforceRateLimit(db, `restorePurchase_ip_${ipHash}`, 40, 60 * 60 * 1000)
      : true;
    if (!allowedUid || !allowedIp) {
      throw new HttpsError("resource-exhausted", "Too many requests.");
    }

    const syncResult = await syncPurchaseToFirestore({
      uid,
      purchaseToken: inputCheck.purchaseToken,
      packageName: inputCheck.packageName,
      source: "RESTORE",
      uidKeyring: getUidKeyring(),
    });

    return {
      accessStatus: syncResult.access.accessStatus,
      statusReason: syncResult.access.statusReason,
      accessEndsAtMs: syncResult.access.accessEndsAt?.toMillis() ?? null,
      allowExtendAfterTime: syncResult.access.allowExtendAfterTime,
      isComplimentary: syncResult.access.isComplimentary,
      acknowledgementState: syncResult.acknowledgementState,
      acknowledgementPending: syncResult.acknowledgementPending,
    };
  }
);

/** 4. processPlayNotification() (RTDN Pub/Sub Push) */
export const processPlayNotification = onRequest(
  {
    secrets: [UID_HMAC_SECRET, UID_HMAC_PREV_KEYS_JSON],
    maxInstances: 10,
  },
  async (req, res) => {
    if (req.method !== "POST") {
      res.status(405).send("Method Not Allowed");
      return;
    }

    let msgRef: FirebaseFirestore.DocumentReference | null = null;
    let currentMessageId = "";
    let currentLeaseOwnerId = "";
    let reachedTerminalStatus = false;

    try {
      const authHeader = req.headers.authorization ?? "";
      const match = authHeader.match(/^Bearer\s+(.+)$/i);
      if (!match) {
        res.status(401).send("Missing Bearer token");
        return;
      }

      const ticket = await oidcClient.verifyIdToken({
        idToken: match[1],
        audience: RTDN_EXPECTED_AUDIENCE.value(),
      });
      const payload = ticket.getPayload();
      if (
        !payload?.email ||
        payload.email !== RTDN_SERVICE_ACCOUNT_EMAIL.value() ||
        payload.email_verified !== true
      ) {
        res.status(403).send("Invalid Pub/Sub sender");
        return;
      }

      const message = req.body?.message;
      const messageId = String(message?.messageId ?? "").trim();
      const rawData = String(message?.data ?? "").trim();
      if (!messageId || !rawData) {
        res.status(400).send("Invalid Pub/Sub message");
        return;
      }

      currentMessageId = messageId;
      msgRef = db.collection("rtdn_messages").doc(messageId);
      const nowMs = Date.now();
      const leaseOwnerId = crypto.randomUUID();

      const decision = await db.runTransaction(async (tx) => {
        const snap = await tx.get(msgRef!);
        const existing = snap.exists
          ? (snap.data() as {
              status?: RtdnMessageStatus;
              finalized?: boolean;
              processingStartedAtMs?: number;
              attempts?: number;
              unknownTokenAttempts?: number;
            })
          : null;

        const nextAction = evaluateRtdnDecision(existing, nowMs);
        if (nextAction === "PROCESS") {
          tx.set(
            msgRef!,
            {
              status: "PROCESSING" as RtdnMessageStatus,
              finalized: false,
              leaseOwnerId,
              processingStartedAtMs: nowMs,
              attempts: (existing?.attempts ?? 0) + 1,
              updatedAt: Timestamp.fromMillis(nowMs),
            },
            { merge: true }
          );
        }
        return {
          action: nextAction,
          isRetry: Boolean(existing),
          previousUnknownAttempts: existing?.unknownTokenAttempts ?? 0,
        };
      });

      if (decision.action === "SKIP_DUPLICATE") {
        await writeAuditLog(db, {
          action: "RTDN_DUPLICATE_IGNORED",
          uid: null,
          details: { messageId },
        }).catch(() => undefined);
        res.status(200).send("Duplicate ignored");
        return;
      }

      if (decision.action === "IN_PROGRESS") {
        res.status(503).send("Message currently processing, retry later");
        return;
      }

      currentLeaseOwnerId = leaseOwnerId;

      if (decision.isRetry) {
        await writeAuditLog(db, {
          action: "RTDN_RETRY_STARTED",
          uid: null,
          details: { messageId },
        }).catch(() => undefined);
      }

      const handleNotFinalized = async (
        outcome: "ALREADY_TERMINAL" | "LEASE_MISMATCH",
        supersededByTerminal: boolean
      ) => {
        await writeAuditLog(db, {
          action:
            outcome === "ALREADY_TERMINAL"
              ? "RTDN_TERMINAL_PROTECTED"
              : "RTDN_LEASE_LOST",
          uid: null,
          details: { messageId, supersededByTerminal },
        }).catch(() => undefined);
        res
          .status(supersededByTerminal ? 200 : 503)
          .send(supersededByTerminal ? "Already finalized" : "Lease lost, retry later");
      };

      const decoded = JSON.parse(
        Buffer.from(rawData, "base64").toString("utf8")
      ) as RtdnDecodedPayload;

      const expectedPkg = PLAY_PACKAGE_NAME.value();
      if (!decoded.packageName || decoded.packageName !== expectedPkg) {
        const resFin = await finalizeRtdnMessage(
          msgRef,
          currentLeaseOwnerId,
          "IGNORED_WRONG_PACKAGE"
        );
        if (resFin.outcome !== "FINALIZED") {
          await handleNotFinalized(resFin.outcome, resFin.supersededByTerminal);
          return;
        }
        reachedTerminalStatus = true;
        await writeAuditLog(db, {
          action: "RTDN_WRONG_PACKAGE_IGNORED",
          uid: null,
          details: { messageId, receivedPackage: decoded.packageName ?? null },
        }).catch(() => undefined);
        res.status(200).send("Ignored package mismatch");
        return;
      }

      if (decoded.testNotification) {
        const resFin = await finalizeRtdnMessage(msgRef, currentLeaseOwnerId, "TEST_OK");
        if (resFin.outcome !== "FINALIZED") {
          await handleNotFinalized(resFin.outcome, resFin.supersededByTerminal);
          return;
        }
        reachedTerminalStatus = true;
        res.status(200).send("Test notification acknowledged");
        return;
      }

      const subNotif = decoded.subscriptionNotification;
      const purchaseToken = subNotif?.purchaseToken;
      if (!purchaseToken) {
        const resFin = await finalizeRtdnMessage(
          msgRef,
          currentLeaseOwnerId,
          "IGNORED_NO_TOKEN"
        );
        if (resFin.outcome !== "FINALIZED") {
          await handleNotFinalized(resFin.outcome, resFin.supersededByTerminal);
          return;
        }
        reachedTerminalStatus = true;
        res.status(200).send("Ignored");
        return;
      }

      const notificationType = subNotif?.notificationType ?? null;
      if (notificationType !== null && !KNOWN_RTDN_NOTIFICATION_TYPES.has(notificationType)) {
        await writeAuditLog(db, {
          action: "RTDN_UNKNOWN_NOTIFICATION_TYPE",
          uid: null,
          details: { messageId, notificationType },
        }).catch(() => undefined);
      }

      const tokenHash = hashPurchaseToken(purchaseToken);
      const recordSnap = await db.collection("purchase_records").doc(tokenHash).get();
      if (!recordSnap.exists) {
        const retryDecision = evaluateUnknownTokenAction(decision.previousUnknownAttempts);

        // 1.3: Ставим в очередь reconciliation С purchaseToken ДО терминальной финализации,
        // чтобы ошибка записи очереди не привела к потере уведомления после UNKNOWN_TOKEN_EXHAUSTED.
        if (retryDecision.queueReconciliation) {
          const reconRef = db.collection("pending_rtdn_reconciliations").doc(tokenHash);
          const nowTs = Timestamp.now();
          const expiresTs = Timestamp.fromMillis(
            nowTs.toMillis() + RECONCILIATION_TTL_DAYS * MS_PER_DAY
          );
          await db.runTransaction(async (tx) => {
            const reconSnap = await tx.get(reconRef);
            if (!reconSnap.exists) {
              const doc: PendingRtdnReconciliation = {
                tokenHash,
                purchaseToken,
                lastMessageId: messageId,
                notificationType,
                packageName: expectedPkg,
                status: "PENDING_RECONCILIATION",
                lastPlayState: null,
                seenCount: 1,
                firstSeenAt: nowTs,
                lastSeenAt: nowTs,
                lastCheckedAt: Timestamp.fromMillis(0),
                reconciledAt: null,
                expiresAt: expiresTs,
              };
              tx.set(reconRef, doc);
            } else {
              const existing = reconSnap.data() as PendingRtdnReconciliation;
              tx.update(reconRef, {
                purchaseToken,
                lastMessageId: messageId,
                notificationType,
                status: "PENDING_RECONCILIATION",
                seenCount: (existing.seenCount ?? 0) + 1,
                lastSeenAt: nowTs,
                expiresAt: expiresTs,
              });
            }
          });
          await writeAuditLog(db, {
            action: "RTDN_RECONCILIATION_QUEUED",
            uid: null,
            details: { messageId, tokenHash, notificationType },
          }).catch(() => undefined);
        }

        const resFin = await finalizeRtdnMessage(
          msgRef,
          currentLeaseOwnerId,
          retryDecision.status,
          { unknownTokenAttempts: retryDecision.nextAttempts }
        );
        if (resFin.outcome !== "FINALIZED") {
          await handleNotFinalized(resFin.outcome, resFin.supersededByTerminal);
          return;
        }
        if (retryDecision.status === "UNKNOWN_TOKEN_EXHAUSTED") {
          reachedTerminalStatus = true;
        }

        await writeAuditLog(db, {
          action:
            retryDecision.status === "UNKNOWN_TOKEN_EXHAUSTED"
              ? "RTDN_UNKNOWN_TOKEN_EXHAUSTED"
              : "RTDN_UNKNOWN_TOKEN_RETRY",
          uid: null,
          details: { messageId, unknownTokenAttempts: retryDecision.nextAttempts },
        }).catch(() => undefined);

        res
          .status(retryDecision.httpStatus)
          .send(
            retryDecision.status === "UNKNOWN_TOKEN_EXHAUSTED"
              ? "Unknown token queued for reconciliation"
              : "Purchase record not ready yet, retry later"
          );
        return;
      }

      const record = recordSnap.data() as PurchaseRecord;
      if (record.ownerDeleted || !record.ownerUid) {
        const resFin = await finalizeRtdnMessage(
          msgRef,
          currentLeaseOwnerId,
          "OWNER_DELETED"
        );
        if (resFin.outcome !== "FINALIZED") {
          await handleNotFinalized(resFin.outcome, resFin.supersededByTerminal);
          return;
        }
        reachedTerminalStatus = true;
        res.status(200).send("Owner deleted");
        return;
      }

      const deletionSnap = await db.collection("account_deletions").doc(record.ownerUid).get();
      if (
        deletionSnap.exists &&
        isAccountLockedForDeletion(deletionSnap.data() as AccountDeletionLock)
      ) {
        const resFin = await finalizeRtdnMessage(
          msgRef,
          currentLeaseOwnerId,
          "OWNER_DELETED"
        );
        if (resFin.outcome !== "FINALIZED") {
          await handleNotFinalized(resFin.outcome, resFin.supersededByTerminal);
          return;
        }
        reachedTerminalStatus = true;
        res.status(200).send("Owner deleting or deleted");
        return;
      }

      try {
        await syncPurchaseToFirestore({
          uid: record.ownerUid,
          purchaseToken,
          packageName: expectedPkg,
          source: "RTDN",
          uidKeyring: getUidKeyring(),
        });
      } catch (syncErr) {
        if (
          syncErr instanceof HttpsError &&
          syncErr.code === "failed-precondition" &&
          String(syncErr.message).includes("deleted")
        ) {
          const resFin = await finalizeRtdnMessage(
            msgRef,
            currentLeaseOwnerId,
            "OWNER_DELETED"
          );
          if (resFin.outcome !== "FINALIZED") {
            await handleNotFinalized(resFin.outcome, resFin.supersededByTerminal);
            return;
          }
          reachedTerminalStatus = true;
          res.status(200).send("Owner deleted during RTDN");
          return;
        }
        throw syncErr;
      }

      const resFin = await finalizeRtdnMessage(
        msgRef,
        currentLeaseOwnerId,
        "PROCESSED",
        { notificationType }
      );
      if (resFin.outcome !== "FINALIZED") {
        await handleNotFinalized(resFin.outcome, resFin.supersededByTerminal);
        return;
      }
      reachedTerminalStatus = true;

      // Ошибка журналирования не может перезаписать терминальный статус PROCESSED на FAILED.
      await writeAuditLog(db, {
        action: "RTDN_PROCESSED",
        uid: record.ownerUid,
        details: { messageId, notificationType },
      }).catch(() => undefined);

      res.status(200).send("OK");
    } catch (err) {
      console.error("processPlayNotification failed:", err);
      // 1.2: Никогда не перезаписываем уже терминальный статус на FAILED.
      if (msgRef && currentLeaseOwnerId && !reachedTerminalStatus) {
        await finalizeRtdnMessage(msgRef, currentLeaseOwnerId, "FAILED", {
          lastErrorAt: Timestamp.now(),
        }).catch(() => undefined);
      }
      await writeAuditLog(db, {
        action: "RTDN_FAILED",
        uid: null,
        details: { messageId: currentMessageId || null },
      }).catch(() => undefined);
      res.status(500).send("Internal error");
    }
  }
);

/**
 * 5. deleteAccountAndData()
 * - Постраничное чтение и обновление purchase_records порциями по 400 документов
 *   (ограниченная память + лимит Firestore 500 ops/batch).
 */
export const deleteAccountAndData = onCall(
  {
    enforceAppCheck: true,
    secrets: [UID_HMAC_SECRET, UID_HMAC_PREV_KEYS_JSON],
    maxInstances: 10,
  },
  async (request) => {
    if (!request.auth) {
      throw new HttpsError("unauthenticated", "Authentication required.");
    }
    const uid = request.auth.uid;
    const uidCandidates = computeCandidateUidHmacs(uid, getUidKeyring());
    const currentOwnerUidHash = uidCandidates[0].hash;
    const currentOwnerUidHashVersion = uidCandidates[0].version;

    const deletionLockRef = db.collection("account_deletions").doc(uid);
    const startTs = Timestamp.now();
    const retentionExpiresAt = Timestamp.fromMillis(
      startTs.toMillis() + AUDIT_LOG_TTL_DAYS * MS_PER_DAY
    );
    await db.runTransaction(async (tx) => {
      const snap = await tx.get(deletionLockRef);
      if (!snap.exists) {
        const lock: AccountDeletionLock = {
          status: "DELETING",
          ownerUidHash: currentOwnerUidHash,
          ownerUidHashVersion: currentOwnerUidHashVersion,
          startedAt: startTs,
          completedAt: null,
          expiresAt: null,
        };
        tx.set(deletionLockRef, lock);
        return;
      }
      const existing = snap.data() as Partial<AccountDeletionLock>;
      if (existing.status === "DELETING" && existing.expiresAt != null) {
        // v2.3: Снимаем устаревший TTL у незавершённой блокировки DELETING (например, из v2.1).
        tx.set(deletionLockRef, { expiresAt: null }, { merge: true });
      } else if (existing.status === "DELETED" && !existing.expiresAt) {
        tx.set(deletionLockRef, { expiresAt: retentionExpiresAt }, { merge: true });
      }
    });

    await writeAuditLog(db, {
      action: "ACCOUNT_DELETE_STARTED",
      uid: null,
      details: {
        ownerUidHashPrefix: currentOwnerUidHash.slice(0, 12),
        uidKeyVersion: currentOwnerUidHashVersion,
      },
    }).catch(() => undefined);

    const userRef = db.collection("users").doc(uid);
    for (const collectionName of FARM_DATA_COLLECTIONS) {
      await db.recursiveDelete(userRef.collection(collectionName));
    }

    await db.recursiveDelete(userRef.collection("meta"));
    await db.recursiveDelete(userRef.collection("private"));
    await db.recursiveDelete(userRef);

    // 2.2: Постраничная выборка и очистка по 400 документов (limit + startAfter).
    const processedIds = new Set<string>();
    const deletedAt = Timestamp.now();
    let totalPseudonymized = 0;
    let batchesCommitted = 0;

    for (const candidate of uidCandidates) {
      let lastDoc: FirebaseFirestore.QueryDocumentSnapshot | null = null;
      while (true) {
        let query = db
          .collection("purchase_records")
          .where("ownerUidHash", "==", candidate.hash)
          .orderBy(FieldPath.documentId())
          .limit(Math.floor(PURCHASE_CLEANUP_BATCH_SIZE / 2));

        if (lastDoc) {
          query = query.startAfter(lastDoc);
        }

        const pageSnap = await query.get();
        if (pageSnap.empty) break;

        const batch = db.batch();
        let tokensInBatch = 0;

        for (const docSnap of pageSnap.docs) {
          if (processedIds.has(docSnap.id)) continue;
          processedIds.add(docSnap.id);
          batch.update(docSnap.ref, {
            ownerUid: null,
            purchaseToken: "",
            ownerDeleted: true,
            ownerDeletedAt: deletedAt,
          });
          batch.set(
            db.collection("purchase_sync_state").doc(docSnap.id),
            {
              ownerUidHash: currentOwnerUidHash,
              ownerDeleted: true,
              generationStatus: "FAILED",
              lastFailureReason: "OWNER_DELETED",
              updatedAt: deletedAt,
            },
            { merge: true }
          );
          tokensInBatch += 1;
        }

        if (tokensInBatch > 0) {
          await batch.commit();
          totalPseudonymized += tokensInBatch;
          batchesCommitted += 1;
        }

        lastDoc = pageSnap.docs[pageSnap.docs.length - 1];
        if (pageSnap.size < Math.floor(PURCHASE_CLEANUP_BATCH_SIZE / 2)) break;
      }
    }

    // v2.0: Очищаем «осиротевшие» документы purchase_sync_state без соответствующего purchase_records.
    let orphanSyncStatesMarked = 0;
    for (const candidate of uidCandidates) {
      let lastSyncDoc: FirebaseFirestore.QueryDocumentSnapshot | null = null;
      while (true) {
        let syncQuery = db
          .collection("purchase_sync_state")
          .where("ownerUidHash", "==", candidate.hash)
          .orderBy(FieldPath.documentId())
          .limit(PURCHASE_CLEANUP_BATCH_SIZE);
        if (lastSyncDoc) {
          syncQuery = syncQuery.startAfter(lastSyncDoc);
        }
        const syncPage = await syncQuery.get();
        if (syncPage.empty) break;

        const batch = db.batch();
        let updatedInBatch = 0;
        for (const docSnap of syncPage.docs) {
          if (processedIds.has(docSnap.id)) continue;
          processedIds.add(docSnap.id);
          batch.set(
            docSnap.ref,
            {
              ownerUidHash: currentOwnerUidHash,
              ownerDeleted: true,
              generationStatus: "FAILED",
              lastFailureReason: "OWNER_DELETED",
              updatedAt: deletedAt,
            },
            { merge: true }
          );
          updatedInBatch += 1;
        }
        if (updatedInBatch > 0) {
          await batch.commit();
          orphanSyncStatesMarked += updatedInBatch;
          batchesCommitted += 1;
        }
        lastSyncDoc = syncPage.docs[syncPage.docs.length - 1];
        if (syncPage.size < PURCHASE_CLEANUP_BATCH_SIZE) break;
      }
    }

    // v2.0: Анонимизируем личные следы (сырой uid) в audit_logs и выставляем TTL 365 дней.
    let auditLogsAnonymized = 0;
    let lastAuditDoc: FirebaseFirestore.QueryDocumentSnapshot | null = null;
    while (true) {
      let auditQuery = db
        .collection("audit_logs")
        .where("uid", "==", uid)
        .orderBy(FieldPath.documentId())
        .limit(PURCHASE_CLEANUP_BATCH_SIZE);
      if (lastAuditDoc) {
        auditQuery = auditQuery.startAfter(lastAuditDoc);
      }
      const auditPage = await auditQuery.get();
      if (auditPage.empty) break;

      const batch = db.batch();
      for (const docSnap of auditPage.docs) {
        batch.update(docSnap.ref, {
          uid: null,
          ownerUidHash: currentOwnerUidHash,
          anonymizedAt: deletedAt,
          expiresAt: retentionExpiresAt,
        });
      }
      await batch.commit();
      auditLogsAnonymized += auditPage.size;
      batchesCommitted += 1;
      lastAuditDoc = auditPage.docs[auditPage.docs.length - 1];
      if (auditPage.size < PURCHASE_CLEANUP_BATCH_SIZE) break;
    }

    await deletionLockRef.set(
      {
        status: "DELETED",
        completedAt: Timestamp.now(),
        expiresAt: retentionExpiresAt,
      },
      { merge: true }
    );

    await writeAuditLog(db, {
      action: "ACCOUNT_DELETED",
      uid: null,
      ownerUidHash: currentOwnerUidHash,
      details: {
        ownerUidHashPrefix: currentOwnerUidHash.slice(0, 12),
        tokensPseudonymized: totalPseudonymized,
        orphanSyncStatesMarked,
        auditLogsAnonymized,
        batchesCommitted,
      },
    }).catch(() => undefined);

    await admin.auth().deleteUser(uid);

    return {
      deleted: true,
      tokensPseudonymized: totalPseudonymized,
      orphanSyncStatesMarked,
      auditLogsAnonymized,
      batchesCommitted,
    };
  }
);

/**
 * Общая логика reconciliation неизвестных RTDN-токенов:
 * - если purchase_records появился -> синхронизирует через syncPurchaseToFirestore() и очищает purchaseToken;
 * - если записи ещё нет -> запрашивает Google Play API напрямую по сохранённому purchaseToken;
 *   если покупка уже EXPIRED или PENDING_PURCHASE_CANCELED -> закрывает очередь и очищает токен.
 */
async function runPendingRtdnReconciliation(batchLimit = 25) {
  const expiredCleaned = await cleanupExpiredReconciliations(50).catch(() => 0);

  // Справедливая очередь round-robin: сначала ещё не проверявшиеся (epoch 0), затем самые давние.
  const pendingSnap = await db
    .collection("pending_rtdn_reconciliations")
    .where("status", "==", "PENDING_RECONCILIATION")
    .orderBy("lastCheckedAt", "asc")
    .limit(batchLimit)
    .get();
  const workerLeaseId = crypto.randomUUID();
  const leaseMs = 2 * 60 * 1000;

  let reconciled = 0;
  let stillMissing = 0;
  let skippedDeleted = 0;
  let closedTerminalFromPlay = 0;

  for (const docSnap of pendingSnap.docs) {
    const item = docSnap.data() as PendingRtdnReconciliation;

    // Безопасный захват записи воркером (ручной и плановый reconciliation не конфликтуют).
    const nowLeaseMs = Date.now();
    const claimed = await db.runTransaction(async (tx) => {
      const freshSnap = await tx.get(docSnap.ref);
      if (!freshSnap.exists) return false;
      const fresh = freshSnap.data() as PendingRtdnReconciliation;
      if (fresh.status !== "PENDING_RECONCILIATION") return false;
      if (
        fresh.reconcileLeaseOwnerId &&
        typeof fresh.reconcileLeaseStartedAtMs === "number" &&
        nowLeaseMs - fresh.reconcileLeaseStartedAtMs < leaseMs
      ) {
        return false;
      }
      tx.update(docSnap.ref, {
        reconcileLeaseOwnerId: workerLeaseId,
        reconcileLeaseStartedAtMs: nowLeaseMs,
      });
      return true;
    });
    if (!claimed) continue;

    const recordSnap = await db.collection("purchase_records").doc(item.tokenHash).get();

    if (recordSnap.exists) {
      const record = recordSnap.data() as PurchaseRecord;
      if (record.ownerDeleted || !record.ownerUid || !record.purchaseToken) {
        await markReconciliationDoneIfQueued(item.tokenHash, null, record.subscriptionState, item.lastMessageId, workerLeaseId);
        skippedDeleted += 1;
        continue;
      }
      try {
        await syncPurchaseToFirestore({
          uid: record.ownerUid,
          purchaseToken: record.purchaseToken,
          packageName: item.packageName,
          source: "RECONCILE",
          uidKeyring: getUidKeyring(),
          expectedLastMessageId: item.lastMessageId,
          expectedReconcileLeaseOwnerId: workerLeaseId,
        });
        reconciled += 1;
      } catch (err) {
        if (err instanceof HttpsError && err.code === "aborted" && err.message === "RECONCILE_LEASE_LOST") {
          continue;
        }
        throw err;
      }
      continue;
    }

    // Записи ещё нет -> проверяем напрямую в Google Play API по сохранённому токену.
    if (!item.purchaseToken) {
      await releaseReconciliationLeaseIfOwned(docSnap.ref, workerLeaseId);
      stillMissing += 1;
      continue;
    }

    const playPurchase = await fetchPlaySubscriptionV2(item.packageName, item.purchaseToken);
    if (
      playPurchase.subscriptionState === "SUBSCRIPTION_STATE_EXPIRED" ||
      playPurchase.subscriptionState === "SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED"
    ) {
      await markReconciliationDoneIfQueued(
        item.tokenHash,
        null,
        playPurchase.subscriptionState,
        item.lastMessageId,
        workerLeaseId
      );
      closedTerminalFromPlay += 1;
    } else {
      await releaseReconciliationLeaseIfOwned(docSnap.ref, workerLeaseId, {
        lastPlayState: playPurchase.subscriptionState ?? null,
      });
      stillMissing += 1;
    }
  }

  return {
    checked: pendingSnap.size,
    reconciled,
    stillMissing,
    skippedDeleted,
    closedTerminalFromPlay,
    expiredCleaned,
  };
}

/** 6a. Ручной административный запуск сверки неизвестных RTDN-токенов. */
export const reconcilePendingRtdn = onCall(
  {
    secrets: [UID_HMAC_SECRET, UID_HMAC_PREV_KEYS_JSON],
    maxInstances: 3,
  },
  async (request) => {
    if (!request.auth || request.auth.token.admin !== true) {
      throw new HttpsError("permission-denied", "Admin privileges required.");
    }
    return runPendingRtdnReconciliation(50);
  }
);

/** 6b. Автоматический плановый запуск reconciliation раз в час (onSchedule). */
export const reconcilePendingRtdnScheduled = onSchedule(
  {
    schedule: "every 60 minutes",
    secrets: [UID_HMAC_SECRET, UID_HMAC_PREV_KEYS_JSON],
    maxInstances: 1,
  },
  async () => {
    const result = await runPendingRtdnReconciliation(25);
    console.log("reconcilePendingRtdnScheduled completed:", result);
  }
);

/**
 * 7. setComplimentary() — строго для администратора, с транзакционной проверкой
 *    account_deletions/{targetUid}.
 */
export const setComplimentary = onCall(
  {
    maxInstances: 5,
  },
  async (request) => {
    if (!request.auth || request.auth.token.admin !== true) {
      throw new HttpsError("permission-denied", "Admin privileges required.");
    }

    const targetUid = String(request.data?.targetUid ?? "").trim();
    const enabled = request.data?.enabled === true;

    if (!targetUid) {
      throw new HttpsError("invalid-argument", "targetUid is required.");
    }

    try {
      await admin.auth().getUser(targetUid);
    } catch {
      throw new HttpsError("not-found", "Target user does not exist.");
    }

    const nowTs = Timestamp.now();
    const deletionLockRef = db.collection("account_deletions").doc(targetUid);
    const accessRef = db
      .collection("users")
      .doc(targetUid)
      .collection("meta")
      .doc("access");

    // 1.1: Проверяем блокировку удаления ВНУТРИ той же транзакции.
    await db.runTransaction(async (tx) => {
      const [deletionSnap, snap] = await Promise.all([
        tx.get(deletionLockRef),
        tx.get(accessRef),
      ]);

      if (
        deletionSnap.exists &&
        isAccountLockedForDeletion(deletionSnap.data() as AccountDeletionLock)
      ) {
        throw new HttpsError(
          "failed-precondition",
          "Account is being deleted or already deleted."
        );
      }

      const prev = snap.exists ? (snap.data() as Partial<AccessDocument>) : {};
      const nextEndsAt = prev.accessEndsAt ?? null;
      const isPrevStillValid =
        nextEndsAt !== null && nextEndsAt.toMillis() > nowTs.toMillis();

      const nextDoc: AccessDocument = {
        accessStatus: enabled
          ? "PAID_ACTIVE"
          : isPrevStillValid && (prev.accessStatus === "TRIAL_ACCOUNT" || prev.accessStatus === "PAID_ACTIVE")
            ? prev.accessStatus
            : "READ_ONLY",
        trialStartedAt: prev.trialStartedAt ?? null,
        accessEndsAt: nextEndsAt,
        isComplimentary: enabled,
        lastVerifiedAt: nowTs,
        allowExtendAfterTime: prev.allowExtendAfterTime ?? null,
        statusReason: enabled
          ? "COMPLIMENTARY"
          : isPrevStillValid
            ? prev.statusReason ?? "EXPIRED"
            : "EXPIRED",
        updatedAt: nowTs,
      };
      tx.set(accessRef, nextDoc, { merge: true });
    });

    let auditLogged = true;
    try {
      await writeAuditLog(db, {
        action: "COMPLIMENTARY_UPDATED",
        uid: targetUid,
        details: { enabled, adminUid: request.auth.uid },
      });
    } catch (err) {
      auditLogged = false;
      console.error("setComplimentary audit log failed:", err);
    }

    return { targetUid, isComplimentary: enabled, auditLogged };
  }
);

/**
 * 10. Единый механизм аренды подтверждения покупки (v2.4):
 *     claimAckLease() -> Google Play API -> finalizeAckAttempt().
 *     Гарантирует, что запоздавший воркер после истечения аренды получает LEASE_LOST
 *     и не может перезаписать статус, счётчик попыток или чужую аренду.
 */
async function claimAckLease(
  purchaseRef: FirebaseFirestore.DocumentReference,
  ownerId: string,
  nowMs: number = Date.now()
): Promise<AckLeaseClaimResult> {
  const leaseId = crypto.randomUUID();
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(purchaseRef);
    const current = snap.exists ? (snap.data() as PurchaseRecord) : null;
    const decision = evaluateAckLeaseClaim(current, nowMs, ACK_LEASE_MS);
    if (decision !== "ALLOW" || !current) {
      return {
        claimed: false,
        reason: decision === "ALLOW" ? "NOT_FOUND" : decision,
      };
    }

    const leaseExpiresAtMs = nowMs + ACK_LEASE_MS;
    tx.update(purchaseRef, {
      ackLeaseId: leaseId,
      ackLeaseOwnerId: ownerId,
      ackLeaseStartedAtMs: nowMs,
      ackLeaseExpiresAtMs: leaseExpiresAtMs,
    });

    // Возвращаем СВЕЖИЙ снимок из транзакции, а не внешний docSnap.data().
    return {
      claimed: true,
      leaseId,
      ownerId,
      record: {
        ...current,
        ackLeaseId: leaseId,
        ackLeaseOwnerId: ownerId,
        ackLeaseStartedAtMs: nowMs,
        ackLeaseExpiresAtMs: leaseExpiresAtMs,
      },
    };
  });
}

async function finalizeAckAttempt(
  purchaseRef: FirebaseFirestore.DocumentReference,
  expectedLeaseId: string,
  buildPatch: (current: PurchaseRecord) => Record<string, unknown>
): Promise<{ outcome: AckFinalizeOutcome; exhaustedNow: boolean; errMsg?: string }> {
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(purchaseRef);
    const current = snap.exists ? (snap.data() as PurchaseRecord) : null;
    const check = evaluateAckLeaseFinalize(current, expectedLeaseId);
    if (check === "NOT_FOUND" || !current) {
      return { outcome: "NOT_FOUND", exhaustedNow: false };
    }
    if (check === "LEASE_LOST") {
      // Старый воркер ничего не меняет и не очищает чужую аренду.
      return { outcome: "LEASE_LOST", exhaustedNow: false };
    }

    const patch = buildPatch(current);
    tx.update(purchaseRef, {
      ...patch,
      ackLeaseId: null,
      ackLeaseOwnerId: null,
      ackLeaseStartedAtMs: null,
      ackLeaseExpiresAtMs: null,
    });
    return {
      outcome: "UPDATED",
      exhaustedNow: patch.ackExhausted === true,
      errMsg: typeof patch.ackLastError === "string" ? patch.ackLastError : undefined,
    };
  });
}

async function attemptAcknowledgeWithLease(
  purchaseRef: FirebaseFirestore.DocumentReference,
  ownerId: string,
  prefetchedPlayPurchase?: SubscriptionPurchaseV2
): Promise<{
  outcome:
    | "ACKNOWLEDGED"
    | "ALREADY_ACKNOWLEDGED"
    | "SKIPPED"
    | "NOT_FOUND"
    | "LEASE_HELD"
    | "LEASE_LOST"
    | "RESCHEDULED"
    | "EXHAUSTED";
  acknowledgementState?: "ACKNOWLEDGEMENT_STATE_PENDING" | "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED";
  acknowledgementPending: boolean;
}> {
  const claim = await claimAckLease(purchaseRef, ownerId);
  if (!claim.claimed) {
    switch (claim.reason) {
      case "ALREADY_ACKNOWLEDGED":
        return {
          outcome: "ALREADY_ACKNOWLEDGED",
          acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
          acknowledgementPending: false,
        };
      case "ACK_EXHAUSTED":
        // Не сбрасываем ackExhausted автоматически — для этого есть requeueExhaustedAcknowledgement().
        return {
          outcome: "EXHAUSTED",
          acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING",
          acknowledgementPending: true,
        };
      case "LEASE_HELD":
        return {
          outcome: "LEASE_HELD",
          acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING",
          acknowledgementPending: true,
        };
      case "OWNER_DELETED":
        return {
          outcome: "SKIPPED",
          acknowledgementPending: false,
        };
      case "NOT_FOUND":
      default:
        return {
          outcome: "NOT_FOUND",
          acknowledgementPending: true,
        };
    }
  }

  const rec = claim.record;
  const leaseId = claim.leaseId;

  const mapNonUpdated = (outcome: AckFinalizeOutcome) => {
    if (outcome === "LEASE_LOST") {
      return { outcome: "LEASE_LOST" as const, acknowledgementPending: true };
    }
    return { outcome: "NOT_FOUND" as const, acknowledgementPending: true };
  };

  // Некорректная запись без ownerUid или purchaseToken закрывается под защитой аренды.
  if (!rec.ownerUid || !rec.purchaseToken) {
    const fin = await finalizeAckAttempt(purchaseRef, leaseId, () => ({
      ackNextRetryAt: null,
      ackExhausted: true,
      ackLastError: "MISSING_OWNER_OR_TOKEN",
      lastVerifiedAt: Timestamp.now(),
    }));
    if (fin.outcome !== "UPDATED") {
      return mapNonUpdated(fin.outcome);
    }
    await writeAuditLog(db, {
      action: "PURCHASE_ACKNOWLEDGE_EXHAUSTED",
      uid: rec.ownerUid ?? null,
      details: { tokenHash: rec.tokenHash, reason: "MISSING_OWNER_OR_TOKEN" },
    }).catch(() => undefined);
    return { outcome: "EXHAUSTED", acknowledgementPending: false };
  }

  const deletionSnap = await db.collection("account_deletions").doc(rec.ownerUid).get();
  if (
    deletionSnap.exists &&
    isAccountLockedForDeletion(deletionSnap.data() as AccountDeletionLock)
  ) {
    const fin = await finalizeAckAttempt(purchaseRef, leaseId, () => ({
      ackNextRetryAt: null,
      ackExhausted: true,
      ackLastError: "OWNER_DELETING",
      lastVerifiedAt: Timestamp.now(),
    }));
    if (fin.outcome !== "UPDATED") {
      return mapNonUpdated(fin.outcome);
    }
    return { outcome: "SKIPPED", acknowledgementPending: false };
  }

  try {
    const playPurchase =
      prefetchedPlayPurchase ??
      (await fetchPlaySubscriptionV2(rec.packageName, rec.purchaseToken));

    if (playPurchase.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") {
      // v2.4.5: Единообразная проверка account_deletions и для уже подтверждённой покупки.
      const alreadyAckDeletionSnap = await db.collection("account_deletions").doc(rec.ownerUid).get();
      const deletedBeforeAlreadyAckFinalize =
        alreadyAckDeletionSnap.exists &&
        isAccountLockedForDeletion(alreadyAckDeletionSnap.data() as AccountDeletionLock);

      const fin = await finalizeAckAttempt(purchaseRef, leaseId, () => ({
        acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
        ackRetryCount: 0,
        ackNextRetryAt: null,
        ackExhausted: deletedBeforeAlreadyAckFinalize,
        ackLastError: deletedBeforeAlreadyAckFinalize ? "OWNER_DELETED_DURING_PLAY_FETCH" : null,
        lastVerifiedAt: Timestamp.now(),
      }));
      if (fin.outcome !== "UPDATED") {
        return mapNonUpdated(fin.outcome);
      }
      if (deletedBeforeAlreadyAckFinalize) {
        await writeAuditLog(db, {
          action: "PURCHASE_ACKNOWLEDGE_EXHAUSTED",
          uid: null,
          details: {
            tokenHash: rec.tokenHash,
            reason: "OWNER_DELETED_DURING_PLAY_FETCH",
            finalPlayAckState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
          },
        }).catch(() => undefined);
        return {
          outcome: "SKIPPED",
          acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
          acknowledgementPending: false,
        };
      }
      return {
        outcome: "ALREADY_ACKNOWLEDGED",
        acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
        acknowledgementPending: false,
      };
    }

    const nowMs = Date.now();
    const expiryMs = playPurchase.lineItems?.[0]?.expiryTime
      ? Date.parse(playPurchase.lineItems[0].expiryTime)
      : null;
    const mapped = deriveAccessStatusFromPlay(
      playPurchase.subscriptionState,
      expiryMs && !Number.isNaN(expiryMs) ? expiryMs : null,
      nowMs
    );

    if (mapped.accessStatus !== "PAID_ACTIVE") {
      const fin = await finalizeAckAttempt(purchaseRef, leaseId, () => ({
        subscriptionState: playPurchase.subscriptionState ?? rec.subscriptionState,
        ackNextRetryAt: null,
        ackExhausted: true,
        ackLastError: `NON_ACTIVE_STATE:${playPurchase.subscriptionState ?? "UNKNOWN"}`,
        lastVerifiedAt: Timestamp.now(),
      }));
      if (fin.outcome !== "UPDATED") {
        return mapNonUpdated(fin.outcome);
      }
      return { outcome: "SKIPPED", acknowledgementPending: false };
    }

    // v2.4.4: Повторная проверка блокировки удаления непосредственно перед внешним acknowledge.
    const preAckDeletionSnap = await db.collection("account_deletions").doc(rec.ownerUid).get();
    if (
      preAckDeletionSnap.exists &&
      isAccountLockedForDeletion(preAckDeletionSnap.data() as AccountDeletionLock)
    ) {
      const fin = await finalizeAckAttempt(purchaseRef, leaseId, () => ({
        ackNextRetryAt: null,
        ackExhausted: true,
        ackLastError: "OWNER_DELETING_BEFORE_ACK",
        lastVerifiedAt: Timestamp.now(),
      }));
      if (fin.outcome !== "UPDATED") {
        return mapNonUpdated(fin.outcome);
      }
      return { outcome: "SKIPPED", acknowledgementPending: false };
    }

    const finalAck = await acknowledgeIfPending(
      rec.packageName,
      rec.productId,
      rec.purchaseToken,
      playPurchase,
      rec.ownerUid
    );

    // v2.4.4: Если удаление началось ВО ВРЕМЯ внешнего запроса acknowledge,
    // фиксируем фактический статус Google Play, но не планируем повторы и не выдаём доступ.
    const postAckDeletionSnap = await db.collection("account_deletions").doc(rec.ownerUid).get();
    const deletedDuringAck =
      postAckDeletionSnap.exists &&
      isAccountLockedForDeletion(postAckDeletionSnap.data() as AccountDeletionLock);

    const fin = await finalizeAckAttempt(purchaseRef, leaseId, () => ({
      acknowledgementState: finalAck,
      ackRetryCount: 0,
      ackNextRetryAt: null,
      ackExhausted: deletedDuringAck,
      ackLastError: deletedDuringAck ? "OWNER_DELETED_DURING_ACK" : null,
      lastVerifiedAt: Timestamp.now(),
    }));
    if (fin.outcome !== "UPDATED") {
      return mapNonUpdated(fin.outcome);
    }
    if (deletedDuringAck) {
      await writeAuditLog(db, {
        action: "PURCHASE_ACKNOWLEDGE_EXHAUSTED",
        uid: null,
        details: {
          tokenHash: rec.tokenHash,
          reason: "OWNER_DELETED_DURING_ACK",
          finalPlayAckState: finalAck,
        },
      }).catch(() => undefined);
      return {
        outcome: "SKIPPED",
        acknowledgementState: finalAck,
        acknowledgementPending: false,
      };
    }
    return {
      outcome: "ACKNOWLEDGED",
      acknowledgementState: finalAck,
      acknowledgementPending: finalAck !== "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
    };
  } catch (err) {
    const errMsg = String(err instanceof Error ? err.message : err).slice(0, 160);
    const fin = await finalizeAckAttempt(purchaseRef, leaseId, (current) => {
      const nextRetryCount = (current.ackRetryCount ?? 0) + 1;
      if (nextRetryCount >= MAX_ACK_RETRIES) {
        return {
          ackRetryCount: nextRetryCount,
          ackNextRetryAt: null,
          ackExhausted: true,
          ackLastError: errMsg,
          lastVerifiedAt: Timestamp.now(),
        };
      }
      const nextDelayMs = computeNextAckRetryDelayMs(nextRetryCount);
      return {
        ackRetryCount: nextRetryCount,
        ackNextRetryAt: Timestamp.fromMillis(Date.now() + nextDelayMs),
        ackExhausted: false,
        ackLastError: errMsg,
        lastVerifiedAt: Timestamp.now(),
      };
    });

    if (fin.outcome !== "UPDATED") {
      return mapNonUpdated(fin.outcome);
    }
    if (fin.exhaustedNow) {
      await writeAuditLog(db, {
        action: "PURCHASE_ACKNOWLEDGE_EXHAUSTED",
        uid: rec.ownerUid,
        details: { tokenHash: rec.tokenHash, reason: errMsg },
      }).catch(() => undefined);
      return {
        outcome: "EXHAUSTED",
        acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING",
        acknowledgementPending: true,
      };
    }
    console.error("attemptAcknowledgeWithLease rescheduled:", rec.tokenHash, errMsg);
    return {
      outcome: "RESCHEDULED",
      acknowledgementState: "ACKNOWLEDGEMENT_STATE_PENDING",
      acknowledgementPending: true,
    };
  }
}

/**
 * Постраничный проход очереди: если первые 25 записей заняты активной арендой,
 * воркер продолжает проход до maxPages страниц, не блокируя остальные покупки.
 */
async function runPendingAcknowledgementsRetry(targetProcessCount = 25, maxPages = 5) {
  const nowTs = Timestamp.now();
  const workerOwnerId = `ack_worker_${crypto.randomUUID()}`;
  const pageSize = targetProcessCount;

  let checked = 0;
  let processed = 0;
  let acknowledged = 0;
  let alreadyAcknowledged = 0;
  let skipped = 0;
  let skippedLeaseHeld = 0;
  let leaseLost = 0;
  let rescheduled = 0;
  let exhausted = 0;

  let lastDoc: FirebaseFirestore.QueryDocumentSnapshot | null = null;
  for (let page = 0; page < maxPages && processed < targetProcessCount; page += 1) {
    let query = db
      .collection("purchase_records")
      .where("acknowledgementState", "==", "ACKNOWLEDGEMENT_STATE_PENDING")
      .where("ownerDeleted", "==", false)
      .where("ackExhausted", "==", false)
      .where("ackNextRetryAt", "<=", nowTs)
      .orderBy("ackNextRetryAt", "asc")
      .limit(pageSize);
    if (lastDoc) {
      query = query.startAfter(lastDoc);
    }

    const snap = await query.get();
    if (snap.empty) break;

    for (const docSnap of snap.docs) {
      if (processed >= targetProcessCount) break;
      checked += 1;
      const res = await attemptAcknowledgeWithLease(docSnap.ref, workerOwnerId);
      if (res.outcome === "LEASE_HELD") {
        skippedLeaseHeld += 1;
        continue;
      }
      processed += 1;
      if (res.outcome === "ACKNOWLEDGED") acknowledged += 1;
      else if (res.outcome === "ALREADY_ACKNOWLEDGED") alreadyAcknowledged += 1;
      else if (res.outcome === "SKIPPED") skipped += 1;
      else if (res.outcome === "LEASE_LOST") leaseLost += 1;
      else if (res.outcome === "RESCHEDULED") rescheduled += 1;
      else if (res.outcome === "EXHAUSTED") exhausted += 1;
    }

    lastDoc = snap.docs[snap.docs.length - 1];
    if (snap.size < pageSize) break;
  }

  return {
    checked,
    processed,
    acknowledged,
    alreadyAcknowledged,
    skipped,
    skippedLeaseHeld,
    leaseLost,
    rescheduled,
    exhausted,
  };
}

/** 10a. Плановый запуск повторного acknowledge раз в час (timeoutSeconds согласован с ACK_LEASE_MS). */
export const retryPendingAcknowledgementsScheduled = onSchedule(
  {
    schedule: "every 60 minutes",
    timeoutSeconds: ACK_FUNCTION_TIMEOUT_SECONDS,
    maxInstances: 1,
  },
  async () => {
    const result = await runPendingAcknowledgementsRetry(25, 5);
    console.log("retryPendingAcknowledgementsScheduled completed:", result);
  }
);

/** 10b. Ручной административный запуск повторного acknowledge. */
export const retryPendingAcknowledgements = onCall(
  {
    timeoutSeconds: ACK_FUNCTION_TIMEOUT_SECONDS,
    maxInstances: 3,
  },
  async (request) => {
    if (!request.auth || request.auth.token.admin !== true) {
      throw new HttpsError("permission-denied", "Admin privileges required.");
    }
    return runPendingAcknowledgementsRetry(50, 5);
  }
);

/**
 * 10c. Контролируемый административный повтор для покупки со статусом ackExhausted: true.
 *      Не сбрасывает активную аренду и пишет событие в audit_logs.
 */
export const requeueExhaustedAcknowledgement = onCall(
  {
    maxInstances: 3,
  },
  async (request) => {
    if (!request.auth || request.auth.token.admin !== true) {
      throw new HttpsError("permission-denied", "Admin privileges required.");
    }
    const tokenHash = String(request.data?.tokenHash ?? "").trim();
    const reason = String(request.data?.reason ?? "ADMIN_MANUAL_REQUEUE").trim().slice(0, 120);
    if (!tokenHash) {
      throw new HttpsError("invalid-argument", "tokenHash is required.");
    }

    const ref = db.collection("purchase_records").doc(tokenHash);
    const nowMs = Date.now();
    const nowTs = Timestamp.fromMillis(nowMs);

    const ownerUid = await db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) {
        throw new HttpsError("not-found", "Purchase record not found.");
      }
      const rec = snap.data() as PurchaseRecord;
      if (rec.ownerDeleted) {
        throw new HttpsError("failed-precondition", "Purchase belongs to a deleted account.");
      }
      if (rec.acknowledgementState === "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED") {
        throw new HttpsError("failed-precondition", "Purchase is already acknowledged.");
      }
      if (rec.ackExhausted !== true) {
        throw new HttpsError("failed-precondition", "Purchase acknowledgement is not exhausted.");
      }
      const leaseState = evaluateAckLeaseMetadataConsistency(rec, nowMs);
      if (leaseState === "INVALID") {
        console.error(
          "requeueExhaustedAcknowledgement: inconsistent ackLease metadata for tokenHash:",
          tokenHash
        );
        throw new HttpsError(
          "failed-precondition",
          "Corrupted or incomplete acknowledgement lease metadata."
        );
      }
      if (leaseState === "ACTIVE") {
        throw new HttpsError("aborted", "Active acknowledgement lease in progress.");
      }
      tx.update(ref, {
        ackExhausted: false,
        ackRetryCount: 0,
        ackNextRetryAt: nowTs,
        ackLastError: null,
        ackLeaseId: null,
        ackLeaseOwnerId: null,
        ackLeaseStartedAtMs: null,
        ackLeaseExpiresAtMs: null,
      });
      return rec.ownerUid ?? null;
    });

    await writeAuditLog(db, {
      action: "PURCHASE_ACKNOWLEDGE_ADMIN_REQUEUED",
      uid: ownerUid,
      details: { tokenHash, adminUid: request.auth.uid, reason },
    }).catch(() => undefined);

    return { requeued: true, tokenHash };
  }
);

/**
 * 10d. Постраничная миграция старых ACKNOWLEDGEMENT_STATE_PENDING записей без ackNextRetryAt.
 *      Не фильтрует по ownerDeleted == false в запросе, чтобы обнаруживать старые документы,
 *      у которых это поле отсутствует. Поддерживает курсор startAfterDocId и безопасный повтор.
 */
export const backfillLegacyPendingAcknowledgements = onCall(
  {
    maxInstances: 1,
  },
  async (request) => {
    if (!request.auth || request.auth.token.admin !== true) {
      throw new HttpsError("permission-denied", "Admin privileges required.");
    }

    const rawPageSize = Number(request.data?.pageSize ?? 100);
    const pageSize = Number.isFinite(rawPageSize)
      ? Math.min(200, Math.max(1, Math.floor(rawPageSize)))
      : 100;
    const rawMaxPages = Number(request.data?.maxPages ?? 5);
    const maxPages = Number.isFinite(rawMaxPages)
      ? Math.min(10, Math.max(1, Math.floor(rawMaxPages)))
      : 5;
    const startAfterDocIdRaw = String(request.data?.startAfterDocId ?? "").trim();

    const nowTs = Timestamp.now();
    let scanned = 0;
    let migrated = 0;
    let skippedMissing = 0;
    let skippedDeleted = 0;
    let skippedExhausted = 0;
    let skippedAlreadyScheduled = 0;
    let lastDocId: string | null = startAfterDocIdRaw || null;
    let done = false;

    for (let page = 0; page < maxPages; page += 1) {
      let query = db
        .collection("purchase_records")
        .where("acknowledgementState", "==", "ACKNOWLEDGEMENT_STATE_PENDING")
        .orderBy(FieldPath.documentId())
        .limit(pageSize);

      if (lastDocId) {
        query = query.startAfter(lastDocId);
      }

      const snap = await query.get();
      if (snap.empty) {
        done = true;
        lastDocId = null;
        break;
      }

      for (const docSnap of snap.docs) {
        scanned += 1;
        // v2.4.3: Повторное чтение и проверка ВНУТРИ транзакции защищают от гонки
        // с deleteAccountAndData() (ownerDeleted: true), ackExhausted и ackNextRetryAt.
        const txOutcome = await db.runTransaction(
          async (
            tx
          ): Promise<
            | "MIGRATED"
            | "SKIPPED_MISSING"
            | "SKIPPED_DELETED"
            | "SKIPPED_EXHAUSTED"
            | "SKIPPED_ALREADY_SCHEDULED"
          > => {
            const freshSnap = await tx.get(docSnap.ref);
            if (!freshSnap.exists) {
              return "SKIPPED_MISSING";
            }
            const current = freshSnap.data() as Partial<PurchaseRecord>;
            if (current.ownerDeleted === true) {
              return "SKIPPED_DELETED";
            }
            if (current.ackExhausted === true) {
              return "SKIPPED_EXHAUSTED";
            }
            if (current.ackNextRetryAt != null) {
              return "SKIPPED_ALREADY_SCHEDULED";
            }
            tx.update(docSnap.ref, {
              ackRetryCount: current.ackRetryCount ?? 0,
              ackExhausted: false,
              ackNextRetryAt: nowTs,
              ...(current.ownerDeleted === undefined ? { ownerDeleted: false } : {}),
            });
            return "MIGRATED";
          }
        );

        if (txOutcome === "MIGRATED") migrated += 1;
        else if (txOutcome === "SKIPPED_MISSING") skippedMissing += 1;
        else if (txOutcome === "SKIPPED_DELETED") skippedDeleted += 1;
        else if (txOutcome === "SKIPPED_EXHAUSTED") skippedExhausted += 1;
        else if (txOutcome === "SKIPPED_ALREADY_SCHEDULED") skippedAlreadyScheduled += 1;
      }

      lastDocId = snap.docs[snap.docs.length - 1].id;
      if (snap.size < pageSize) {
        done = true;
        lastDocId = null;
        break;
      }
    }

    return {
      scanned,
      migrated,
      skippedMissing,
      skippedDeleted,
      skippedExhausted,
      skippedAlreadyScheduled,
      nextCursor: lastDocId,
      done,
    };
  }
);
