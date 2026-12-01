const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write user settings, milk entries, or payments", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      defaultRatePerLiter: 64,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("milkEntries").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("payments").get()
  );
});

test("Owner can create, read, and update UserSettings with valid bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      defaultRatePerLiter: 64.0,
      dairyName: "Sharma Dairy",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Partial update of defaultRatePerLiter and dairyName
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultRatePerLiter: 68.5,
      dairyName: "Fresh Farm Dairy",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid rate (<= 0)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultRatePerLiter: 0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      defaultRatePerLiter: 70,
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can CRUD MilkEntry and list subcollection queries matching Kotlin repository", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const entryRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("milkEntries")
    .doc("entry_1");

  // Create entry (no @DocumentId `id` field, optional note omitted or string)
  await assertSucceeds(
    entryRef.set({
      userId: ALICE_UID,
      dateKey: "2026-12-01",
      monthKey: "2026-12",
      session: "MORNING",
      ratePerLiter: 64.0,
      amount: 100.0,
      liters: 1.56,
      paidAmount: 60.0,
      note: "Buffalo milk",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query on user-scoped subcollection (matches observeMilkEntries)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("milkEntries").get()
  );

  // Quick mark-paid partial update (matches markEntryPaid)
  await assertSucceeds(
    entryRef.update({
      paidAmount: 100.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Full entry edit partial update (matches updateMilkEntry)
  await assertSucceeds(
    entryRef.update({
      dateKey: "2026-12-01",
      monthKey: "2026-12",
      session: "EVENING",
      ratePerLiter: 65.0,
      amount: 130.0,
      liters: 2.0,
      paidAmount: 100.0,
      note: "Evening extra",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject extra `id` field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("milkEntries")
      .doc("entry_bad")
      .set({
        id: "entry_bad",
        userId: ALICE_UID,
        dateKey: "2026-12-01",
        monthKey: "2026-12",
        session: "MORNING",
        ratePerLiter: 64.0,
        amount: 64.0,
        liters: 1.0,
        paidAmount: 0.0,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject invalid session enum
  await assertFails(
    entryRef.update({
      session: "MIDNIGHT",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Reject future timestamp
  await assertFails(
    entryRef.update({
      paidAmount: 50.0,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Delete entry
  await assertSucceeds(entryRef.delete());
});

test("Owner can CRUD MilkPayment and list payments subcollection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const payRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("payments")
    .doc("pay_1");

  await assertSucceeds(
    payRef.set({
      userId: ALICE_UID,
      dateKey: "2026-12-01",
      monthKey: "2026-12",
      amount: 500.0,
      mode: "UPI",
      note: "Weekly settlement",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("payments").get()
  );

  // Reject zero payment amount
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("payments")
      .doc("pay_zero")
      .set({
        userId: ALICE_UID,
        dateKey: "2026-12-01",
        monthKey: "2026-12",
        amount: 0,
        mode: "CASH",
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(payRef.delete());
});

test("Cross-user isolation: Alice cannot read or write Bob's settings, entries, or payments", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      defaultRatePerLiter: 70.0,
      createdAt: created,
      updatedAt: created,
    });
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("milkEntries")
      .doc("bob_entry")
      .set({
        userId: BOB_UID,
        dateKey: "2026-12-01",
        monthKey: "2026-12",
        session: "MORNING",
        ratePerLiter: 70.0,
        amount: 70.0,
        liters: 1.0,
        paidAmount: 0.0,
        createdAt: created,
        updatedAt: created,
      });
    await adminDb
      .collection("users")
      .doc(BOB_UID)
      .collection("payments")
      .doc("bob_pay")
      .set({
        userId: BOB_UID,
        dateKey: "2026-12-01",
        monthKey: "2026-12",
        amount: 200.0,
        mode: "CASH",
        createdAt: created,
        updatedAt: created,
      });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("milkEntries").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("milkEntries")
      .doc("bob_entry")
      .update({ paidAmount: 70.0, updatedAt: new Date(Date.now() - 1000) })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("payments").get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("payments")
      .doc("bob_pay")
      .delete()
  );
});
