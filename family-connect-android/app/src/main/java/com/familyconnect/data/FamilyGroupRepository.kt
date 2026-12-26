package com.familyconnect.data

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID
import kotlin.random.Random

class FamilyGroupRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val usersRef = db.collection("users")
    private val groupsRef = db.collection("familyGroups")
    private val chatsRef = db.collection("chats")

    fun saveMyProfile(uid: String, displayName: String) {
        usersRef.document(uid).set(mapOf("uid" to uid, "displayName" to displayName), com.google.firebase.firestore.SetOptions.merge())
    }

    fun saveMyFcmToken(uid: String, token: String) {
        usersRef.document(uid).set(mapOf("fcmToken" to token), com.google.firebase.firestore.SetOptions.merge())
    }

    /** Creates a brand-new family circle containing just the creator, with a shareable invite code. */
    suspend fun createGroup(creatorUid: String, groupName: String): FamilyGroup {
        val groupId = UUID.randomUUID().toString()
        val groupChatId = UUID.randomUUID().toString()
        val code = (1..6).map { Random.nextInt(0, 10) }.joinToString("")

        chatsRef.document(groupChatId).set(
            Chat(chatId = groupChatId, memberUids = listOf(creatorUid), title = groupName)
        ).await()

        val group = FamilyGroup(
            groupId = groupId, groupName = groupName, inviteCode = code,
            memberUids = listOf(creatorUid), groupChatId = groupChatId
        )
        groupsRef.document(groupId).set(group).await()
        return group
    }

    /**
     * Joins an existing family circle by invite code: adds the new member to the
     * group + the shared group chat, and creates a 1:1 chat with every existing member.
     */
    suspend fun joinGroupByInviteCode(code: String, newUid: String, newDisplayName: String): FamilyGroup? {
        val snap = groupsRef.whereEqualTo("inviteCode", code).limit(1).get().await()
        val doc = snap.documents.firstOrNull() ?: return null
        val group = doc.toObject(FamilyGroup::class.java) ?: return null
        if (newUid in group.memberUids) return group

        val updatedMembers = group.memberUids + newUid
        groupsRef.document(group.groupId).update("memberUids", updatedMembers).await()
        chatsRef.document(group.groupChatId).update("memberUids", updatedMembers).await()

        // 1:1 chat with each existing member
        group.memberUids.forEach { existingUid ->
            val otherProfile = usersRef.document(existingUid).get().await()
                .toObject(UserProfile::class.java)
            val chatId = UUID.randomUUID().toString()
            chatsRef.document(chatId).set(
                Chat(
                    chatId = chatId,
                    memberUids = listOf(existingUid, newUid),
                    title = otherProfile?.displayName ?: newDisplayName
                )
            )
        }
        return group.copy(memberUids = updatedMembers)
    }

    fun observeMyGroup(uid: String): Flow<FamilyGroup?> = callbackFlow {
        val reg = groupsRef.whereArrayContains("memberUids", uid).limit(1)
            .addSnapshotListener { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                trySend(snap?.documents?.firstOrNull()?.toObject(FamilyGroup::class.java))
            }
        awaitClose { reg.remove() }
    }
}
