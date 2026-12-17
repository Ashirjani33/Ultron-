const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_ultron_1";
const BOB_UID = "bob_ultron_2";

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

test("Unauthenticated users cannot read or write any Ultron AI collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/memory_nodes`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/memory_nodes`).doc("node_1").set({
      userId: ALICE_UID,
      label: "Unauthorized Node",
      category: "Fact",
      details: "Test",
      tags: ["hack"],
      importance: 5,
      linkedNodeIds: [],
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/command_logs`).get());
});

test("Owner can create, update, list, and delete Cerebro memory nodes; @DocumentId id and ghost fields rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/memory_nodes`).doc("node_1").set({
      userId: ALICE_UID,
      label: "Project Ultron Core",
      category: "Project",
      details: "Mobile HUD integration with Firebase AI Logic.",
      tags: ["ai", "android"],
      importance: 9,
      linkedNodeIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/memory_nodes`).get());

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/memory_nodes`).doc("node_1").update({
      details: "Updated mobile HUD details.",
      importance: 10,
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/memory_nodes`).doc("node_1").update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject @DocumentId 'id' field in payload
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/memory_nodes`).doc("node_2").set({
      id: "node_2",
      userId: ALICE_UID,
      label: "Bad ID Node",
      category: "Fact",
      details: "Should fail",
      tags: [],
      importance: 5,
      linkedNodeIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject invalid category & future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/memory_nodes`).doc("node_3").set({
      userId: ALICE_UID,
      label: "Bad Category",
      category: "AdminRoot",
      details: "Invalid",
      tags: [],
      importance: 5,
      linkedNodeIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/memory_nodes`).doc("node_4").set({
      userId: ALICE_UID,
      label: "Future Clock",
      category: "Fact",
      details: "Spoofed timestamp",
      tags: [],
      importance: 5,
      linkedNodeIds: [],
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/memory_nodes`).doc("node_1").delete());
});

test("Cross-user isolation blocks reading or mutating another user's presets, dossiers, and logs", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection(`users/${BOB_UID}/workspace_presets`).doc("preset_bob").set({
      userId: BOB_UID,
      name: "Stealth Mode",
      modeKey: "CYBER_AUDIT",
      accentHex: "#FF1F43",
      description: "Bob preset",
      sfxPreset: "sonar",
      focusMinutes: 45,
      quickUrls: ["https://example.com"],
      createdAt: created,
      updatedAt: created,
    });
    await db.collection(`users/${BOB_UID}/drone_dossiers`).doc("dos_bob").set({
      userId: BOB_UID,
      targetQuery: "Quantum cryptography",
      reconSummary: "R",
      economicSummary: "E",
      architectureSummary: "A",
      executiveVerdict: "V",
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection(`users/${BOB_UID}/workspace_presets`).doc("preset_bob").get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/workspace_presets`).get());
  await assertFails(aliceDb.collection(`users/${BOB_UID}/drone_dossiers`).doc("dos_bob").delete());
  await assertFails(
    aliceDb.collection(`users/${BOB_UID}/command_logs`).doc("log_hijack").set({
      userId: ALICE_UID,
      role: "USER",
      message: "Hijack",
      taskMode: "GENERAL",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Owner can create and update WorkspacePreset, DroneDossier, and CommandLog", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/workspace_presets`).doc("preset_1").set({
      userId: ALICE_UID,
      name: "Coding Protocol",
      modeKey: "CODING",
      accentHex: "#00D4FF",
      description: "Deep focus engineering",
      sfxPreset: "servo",
      focusMinutes: 50,
      quickUrls: ["https://github.com"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/drone_dossiers`).doc("dos_1").set({
      userId: ALICE_UID,
      targetQuery: "Edge AI chips 2026",
      reconSummary: "Technical specs",
      economicSummary: "Market scale",
      architectureSummary: "Risk analysis",
      executiveVerdict: "Deploy edge inference",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/command_logs`).doc("log_1").set({
      userId: ALICE_UID,
      role: "USER",
      message: "Ultron, status report.",
      taskMode: "GENERAL",
      createdAt: created,
      updatedAt: created,
    })
  );
});
