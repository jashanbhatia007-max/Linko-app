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
const ALICE_NEW = "alice_new_uid_003";
const KEY_HASH = "a".repeat(64);
const PROOF_HASH = "b".repeat(64);
const WRONG_HASH = "c".repeat(64);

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

test("Unauthenticated users cannot read or write any LINKO collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(ALICE).get());
  await assertFails(unauth.collection("publicKeys").doc(ALICE).get());
  await assertFails(unauth.collection("conversations").where("memberUids", "array-contains", ALICE).get());
  await assertFails(unauth.collection("statuses").where("viewerIds", "array-contains", ALICE).get());
});

test("Public keys allow exact-UID get but strictly forbid list scraping", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    alice.collection("publicKeys").doc(ALICE).set({
      uid: ALICE,
      kty: "EC",
      crv: "P-256",
      x: "1234567890123456789012345678901234567890123",
      y: "abcdef1234567890123456789012345678901234567",
      algorithm: "ECDH-P256-AES-GCM-256",
      updatedAt: now,
    })
  );

  await assertSucceeds(bob.collection("publicKeys").doc(ALICE).get());
  await assertFails(bob.collection("publicKeys").get());
  await assertFails(bob.collection("users").get());
});

test("Recovery proofs and transfers are strictly write-only and verify SHA-256 proof", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const aliceNew = testEnv.authenticatedContext(ALICE_NEW).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("handles").doc("alice").set({
      uid: ALICE, handle: "alice", linkoId: "LNK-ABCD-1234",
      displayName: "Alice", avatarColor: "#EF4444", updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("linkoIds").doc("LNK-ABCD-1234").set({
      uid: ALICE, linkoId: "LNK-ABCD-1234", handle: "alice",
      displayName: "Alice", avatarColor: "#EF4444", updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("recoveryKeys").doc(KEY_HASH).set({
      uid: ALICE, keyHash: KEY_HASH, handle: "alice", linkoId: "LNK-ABCD-1234",
      displayName: "Alice", avatarColor: "#EF4444", updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("recoveryProofs").doc(ALICE).set({
      uid: ALICE, proofHash: PROOF_HASH, updatedAt: now,
    })
  );

  // Strict read: false on recoveryProofs and recoveryTransfers
  await assertFails(alice.collection("recoveryProofs").doc(ALICE).get());
  await assertFails(bob.collection("recoveryProofs").doc(ALICE).get());
  await assertFails(alice.collection("recoveryTransfers").doc(ALICE).get());

  // Wrong proof fails
  await assertFails(
    bob.collection("recoveryTransfers").doc(ALICE).set({
      oldUid: ALICE, newUid: BOB, claimKeyHash: KEY_HASH,
      proofHash: WRONG_HASH, createdAt: now,
    })
  );

  // Valid atomic recovery transfer succeeds
  const batch = aliceNew.batch();
  batch.set(aliceNew.collection("recoveryTransfers").doc(ALICE), {
    oldUid: ALICE, newUid: ALICE_NEW, claimKeyHash: KEY_HASH,
    proofHash: PROOF_HASH, createdAt: now,
  });
  batch.update(aliceNew.collection("handles").doc("alice"), {
    uid: ALICE_NEW, updatedAt: now,
  });
  batch.update(aliceNew.collection("linkoIds").doc("LNK-ABCD-1234"), {
    uid: ALICE_NEW, updatedAt: now,
  });
  batch.update(aliceNew.collection("recoveryKeys").doc(KEY_HASH), {
    uid: ALICE_NEW, updatedAt: now,
  });
  await assertSucceeds(batch.commit());
});

test("Conversations, E2EE messages, statuses, and calls enforce participant scoping", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext("mallory_999").firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("conversations").doc("dm_a_b").set({
      type: "direct", memberUids: [ALICE, BOB], adminUids: [],
      title: "", description: "", accentColor: "#EF4444",
      lastPreview: "🔒 Encrypted message", lastSenderUid: ALICE, lastMessageType: "text",
      lastMessageAt: now, typingUids: [], createdBy: ALICE, createdAt: now, updatedAt: now,
    })
  );

  await assertSucceeds(alice.collection("conversations").where("memberUids", "array-contains", ALICE).get());
  await assertFails(alice.collection("conversations").get());
  await assertFails(mallory.collection("conversations").doc("dm_a_b").get());

  await assertSucceeds(
    alice.collection("conversations").doc("dm_a_b").collection("messages").doc("m1").set({
      senderUid: ALICE, senderName: "Alice", memberUids: [ALICE, BOB],
      messageType: "text", encrypted: true, ciphertext: "e2ee:v1:abc:def",
      ttl: 5, hopCount: 0, transport: "cloud", forwarded: false,
      readByUids: [ALICE], createdAt: now,
    })
  );

  // Bob (participant) can delete message; Mallory cannot
  await assertFails(mallory.collection("conversations").doc("dm_a_b").collection("messages").doc("m1").delete());
  await assertSucceeds(bob.collection("conversations").doc("dm_a_b").collection("messages").doc("m1").delete());

  // Status visibility strictly scoped to viewerIds
  await assertSucceeds(
    alice.collection("statuses").doc("s1").set({
      authorUid: ALICE, authorName: "Alice", authorHandle: "alice", authorColor: "#EF4444",
      viewerIds: [ALICE, BOB], statusType: "text", text: "Hello",
      bgColor: "#09090B", createdAt: now, expiresAt: new Date(Date.now() + 86400000),
    })
  );
  await assertSucceeds(bob.collection("statuses").doc("s1").get());
  await assertFails(mallory.collection("statuses").doc("s1").get());
});

test("Direct chat creation flow: get() non-existent dm_* -> set() -> get() existing -> third party denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext("mallory_999").firestore();
  const convId = `dm_${[ALICE, BOB].sort().join("_")}`;
  const now = new Date(Date.now() - 2000);

  // Non-existent direct chat lookup succeeds for participants and fails for third party
  const preSnap = await assertSucceeds(alice.collection("conversations").doc(convId).get());
  if (preSnap.exists) throw new Error("Expected non-existent conversation");
  await assertFails(mallory.collection("conversations").doc(convId).get());

  // Exact payload from LinkoChatRepository.openOrCreateDirectChat
  await assertSucceeds(
    alice.collection("conversations").doc(convId).set({
      type: "direct",
      memberUids: [ALICE, BOB].sort(),
      adminUids: [],
      title: "",
      description: "",
      accentColor: "#EF4444",
      lastPreview: "🔒 End-to-end encrypted",
      lastSenderUid: ALICE,
      lastMessageType: "system",
      lastMessageAt: now,
      typingUids: [],
      memberNames: { [ALICE]: "Alice", [BOB]: "Bob" },
      memberHandles: { [ALICE]: "alice", [BOB]: "bob" },
      memberColors: { [ALICE]: "#EF4444", [BOB]: "#3B82F6" },
      createdBy: ALICE,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Participants can read; third party cannot
  await assertSucceeds(alice.collection("conversations").doc(convId).get());
  await assertSucceeds(bob.collection("conversations").doc(convId).get());
  await assertFails(mallory.collection("conversations").doc(convId).get());
});

test("Chunked videos enforce participant scoping and per-chunk size limits", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext("mallory_999").firestore();
  const convId = `dm_${[ALICE, BOB].sort().join("_")}`;
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    alice.collection("conversations").doc(convId).set({
      type: "direct", memberUids: [ALICE, BOB].sort(), adminUids: [],
      title: "", description: "", accentColor: "#EF4444",
      lastPreview: "🔒 Encrypted Video", lastSenderUid: ALICE, lastMessageType: "video",
      lastMessageAt: now, typingUids: [], createdBy: ALICE, createdAt: now, updatedAt: now,
    })
  );

  const chunkRef = alice.collection("conversations").doc(convId)
    .collection("messages").doc("vid1").collection("chunks").doc("c_0");
  await assertSucceeds(
    chunkRef.set({
      senderUid: ALICE, memberUids: [ALICE, BOB].sort(),
      index: 0, data: "A".repeat(1000), createdAt: now,
    })
  );
  await assertSucceeds(
    bob.collection("conversations").doc(convId)
      .collection("messages").doc("vid1").collection("chunks")
      .where("memberUids", "array-contains", BOB).get()
  );
  await assertFails(
    mallory.collection("conversations").doc(convId)
      .collection("messages").doc("vid1").collection("chunks").doc("c_0").get()
  );
  // Oversized chunk (> 700,000 chars) rejected
  await assertFails(
    alice.collection("conversations").doc(convId)
      .collection("messages").doc("vid1").collection("chunks").doc("c_1").set({
        senderUid: ALICE, memberUids: [ALICE, BOB].sort(),
        index: 1, data: "A".repeat(710000), createdAt: now,
      })
  );

  // Status chunk visibility
  const sChunkRef = alice.collection("statuses").doc("svid1").collection("chunks").doc("c_0");
  await assertSucceeds(
    sChunkRef.set({
      authorUid: ALICE, viewerIds: [ALICE, BOB],
      index: 0, data: "B".repeat(1000), createdAt: now,
    })
  );
  await assertSucceeds(bob.collection("statuses").doc("svid1").collection("chunks").doc("c_0").get());
  await assertFails(mallory.collection("statuses").doc("svid1").collection("chunks").doc("c_0").get());
});

test("Group avatarBase64, message deliveredByUids/readByUids, and peer avatar get work safely", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const mallory = testEnv.authenticatedContext("mallory_999").firestore();
  const now = new Date(Date.now() - 2000);

  // Alice saves profile with avatar; Bob can get it directly (list remains forbidden)
  await assertSucceeds(
    alice.collection("users").doc(ALICE).set({
      uid: ALICE, handle: "alice", linkoId: "LNK-ABCD-1234", displayName: "Alice",
      avatarColor: "#EF4444", avatarBase64: "ZGF0YQ==",
      readReceiptsEnabled: true, typingIndicatorsEnabled: true, defaultTtl: 5,
      createdAt: now, updatedAt: now,
    })
  );
  await assertSucceeds(bob.collection("users").doc(ALICE).get());
  await assertFails(bob.collection("users").get());

  // Group conversation with avatarBase64
  await assertSucceeds(
    alice.collection("conversations").doc("grp_1").set({
      type: "group", memberUids: [ALICE, BOB], adminUids: [ALICE],
      title: "Team", description: "", accentColor: "#EF4444",
      avatarBase64: "Z3JvdXA=",
      lastPreview: "Group created", lastSenderUid: ALICE, lastMessageType: "system",
      lastMessageAt: now, typingUids: [], createdBy: ALICE, createdAt: now, updatedAt: now,
    })
  );
  // Updating group avatar within limit succeeds; oversized avatar rejected
  await assertSucceeds(
    bob.collection("conversations").doc("grp_1").update({
      avatarBase64: "bmV3Z3JvdXA=", updatedAt: now,
    })
  );
  await assertFails(
    alice.collection("conversations").doc("grp_1").update({
      avatarBase64: "X".repeat(760000), updatedAt: now,
    })
  );

  // Message created with deliveredByUids + readByUids
  const msgRef = alice.collection("conversations").doc("grp_1").collection("messages").doc("m_deliv");
  await assertSucceeds(
    msgRef.set({
      senderUid: ALICE, senderName: "Alice", memberUids: [ALICE, BOB],
      messageType: "text", encrypted: false, ciphertext: "hi",
      ttl: 5, hopCount: 0, transport: "cloud", forwarded: false,
      deliveredByUids: [ALICE], readByUids: [ALICE], createdAt: now,
    })
  );
  // Bob can mark delivered and read; Mallory cannot
  await assertSucceeds(
    bob.collection("conversations").doc("grp_1").collection("messages").doc("m_deliv").update({
      deliveredByUids: [ALICE, BOB],
    })
  );
  await assertSucceeds(
    bob.collection("conversations").doc("grp_1").collection("messages").doc("m_deliv").update({
      deliveredByUids: [ALICE, BOB], readByUids: [ALICE, BOB],
    })
  );
  await assertFails(
    mallory.collection("conversations").doc("grp_1").collection("messages").doc("m_deliv").update({
      deliveredByUids: [ALICE, "mallory_999"],
    })
  );
});

test("Presence, blocking, polls, edit/unsend/star, group invite join, status views, and reports", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const charlie = testEnv.authenticatedContext("charlie_uid_003").firestore();
  const mallory = testEnv.authenticatedContext("mallory_999").firestore();
  const now = new Date(Date.now() - 2000);

  // 1. User presence & blocking fields
  await assertSucceeds(
    alice.collection("users").doc(ALICE).set({
      uid: ALICE, handle: "alice", linkoId: "LNK-ABCD-1234", displayName: "Alice",
      avatarColor: "#EF4444", readReceiptsEnabled: true, typingIndicatorsEnabled: true,
      defaultTtl: 5, isOnline: true, lastSeenAt: now, showLastSeen: true, blockedUids: [],
      createdAt: now, updatedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("users").doc(ALICE).update({
      isOnline: false, lastSeenAt: now, showLastSeen: false, blockedUids: ["mallory_999"],
      updatedAt: now,
    })
  );

  // 2. Group with inviteCode, disappearingHours, adminsOnly, pinnedByUids/mutedByUids/hiddenByUids
  await assertSucceeds(
    alice.collection("conversations").doc("grp_inv").set({
      type: "group", memberUids: [ALICE, BOB], adminUids: [ALICE],
      title: "VIP", description: "Invite test", accentColor: "#EF4444",
      disappearingHours: 24, adminsOnly: false, inviteCode: "LNK-GRP-ABC123",
      pinnedByUids: [], mutedByUids: [], hiddenByUids: [],
      lastPreview: "Group created", lastSenderUid: ALICE, lastMessageType: "system",
      lastMessageAt: now, typingUids: [],
      memberNames: { [ALICE]: "Alice", [BOB]: "Bob" },
      memberHandles: { [ALICE]: "alice", [BOB]: "bob" },
      memberColors: { [ALICE]: "#EF4444", [BOB]: "#3B82F6" },
      createdBy: ALICE, createdAt: now, updatedAt: now,
    })
  );

  // 3. Poll message create, vote, star, edit/unsend permissions
  const pollRef = alice.collection("conversations").doc("grp_inv").collection("messages").doc("poll_1");
  await assertSucceeds(
    pollRef.set({
      senderUid: ALICE, senderName: "Alice", memberUids: [ALICE, BOB],
      messageType: "poll", encrypted: false, ciphertext: "Best time?",
      pollQuestion: "Best time?", pollOptions: ["Morning", "Evening"], pollVotes: {},
      starredByUids: [], ttl: 5, hopCount: 0, transport: "cloud", forwarded: false,
      deliveredByUids: [ALICE], readByUids: [ALICE],
      expiresAt: new Date(Date.now() + 86400000), createdAt: now,
    })
  );
  // Bob can vote and star
  await assertSucceeds(
    bob.collection("conversations").doc("grp_inv").collection("messages").doc("poll_1").update({
      pollVotes: { [BOB]: 1 },
    })
  );
  await assertSucceeds(
    bob.collection("conversations").doc("grp_inv").collection("messages").doc("poll_1").update({
      starredByUids: [BOB],
    })
  );
  // Bob (non-sender) cannot edit ciphertext or unsend
  await assertFails(
    bob.collection("conversations").doc("grp_inv").collection("messages").doc("poll_1").update({
      ciphertext: "Tampered", edited: true,
    })
  );
  // Alice (sender) can edit and unsend
  const txtRef = alice.collection("conversations").doc("grp_inv").collection("messages").doc("txt_1");
  await assertSucceeds(
    txtRef.set({
      senderUid: ALICE, senderName: "Alice", memberUids: [ALICE, BOB],
      messageType: "text", encrypted: false, ciphertext: "Original",
      replyToMessageId: "poll_1", replyToSenderName: "Alice", replyToPreview: "Best time?",
      ttl: 5, hopCount: 0, transport: "cloud", forwarded: false,
      deliveredByUids: [ALICE], readByUids: [ALICE], createdAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("conversations").doc("grp_inv").collection("messages").doc("txt_1").update({
      ciphertext: "Edited", edited: true,
    })
  );
  await assertSucceeds(
    alice.collection("conversations").doc("grp_inv").collection("messages").doc("txt_1").update({
      ciphertext: "", deleted: true, messageType: "text",
    })
  );

  // 4. Group invite doc: exact get allowed, list denied; non-member joins adding only self
  await assertSucceeds(
    alice.collection("groupInvites").doc("LNK-GRP-ABC123").set({
      code: "LNK-GRP-ABC123", conversationId: "grp_inv", title: "VIP",
      accentColor: "#EF4444", createdBy: ALICE, updatedAt: now,
    })
  );
  await assertSucceeds(charlie.collection("groupInvites").doc("LNK-GRP-ABC123").get());
  await assertFails(charlie.collection("groupInvites").get());
  await assertSucceeds(
    charlie.collection("conversations").doc("grp_inv").update({
      memberUids: [ALICE, BOB, "charlie_uid_003"],
      "memberNames.charlie_uid_003": "Charlie",
      "memberHandles.charlie_uid_003": "charlie",
      "memberColors.charlie_uid_003": "#22C55E",
      updatedAt: now,
    })
  );
  // Cannot add someone else on invite join
  await assertFails(
    mallory.collection("conversations").doc("grp_inv").update({
      memberUids: [ALICE, BOB, "charlie_uid_003", "evil_1", "evil_2"],
      updatedAt: now,
    })
  );

  // 5. Status views: viewer records own view, author lists views with authorUid filter
  await assertSucceeds(
    alice.collection("statuses").doc("s_view").set({
      authorUid: ALICE, authorName: "Alice", authorHandle: "alice", authorColor: "#EF4444",
      viewerIds: [ALICE, BOB], statusType: "text", text: "Hi",
      bgColor: "#09090B", createdAt: now, expiresAt: new Date(Date.now() + 86400000),
    })
  );
  await assertSucceeds(
    bob.collection("statuses").doc("s_view").collection("views").doc(BOB).set({
      viewerUid: BOB, authorUid: ALICE, viewerName: "Bob", viewerHandle: "bob",
      viewerColor: "#3B82F6", viewedAt: now,
    })
  );
  await assertFails(
    mallory.collection("statuses").doc("s_view").collection("views").doc(BOB).set({
      viewerUid: BOB, authorUid: ALICE, viewerName: "Fake", viewerHandle: "fake",
      viewerColor: "#000000", viewedAt: now,
    })
  );
  await assertSucceeds(
    alice.collection("statuses").doc("s_view").collection("views").where("authorUid", "==", ALICE).get()
  );
  await assertFails(
    mallory.collection("statuses").doc("s_view").collection("views").where("authorUid", "==", ALICE).get()
  );

  // 6. Reports are strictly write-only
  await assertSucceeds(
    alice.collection("reports").doc("rep_1").set({
      reporterUid: ALICE, targetUid: "mallory_999", reason: "Spam", createdAt: now,
    })
  );
  await assertFails(alice.collection("reports").doc("rep_1").get());
  await assertFails(alice.collection("reports").get());

  // 7. appConfig/latest allows signed-in exact-doc get, denies list/write and unauth reads
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(alice.collection("appConfig").doc("latest").get());
  await assertFails(alice.collection("appConfig").get());
  await assertFails(unauth.collection("appConfig").doc("latest").get());
  await assertFails(
    alice.collection("appConfig").doc("latest").set({
      latestVersionCode: 99, latestVersionName: "9.9", downloadUrl: "https://evil.example/a.apk",
    })
  );
});



