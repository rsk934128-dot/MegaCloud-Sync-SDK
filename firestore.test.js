const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validDeviceFileCreate(uid, fileKey = "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2") {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    fileKey,
    fileName: "report.pdf",
    folderName: "Downloads",
    relativePath: "Downloads/report.pdf",
    mimeType: "application/pdf",
    sizeBytes: 20480,
    lastModifiedMs: 1710000000000,
    folder: false,
    uploadRequested: false,
    syncedToStorage: false,
    downloadUrl: "",
    storagePath: "",
    deviceName: "Google Pixel",
    localUriOrPath: "content://com.android.externalstorage.documents/tree/primary%3ADownload/document/1",
    createdAt: now,
    updatedAt: now,
  };
}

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

test("Unauthenticated users cannot read or write any user collections or deviceFiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("deviceFiles").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("auditReports").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("deviceFiles")
      .doc("k1")
      .set(validDeviceFileCreate(ALICE_UID, "k1"))
  );
});

test("Cross-user isolation: Bob cannot read, list, write, or delete Alice's deviceFiles or reports", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("deviceFiles")
      .doc("k1")
      .set(validDeviceFileCreate(ALICE_UID, "k1"));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDoc = bobDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("deviceFiles")
    .doc("k1");

  await assertFails(aliceDoc.get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("deviceFiles").get()
  );
  await assertFails(aliceDoc.update({ uploadRequested: true }));
  await assertFails(aliceDoc.delete());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("deviceFiles")
      .doc("k2")
      .set(validDeviceFileCreate(ALICE_UID, "k2"))
  );
});

test("Authenticated owner: userProfile, auditReports, backedUpApks succeed with valid payloads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject invalid short email
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "a@b",
      displayName: "Alice",
    })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("auditReports")
      .doc("rep_1")
      .set({
        userId: ALICE_UID,
        reportId: "rep_1",
        scanDateEpochMs: 1710000000000,
        totalAppsScanned: 10,
        safeCount: 9,
        lowRiskCount: 1,
        mediumRiskCount: 0,
        criticalRiskCount: 0,
        overallThreatScore: 5,
        keyFindings: ["All clean"],
        isSyncedToCloud: true,
        cloudSyncUrl: "https://mega.nz/file/abc",
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("backedUpApks")
      .doc("com_example_app")
      .set({
        userId: ALICE_UID,
        packageName: "com.example.app",
        appName: "Example",
        versionName: "1.0",
        apkSizeBytes: 1024000,
        threatScore: 10,
        threatLevel: "SAFE",
        cloudStorageUrl: "https://mega.nz/file/apk",
        createdAt: now,
        updatedAt: now,
      })
  );
});

test("Authenticated owner: deviceFiles list (empty & non-empty), create, web uploadRequested toggle, markDeviceFileUploaded update, and delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const collectionRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("deviceFiles");

  // Empty list succeeds cleanly
  await assertSucceeds(collectionRef.get());

  const fileKey = "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2";
  const docRef = collectionRef.doc(fileKey);

  // Create matching FirebaseRepository.syncDeviceFiles
  await assertSucceeds(docRef.set(validDeviceFileCreate(ALICE_UID, fileKey)));

  // Read & list succeed
  await assertSucceeds(docRef.get());
  await assertSucceeds(collectionRef.get());

  // Web dashboard sets uploadRequested = true
  await assertSucceeds(
    docRef.update({
      uploadRequested: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Android fulfills upload & calls FirebaseRepository.markDeviceFileUploaded
  await assertSucceeds(
    docRef.update({
      syncedToStorage: true,
      uploadRequested: false,
      downloadUrl: "https://firebasestorage.googleapis.com/v0/b/bucket/o/report.pdf",
      storagePath: "device_sync/Downloads/report.pdf",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Owner can delete
  await assertSucceeds(docRef.delete());
});

test("deviceFiles validation: rejects @DocumentId 'id', negative size, empty/oversized names, and immutable field mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const collectionRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("deviceFiles");

  // Reject document containing @DocumentId 'id'
  const withId = { ...validDeviceFileCreate(ALICE_UID, "k_id"), id: "k_id" };
  await assertFails(collectionRef.doc("k_id").set(withId));

  // Reject negative sizeBytes
  const negSize = { ...validDeviceFileCreate(ALICE_UID, "k_neg"), sizeBytes: -5 };
  await assertFails(collectionRef.doc("k_neg").set(negSize));

  // Reject empty fileName and > 256 char fileName
  const emptyName = { ...validDeviceFileCreate(ALICE_UID, "k_empty"), fileName: "" };
  await assertFails(collectionRef.doc("k_empty").set(emptyName));
  const longName = { ...validDeviceFileCreate(ALICE_UID, "k_long"), fileName: "x".repeat(257) };
  await assertFails(collectionRef.doc("k_long").set(longName));

  // Create valid doc, then verify immutable fileKey & userId cannot be changed on update
  const fileKey = "immutable_key_001";
  const docRef = collectionRef.doc(fileKey);
  await assertSucceeds(docRef.set(validDeviceFileCreate(ALICE_UID, fileKey)));

  await assertFails(docRef.update({ fileKey: "tampered_key" }));
  await assertFails(docRef.update({ userId: BOB_UID }));
});
