package com.familyconnect.data

/** One 1:1 or group conversation. */
data class Chat(
    val chatId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val lastMessage: String = "",
    val lastMessageAtEpochMs: Long = 0L
)

enum class MessageType { TEXT, IMAGE, SYSTEM }

data class ChatMessage(
    val messageId: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val type: MessageType = MessageType.TEXT,
    val text: String = "",
    val mediaUrl: String? = null,
    val sentAtEpochMs: Long = 0L,
    val readBy: List<String> = emptyList()
)

enum class CallType { AUDIO, VIDEO }

/** A single call invitation / session, signaled via Firestore. */
data class CallSession(
    val callId: String = "",
    val chatId: String = "",
    val callerUid: String = "",
    val callerName: String = "",
    val calleeUid: String = "",
    val type: CallType = CallType.AUDIO,
    val status: String = "ringing", // ringing | accepted | declined | ended
    val isScreenShare: Boolean = false,
    val createdAtEpochMs: Long = 0L
)

/** A user's public profile — just enough to show them in chats/contact lists. */
data class UserProfile(
    val uid: String = "",
    val displayName: String = "",
    val fcmToken: String = ""
)

/**
 * A family circle. `inviteCode` is a short code an existing member shares with
 * a new member; joining with it adds them to `memberUids` and auto-creates a
 * 1:1 chat with every existing member, plus the shared group chat.
 */
data class FamilyGroup(
    val groupId: String = "",
    val groupName: String = "",
    val inviteCode: String = "",
    val memberUids: List<String> = emptyList(),
    val groupChatId: String = ""
)

/** WebRTC signaling payloads, stored as Firestore subcollection documents under a call. */
data class SignalMessage(
    val fromUid: String = "",
    val kind: String = "", // "offer" | "answer" | "ice"
    val sdp: String? = null,
    val sdpMid: String? = null,
    val sdpMLineIndex: Int? = null,
    val candidate: String? = null,
    val timestampEpochMs: Long = 0L
)
