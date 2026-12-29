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
const CHARLIE_UID = "charlie_789";
const ROOM_CODE = "VIBO42";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write profiles or rooms", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(unauth.collection("rooms").get());
  await assertFails(
    unauth.collection("rooms").doc(ROOM_CODE).set({
      title: "Hack",
      hostId: ALICE_UID,
      hostName: "Alice",
      roomCode: ROOM_CODE,
      status: "active",
      memberUids: [ALICE_UID],
      participantCount: 1,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile is private to owner and rejects ghost fields / PII leaks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد",
      email: "alice@example.com",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Spoof", updatedAt: now }));
  await assertFails(aliceDb.collection("users").get());

  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "متاح لمكالمات الفيديو",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field & future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Room creation, code lookup, join, leave, host end, and terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Alice creates room (no @DocumentId `id` key)
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set({
      title: "غرفة السهرة",
      hostId: ALICE_UID,
      hostName: "أليس",
      roomCode: ROOM_CODE,
      status: "active",
      memberUids: [ALICE_UID],
      participantCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Extra `id` field rejected
  await assertFails(
    aliceDb.collection("rooms").doc("VIBO99").set({
      id: "VIBO99",
      title: "Bad",
      hostId: ALICE_UID,
      hostName: "أليس",
      roomCode: "VIBO99",
      status: "active",
      memberUids: [ALICE_UID],
      participantCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Scoped list query succeeds; unfiltered query fails
  await assertSucceeds(
    aliceDb.collection("rooms").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(aliceDb.collection("rooms").get());

  // Bob looks up room by exact code and joins
  await assertSucceeds(bobDb.collection("rooms").doc(ROOM_CODE).get());
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, BOB_UID],
      participantCount: 2,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Bob cannot end the room (host only)
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      status: "ended",
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Bob leaves
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID],
      participantCount: 1,
      updatedAt: new Date(Date.now() - 1200),
    })
  );

  // Host ends room -> terminal state locked
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      status: "ended",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    charlieDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, CHARLIE_UID],
      participantCount: 2,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Room participants and chat messages enforce membership & immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set({
      title: "مكالمة الفريق",
      hostId: ALICE_UID,
      hostName: "أليس",
      roomCode: ROOM_CODE,
      status: "active",
      memberUids: [ALICE_UID],
      participantCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Non-member Bob cannot post message or join participant doc directly
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).collection("messages").doc("msg1").set({
      senderId: BOB_UID,
      senderName: "بوب",
      text: "Intruder",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: created,
    })
  );

  // Alice creates participant presence & sends message
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("participants").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أليس",
      cameraOn: true,
      micOn: true,
      handRaised: false,
      memberUids: [ALICE_UID],
      joinedAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("participants").doc(ALICE_UID).update({
      micOn: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("messages").doc("msg1").set({
      senderId: ALICE_UID,
      senderName: "أليس",
      text: "أهلاً بالجميع!",
      memberUids: [ALICE_UID],
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Messages are immutable
  await assertFails(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("messages").doc("msg1").update({
      text: "Edited",
    })
  );

  // Scoped list queries succeed; unfiltered fail
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).collection("messages")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(bobDb.collection("rooms").doc(ROOM_CODE).collection("messages").get());
});
