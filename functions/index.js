const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");

initializeApp();

const DATABASE_ID = "ai-studio-android-linko-b52b9b0c-bd8d-42fe-a942-d93893866b8c";
const db = getFirestore(DATABASE_ID);
const messaging = getMessaging();

function safePreview(msg) {
  switch (msg.messageType) {
    case "image":
      return "Encrypted photo";
    case "video":
      return "Encrypted video";
    case "voice":
      return "Voice note";
    case "file":
      return msg.mediaName ? `File: ${msg.mediaName}` : "Encrypted file";
    case "poll":
      return msg.pollQuestion ? `Poll: ${msg.pollQuestion}` : "New poll";
    case "missed_voice":
      return "Missed voice call";
    case "missed_video":
      return "Missed video call";
    default:
      return msg.encrypted ? "New encrypted message" : (msg.ciphertext || "New message").slice(0, 140);
  }
}

async function getRecipientTokens(uids, excludedUid) {
  const results = [];
  for (const uid of uids) {
    if (!uid || uid === excludedUid) continue;
    const snap = await db.collection("users").doc(uid).get();
    if (!snap.exists) continue;
    const user = snap.data() || {};
    const blocked = Array.isArray(user.blockedUids) ? user.blockedUids : [];
    if (blocked.includes(excludedUid)) continue;
    if (typeof user.fcmToken === "string" && user.fcmToken.length > 20) {
      results.push({ uid, token: user.fcmToken });
    }
  }
  return results;
}

exports.onNewMessageSendPush = onDocumentCreated(
  {
    document: "conversations/{conversationId}/messages/{messageId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const msg = snap.data();
    const convId = event.params.conversationId;
    if (!msg || msg.messageType === "system") return;

    const convSnap = await db.collection("conversations").doc(convId).get();
    if (!convSnap.exists) return;
    const conv = convSnap.data() || {};
    const muted = Array.isArray(conv.mutedByUids) ? conv.mutedByUids : [];
    const members = Array.isArray(msg.memberUids) ? msg.memberUids : (conv.memberUids || []);
    const targetUids = members.filter((id) => id !== msg.senderUid && !muted.includes(id));
    if (targetUids.length === 0) return;

    const recipients = await getRecipientTokens(targetUids, msg.senderUid);
    if (recipients.length === 0) return;

    const title = conv.type === "group" && conv.title ? conv.title : (msg.senderName || "LINKO");
    const preview = safePreview(msg);
    const ciphertext = typeof msg.ciphertext === "string" && msg.ciphertext.length <= 3000 ? msg.ciphertext : "";

    await messaging.sendEachForMulticast({
      tokens: recipients.map((r) => r.token),
      data: {
        type: "message",
        conversationId: convId,
        senderUid: String(msg.senderUid || ""),
        senderName: String(msg.senderName || ""),
        isGroup: conv.type === "group" ? "true" : "false",
        messageType: String(msg.messageType || "text"),
        encrypted: msg.encrypted ? "true" : "false",
        ciphertext,
        title: String(title),
        preview: String(preview),
      },
      android: {
        priority: "high",
        ttl: 24 * 60 * 60 * 1000,
      },
    });
  }
);

exports.onIncomingCallSendPush = onDocumentCreated(
  {
    document: "incomingCalls/{callId}",
    database: DATABASE_ID,
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;
    const call = snap.data();
    if (!call || call.status !== "ringing" || !call.calleeUid) return;

    const recipients = await getRecipientTokens([call.calleeUid], call.callerUid);
    if (recipients.length === 0) return;

    await messaging.sendEachForMulticast({
      tokens: recipients.map((r) => r.token),
      data: {
        type: "call",
        callId: event.params.callId,
        conversationId: String(call.conversationId || ""),
        callerName: String(call.callerName || "LINKO Contact"),
        callType: String(call.callType || "voice"),
      },
      android: {
        priority: "high",
        ttl: 30 * 1000,
      },
    });
  }
);
