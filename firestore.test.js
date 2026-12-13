const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ultron_123";
const BOB_UID = "bob_ultron_456";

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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("config")
      .doc("settings")
      .set({
        userId: ALICE_UID,
        wakeWordEnabled: true,
      })
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("commands")
      .doc("cmd_1")
      .get()
  );
});

test("Owner can create, read, and partially update UltronSettings without mutating immutable fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const settingsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("config")
    .doc("settings");

  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      wakeWordEnabled: true,
      wakeWord: "ultron",
      noiseGateLevel: 45,
      silentMicFeedback: true,
      overlayOpacityPercent: 50,
      alwaysOnLockscreen: true,
      activeProvider: "GEMINI_FIREBASE",
      customEndpoint: "",
      hologramTheme: "AMBER_CYAN",
      autoSelfModify: true,
      rotationSpeed: 1.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    settingsRef.update({
      overlayOpacityPercent: 50,
      hologramTheme: "CRIMSON_GOLD",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    settingsRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field (shadow update)
  await assertFails(
    settingsRef.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject wrong config doc ID
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("config")
      .doc("hacked_doc")
      .set({
        userId: ALICE_UID,
        wakeWordEnabled: true,
        wakeWord: "ultron",
        noiseGateLevel: 45,
        silentMicFeedback: true,
        overlayOpacityPercent: 50,
        alwaysOnLockscreen: true,
        activeProvider: "GEMINI_FIREBASE",
        customEndpoint: "",
        hologramTheme: "AMBER_CYAN",
        autoSelfModify: true,
        rotationSpeed: 1.0,
        createdAt: created,
        updatedAt: created,
      })
  );
});

test("Owner can create, list, update, and delete 3D HologramProject; cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const projRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_drone_1");

  await assertSucceeds(
    projRef.set({
      userId: ALICE_UID,
      title: "Quad-Core Recon Drone",
      prompt: "Create a futuristic 3D recon drone blueprint",
      category: "ROBOTICS",
      summary: "Carbon-titanium quadcopter frame with LiDAR dome.",
      geometryType: "DRONE_FRAME",
      blueprintJson: '{"vertices":[],"edges":[]}',
      primaryColorHex: "#FFB300",
      accentColorHex: "#00E5FF",
      savedToGallery: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List works even on owner's collection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );

  // Partial update works
  await assertSucceeds(
    projRef.update({
      savedToGallery: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject extra `id` field matching @DocumentId trap
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_bad")
      .set({
        id: "proj_bad",
        userId: ALICE_UID,
        title: "Bad",
        prompt: "Bad",
        category: "OTHER",
        summary: "Bad",
        geometryType: "CUBE_CORE",
        blueprintJson: "{}",
        primaryColorHex: "#FFB300",
        accentColorHex: "#00E5FF",
        savedToGallery: false,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Cross-user read/write/delete denied
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_drone_1")
      .get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_drone_1")
      .delete()
  );

  // Owner delete succeeds
  await assertSucceeds(projRef.delete());
});

test("CommandLog allows owner create/list/delete and rejects updates and tampered future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const cmdRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("commands")
    .doc("cmd_1");

  await assertSucceeds(
    cmdRef.set({
      userId: ALICE_UID,
      role: "USER",
      mode: "ONLINE_GEMINI",
      content: "Ultron, design a fusion core",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("commands").get()
  );

  // Updates forbidden on append-only logs
  await assertFails(cmdRef.update({ content: "tampered" }));

  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("commands")
      .doc("cmd_future")
      .set({
        userId: ALICE_UID,
        role: "USER",
        mode: "OFFLINE_CORE",
        content: "2+2",
        createdAt: new Date(Date.now() + 60000),
      })
  );

  await assertSucceeds(cmdRef.delete());
});
