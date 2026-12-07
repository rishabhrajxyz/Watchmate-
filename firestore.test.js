const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_host_123";
const BOB_UID = "bob_guest_456";
const CHARLIE_UID = "charlie_outsider_789";
const ROOM_CODE = "482915";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validRoomPayload(hostUid = ALICE_UID, now = new Date(Date.now() - 2000)) {
  return {
    roomCode: ROOM_CODE,
    title: "Friday Movie Night",
    hostUid,
    hostName: "Alice",
    allowAllControl: false,
    memberUids: [hostUid],
    playing: false,
    positionSec: 0.0,
    mediaUrl: "https://www.netflix.com/browse",
    lastActionByUid: hostUid,
    lastActionByName: "Alice",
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

test("Unauthenticated users cannot read, list, or create rooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("rooms").doc(ROOM_CODE).get());
  await assertFails(unauthDb.collection("rooms").get());
  await assertFails(
    unauthDb.collection("rooms").doc(ROOM_CODE).set(validRoomPayload())
  );
});

test("Host can create a valid room and query their joined rooms; unfiltered list fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set(validRoomPayload())
  );

  // Scoped Kotlin query: whereArrayContains("memberUids", uid)
  await assertSucceeds(
    aliceDb
      .collection("rooms")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Unfiltered list query must fail
  await assertFails(aliceDb.collection("rooms").get());

  // Shadow field injection must fail
  await assertFails(
    aliceDb
      .collection("rooms")
      .doc("112233")
      .set({
        ...validRoomPayload(),
        roomCode: "112233",
        isAdmin: true,
      })
  );

  // Invalid room code format must fail
  await assertFails(
    aliceDb
      .collection("rooms")
      .doc("BADCODE")
      .set({ ...validRoomPayload(), roomCode: "BADCODE" })
  );

  // Future timestamp tampering must fail
  await assertFails(
    aliceDb
      .collection("rooms")
      .doc("998877")
      .set({
        ...validRoomPayload(),
        roomCode: "998877",
        createdAt: new Date(Date.now() + 60000),
      })
  );
});

test("Guest can join room, host controls playback by default, and allowAllControl toggle unlocks guest sync", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set(validRoomPayload())
  );

  // Bob looks up room by exact 6-digit code and joins by adding self to memberUids
  await assertSucceeds(bobDb.collection("rooms").doc(ROOM_CODE).get());
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // While allowAllControl is false, Bob cannot update playback
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      playing: true,
      positionSec: 42.5,
      mediaUrl: "https://www.netflix.com/watch/80057281",
      lastActionByUid: BOB_UID,
      lastActionByName: "Bob",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot toggle allowAllControl (host only)
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      allowAllControl: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Host can update playback
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      playing: true,
      positionSec: 120.0,
      mediaUrl: "https://www.netflix.com/watch/80057281",
      lastActionByUid: ALICE_UID,
      lastActionByName: "Alice",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Host enables allowAllControl
  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      allowAllControl: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Now Bob (a member) can sync playback
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      playing: false,
      positionSec: 135.2,
      mediaUrl: "https://www.netflix.com/watch/80057281",
      lastActionByUid: BOB_UID,
      lastActionByName: "Bob",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Non-member Charlie still cannot update playback even with allowAllControl == true
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(
    charlieDb.collection("rooms").doc(ROOM_CODE).update({
      playing: true,
      positionSec: 200.0,
      mediaUrl: "https://www.netflix.com/watch/80057281",
      lastActionByUid: CHARLIE_UID,
      lastActionByName: "Charlie",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable hostUid & createdAt cannot be modified even by host
  await assertFails(
    aliceDb.collection("rooms").doc(ROOM_CODE).update({
      hostUid: BOB_UID,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Subcollections (participants, messages, reactions) enforce membership, ownership, and query isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("rooms").doc(ROOM_CODE).set(validRoomPayload(ALICE_UID, now))
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_CODE).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Participant presence create & update
  await assertSucceeds(
    aliceDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("participants")
      .doc(ALICE_UID)
      .set({
        uid: ALICE_UID,
        roomCode: ROOM_CODE,
        displayName: "Alice",
        micMuted: false,
        cameraEnabled: true,
        agoraUid: 1001,
        memberUids: [ALICE_UID, BOB_UID],
        joinedAt: now,
        updatedAt: now,
      })
  );

  // Bob cannot overwrite Alice's participant doc
  await assertFails(
    bobDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("participants")
      .doc(ALICE_UID)
      .update({
        micMuted: true,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Bob can send chat message & emoji reaction
  await assertSucceeds(
    bobDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .doc("msg_001")
      .set({
        roomCode: ROOM_CODE,
        senderUid: BOB_UID,
        senderName: "Bob",
        text: "That plot twist was wild!",
        memberUids: [ALICE_UID, BOB_UID],
        createdAt: new Date(Date.now() - 1000),
      })
  );

  // Invalid emoji is rejected
  await assertFails(
    bobDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("reactions")
      .doc("rx_bad")
      .set({
        roomCode: ROOM_CODE,
        senderUid: BOB_UID,
        senderName: "Bob",
        emoji: "💣",
        memberUids: [ALICE_UID, BOB_UID],
        createdAt: new Date(Date.now() - 1000),
      })
  );

  // Allowed emoji succeeds
  await assertSucceeds(
    bobDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("reactions")
      .doc("rx_001")
      .set({
        roomCode: ROOM_CODE,
        senderUid: BOB_UID,
        senderName: "Bob",
        emoji: "🔥",
        memberUids: [ALICE_UID, BOB_UID],
        createdAt: new Date(Date.now() - 1000),
      })
  );

  // Scoped member queries succeed
  await assertSucceeds(
    aliceDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertSucceeds(
    aliceDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("reactions")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Outsider Charlie cannot create messages or list messages unfiltered
  await assertFails(
    charlieDb
      .collection("rooms")
      .doc(ROOM_CODE)
      .collection("messages")
      .doc("msg_hack")
      .set({
        roomCode: ROOM_CODE,
        senderUid: CHARLIE_UID,
        senderName: "Charlie",
        text: "Intruder",
        memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
        createdAt: new Date(Date.now() - 1000),
      })
  );
  await assertFails(
    charlieDb.collection("rooms").doc(ROOM_CODE).collection("messages").get()
  );
});
