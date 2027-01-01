const fs = require("fs");
const path = require("path");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { doc, setDoc, updateDoc, deleteDoc, getDoc, Timestamp } = require("firebase/firestore");

const PROJECT_ID = "adil-farm-rules-test";
const UID = "user_alice";
const OTHER_UID = "user_bob";
const FIELD_ID = "field_north";
const MISSING_FIELD_ID = "field_does_not_exist";

async function seedAccess(testEnv, uid, active = true) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const endsAt = active
      ? Timestamp.fromMillis(Date.now() + 30 * 24 * 60 * 60 * 1000)
      : Timestamp.fromMillis(Date.now() - 60 * 1000);
    await setDoc(doc(db, `users/${uid}/meta/access`), {
      accessStatus: active ? "PAID_ACTIVE" : "READ_ONLY",
      accessEndsAt: endsAt,
      isComplimentary: false,
    });
  });
}

async function run() {
  const rulesPath = path.resolve(__dirname, "../firestore.rules");
  const testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync(rulesPath, "utf8"),
      host: "127.0.0.1",
      port: 8080,
    },
  });

  let passed = 0;
  async function check(name, fn) {
    try {
      await fn();
      passed++;
      console.log(`PASS: ${name}`);
    } catch (err) {
      console.error(`FAIL: ${name}`);
      console.error(err);
      process.exitCode = 1;
    }
  }

  try {
    await seedAccess(testEnv, UID, true);
    await seedAccess(testEnv, OTHER_UID, true);
    await seedAccess(testEnv, "user_expired", false);

    const alice = testEnv.authenticatedContext(UID).firestore();
    const bob = testEnv.authenticatedContext(OTHER_UID).firestore();
    const expired = testEnv.authenticatedContext("user_expired").firestore();
    const anon = testEnv.unauthenticatedContext().firestore();

    await check("1. Unauthenticated read/write denied", async () => {
      await assertFails(getDoc(doc(anon, `users/${UID}/fields/${FIELD_ID}`)));
      await assertFails(setDoc(doc(anon, `users/${UID}/fields/${FIELD_ID}`), { name: "X" }));
    });

    await check("2. Cross-user access denied", async () => {
      await assertFails(setDoc(doc(bob, `users/${UID}/fields/${FIELD_ID}`), { name: "Hack" }));
      await assertFails(getDoc(doc(bob, `users/${UID}/fields/${FIELD_ID}`)));
    });

    await check("3. Expired (READ_ONLY) user cannot create field", async () => {
      await assertFails(setDoc(doc(expired, "users/user_expired/fields/f1"), { name: "RO" }));
    });

    await check("4. Active owner can create field", async () => {
      await assertSucceeds(setDoc(doc(alice, `users/${UID}/fields/${FIELD_ID}`), { name: "North" }));
    });

    await check("5. A-08: Child record with non-existent fieldId denied", async () => {
      await assertFails(setDoc(doc(alice, `users/${UID}/works/w_orphan`), { fieldId: MISSING_FIELD_ID, workType: "Pruning" }));
      await assertFails(setDoc(doc(alice, `users/${UID}/irrigation/i_orphan`), { fieldId: MISSING_FIELD_ID, durationHours: 1 }));
    });

    await check("6. A-02b: Mandatory child record missing/empty/null fieldId denied", async () => {
      await assertFails(setDoc(doc(alice, `users/${UID}/works/w_missing`), { workType: "Pruning" }));
      await assertFails(setDoc(doc(alice, `users/${UID}/works/w_empty`), { fieldId: "", workType: "Pruning" }));
      await assertFails(setDoc(doc(alice, `users/${UID}/sales/s_null`), { fieldId: null, productName: "Apricot" }));
    });

    await check("7. A-02b: Global task without fieldId or null fieldId allowed", async () => {
      await assertSucceeds(setDoc(doc(alice, `users/${UID}/tasks/t_global_1`), { title: "Call agronomist" }));
      await assertSucceeds(setDoc(doc(alice, `users/${UID}/tasks/t_global_2`), { title: "Order fertilizer", fieldId: null }));
    });

    await check("8. Child record with existing unlocked fieldId allowed", async () => {
      await assertSucceeds(setDoc(doc(alice, `users/${UID}/works/w1`), { fieldId: FIELD_ID, workType: "Pruning" }));
      await assertSucceeds(setDoc(doc(alice, `users/${UID}/tasks/t_field`), { title: "Water north", fieldId: FIELD_ID }));
    });

    await check("9. A-02a: Direct delete of field WITHOUT lock denied", async () => {
      await assertFails(deleteDoc(doc(alice, `users/${UID}/fields/${FIELD_ID}`)));
    });

    await check("10. Owner can create field_deletion_locks/{fieldId}", async () => {
      await assertSucceeds(setDoc(doc(alice, `users/${UID}/field_deletion_locks/${FIELD_ID}`), {
        fieldId: FIELD_ID,
        status: "DELETING",
        startedAt: Date.now(),
      }));
    });

    await check("11. A-02: Child create/update for locked field denied", async () => {
      await assertFails(setDoc(doc(alice, `users/${UID}/works/w_after_lock`), { fieldId: FIELD_ID, workType: "Late" }));
      await assertFails(updateDoc(doc(alice, `users/${UID}/works/w1`), { workType: "Updated" }));
      await assertFails(setDoc(doc(alice, `users/${UID}/tasks/t_locked`), { title: "Late task", fieldId: FIELD_ID }));
    });

    await check("12. A-02: Recreating or updating locked field denied", async () => {
      await assertFails(setDoc(doc(alice, `users/${UID}/fields/${FIELD_ID}`), { name: "Resurrected" }));
    });

    await check("13. A-02: Client cannot delete field_deletion_locks/{fieldId}", async () => {
      await assertFails(deleteDoc(doc(alice, `users/${UID}/field_deletion_locks/${FIELD_ID}`)));
    });

    await check("14. A-02a: Delete of child doc and field WITH lock allowed", async () => {
      await assertSucceeds(deleteDoc(doc(alice, `users/${UID}/works/w1`)));
      await assertSucceeds(deleteDoc(doc(alice, `users/${UID}/fields/${FIELD_ID}`)));
    });

    console.log(`\nFIRESTORE RULES SUMMARY: ${passed}/14 tests passed.`);
  } finally {
    await testEnv.cleanup();
  }
}

run().catch((err) => {
  console.error(err);
  process.exit(1);
});
