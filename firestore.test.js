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

test("Unauthenticated user: cannot read or write any user profile, conversation, message, or saved note", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Intruder",
      preferredTheme: "dark",
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("saved_notes").get());
});

test("UserProfile: owner can create and partially update theme, rejecting ghost fields and cross-user reads", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أليس",
      email: "alice@example.com",
      preferredTheme: "dark",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredTheme: "light",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Ghost field rejected (Shadow Update)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user PII read rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Hacked" }));
});

test("Conversations & Messages: parent gate, Kotlin-aligned payloads, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");

  // Message creation without parent conversation must fail (Parent Gate)
  await assertFails(
    convRef.collection("messages").doc("msg_orphan").set({
      sender: "user",
      text: "مرحبا",
      containsImage: false,
      createdAt: past,
    })
  );

  // Create conversation (mirrors Kotlin payload without @DocumentId `id`)
  await assertSucceeds(
    convRef.set({
      title: "خطة الإنتاجية",
      lastPreview: "صمّم لي خطة يومية",
      messageCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Extra `id` field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_2").set({
      id: "conv_2",
      title: "Invalid",
      lastPreview: "",
      messageCount: 0,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Create user and model messages under existing conversation
  await assertSucceeds(
    convRef.collection("messages").doc("msg_1").set({
      sender: "user",
      text: "صمّم لي خطة يومية",
      containsImage: false,
      createdAt: past,
    })
  );
  await assertSucceeds(
    convRef.collection("messages").doc("msg_2").set({
      sender: "model",
      text: "إليك خطة يومية متكاملة...",
      containsImage: false,
      createdAt: new Date(Date.now() - 3000),
    })
  );

  // Update conversation metadata (messageCount > 500 allowed, lastPreview, updatedAt)
  await assertSucceeds(
    convRef.update({
      lastPreview: "إليك خطة يومية متكاملة...",
      messageCount: 1200,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Messages are immutable on update
  await assertFails(
    convRef.collection("messages").doc("msg_1").update({
      text: "Tampered",
    })
  );

  // List queries succeed for owner, fail for another user
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertSucceeds(convRef.collection("messages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").collection("messages").get());
});

test("SavedNotes: owner CRUD, enum bounds, future timestamp rejection, and cross-user denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const past = new Date(Date.now() - 5000);

  const noteRef = aliceDb.collection("users").doc(ALICE_UID).collection("saved_notes").doc("note_1");

  await assertSucceeds(
    noteRef.set({
      toolType: "summarize",
      title: "ملخص مقال التقنية",
      content: "النقاط الأساسية للمقال...",
      tag: "عملي",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Invalid enum toolType rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_notes").doc("note_bad_enum").set({
      toolType: "unknown_tool",
      title: "Bad",
      content: "Bad",
      tag: "tag",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_notes").doc("note_future").set({
      toolType: "translate",
      title: "Future",
      content: "Content",
      tag: "en",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Owner list & delete succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("saved_notes").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("saved_notes").get());
  await assertSucceeds(noteRef.delete());
});
