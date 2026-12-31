package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.calls.LinkoCallService
import com.example.data.Conversation
import com.example.data.IncomingCall
import com.example.data.LinkoChatRepository
import com.example.data.LinkoPreferences
import com.example.data.LinkoRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 100% free, zero-server background alert listener powered directly by Firestore
 * real-time snapshots (no Firebase Blaze plan or Cloud Functions required).
 * Uses Android's official remoteMessaging foreground service type, self-heals
 * after transient network errors, and launches full-screen ringing via
 * [LinkoCallService] whenever an incoming voice/video call arrives.
 */
class LinkoBackgroundSyncService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var convListener: ListenerRegistration? = null
    private var callListener: ListenerRegistration? = null
    private var profileListener: ListenerRegistration? = null
    private var reconnectJob: Job? = null
    private var activeUid: String? = null
    private var initialConvDone = false
    private var initialCallDone = false
    @Volatile private var blockedUids: Set<String> = emptySet()
    @Volatile private var explicitlyStopped = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            explicitlyStopped = true
            isRunning = false
            reconnectJob?.cancel()
            stopListeners()
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Exception) {
            }
            stopSelf()
            return START_NOT_STICKY
        }

        explicitlyStopped = false
        val uid = Firebase.auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }

        LinkoNotificationHelper.ensureChannels(this)
        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this,
            9001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val ongoing = NotificationCompat.Builder(this, LinkoNotificationHelper.CHANNEL_BACKGROUND_SYNC)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(ContextCompat.getColor(this, R.color.linko_accent_red))
            .setContentTitle("LINKO")
            .setContentText("Listening for encrypted messages & calls")
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(pending)
            .build()

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
        } else 0

        try {
            ServiceCompat.startForeground(this, NOTIF_ID, ongoing, fgsType)
            isRunning = true
        } catch (_: Exception) {
            isRunning = false
            stopSelf()
            return START_NOT_STICKY
        }

        if (activeUid != uid || convListener == null || callListener == null) {
            startListeners(uid)
        }
        return START_STICKY
    }

    private fun scheduleReconnect(uid: String) {
        if (explicitlyStopped) return
        if (reconnectJob?.isActive == true) return
        reconnectJob = scope.launch {
            delay(RECONNECT_DELAY_MS)
            if (!explicitlyStopped && Firebase.auth.currentUser?.uid == uid) {
                startListeners(uid)
            }
        }
    }

    private fun startListeners(uid: String) {
        stopListeners()
        activeUid = uid
        initialConvDone = false
        initialCallDone = false

        val ctx = applicationContext
        val db = FirebaseFirestore.getInstance(ctx.getString(R.string.firestore_database_id))
        val coreRepo = LinkoRepository(ctx)
        val chatRepo = LinkoChatRepository(coreRepo)
        val prefs = LinkoPreferences(ctx)

        profileListener = db.collection("users").document(uid)
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    scheduleReconnect(uid)
                    return@addSnapshotListener
                }
                @Suppress("UNCHECKED_CAST")
                val list = snap?.get("blockedUids") as? List<String>
                blockedUids = list?.toSet() ?: emptySet()
            }

        convListener = db.collection("conversations")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) {
                    scheduleReconnect(uid)
                    return@addSnapshotListener
                }
                val convs = snap.toObjects(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val first = !initialConvDone
                initialConvDone = true

                if (first) {
                    convs.forEach { c ->
                        val ms = c.lastMessageAt?.toDate()?.time ?: 0L
                        LinkoNotificationState.seedMessageTime(c.id, ms)
                    }
                    return@addSnapshotListener
                }

                scope.launch {
                    val pushOn = runCatching { prefs.pushNotificationsEnabled.first() }.getOrDefault(true)
                    if (!pushOn) return@launch
                    val hidePreviews = runCatching { prefs.hideNotificationPreviews.first() }.getOrDefault(false)

                    for (conv in convs) {
                        if (conv.lastSenderUid.isBlank() || conv.lastSenderUid == uid) continue
                        if (uid in conv.mutedByUids || conv.lastSenderUid in blockedUids) continue
                        if (LinkoNotificationState.isAppInForeground &&
                            LinkoNotificationState.activeConversationId == conv.id
                        ) continue

                        val lastMs = conv.lastMessageAt?.toDate()?.time ?: continue
                        if (!LinkoNotificationState.markAndCheckMessageNotified(conv.id, lastMs)) continue

                        val title = conv.displayTitle(uid)
                        val preview = if (hidePreviews) {
                            "New message"
                        } else {
                            chatRepo.fetchLatestIncomingPreview(conv, uid) ?: conv.lastPreview
                        }
                        LinkoNotificationHelper.showMessageNotification(
                            context = ctx,
                            conversationId = conv.id,
                            title = title,
                            preview = preview,
                            hidePreview = hidePreviews
                        )
                    }
                }
            }

        callListener = db.collection("incomingCalls")
            .whereArrayContains("memberUids", uid)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) {
                    scheduleReconnect(uid)
                    return@addSnapshotListener
                }
                val calls = snap.toObjects(IncomingCall::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                val nowMs = System.currentTimeMillis()
                val first = !initialCallDone
                initialCallDone = true

                // Always stop ringing immediately if a call transitions out of ringing.
                calls.filter { it.status in TERMINAL_CALL_STATUSES }.forEach { call ->
                    if (call.id.isNotBlank()) {
                        LinkoCallService.stopIfMatching(ctx, call.id)
                    }
                }

                if (first) {
                    // Seed stale/non-ringing calls, EXCEPT fresh incoming calls (<60s old)
                    // so a service restart never drops a call that is actively ringing right now.
                    val freshRinging = calls.filter { call ->
                        call.id.isNotBlank() &&
                            call.calleeUid == uid &&
                            call.status == "ringing" &&
                            call.callerUid !in blockedUids &&
                            isFreshCall(call, nowMs)
                    }
                    val freshIds = freshRinging.map { it.id }.toSet()
                    calls.forEach { call ->
                        if (call.id.isNotBlank() && call.id !in freshIds) {
                            LinkoNotificationState.markAndCheckCallNotified(call.id)
                        }
                    }
                    if (freshRinging.isNotEmpty() && !LinkoNotificationState.isAppInForeground) {
                        scope.launch {
                            val pushOn = runCatching { prefs.pushNotificationsEnabled.first() }.getOrDefault(true)
                            if (!pushOn) return@launch
                            freshRinging.forEach { call ->
                                if (LinkoNotificationState.markAndCheckCallNotified(call.id)) {
                                    LinkoCallService.showIncoming(
                                        context = ctx,
                                        callId = call.id,
                                        callerName = call.callerName,
                                        isVideo = call.callType == "video",
                                        conversationId = call.conversationId,
                                        callerUid = call.callerUid
                                    )
                                }
                            }
                        }
                    }
                    return@addSnapshotListener
                }

                scope.launch {
                    val pushOn = runCatching { prefs.pushNotificationsEnabled.first() }.getOrDefault(true)
                    if (!pushOn) return@launch

                    calls.filter { call ->
                        call.id.isNotBlank() &&
                            call.calleeUid == uid &&
                            call.status == "ringing" &&
                            call.callerUid !in blockedUids &&
                            isFreshCall(call, nowMs) &&
                            !LinkoNotificationState.isAppInForeground
                    }.forEach { call ->
                        if (LinkoNotificationState.markAndCheckCallNotified(call.id)) {
                            LinkoCallService.showIncoming(
                                context = ctx,
                                callId = call.id,
                                callerName = call.callerName,
                                isVideo = call.callType == "video",
                                conversationId = call.conversationId,
                                callerUid = call.callerUid
                            )
                        }
                    }
                }
            }
    }

    private fun isFreshCall(call: IncomingCall, nowMs: Long): Boolean {
        val createdMs = call.createdAt?.toDate()?.time ?: return true
        return (nowMs - createdMs) in -10_000L..FRESH_CALL_WINDOW_MS
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!explicitlyStopped && Firebase.auth.currentUser != null) {
            scheduleRestartIfAllowed(applicationContext)
        }
    }

    private fun stopListeners() {
        convListener?.remove()
        convListener = null
        callListener?.remove()
        callListener = null
        profileListener?.remove()
        profileListener = null
        activeUid = null
    }

    override fun onDestroy() {
        isRunning = false
        reconnectJob?.cancel()
        stopListeners()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.action.START_BG_SYNC"
        const val ACTION_STOP = "com.example.action.STOP_BG_SYNC"
        private const val NOTIF_ID = 4301
        private const val RECONNECT_DELAY_MS = 5_000L
        private const val FRESH_CALL_WINDOW_MS = 60_000L
        private val TERMINAL_CALL_STATUSES = setOf("accepted", "declined", "missed", "ended")

        @Volatile
        var isRunning: Boolean = false
            private set

        fun start(context: Context) {
            if (Firebase.auth.currentUser == null) return
            if (!LinkoNotificationHelper.hasNotificationPermission(context)) return
            val intent = Intent(context, LinkoBackgroundSyncService::class.java).apply {
                action = ACTION_START
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            isRunning = false
            try {
                context.startService(
                    Intent(context, LinkoBackgroundSyncService::class.java).apply {
                        action = ACTION_STOP
                    }
                )
            } catch (_: Exception) {
            }
        }

        fun scheduleRestartIfAllowed(context: Context) {
            val pm = context.getSystemService(PowerManager::class.java)
            val unrestricted = Build.VERSION.SDK_INT < Build.VERSION_CODES.M ||
                pm?.isIgnoringBatteryOptimizations(context.packageName) == true
            if (!unrestricted) return
            try {
                val alarm = context.getSystemService(AlarmManager::class.java) ?: return
                val restartIntent = Intent(context, LinkoBackgroundSyncService::class.java).apply {
                    action = ACTION_START
                }
                val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(
                        context,
                        9002,
                        restartIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                } else {
                    PendingIntent.getService(
                        context,
                        9002,
                        restartIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
                alarm.setAndAllowWhileIdle(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + 2_000L,
                    pi
                )
            } catch (_: Exception) {
            }
        }
    }
}
