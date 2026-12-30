package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * In-process foreground/active-chat tracker used to suppress duplicate alerts
 * for whichever conversation the user is currently reading.
 */
object LinkoNotificationState {
    @Volatile var isAppInForeground: Boolean = false
    @Volatile var activeConversationId: String? = null
    private val lastNotifiedMessageMs = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val notifiedCallIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun markAndCheckMessageNotified(conversationId: String, messageTimeMs: Long): Boolean {
        if (conversationId.isBlank() || messageTimeMs <= 0L) return false
        val prev = lastNotifiedMessageMs[conversationId] ?: -1L
        if (messageTimeMs <= prev) return false
        lastNotifiedMessageMs[conversationId] = messageTimeMs
        return true
    }

    fun seedMessageTime(conversationId: String, messageTimeMs: Long) {
        if (conversationId.isBlank() || messageTimeMs <= 0L) return
        val prev = lastNotifiedMessageMs[conversationId] ?: -1L
        if (messageTimeMs > prev) lastNotifiedMessageMs[conversationId] = messageTimeMs
    }

    fun markAndCheckCallNotified(callId: String): Boolean {
        if (callId.isBlank()) return false
        return notifiedCallIds.add(callId)
    }
}

/**
 * Centralized Android notification channels and builders for LINKO messages,
 * status updates, and incoming call alerts.
 */
object LinkoNotificationHelper {
    const val CHANNEL_MESSAGES = "linko_messages"
    const val CHANNEL_STATUS = "linko_status"
    const val CHANNEL_CALLS = "linko_calls_push"
    const val CHANNEL_BACKGROUND_SYNC = "linko_background_sync"

    const val EXTRA_OPEN_CONVERSATION_ID = "extra_open_conversation_id"
    const val EXTRA_OPEN_TAB = "extra_open_tab"
    const val EXTRA_CALL_ID = "extra_call_id"

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return

        val messages = NotificationChannel(
            CHANNEL_MESSAGES,
            "Messages",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Encrypted direct and group messages."
            enableVibration(true)
            setShowBadge(true)
        }

        val status = NotificationChannel(
            CHANNEL_STATUS,
            "Status Updates",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "New stories and status updates from your contacts."
            setShowBadge(false)
        }

        val calls = NotificationChannel(
            CHANNEL_CALLS,
            "Call Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Incoming voice and video call push alerts."
            enableVibration(true)
            setShowBadge(true)
        }

        val sync = NotificationChannel(
            CHANNEL_BACKGROUND_SYNC,
            "Background Alerts Service",
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = "Keeps encrypted message and call alerts live in the background."
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }

        nm.createNotificationChannel(messages)
        nm.createNotificationChannel(status)
        nm.createNotificationChannel(calls)
        nm.createNotificationChannel(sync)
    }

    fun showMessageNotification(
        context: Context,
        conversationId: String,
        title: String,
        preview: String,
        hidePreview: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_CONVERSATION_ID, conversationId)
        }
        val reqCode = (conversationId.hashCode() and 0x7FFFFFFF)
        val pending = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val safeTitle = if (hidePreview) "LINKO" else title.ifBlank { "LINKO" }
        val safeBody = if (hidePreview) {
            "New encrypted message"
        } else {
            preview.ifBlank { "New encrypted message" }.take(160)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(ContextCompat.getColor(context, R.color.linko_accent_red))
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(safeBody))
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(
                if (hidePreview) NotificationCompat.VISIBILITY_PRIVATE
                else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(reqCode, notification)
        } catch (_: SecurityException) {
        }
    }

    fun showStatusNotification(
        context: Context,
        statusId: String,
        authorName: String,
        text: String,
        hidePreview: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TAB, 1)
        }
        val reqCode = (("status_$statusId").hashCode() and 0x7FFFFFFF)
        val pending = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (hidePreview) "LINKO Status" else "${authorName.ifBlank { "Contact" }} posted a status"
        val body = if (hidePreview) "Open LINKO to view" else text.ifBlank { "New status update" }.take(120)

        val notification = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(ContextCompat.getColor(context, R.color.linko_accent_red))
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pending)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(reqCode, notification)
        } catch (_: SecurityException) {
        }
    }

    fun showIncomingCallPushNotification(
        context: Context,
        callId: String,
        conversationId: String,
        callerName: String,
        isVideo: Boolean,
        hidePreview: Boolean
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannels(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALL_ID, callId)
            if (conversationId.isNotBlank()) {
                putExtra(EXTRA_OPEN_CONVERSATION_ID, conversationId)
            }
        }
        val reqCode = (("call_$callId").hashCode() and 0x7FFFFFFF)
        val pending = PendingIntent.getActivity(
            context,
            reqCode,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isVideo) "Incoming video call" else "Incoming voice call"
        val body = if (hidePreview) "Tap to answer in LINKO" else "${callerName.ifBlank { "LINKO Contact" }} · Encrypted"

        val notification = NotificationCompat.Builder(context, CHANNEL_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(ContextCompat.getColor(context, R.color.linko_accent_red))
            .setContentTitle(title)
            .setContentText(body)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setAutoCancel(true)
            .setFullScreenIntent(pending, true)
            .setContentIntent(pending)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(reqCode, notification)
        } catch (_: SecurityException) {
        }
    }

    fun cancelConversationNotification(context: Context, conversationId: String) {
        if (conversationId.isBlank()) return
        try {
            val reqCode = (conversationId.hashCode() and 0x7FFFFFFF)
            NotificationManagerCompat.from(context).cancel(reqCode)
        } catch (_: Exception) {
        }
    }
}
