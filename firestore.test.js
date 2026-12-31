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
const ADMIN_EMAIL = "itionlineexampro@gmail.com";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write profiles or projects", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertFails(db.collection("ai_models").get());
});

test("User profile enforces ownership and blocks role self-escalation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Amar Dev",
      email: "amar@example.com",
      role: "USER",
      themeMode: "DARK",
      language: "EN",
      defaultModel: "auto",
      agentMode: "AGENT",
      editorFontSize: 13,
      tabSize: 4,
      autoSave: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Role escalation denied on update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid theme update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      themeMode: "LIGHT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cross-user read denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Self-assigned SUPER_ADMIN on create denied
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Mallory",
      role: "SUPER_ADMIN",
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Projects, files, checkpoints, buildJobs, and packageJobs enforce strict isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const projectRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("projects")
    .doc("proj_1");

  await assertSucceeds(
    projectRef.set({
      userId: ALICE_UID,
      name: "Portfolio Web",
      category: "WEBSITE",
      framework: "React Vite",
      initialPrompt: "Build a clean portfolio website",
      modelId: "gemini-4-hydrogen",
      status: "READY",
      archived: false,
      fileCount: 1,
      sizeBytes: 1200,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Extra @DocumentId `id` field rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_bad")
      .set({
        id: "proj_bad",
        userId: ALICE_UID,
        name: "Bad",
        category: "WEBSITE",
        framework: "HTML, CSS, JavaScript",
        status: "DRAFT",
        createdAt: past,
        updatedAt: past,
      })
  );

  // List empty or populated subcollection succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("projects").get()
  );
  await assertSucceeds(projectRef.collection("files").get());

  // File CRUD
  await assertSucceeds(
    projectRef.collection("files").doc("file_index").set({
      userId: ALICE_UID,
      path: "index.html",
      name: "index.html",
      language: "html",
      content: "<h1>Hello Nexora</h1>",
      gitStatus: "ADDED",
      directory: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Build job
  await assertSucceeds(
    projectRef.collection("buildJobs").doc("build_1").set({
      userId: ALICE_UID,
      format: "ZIP",
      buildMode: "DEBUG",
      status: "CONFIGURED",
      command: "zip -r project.zip .",
      versionName: "1.0.0",
      versionCode: 1,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Package job
  await assertSucceeds(
    projectRef.collection("packageJobs").doc("pkg_1").set({
      userId: ALICE_UID,
      manager: "NPM",
      packageName: "axios",
      version: "latest",
      command: "npm install axios",
      status: "SPEC_ADDED",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Cross-user access blocked
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("projects")
      .doc("proj_1")
      .collection("files")
      .doc("file_index")
      .get()
  );
});

test("Conversations and messages work for owner and reject tampering", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 4000);
  const convRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("conversations")
    .doc("conv_1");

  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      projectId: "proj_1",
      title: "Build dashboard",
      mode: "AGENT",
      modelId: "gemini-4-hydrogen",
      permissionMode: "ASK",
      messageCount: 1,
      lastMessagePreview: "Create dashboard layout",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    convRef.collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      senderRole: "AGENT",
      content: "I will analyze requirements and scaffold the files.",
      mode: "AGENT",
      modelId: "gemini-4-hydrogen",
      planSteps: ["Analyze requirements", "Create project files"],
      createdAt: past,
    })
  );

  // Immutable message update denied
  await assertFails(
    convRef.collection("messages").doc("msg_1").update({ content: "tampered" })
  );
});

test("Admin can manage ai_models while regular user can only read", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv
    .authenticatedContext("admin_1", {
      email: ADMIN_EMAIL,
      email_verified: true,
    })
    .firestore();
  const spoofAdminDb = testEnv
    .authenticatedContext("spoof_1", {
      email: ADMIN_EMAIL,
      email_verified: false,
    })
    .firestore();
  const past = new Date(Date.now() - 2000);

  const modelPayload = {
    provider: "Google Gemini",
    modelId: "gemini-4-hydrogen",
    displayName: "Gemini 4 Hydrogen",
    capability: "Coding & Reasoning",
    active: true,
    contextWindow: "1M",
    updatedAt: past,
  };

  await assertFails(
    aliceDb.collection("ai_models").doc("gemini_4").set(modelPayload)
  );
  await assertFails(
    spoofAdminDb.collection("ai_models").doc("gemini_4").set(modelPayload)
  );
  await assertSucceeds(
    adminDb.collection("ai_models").doc("gemini_4").set(modelPayload)
  );
  await assertSucceeds(aliceDb.collection("ai_models").get());
});
