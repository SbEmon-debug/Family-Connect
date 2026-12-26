package com.familyconnect.call

import com.familyconnect.data.CallSession
import com.familyconnect.data.SignalMessage
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Exchanges WebRTC offer/answer/ICE candidates between two devices via a
 * Firestore document tree: calls/{callId} + calls/{callId}/signals/{auto-id}
 */
class SignalingRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    private val callsRef = db.collection("calls")

    fun createCall(session: CallSession, onCreated: (String) -> Unit) {
        val ref = callsRef.document(session.callId)
        ref.set(session).addOnSuccessListener { onCreated(session.callId) }
    }

    fun observeCall(callId: String): Flow<CallSession?> = callbackFlow {
        val reg = callsRef.document(callId).addSnapshotListener { snap, err ->
            if (err != null) { close(err); return@addSnapshotListener }
            trySend(snap?.toObject(CallSession::class.java))
        }
        awaitClose { reg.remove() }
    }

    fun updateStatus(callId: String, status: String) {
        callsRef.document(callId).update("status", status)
    }

    fun sendSignal(callId: String, message: SignalMessage) {
        callsRef.document(callId).collection("signals").add(message)
    }

    fun observeSignals(callId: String): Flow<SignalMessage> = callbackFlow {
        val reg = callsRef.document(callId).collection("signals")
            .orderBy("timestampEpochMs", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                snap?.documentChanges?.forEach { change ->
                    if (change.type == com.google.firebase.firestore.DocumentChange.Type.ADDED) {
                        change.document.toObject(SignalMessage::class.java).let { trySend(it) }
                    }
                }
            }
        awaitClose { reg.remove() }
    }

    /** Incoming calls for this user: simple polling target for a "ringing" listener screen. */
    fun observeIncomingCalls(myUid: String): Flow<List<CallSession>> = callbackFlow {
        val reg = callsRef
            .whereEqualTo("calleeUid", myUid)
            .whereEqualTo("status", "ringing")
            .addSnapshotListener { snap, err ->
                if (err != null) { close(err); return@addSnapshotListener }
                trySend(snap?.toObjects(CallSession::class.java) ?: emptyList())
            }
        awaitClose { reg.remove() }
    }
}
