const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid_001";
const BOB = "bob_uid_002";
const MALLORY = "mallory_uid_003";
const CHAT_ID = `${ALICE}_${BOB}`;
const SAMPLE_HASH = "a".repeat(64);

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

const past = (ms = 5000) => new Date(Date.now() - ms);

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("directory").doc(ALICE).get());
  await assertFails(unauth.collection("handles").doc("alice").get());
  await assertFails(unauth.collection("phone_hashes").doc(SAMPLE_HASH).get());
  await assertFails(unauth.collection("chats").where("memberUids", "array-contains", ALICE).get());
  await assertFails(unauth.collection("friend_requests").where("participantUids", "array-contains", ALICE).get());
  await assertFails(unauth.collection("calls").where("memberUids", "array-contains", ALICE).get());
});

test("Directory profile: owner CRUD, peer exact get, no blanket list scraping", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = past(10000);

  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE).set({
      userId: ALICE,
      displayName: "Alice",
      handle: "alice_dev",
      bio: "Encrypted always",
      avatarColor: "#10B981",
      publicKey: "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE",
      safetyFingerprint: "12345 67890 12345 67890",
      presenceStatus: "ONLINE",
      hideLastSeen: false,
      phoneHash: SAMPLE_HASH,
      lastSeenAt: ts,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Peer can exact-get public card (no raw email/phone stored)
  await assertSucceeds(bobDb.collection("directory").doc(ALICE).get());
  // Peer cannot list all directory profiles
  await assertFails(bobDb.collection("directory").get());
  // Peer cannot edit Alice's card
  await assertFails(bobDb.collection("directory").doc(ALICE).update({ displayName: "Hacked", updatedAt: past() }));
  // Owner partial update succeeds
  await assertSucceeds(aliceDb.collection("directory").doc(ALICE).update({ bio: "Updated bio", updatedAt: past() }));
  // Ghost field rejected
  await assertFails(aliceDb.collection("directory").doc(ALICE).update({ isAdmin: true, updatedAt: past() }));
  // Future timestamp rejected
  await assertFails(aliceDb.collection("directory").doc(ALICE).update({ bio: "Bad time", updatedAt: new Date(Date.now() + 60000) }));
});

test("Handle and phone_hash exact lookup indexes block list scraping and hijacking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();

  await assertSucceeds(aliceDb.collection("handles").doc("alice_dev").set({ userId: ALICE, createdAt: past() }));
  await assertSucceeds(aliceDb.collection("phone_hashes").doc(SAMPLE_HASH).set({ userId: ALICE, createdAt: past() }));

  await assertSucceeds(bobDb.collection("handles").doc("alice_dev").get());
  await assertSucceeds(bobDb.collection("phone_hashes").doc(SAMPLE_HASH).get());

  // No list scraping allowed
  await assertFails(bobDb.collection("handles").get());
  await assertFails(bobDb.collection("phone_hashes").get());

  // Spoofed userId rejected
  await assertFails(bobDb.collection("handles").doc("bob_spoof").set({ userId: ALICE, createdAt: past() }));
  // Overwriting another user's handle rejected
  await assertFails(bobDb.collection("handles").doc("alice_dev").delete());
});

test("Private PII & GUI preferences are strictly owner-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const ts = past(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("private").doc("info").set({
      userId: ALICE,
      email: "alice@example.com",
      phoneNumber: "+15551234567",
      phoneVerified: true,
      readReceipts: true,
      showLastSeen: true,
      typingIndicators: true,
      screenshotBlock: true,
      appLockEnabled: false,
      disappearingHours: 24,
      pushAlertsEnabled: true,
      hideNotificationPreview: false,
      lowDataMode: false,
      blockedUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("preferences").doc("gui").set({
      userId: ALICE,
      themeMode: "DARK",
      amoledBlack: true,
      accentPalette: "EMERALD",
      bubbleRadiusDp: 18,
      fontScale: 1.0,
      compactMode: false,
      wallpaperStyle: "TOPO",
      showSafetyBadges: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE).collection("private").doc("info").get());
  await assertFails(bobDb.collection("users").doc(ALICE).collection("preferences").doc("gui").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("preferences").doc("gui").update({
      accentPalette: "VIOLET",
      bubbleRadiusDp: 22,
      updatedAt: past(),
    })
  );
  // Out-of-bounds bubble radius rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("preferences").doc("gui").update({
      bubbleRadiusDp: 99,
      updatedAt: past(),
    })
  );
});

