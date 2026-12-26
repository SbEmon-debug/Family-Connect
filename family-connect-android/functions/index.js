/**
 * Cloud Functions for Family Connect.
 *
 * Deploy with:
 *   cd functions && npm install
 *   firebase deploy --only functions
 *
 * Requires the Firestore + FCM APIs enabled on your Firebase project, and that
 * the Android app has already written each user's FCM token to
 * users/{uid}.fcmToken (MainActivity does this on sign-in).
 */
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentCreated } = require("firebase-functions/v2/firestore");

initializeApp();
const db = getFirestore();
const messaging = getMessaging();

async function tokenFor(uid) {
  const snap = await db.collection("users").doc(uid).get();
  return snap.exists ? snap.data().fcmToken : null;
}

/** Push "New message" to every other member of the chat when a message is sent. */
exports.onNewMessage = onDocumentCreated(
  "chats/{chatId}/messages/{messageId}",
  async (event) => {
    const message = event.data.data();
    const chatId = event.params.chatId;

    const chatSnap = await db.collection("chats").doc(chatId).get();
    if (!chatSnap.exists) return;
    const chat = chatSnap.data();

    const recipients = (chat.memberUids || []).filter((uid) => uid !== message.senderUid);
    const tokens = (await Promise.all(recipients.map(tokenFor))).filter(Boolean);
    if (tokens.length === 0) return;

    await messaging.sendEachForMulticast({
      tokens,
      notification: {
        title: message.senderName || "New message",
        body: message.type === "IMAGE" ? "📷 Sent a photo" : (message.text || ""),
      },
      data: { type: "new_message", chatId },
    });
  }
);

/** Push a high-priority "Incoming call" notification to the callee when a call starts ringing. */
exports.onNewCall = onDocumentCreated("calls/{callId}", async (event) => {
  const call = event.data.data();
  if (call.status !== "ringing") return;

  const token = await tokenFor(call.calleeUid);
  if (!token) return;

  await messaging.send({
    token,
    notification: {
      title: `Incoming ${call.type === "VIDEO" ? "video" : "audio"} call`,
      body: call.callerName || "Family Connect",
    },
    android: { priority: "high" },
    data: { type: "incoming_call", callId: event.params.callId, chatId: call.chatId || "" },
  });
});
