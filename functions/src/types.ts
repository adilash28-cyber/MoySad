import { Timestamp } from "firebase-admin/firestore";

/** Состояния доступа ADIL FARM (v1.5 APPROVED). */
export type AccessStatus =
  | "TRIAL_ACCOUNT"
  | "PAID_ACTIVE"
  | "READ_ONLY";

/** Точные значения subscriptionState из Google Play Developer API (SubscriptionPurchaseV2). */
export type PlaySubscriptionState =
  | "SUBSCRIPTION_STATE_PENDING"
  | "SUBSCRIPTION_STATE_ACTIVE"
  | "SUBSCRIPTION_STATE_CANCELED"
  | "SUBSCRIPTION_STATE_PENDING_PURCHASE_CANCELED"
  | "SUBSCRIPTION_STATE_EXPIRED";

/** Точные значения acknowledgementState из Google Play Developer API. */
export type PlayAcknowledgementState =
  | "ACKNOWLEDGEMENT_STATE_PENDING"
  | "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED";

/** Статусы обработки входящего Pub/Sub уведомления RTDN. */
export type RtdnMessageStatus =
  | "PROCESSING"
  | "FAILED"
  | "PROCESSED"
  | "TEST_OK"
  | "IGNORED_NO_TOKEN"
  | "IGNORED_WRONG_PACKAGE"
  | "UNKNOWN_TOKEN_RETRY"
  | "UNKNOWN_TOKEN_EXHAUSTED"
  | "OWNER_DELETED";

/** Статус блокировки удаления аккаунта в account_deletions/{uid}. */
export type AccountDeletionStatus = "DELETING" | "DELETED";

export interface AccountDeletionLock {
  status: AccountDeletionStatus;
  ownerUidHash: string;
  ownerUidHashVersion: string;
  startedAt: Timestamp;
  completedAt: Timestamp | null;
  /** TTL-метка хранения блокировки (устанавливается ТОЛЬКО после перехода в DELETED). */
  expiresAt?: Timestamp | null;
}

/** Документ users/{uid}/meta/access (клиент: только чтение, БЕЗ purchaseToken). */
export interface AccessDocument {
  accessStatus: AccessStatus;
  trialStartedAt: Timestamp | null;
  accessEndsAt: Timestamp | null;
  isComplimentary: boolean;
  lastVerifiedAt: Timestamp;
  /** Точное значение lineItems[].prepaidPlan.allowExtendAfterTime (ISO). */
  allowExtendAfterTime: string | null;
  statusReason:
    | "TRIAL_GRANTED"
    | "TRIAL_ALREADY_USED"
    | "PAID_VERIFIED"
    | "EXPIRED"
    | "PENDING"
    | "CANCELED"
    | "COMPLIMENTARY"
    | "REVOKED";
  updatedAt: Timestamp;
}

/** Результат синхронизации покупки (включая признак отложенного acknowledge). */
export interface SyncPurchaseResult {
  access: AccessDocument;
  acknowledgementState: PlayAcknowledgementState;
  acknowledgementPending: boolean;
}

/** Закрытый серверный документ purchase_records/{tokenHash}. */
export interface PurchaseRecord {
  ownerUid: string | null;
  ownerUidHash: string;
  ownerUidHashVersion: string;
  tokenHash: string;
  purchaseToken: string;
  linkedPurchaseTokenHash: string | null;
  packageName: string;
  productId: string;
  basePlanId: string;
  subscriptionState: PlaySubscriptionState;
  acknowledgementState: PlayAcknowledgementState;
  expiryTimeIso: string | null;
  allowExtendAfterTimeIso: string | null;
  lastVerifiedAt: Timestamp;
  /** Монотонный номер поколения синхронизации из purchase_sync_state/{tokenHash}. */
  syncGeneration: number;
  /** Метаданные очереди повторного acknowledge (исключают блокировку очереди). */
  ackRetryCount?: number;
  ackNextRetryAt?: Timestamp | null;
  ackLastError?: string | null;
  ackExhausted?: boolean;
  ackLeaseId?: string | null;
  ackLeaseOwnerId?: string | null;
  ackLeaseStartedAtMs?: number | null;
  ackLeaseExpiresAtMs?: number | null;
  ownerDeleted: boolean;
  ownerDeletedAt: Timestamp | null;
}

/**
 * Ожидающая сверка неизвестного RTDN-токена.
 * Хранит purchaseToken временно ТОЛЬКО на сервере (закрыто в firestore.rules),
 * чтобы reconciliation мог реально обратиться к Google Play API.
 * После завершения сверки purchaseToken очищается ("").
 * Поле expiresAt предназначено для Firestore TTL-политики (7 дней).
 */
export interface PendingRtdnReconciliation {
  tokenHash: string;
  purchaseToken: string;
  lastMessageId: string;
  notificationType: number | null;
  packageName: string;
  status: "PENDING_RECONCILIATION" | "RECONCILED";
  lastPlayState: PlaySubscriptionState | null;
  seenCount: number;
  firstSeenAt: Timestamp;
  lastSeenAt: Timestamp;
  lastCheckedAt: Timestamp;
  reconcileLeaseOwnerId?: string | null;
  reconcileLeaseStartedAtMs?: number | null;
  reconciledAt: Timestamp | null;
  expiresAt: Timestamp;
}

