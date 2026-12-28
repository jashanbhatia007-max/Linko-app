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
