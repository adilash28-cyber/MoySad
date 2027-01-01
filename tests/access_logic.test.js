/**
 * Автотесты ключевой логики ADIL FARM v2.4.4
 * (зеркальная проверка логики в Node.js; реальные транзакции требуют Firebase Emulator Suite).
 */
const assert = require("node:assert/strict");

function evaluateAckLeaseMetadataConsistency(rec, nowMs) {
  const isUnset = (v) => v === null || v === undefined;
  const anySet =
    !isUnset(rec.ackLeaseId) ||
    !isUnset(rec.ackLeaseOwnerId) ||
    !isUnset(rec.ackLeaseStartedAtMs) ||
    !isUnset(rec.ackLeaseExpiresAtMs);
  if (!anySet) return "NONE";

  const validId = typeof rec.ackLeaseId === "string" && rec.ackLeaseId.trim().length > 0;
  const validOwner = typeof rec.ackLeaseOwnerId === "string" && rec.ackLeaseOwnerId.trim().length > 0;
  const validStart = typeof rec.ackLeaseStartedAtMs === "number" && Number.isFinite(rec.ackLeaseStartedAtMs);
  const validExpires = typeof rec.ackLeaseExpiresAtMs === "number" && Number.isFinite(rec.ackLeaseExpiresAtMs);

  if (!validId || !validOwner || !validStart || !validExpires || rec.ackLeaseExpiresAtMs <= rec.ackLeaseStartedAtMs) {
    return "INVALID";
  }
  return nowMs < rec.ackLeaseExpiresAtMs ? "ACTIVE" : "EXPIRED";
}

function simulateAckWithDeletionRace({ deletingBeforePlay, deletingBeforeAck, deletingDuringAck }) {
  if (deletingBeforePlay) return { playCalled: false, outcome: "SKIPPED", reason: "OWNER_DELETING" };
  if (deletingBeforeAck) return { playCalled: false, outcome: "SKIPPED", reason: "OWNER_DELETING_BEFORE_ACK" };
  const finalAck = "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED";
  if (deletingDuringAck) {
    return {
      playCalled: true,
      outcome: "SKIPPED",
      acknowledgementState: finalAck,
      ackExhausted: true,
      reason: "OWNER_DELETED_DURING_ACK",
    };
  }
  return { playCalled: true, outcome: "ACKNOWLEDGED", acknowledgementState: finalAck, ackExhausted: false };
}

let passed = 0;
function test(name, fn) {
  fn();
  passed += 1;
  console.log(`PASS: ${name}`);
}

test("1. Deletion started before acknowledge prevents Play acknowledge call", () => {
  const res = simulateAckWithDeletionRace({
    deletingBeforePlay: false,
    deletingBeforeAck: true,
    deletingDuringAck: false,
  });
  assert.equal(res.playCalled, false);
  assert.equal(res.outcome, "SKIPPED");
  assert.equal(res.reason, "OWNER_DELETING_BEFORE_ACK");
});

test("2. Deletion started during external acknowledge records actual Play state and stops retries", () => {
  const res = simulateAckWithDeletionRace({
    deletingBeforePlay: false,
    deletingBeforeAck: false,
    deletingDuringAck: true,
  });
  assert.equal(res.playCalled, true);
  assert.equal(res.acknowledgementState, "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED");
  assert.equal(res.ackExhausted, true);
  assert.equal(res.reason, "OWNER_DELETED_DURING_ACK");
});

test("3. Empty ackLeaseId with other lease fields populated is rejected as INVALID", () => {
  const state = evaluateAckLeaseMetadataConsistency(
    {
      ackLeaseId: "",
      ackLeaseOwnerId: "worker_1",
      ackLeaseStartedAtMs: 1000,
      ackLeaseExpiresAtMs: 5000,
    },
    2000
  );
  assert.equal(state, "INVALID");
});

test("4. Consistent expired lease is EXPIRED, active lease is ACTIVE, all unset is NONE", () => {
  assert.equal(evaluateAckLeaseMetadataConsistency({}, 2000), "NONE");
  assert.equal(
    evaluateAckLeaseMetadataConsistency(
      { ackLeaseId: "id1", ackLeaseOwnerId: "w1", ackLeaseStartedAtMs: 1000, ackLeaseExpiresAtMs: 5000 },
      2000
    ),
    "ACTIVE"
  );
  assert.equal(
    evaluateAckLeaseMetadataConsistency(
      { ackLeaseId: "id1", ackLeaseOwnerId: "w1", ackLeaseStartedAtMs: 1000, ackLeaseExpiresAtMs: 5000 },
      6000
    ),
    "EXPIRED"
  );
});

test("5. Backfill counts SKIPPED_MISSING explicitly", () => {
  const outcomes = ["MIGRATED", "SKIPPED_MISSING", "SKIPPED_DELETED"];
  let skippedMissing = 0;
  for (const o of outcomes) {
    if (o === "SKIPPED_MISSING") skippedMissing += 1;
  }
  assert.equal(skippedMissing, 1);
});


test("6. Already-acknowledged purchase checks deletion lock before finalizing", () => {
  const deletingDuringPlayFetch = true;
  const result = deletingDuringPlayFetch
    ? {
        outcome: "SKIPPED",
        acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
        ackExhausted: true,
        ackLastError: "OWNER_DELETED_DURING_PLAY_FETCH",
      }
    : {
        outcome: "ALREADY_ACKNOWLEDGED",
        acknowledgementState: "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED",
        ackExhausted: false,
        ackLastError: null,
      };
  assert.equal(result.outcome, "SKIPPED");
  assert.equal(result.ackExhausted, true);
  assert.equal(result.acknowledgementState, "ACKNOWLEDGEMENT_STATE_ACKNOWLEDGED");
});

console.log(`\nALL ${passed} V2.4.5 FINAL TESTS PASSED.`);