/** Ожидаемая структура lineItem из Google Play SubscriptionPurchaseV2. */
export interface PlayLineItem {
  productId?: string;
  expiryTime?: string;
  prepaidPlan?: {
    allowExtendAfterTime?: string;
  };
  offerDetails?: {
    basePlanId?: string;
    offerId?: string;
  };
}

/** Упрощённое представление ответа purchases.subscriptionsv2.get. */
export interface SubscriptionPurchaseV2 {
  subscriptionState?: PlaySubscriptionState;
  acknowledgementState?: PlayAcknowledgementState;
  linkedPurchaseToken?: string;
  externalAccountIdentifiers?: {
    obfuscatedExternalAccountId?: string;
    obfuscatedExternalProfileId?: string;
  };
  lineItems?: PlayLineItem[];
}

/** Запись серверного журнала выдачи/отзыва доступа (без карт и сырых токенов). */
export interface AuditEvent {
  action:
    | "TRIAL_GRANTED"
    | "TRIAL_DENIED_ALREADY_USED"
    | "PURCHASE_VERIFIED"
    | "PURCHASE_ACKNOWLEDGED"
    | "PURCHASE_ACKNOWLEDGE_PENDING"
    | "PURCHASE_ACKNOWLEDGE_EXHAUSTED"
    | "PURCHASE_ACKNOWLEDGE_ADMIN_REQUEUED"
    | "PURCHASE_REJECTED"
    | "PURCHASE_RESTORED"
    | "RTDN_PROCESSED"
    | "RTDN_RETRY_STARTED"
    | "RTDN_UNKNOWN_TOKEN_RETRY"
    | "RTDN_UNKNOWN_TOKEN_EXHAUSTED"
    | "RTDN_RECONCILIATION_QUEUED"
    | "RTDN_RECONCILED"
    | "RTDN_UNKNOWN_NOTIFICATION_TYPE"
    | "RTDN_WRONG_PACKAGE_IGNORED"
    | "RTDN_LEASE_LOST"
    | "RTDN_TERMINAL_PROTECTED"
    | "RTDN_FAILED"
    | "RTDN_DUPLICATE_IGNORED"
    | "COMPLIMENTARY_UPDATED"
    | "ACCOUNT_DELETE_STARTED"
    | "ACCOUNT_DELETED";
  uid: string | null;
  ownerUidHash?: string | null;
  anonymizedAt?: Timestamp | null;
  details: Record<string, string | number | boolean | null>;
  createdAt: Timestamp;
  expiresAt?: Timestamp;
}

/** Декодированное содержимое Push-уведомления Pub/Sub (RTDN). */
export interface RtdnDecodedPayload {
  packageName?: string;
  eventTimeMillis?: string;
  subscriptionNotification?: {
    version?: string;
    notificationType?: number;
    purchaseToken?: string;
    subscriptionId?: string;
  };
  testNotification?: {
    version?: string;
  };
}

/** Одна версия HMAC-ключа. */
export interface HmacKeyEntry {
  version: string;
  secret: string;
}

/** Активная версия + произвольное количество предыдущих версий ключей (v1, v2, v3, ...). */
export interface HmacKeyring {
  currentVersion: string;
  currentSecret: string;
  previousKeys: HmacKeyEntry[];
}

export type PurchaseSyncGenerationStatus = "PENDING" | "APPLIED" | "FAILED";

export type PurchaseSyncOutcome =
  | "APPLIED"
  | "STALE_GENERATION"
  | "RECONCILED"
  | "RECONCILE_LEASE_LOST";

/**
 * Служебный документ монотонного поколения синхронизации для каждого purchaseToken.
 * Не содержит сырого UID или purchaseToken.
 */
export interface PurchaseSyncState {
  generation: number;
  lastAppliedGeneration: number;
  generationStatus: PurchaseSyncGenerationStatus;
  generationStartedAtMs: number;
  ownerUidHash: string | null;
  ownerDeleted: boolean;
  lastFailureReason: string | null;
  updatedAt: Timestamp;
}

/** Причина отказа в захвате аренды на подтверждение покупки. */
export type AckLeaseClaimReason =
  | "NOT_FOUND"
  | "ALREADY_ACKNOWLEDGED"
  | "ACK_EXHAUSTED"
  | "OWNER_DELETED"
  | "LEASE_HELD";

/** Результат транзакционного захвата аренды на подтверждение покупки. */
export type AckLeaseClaimResult =
  | {
      claimed: true;
      leaseId: string;
      ownerId: string;
      record: PurchaseRecord;
    }
  | {
      claimed: false;
      reason: AckLeaseClaimReason;
    };

/** Исход транзакционной финализации попытки подтверждения покупки. */
export type AckFinalizeOutcome = "UPDATED" | "LEASE_LOST" | "NOT_FOUND";
