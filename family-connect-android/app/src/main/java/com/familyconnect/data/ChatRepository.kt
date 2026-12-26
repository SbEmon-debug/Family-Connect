package com.familyconnect.data

import android.net.Uri
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ChatRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val storage: FirebaseStorage = FirebaseStorage.getInstance()
) {
    private val chatsRef = db.collection("chats")

    fun observeChatsFor(uid: String): Flow<List<Chat>> = callbackFlow {
        val reg = chatsRef
            .whereArrayContains("memberUids", uid)
            .orderBy("lastMessageAtEpochMs", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                trySend(snap?.toObjects(Chat::class.java) ?: emptyList())
            }
        awaitClose { reg.remove() }
    }

    fun observeMessages(chatId: String): Flow<List<ChatMessage>> = callbackFlow {
        val reg = chatsRef.document(chatId).collection("messages")
            .orderBy("sentAtEpochMs", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                trySend(snap?.toObjects(ChatMessage::class.java) ?: emptyList())
            }
        awaitClose { reg.remove() }
    }

    fun sendTextMessage(chatId: String, senderUid: String, senderName: String, text: String) {
        val message = ChatMessage(
            messageId = UUID.randomUUID().toString(),
            senderUid = senderUid,
            senderName = senderName,
            type = MessageType.TEXT,
            text = text,
            sentAtEpochMs = System.currentTimeMillis()
        )
        chatsRef.document(chatId).collection("messages").document(message.messageId).set(message)
        chatsRef.document(chatId).update(
            mapOf(
                "lastMessage" to text,
                "lastMessageAtEpochMs" to message.sentAtEpochMs
            )
        )
    }

    /**
     * Uploads [imageUri] to Firebase Storage under chat_media/{chatId}/{uuid}.jpg
     * then writes an IMAGE-type ChatMessage pointing at the uploaded file's URL.
     */
    suspend fun sendImageMessage(chatId: String, senderUid: String, senderName: String, imageUri: Uri) {
        val path = "chat_media/$chatId/${UUID.randomUUID()}.jpg"
        val ref = storage.reference.child(path)
        ref.putFile(imageUri).await()
        val downloadUrl = ref.downloadUrl.await().toString()

        val message = ChatMessage(
            messageId = UUID.randomUUID().toString(),
            senderUid = senderUid,
            senderName = senderName,
            type = MessageType.IMAGE,
            mediaUrl = downloadUrl,
            sentAtEpochMs = System.currentTimeMillis()
        )
        chatsRef.document(chatId).collection("messages").document(message.messageId).set(message).await()
        chatsRef.document(chatId).update(
            mapOf("lastMessage" to "📷 Photo", "lastMessageAtEpochMs" to message.sentAtEpochMs)
        ).await()
    }

    fun createChat(memberUids: List<String>, title: String, onCreated: (String) -> Unit) {
        val chatId = UUID.randomUUID().toString()
        val chat = Chat(chatId = chatId, memberUids = memberUids, title = title)
        chatsRef.document(chatId).set(chat).addOnSuccessListener { onCreated(chatId) }
    }
}
