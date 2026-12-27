const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_ckd_01";
const BOB = "bob_ckd_02";

const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const port = parseInt(portStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host, port },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write health data", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 1000);
  await assertFails(db.doc(`users/${ALICE}`).get());
  await assertFails(db.collection(`users/${ALICE}/bp_records`).get());
  await assertFails(
    db.doc(`users/${ALICE}/bp_records/bp1`).set({
      userId: ALICE,
      date: "2026-12-26",
      timeLabel: "Sáng",
      systolic: 122,
      diastolic: 78,
      pulse: 72,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Owner can manage profile, weight, bp, lab, rx, cost lines, and visit meta", async () => {
  const db = testEnv.authenticatedContext(ALICE).firestore();
  const ts = new Date(Date.now() - 5000);
  const ts2 = new Date(Date.now() - 1000);

  await assertSucceeds(
    db.doc(`users/${ALICE}`).set({
      userId: ALICE,
      name: "Nguyễn Văn A",
      birthYear: 1978,
      gender: "Nam",
      condition: "Bệnh thận mạn",
      heightCm: 168.0,
      currentWeightKg: 64.5,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    db.doc(`users/${ALICE}`).update({
      currentWeightKg: 65.0,
      updatedAt: ts2,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE}/weights/2026-12-26`).set({
      userId: ALICE,
      date: "2026-12-26",
      weightKg: 65.0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE}/bp_records/bp_01`).set({
      userId: ALICE,
      date: "2026-12-26",
      timeLabel: "Sáng",
      systolic: 124,
      diastolic: 78,
      pulse: 70,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE}/lab_records/lab_01`).set({
      userId: ALICE,
      date: "2026-12-20",
      name: "eGFR",
      numericValue: 56.2,
      textValue: "56.2",
      unit: "mL/ph/1,73m²",
      refRange: ">=90",
      groupName: "Sinh hóa",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE}/prescriptions/rx_01`).set({
      userId: ALICE,
      date: "2026-12-20",
      text: "1. Irbesartan 150mg\n   Ngày 1 lần, mỗi lần 1 viên sau ăn",
      durationDays: 30,
      followUpDate: "2027-01-19",
      reminderEnabled: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    db.doc(`users/${ALICE}/prescriptions/rx_01`).update({
      durationDays: 60,
      reminderEnabled: false,
      updatedAt: ts2,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE}/cost_lines/cl_01`).set({
      userId: ALICE,
      visitDate: "2026-12-20",
      categoryIndex: 3,
      name: "Tiền thuốc",
      selfPay: 990158,
      bhyt: 245482,
      sourceKey: "bk:20261220",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Legacy cost_lines record with optional bhytOffRoute remains compatible
  await assertSucceeds(
    db.doc(`users/${ALICE}/cost_lines/cl_legacy`).set({
      userId: ALICE,
      visitDate: "2026-12-19",
      categoryIndex: 1,
      name: "Tiền xét nghiệm",
      selfPay: 100000,
      bhyt: 200000,
      bhytOffRoute: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    db.doc(`users/${ALICE}/cost_visits/2026-12-20`).set({
      userId: ALICE,
      visitDate: "2026-12-20",
      days: 30,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(db.collection(`users/${ALICE}/bp_records`).get());
  await assertSucceeds(db.collection(`users/${ALICE}/lab_records`).get());
  await assertSucceeds(db.collection(`users/${ALICE}/prescriptions`).get());
  await assertSucceeds(db.collection(`users/${ALICE}/cost_lines`).get());
  await assertSucceeds(db.collection(`users/${ALICE}/cost_visits`).get());
});

test("Cross-user access and invalid payloads are strictly rejected", async () => {
  const ts = new Date(Date.now() - 5000);
  const futureTs = new Date(Date.now() + 60000);
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE}/bp_records/bp_01`).set({
      userId: ALICE,
      date: "2026-12-26",
      timeLabel: "Sáng",
      systolic: 120,
      diastolic: 76,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read, list, update, or delete Alice's records
  await assertFails(bobDb.doc(`users/${ALICE}/bp_records/bp_01`).get());
  await assertFails(bobDb.collection(`users/${ALICE}/bp_records`).get());
  await assertFails(bobDb.doc(`users/${ALICE}/bp_records/bp_01`).delete());

  // Reject ghost field / @DocumentId 'id'
  await assertFails(
    aliceDb.doc(`users/${ALICE}/bp_records/bp_02`).set({
      id: "bp_02",
      userId: ALICE,
      date: "2026-12-26",
      timeLabel: "Sáng",
      systolic: 120,
      diastolic: 76,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE}/bp_records/bp_03`).set({
      userId: ALICE,
      date: "2026-12-26",
      timeLabel: "Sáng",
      systolic: 120,
      diastolic: 76,
      createdAt: futureTs,
      updatedAt: futureTs,
    })
  );

  // Reject invalid lab groupName
  await assertFails(
    aliceDb.doc(`users/${ALICE}/lab_records/bad_group`).set({
      userId: ALICE,
      date: "2026-12-20",
      name: "Kali",
      numericValue: 4.1,
      textValue: "4.1",
      unit: "mmol/L",
      refRange: "3.4-4.5",
      groupName: "Unknown",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.doc(`users/${ALICE}/bp_records/bp_01`).update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject invalid gender value
  await assertFails(
    aliceDb.doc(`users/${ALICE}`).set({
      userId: ALICE,
      name: "Test",
      gender: "Other",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject invalid followUpDate format
  await assertFails(
    aliceDb.doc(`users/${ALICE}/prescriptions/bad_rx`).set({
      userId: ALICE,
      date: "2026-12-20",
      text: "1. Thuốc A",
      followUpDate: "19/01/2027",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
