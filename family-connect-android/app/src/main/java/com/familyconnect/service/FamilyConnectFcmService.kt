package com.familyconnect.service

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Receives push notifications for new messages / incoming calls when the app
 * is backgrounded. The actual call-ringing UI is driven by Firestore's
 * "calls" collection (SignalingRepository.observeIncomingCalls); this service
 * just makes sure a heads-up notification appears even if the app is killed.
 *
 * To fully wire this up: send FCM pushes from a small Cloud Function that
 * triggers on new documents in calls/{callId} and chats/{chatId}/messages/{id}.
 */
class FamilyConnectFcmService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        // TODO: build a NotificationCompat notification here for
        // message.data["type"] == "incoming_call" / "new_message"
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        // TODO: save `token` under users/{uid}/fcmToken in Firestore so your
        // Cloud Function knows where to send pushes for this user.
    }
}
