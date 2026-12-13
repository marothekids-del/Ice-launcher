const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

test("Unauthenticated user cannot read or write any user profile or subcollection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("instances").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("instances").doc("inst_1").set({
      userId: ALICE_UID,
      name: "Fabric 1.21.4",
      minecraftVersion: "1.21.4",
      modLoader: "FABRIC",
      loaderVersion: "0.16.10",
      javaVersion: 21,
      graphicsBackend: "MOBILEGLUES",
      graphicsProfile: "PERFORMANCE",
      allocatedRamMb: 2560,
      resolutionScalePercent: 85,
      jvmArgs: "-XX:+UseG1GC",
      controlLayoutId: "default_layout",
      installed: false,
      lastPlayedAt: 0,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Authenticated owner can create and partially update UserProfile; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "StevePlayer",
      email: "steve@example.com",
      activePerformanceProfile: "BALANCED",
      preferredGraphicsBackend: "AUTO",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      activePerformanceProfile: "PERFORMANCE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({
    displayName: "Hijacked",
    updatedAt: new Date(Date.now() - 1000),
  }));

  // Immutable createdAt change denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("GameInstance CRUD, validation bounds, and @DocumentId exclusion", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("instances").doc("inst_fabric").set({
      userId: ALICE_UID,
      name: "Sodium Ultra 1.21.4",
      minecraftVersion: "1.21.4",
      modLoader: "FABRIC",
      loaderVersion: "0.16.10",
      javaVersion: 21,
      graphicsBackend: "MOBILEGLUES",
      graphicsProfile: "PERFORMANCE",
      allocatedRamMb: 3072,
      resolutionScalePercent: 80,
      jvmArgs: "-XX:+UseG1GC -XX:MaxGCPauseMillis=30",
      controlLayoutId: "preset_pvp",
      installed: true,
      lastPlayedAt: Date.now() - 2000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("instances").get()
  );

  // Bob cannot list Alice's instances
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("instances").get()
  );

  // @DocumentId `id` field in payload is rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("instances").doc("inst_bad").set({
      id: "inst_bad",
      userId: ALICE_UID,
      name: "Bad",
      minecraftVersion: "1.21.4",
      modLoader: "VANILLA",
      loaderVersion: "",
      javaVersion: 21,
      graphicsBackend: "AUTO",
      graphicsProfile: "BALANCED",
      allocatedRamMb: 2048,
      resolutionScalePercent: 100,
      jvmArgs: "",
      controlLayoutId: "preset_default",
      installed: false,
      lastPlayedAt: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Out-of-bounds RAM denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("instances").doc("inst_fabric").update({
      allocatedRamMb: 64,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("ControlLayout, SavedServer, SavedSkin, and CrashDiagnosticRecord rules enforce ownership and bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("controlLayouts").doc("layout_pvp").set({
      userId: ALICE_UID,
      name: "Claw PvP",
      presetType: "PVP",
      leftHanded: false,
      joystickMode: "DYNAMIC",
      cameraSensitivity: 1.4,
      mouseSensitivity: 1.2,
      touchAcceleration: true,
      globalOpacity: 0.75,
      buttonsJson: "[]",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("servers").doc("srv_hypixel").set({
      userId: ALICE_UID,
      name: "Hypixel",
      address: "mc.hypixel.net",
      port: 25565,
      groupName: "Minigames",
      favorite: true,
      lastJoinedAt: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("skins").doc("skin_1").set({
      userId: ALICE_UID,
      name: "Ice Knight",
      modelType: "SLIM",
      localFileName: "ice_knight.png",
      activeOnProfile: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("diagnostics").doc("diag_1").set({
      userId: ALICE_UID,
      instanceName: "Sodium Ultra 1.21.4",
      minecraftVersion: "1.21.4",
      javaVersion: 21,
      graphicsBackend: "GL4ES",
      category: "GRAPHICS_FAILURE",
      summary: "Sodium requires OpenGL 3.3+ or MobileGlues.",
      recommendation: "Switch backend to MobileGlues.",
      aiModelUsed: "gemini-4-carbon",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("servers").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("skins").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("diagnostics").get());

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("servers").doc("srv_future").set({
      userId: ALICE_UID,
      name: "Future",
      address: "play.example.net",
      port: 25565,
      groupName: "",
      favorite: false,
      lastJoinedAt: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