test("Friend requests: sender creates PENDING, recipient accepts, third party denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const malloryDb = testEnv.authenticatedContext(MALLORY).firestore();
  const ts = past(5000);
  const reqId = `${ALICE}_${BOB}`;

  await assertSucceeds(
    aliceDb.collection("friend_requests").doc(reqId).set({
      fromUid: ALICE,
      toUid: BOB,
      participantUids: [ALICE, BOB],
      fromName: "Alice",
      fromHandle: "alice_dev",
      fromAvatarColor: "#10B981",
      toName: "Bob",
      toHandle: "bob_sec",
      toAvatarColor: "#3B82F6",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query matches Kotlin repository
  await assertSucceeds(bobDb.collection("friend_requests").where("participantUids", "array-contains", BOB).get());
  // Unfiltered query denied
  await assertFails(malloryDb.collection("friend_requests").get());
  // Sender cannot self-accept
  await assertFails(aliceDb.collection("friend_requests").doc(reqId).update({ status: "ACCEPTED", updatedAt: past() }));
  // Recipient accepts
  await assertSucceeds(bobDb.collection("friend_requests").doc(reqId).update({ status: "ACCEPTED", updatedAt: past() }));
  // Terminal state locked after ACCEPTED
  await assertFails(bobDb.collection("friend_requests").doc(reqId).update({ status: "DECLINED", updatedAt: past() }));
});

test("Chats & encrypted messages enforce memberUids isolation and action-based updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const malloryDb = testEnv.authenticatedContext(MALLORY).firestore();
  const ts = past(8000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).set({
      memberUids: [ALICE, BOB],
      memberNames: { [ALICE]: "Alice", [BOB]: "Bob" },
      memberHandles: { [ALICE]: "alice_dev", [BOB]: "bob_sec" },
      memberAvatarColors: { [ALICE]: "#10B981", [BOB]: "#3B82F6" },
      memberPublicKeys: { [ALICE]: "keyA_0123456789abcdef", [BOB]: "keyB_0123456789abcdef" },
      lastMessageType: "TEXT",
      lastMessageSenderId: ALICE,
      unreadCounts: { [ALICE]: 0, [BOB]: 0 },
      typingUids: [],
      disappearingHours: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").set({
      chatId: CHAT_ID,
      senderId: ALICE,
      memberUids: [ALICE, BOB],
      messageType: "TEXT",
      ciphertext: "dGVzdC1jaXBoZXJ0ZXh0",
      iv: "dGVzdC1pdg==",
      encryptionAlgo: "ECDH-P256+AES-256-GCM",
      reactions: {},
      deliveryStatus: "SENT",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered Kotlin query succeeds for members, fails for non-member or unfiltered
  await assertSucceeds(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").where("memberUids", "array-contains", BOB).get()
  );
  await assertFails(malloryDb.collection("chats").doc(CHAT_ID).collection("messages").get());
  await assertFails(malloryDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").get());
  const mallorySnap = await assertSucceeds(
    malloryDb.collection("chats").doc(CHAT_ID).collection("messages").where("memberUids", "array-contains", MALLORY).get()
  );
  if (!mallorySnap.empty) throw new Error("Non-member must see zero messages");

  // Bob can react (emoji emotion) and update deliveryStatus
  await assertSucceeds(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      reactions: { [BOB]: "❤️" },
      deliveryStatus: "READ",
      updatedAt: past(),
    })
  );

  // Bob cannot rewrite Alice's ciphertext
  await assertFails(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_1").update({
      ciphertext: "tampered",
      updatedAt: past(),
    })
  );

  // Sender cannot spoof senderId on create
  await assertFails(
    bobDb.collection("chats").doc(CHAT_ID).collection("messages").doc("msg_spoof").set({
      chatId: CHAT_ID,
      senderId: ALICE,
      memberUids: [ALICE, BOB],
      messageType: "TEXT",
      ciphertext: "c3Bvb2Y=",
      iv: "aXY=",
      encryptionAlgo: "ECDH-P256+AES-256-GCM",
      reactions: {},
      deliveryStatus: "SENT",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Voice & Video calls signaling restricts access and locks terminal states", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const malloryDb = testEnv.authenticatedContext(MALLORY).firestore();
  const ts = past(5000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE,
      calleeId: BOB,
      memberUids: [ALICE, BOB],
      callerName: "Alice",
      callerAvatarColor: "#10B981",
      calleeName: "Bob",
      calleeAvatarColor: "#3B82F6",
      callType: "VIDEO",
      status: "RINGING",
      durationSec: 0,
      encrypted: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("calls").where("memberUids", "array-contains", BOB).get());
  await assertFails(malloryDb.collection("calls").doc("call_1").get());
  await assertSucceeds(bobDb.collection("calls").doc("call_1").update({ status: "ACCEPTED", updatedAt: past() }));
  await assertSucceeds(aliceDb.collection("calls").doc("call_1").update({ status: "ENDED", durationSec: 42, updatedAt: past() }));
  // Cannot reopen ended call
  await assertFails(aliceDb.collection("calls").doc("call_1").update({ status: "RINGING", updatedAt: past() }));
});
