package com.example.notifications

import android.content.Context
import android.util.Log
import com.example.R
import com.example.calls.LinkoCallService
import com.example.crypto.EcPublicJwk
import com.example.crypto.LinkoCrypto
import com.example.data.LinkoPreferences
import com.example.data.PublicKeyDoc
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Handles Firebase Cloud Messaging token rotation and background push delivery
 * (messages, status updates, and incoming voice/video calls) even when the app
 * is backgrounded or force-closed (once FCM Cloud Functions are deployed).
 */
class LinkoMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        if (token.isBlank() || token.length > 300) return
        val ctx = applicationContext
        serviceScope.launch {
            try {
                LinkoPreferences(ctx).setFcmToken(token)
                persistTokenToFirestore(ctx, token)
            } catch (e: Exception) {
                Log.w(TAG, "Failed saving refreshed FCM token: ${e.message}")
            }
        }
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        val ctx = applicationContext
        val data = remoteMessage.data

        serviceScope.launch {
            val prefs = LinkoPreferences(ctx)
            val pushEnabled = runCatching { prefs.pushNotificationsEnabled.first() }.getOrDefault(true)
            if (!pushEnabled) return@launch

            val hidePreviews = runCatching { prefs.hideNotificationPreviews.first() }.getOrDefault(false)
            val maskContent = hidePreviews

            when (data["type"]) {
                "call" -> {
                    val callId = data["callId"].orEmpty()
                    val convId = data["conversationId"].orEmpty()
                    val callerName = data["callerName"].orEmpty().ifBlank { "LINKO Contact" }
                    val isVideo = data["callType"] == "video"
                    if (LinkoNotificationState.isAppInForeground) {
                        LinkoCallService.showIncoming(ctx, callId, callerName, isVideo)
                    } else {
                        LinkoNotificationHelper.showIncomingCallPushNotification(
                            context = ctx,
                            callId = callId,
                            conversationId = convId,
                            callerName = callerName,
                            isVideo = isVideo,
                            hidePreview = maskContent
                        )
                    }
                }
                "status" -> {
                    val statusId = data["statusId"].orEmpty()
                    val authorName = data["authorName"].orEmpty().ifBlank { "Contact" }
                    val preview = data["preview"].orEmpty().ifBlank { "Posted a status update" }
                    LinkoNotificationHelper.showStatusNotification(
                        context = ctx,
                        statusId = statusId,
                        authorName = authorName,
                        text = preview,
                        hidePreview = maskContent
                    )
                }
                "message" -> {
                    val convId = data["conversationId"].orEmpty()
                    if (LinkoNotificationState.isAppInForeground &&
                        convId.isNotBlank() &&
                        LinkoNotificationState.activeConversationId == convId
                    ) {
                        return@launch
                    }
                    val title = data["title"].orEmpty().ifBlank {
                        data["senderName"].orEmpty().ifBlank { "LINKO" }
                    }
                    val rawPreview = data["preview"].orEmpty()
                    val preview = if (!maskContent) {
                        resolveMessagePreview(ctx, data, rawPreview)
                    } else {
                        "New message"
                    }
                    LinkoNotificationHelper.showMessageNotification(
                        context = ctx,
                        conversationId = convId,
                        title = title,
                        preview = preview,
                        hidePreview = maskContent
                    )
                }
                else -> {
                    val notif = remoteMessage.notification
                    if (notif != null) {
                        LinkoNotificationHelper.showMessageNotification(
                            context = ctx,
                            conversationId = data["conversationId"].orEmpty().ifBlank { "general" },
                            title = notif.title ?: "LINKO",
                            preview = notif.body ?: "New notification",
                            hidePreview = maskContent
                        )
                    }
                }
            }
        }
    }

    private suspend fun resolveMessagePreview(
        context: Context,
        data: Map<String, String>,
        fallback: String
    ): String {
        val encrypted = data["encrypted"] == "true"
        val ciphertext = data["ciphertext"].orEmpty()
        val senderUid = data["senderUid"].orEmpty()
        val senderName = data["senderName"].orEmpty()
        val isGroup = data["isGroup"] == "true"

        val plain = if (encrypted && senderUid.isNotBlank() && LinkoCrypto.isEncryptedEnvelope(ciphertext)) {
            runCatching {
                val (myPriv, _) = LinkoCrypto.generateOrLoadIdentityKeyPair(context)
                val dbId = context.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val snap = db.collection("publicKeys").document(senderUid).get().await()
                val doc = snap.toObject(PublicKeyDoc::class.java)
                if (doc != null && doc.x.isNotBlank() && doc.y.isNotBlank()) {
                    val sharedKey = LinkoCrypto.deriveSharedAesKey(
                        myPriv,
                        EcPublicJwk(doc.kty, doc.crv, doc.x, doc.y, doc.algorithm)
                    )
                    LinkoCrypto.decryptMessage(ciphertext, sharedKey)
                } else null
            }.getOrNull()
        } else if (!encrypted && ciphertext.isNotBlank()) {
            ciphertext
        } else null

        val body = (plain ?: fallback.ifBlank { "New message" }).trim().take(160)
        return if (isGroup && senderName.isNotBlank() && !body.startsWith("$senderName:")) {
            "$senderName: $body"
        } else body
    }

    companion object {
        private const val TAG = "LinkoMessagingService"

        suspend fun persistTokenToFirestore(context: Context, token: String): Boolean {
            if (token.isBlank() || token.length > 300) return false
            val uid = Firebase.auth.currentUser?.uid ?: return false
            return try {
                val dbId = context.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                db.collection("users").document(uid)
                    .update(
                        mapOf(
                            "fcmToken" to token,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    .await()
                true
            } catch (e: Exception) {
                Log.w(TAG, "FCM token Firestore sync skipped: ${e.message}")
                false
            }
        }

        /**
         * Attempts to fetch the current FCM registration token and save it locally +
         * in Firestore (/users/{uid}.fcmToken). Returns a pair of (tokenOrNull, statusMessage).
         */
        suspend fun syncFcmToken(context: Context): Pair<String?, String> {
            return try {
                val token = FirebaseMessaging.getInstance().token.await()
                if (token.isNullOrBlank()) {
                    null to "Push token unavailable"
                } else {
                    LinkoPreferences(context).setFcmToken(token)
                    val saved = persistTokenToFirestore(context, token)
                    if (saved) token to "Push token active"
                    else token to "Token saved locally (sign in to sync)"
                }
            } catch (e: Exception) {
                Log.w(TAG, "FCM registration unavailable: ${e.message}")
                null to "Background alerts active · enable FCM in Firebase Console"
            }
        }
    }
}
