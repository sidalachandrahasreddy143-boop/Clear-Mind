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

function validAnalysisPayload(uid, extra = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    mode: "clarity",
    title: "Utility Notice Breakdown",
    promptPreview: "Letter about meter check",
    summary: "Your utility company scheduled a routine inspection.",
    urgency: "low",
    language: "ENGLISH",
    steps: ["Confirm appointment window"],
    facts: ["Routine meter check mentioned"],
    questions: [],
    groundingSources: [],
    createdAt: now,
    updatedAt: now,
    ...extra,
  };
}

function validChatPayload(uid, extra = {}) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    role: "user",
    content: "What is the weather forecast today?",
    modelTier: "balanced",
    searchGrounded: true,
    mapsGrounded: false,
    groundingSources: [],
    createdAt: now,
    ...extra,
  };
}

test("Unauthenticated users cannot read or write analyses or chat messages", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("analyses").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("analyses")
      .doc("a_1")
      .set(validAnalysisPayload(ALICE_UID))
  );
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("chat_messages").get());
});

test("Owner can create, list, partially update, and delete analysis record; rejects extra id field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("analyses");

  await assertSucceeds(col.doc("analysis_1").set(validAnalysisPayload(ALICE_UID)));
  await assertSucceeds(col.doc("analysis_2").set(validAnalysisPayload(ALICE_UID, {
    mode: "decision",
    verdict: "Yes",
    score: 88,
  })));
  await assertSucceeds(col.orderBy("createdAt", "desc").get());

  // Partial update of allowlisted keys only
  await assertSucceeds(
    col.doc("analysis_1").update({
      title: "Updated Title",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt tamper
  await assertFails(
    col.doc("analysis_1").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Reject ghost field / @DocumentId id leak
  await assertFails(
    col.doc("analysis_3").set(validAnalysisPayload(ALICE_UID, { id: "analysis_3", isAdmin: true }))
  );

  // Reject tampered future timestamp
  await assertFails(
    col.doc("analysis_4").set(
      validAnalysisPayload(ALICE_UID, {
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
    )
  );

  await assertSucceeds(col.doc("analysis_1").delete());
});

test("Owner can create, list, and delete chat messages, and cannot cross-read Bob's data", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_messages")
      .doc("msg_1")
      .set(validChatPayload(ALICE_UID))
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("chat_messages")
      .orderBy("createdAt", "asc")
      .get()
  );

  // Cross-user isolation checks
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("chat_messages").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("analyses").get());
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("analyses")
      .doc("bob_spoof")
      .set(validAnalysisPayload(BOB_UID))
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chat_messages").doc("msg_1").delete()
  );
});
