package com.example.calls

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.LinkoPreferences
import com.example.notifications.LinkoNotificationHelper
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground Service powering LINKO incoming/active voice & video calls,
 * looping ringtone/vibration alerts, wake lock, full-screen CallStyle banner
 * with Accept/Decline actions, and automatic cancellation when caller hangs up.
 */
class LinkoCallService : Service() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val tonePlayer = LinkoTonePlayer()
    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var screenWakeLock: PowerManager.WakeLock? = null
    private var callStatusListener: ListenerRegistration? = null
    private var timeoutRunnable: Runnable? = null
    private var activeCallId: String? = null
    private var ringingGeneration: Int = 0
    private var ringStartedAtMs: Long = 0L
    private var volumeReceiverRegistered = false
    private val volumeButtonReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == "android.media.VOLUME_CHANGED_ACTION") {
                if (System.currentTimeMillis() - ringStartedAtMs > 450L && currentRingingCallId != null) {
                    stopRinging()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels(this)
        when (intent?.action) {
            ACTION_INCOMING_CALL, ACTION_TEST_INCOMING -> {
                val isTest = intent.action == ACTION_TEST_INCOMING
                val callId = if (isTest) TEST_CALL_ID else intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                val convId = intent.getStringExtra(EXTRA_CONV_ID).orEmpty()
                val callerUid = intent.getStringExtra(EXTRA_CALLER_UID).orEmpty()
                val callerName = intent.getStringExtra(EXTRA_CALL_NAME).orEmpty().ifBlank {
                    if (isTest) "Test Caller" else "LINKO Contact"
                }
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                val timeoutMs = if (isTest) TEST_RING_TIMEOUT_MS else RING_TIMEOUT_MS

                if (callId.isNotBlank() && currentRingingCallId == callId) {
                    return START_NOT_STICKY
                }

                // Clear any fallback static push notification so we never double-notify.
                if (!isTest && callId.isNotBlank()) {
                    LinkoNotificationHelper.cancelIncomingCallPushNotification(this, callId)
                }

                activeCallId = callId
                currentRingingCallId = callId.ifBlank { null }

                val notif = buildIncomingNotification(callId, convId, callerName, isVideo, timeoutMs)
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                } else 0

                val startedForeground = try {
                    ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
                    true
                } catch (_: Exception) {
                    false
                }

                if (!startedForeground) {
                    if (!isTest) {
                        LinkoNotificationHelper.showIncomingCallPushNotification(
                            context = this,
                            callId = callId,
                            conversationId = convId,
                            callerName = callerName,
                            isVideo = isVideo,
                            hidePreview = false
                        )
                    }
                    stopSelf()
                    return START_NOT_STICKY
                }

                acquireWakeLocks(timeoutMs + 5_000L)
                startRinging(callerUid)
                scheduleAutoTimeout(timeoutMs)

                if (!isTest && callId.isNotBlank()) {
                    observeRemoteCallStatus(callId)
                } else {
                    clearCallStatusListener()
                }
            }

            ACTION_SILENCE_RING -> {
                stopRinging()
            }

            ACTION_DECLINE_CALL -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty().ifBlank { activeCallId.orEmpty() }
                stopRingingAndListeners()
                if (callId.isNotBlank()) {
                    LinkoNotificationHelper.cancelIncomingCallPushNotification(this, callId)
                    if (callId != TEST_CALL_ID) {
                        try {
                            val dbId = getString(R.string.firestore_database_id)
                            FirebaseFirestore.getInstance(dbId)
                                .collection("incomingCalls")
                                .document(callId)
                                .update(mapOf("status" to "declined"))
                        } catch (_: Exception) {
                        }
                    }
                }
                dismissForegroundAndStop()
            }

            ACTION_ACTIVE_CALL -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                if (callId.isNotBlank()) {
                    LinkoNotificationHelper.cancelIncomingCallPushNotification(this, callId)
                }
                stopRingingAndListeners()
                val peerName = intent.getStringExtra(EXTRA_CALL_NAME).orEmpty().ifBlank { "LINKO Contact" }
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                val notif = buildOngoingNotification(peerName, isVideo)
                val hasMic = ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                val hasCam = ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    var t = 0
                    if (hasMic) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    if (isVideo && hasCam) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    if (t == 0) ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL else t
                } else 0
                try {
                    ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
                } catch (_: Exception) {
                    stopSelf()
                }
            }

            ACTION_STOP -> {
                val matchCallId = intent.getStringExtra(EXTRA_CALL_ID)
                if (!matchCallId.isNullOrBlank() && activeCallId != null && activeCallId != matchCallId) {
                    return START_NOT_STICKY
                }
                stopRingingAndListeners()
                dismissForegroundAndStop()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (activeInstance === this) activeInstance = null
        stopRingingAndListeners()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun observeRemoteCallStatus(callId: String) {
        clearCallStatusListener()
        try {
            val dbId = getString(R.string.firestore_database_id)
            callStatusListener = FirebaseFirestore.getInstance(dbId)
                .collection("incomingCalls")
                .document(callId)
                .addSnapshotListener { snap, err ->
                    if (err != null) return@addSnapshotListener
                    if (snap == null || !snap.exists()) {
                        stopRingingAndListeners()
                        dismissForegroundAndStop()
                        return@addSnapshotListener
                    }
                    val status = snap.getString("status").orEmpty()
                    if (status in TERMINAL_STATUSES) {
                        LinkoNotificationHelper.cancelIncomingCallPushNotification(this, callId)
                        stopRingingAndListeners()
                        dismissForegroundAndStop()
                    }
                }
        } catch (_: Exception) {
        }
    }

    private fun clearCallStatusListener() {
        callStatusListener?.remove()
        callStatusListener = null
    }

    private fun scheduleAutoTimeout(timeoutMs: Long) {
        cancelAutoTimeout()
        val runnable = Runnable {
            val callId = activeCallId
            if (!callId.isNullOrBlank() && callId != TEST_CALL_ID) {
                LinkoNotificationHelper.cancelIncomingCallPushNotification(this, callId)
            }
            stopRingingAndListeners()
            dismissForegroundAndStop()
        }
        timeoutRunnable = runnable
        mainHandler.postDelayed(runnable, timeoutMs)
    }

    private fun cancelAutoTimeout() {
        timeoutRunnable?.let { mainHandler.removeCallbacks(it) }
        timeoutRunnable = null
    }

    private fun acquireWakeLocks(timeoutMs: Long) {
        releaseWakeLocks()
        val pm = getSystemService(PowerManager::class.java) ?: return
        try {
            cpuWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LINKO:IncomingCallCpu").apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
        } catch (_: Exception) {
        }
        try {
            if (!pm.isInteractive) {
                @Suppress("DEPRECATION")
                screenWakeLock = pm.newWakeLock(
                    PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                    "LINKO:IncomingCallScreen"
                ).apply {
                    setReferenceCounted(false)
                    acquire(10_000L)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun releaseWakeLocks() {
        try {
            if (cpuWakeLock?.isHeld == true) cpuWakeLock?.release()
        } catch (_: Exception) {
        }
        cpuWakeLock = null
        try {
            if (screenWakeLock?.isHeld == true) screenWakeLock?.release()
        } catch (_: Exception) {
        }
        screenWakeLock = null
    }

    private fun startRinging(callerUid: String = "") {
        stopRinging()
        ringStartedAtMs = System.currentTimeMillis()
        registerVolumeReceiver()
        val gen = ++ringingGeneration
        val ctx = applicationContext
        serviceScope.launch {
            val prefs = LinkoPreferences(ctx)
            val contactMap = runCatching { prefs.contactRingtones.first() }.getOrDefault(emptyMap())
            val globalId = runCatching { prefs.selectedRingtoneId.first() }.getOrDefault(LinkoToneCatalog.RINGTONE_DEVICE_DEFAULT)
            val customUri = runCatching { prefs.customRingtoneUri.first() }.getOrDefault("")
            val fadeIn = runCatching { prefs.fadeInRingtone.first() }.getOrDefault(false)
            val vibId = runCatching { prefs.vibrationPresetId.first() }.getOrDefault("standard")
            val effectiveRingtoneId = callerUid.takeIf { it.isNotBlank() }?.let { contactMap[it] }
                ?.takeIf { it.isNotBlank() } ?: globalId

            if (gen != ringingGeneration) return@launch

            if (effectiveRingtoneId != LinkoToneCatalog.RINGTONE_DEVICE_DEFAULT &&
                effectiveRingtoneId != LinkoToneCatalog.RINGTONE_CUSTOM &&
                effectiveRingtoneId != LinkoToneCatalog.RINGTONE_SILENT
            ) {
                runCatching {
                    LinkoToneSynthesizer.ensureToneFile(ctx, effectiveRingtoneId, isCallerTune = false)
                }
            }

            if (gen != ringingGeneration) return@launch

            mainHandler.post {
                if (gen != ringingGeneration) return@post
                tonePlayer.playRingtone(
                    context = ctx,
                    ringtoneId = effectiveRingtoneId,
                    customUriString = customUri,
                    fadeIn = fadeIn,
                    looping = true,
                    usage = AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                )
                startVibration(vibId)
            }
        }
    }

    private fun startVibration(vibrationPresetId: String) {
        val preset = LinkoToneCatalog.findVibration(vibrationPresetId)
        if (preset.pattern.isEmpty()) return
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(
                    VibrationEffect.createWaveform(preset.pattern, 0),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .build()
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(preset.pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun registerVolumeReceiver() {
        if (volumeReceiverRegistered) return
        try {
            val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
            ContextCompat.registerReceiver(
                this,
                volumeButtonReceiver,
                filter,
                ContextCompat.RECEIVER_EXPORTED
            )
            volumeReceiverRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun unregisterVolumeReceiver() {
        if (!volumeReceiverRegistered) return
        try {
            unregisterReceiver(volumeButtonReceiver)
        } catch (_: Exception) {
        }
        volumeReceiverRegistered = false
    }

    private fun stopRinging() {
        ringingGeneration++
        unregisterVolumeReceiver()
        try {
            tonePlayer.stop()
        } catch (_: Exception) {
        }
        try {
            ringtone?.stop()
        } catch (_: Exception) {
        }
        ringtone = null
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
        }
        vibrator = null
    }

    private fun stopRingingAndListeners() {
        cancelAutoTimeout()
        clearCallStatusListener()
        stopRinging()
        releaseWakeLocks()
        currentRingingCallId = null
        activeCallId = null
    }

    private fun dismissForegroundAndStop() {
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (_: Exception) {
        }
        stopSelf()
    }

    private fun buildIncomingNotification(
        callId: String,
        convId: String,
        callerName: String,
        isVideo: Boolean,
        timeoutMs: Long
    ): Notification {
        val fullIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_AUTO_ANSWER, false)
            if (convId.isNotBlank()) putExtra(LinkoNotificationHelper.EXTRA_OPEN_CONVERSATION_ID, convId)
        }
        val answerIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, callId)
            putExtra(EXTRA_AUTO_ANSWER, true)
            if (convId.isNotBlank()) putExtra(LinkoNotificationHelper.EXTRA_OPEN_CONVERSATION_ID, convId)
        }
        val declineIntent = Intent(this, LinkoCallService::class.java).apply {
            action = ACTION_DECLINE_CALL
            putExtra(EXTRA_CALL_ID, callId)
        }

        val fullPending = PendingIntent.getActivity(
            this, 101, fullIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val answerPending = PendingIntent.getActivity(
            this, 103, answerIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val declinePending = PendingIntent.getService(
            this, 104, declineIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val typeLabel = if (callId == TEST_CALL_ID) {
            "Test incoming call · Rings on lockscreen"
        } else if (isVideo) {
            "Incoming LINKO video call"
        } else {
            "Incoming LINKO voice call"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_INCOMING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(ContextCompat.getColor(this, R.color.linko_accent_red))
            .setContentTitle(callerName)
            .setContentText(typeLabel)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(timeoutMs)
            .setFullScreenIntent(fullPending, true)
            .setContentIntent(fullPending)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val person = Person.Builder()
                .setName(callerName)
                .setImportant(true)
                .build()
            builder.setStyle(
                NotificationCompat.CallStyle.forIncomingCall(person, declinePending, answerPending)
                    .setIsVideo(isVideo)
            )
        } else {
            builder
                .addAction(0, "Decline", declinePending)
                .addAction(0, "Answer", answerPending)
        }

        return builder.build()
    }

    private fun buildOngoingNotification(peerName: String, isVideo: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(
            this, 102, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setColor(ContextCompat.getColor(this, R.color.linko_accent_red))
            .setContentTitle(if (isVideo) "LINKO Video Call" else "LINKO Voice Call")
            .setContentText("Connected with $peerName")
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pending)
            .build()
    }

    companion object {
        const val CHANNEL_INCOMING = "linko_incoming_calls_v2"
        const val CHANNEL_ONGOING = "linko_ongoing_calls"
        const val NOTIF_ID = 4201
        const val ACTION_INCOMING_CALL = "com.example.action.INCOMING_CALL"
        const val ACTION_TEST_INCOMING = "com.example.action.TEST_INCOMING_CALL"
        const val ACTION_ACTIVE_CALL = "com.example.action.ACTIVE_CALL"
        const val ACTION_DECLINE_CALL = "com.example.action.DECLINE_CALL"
        const val ACTION_SILENCE_RING = "com.example.action.SILENCE_RING"
        const val ACTION_STOP = "com.example.action.STOP_CALL"
        const val EXTRA_CALL_ID = "extra_call_id"
        const val EXTRA_CALL_NAME = "extra_call_name"
        const val EXTRA_IS_VIDEO = "extra_is_video"
        const val EXTRA_AUTO_ANSWER = "extra_auto_answer"
        const val EXTRA_CONV_ID = "extra_conv_id"
        const val EXTRA_CALLER_UID = "extra_caller_uid"
        const val TEST_CALL_ID = "test_incoming_call"

        private const val RING_TIMEOUT_MS = 45_000L
        private const val TEST_RING_TIMEOUT_MS = 15_000L
        private val TERMINAL_STATUSES = setOf("accepted", "declined", "missed", "ended")

        @Volatile
        private var activeInstance: LinkoCallService? = null

        @Volatile
        var currentRingingCallId: String? = null
            private set

        fun silenceRinging(context: Context) {
            val svc = activeInstance
            if (svc != null) {
                svc.mainHandler.post { svc.stopRinging() }
            } else if (currentRingingCallId != null) {
                try {
                    context.startService(
                        Intent(context, LinkoCallService::class.java).apply {
                            action = ACTION_SILENCE_RING
                        }
                    )
                } catch (_: Exception) {
                }
            }
        }

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val incoming = NotificationChannel(
                CHANNEL_INCOMING,
                "Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen alerts for incoming LINKO voice and video calls."
                // Service plays looping ringtone directly so sound never cuts off.
                setSound(null, null)
                enableVibration(true)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(true)
            }
            val ongoing = NotificationChannel(
                CHANNEL_ONGOING,
                "Ongoing Calls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active LINKO call indicator."
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(incoming)
            nm.createNotificationChannel(ongoing)
        }

        fun showIncoming(
            context: Context,
            callId: String,
            callerName: String,
            isVideo: Boolean,
            conversationId: String = "",
            callerUid: String = ""
        ) {
            if (callId.isNotBlank() && currentRingingCallId == callId) return
            val intent = Intent(context, LinkoCallService::class.java).apply {
                action = ACTION_INCOMING_CALL
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_CALL_NAME, callerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
                putExtra(EXTRA_CONV_ID, conversationId)
                if (callerUid.isNotBlank()) putExtra(EXTRA_CALLER_UID, callerUid)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                // Fallback when Android blocks background foreground-service start.
                LinkoNotificationHelper.showIncomingCallPushNotification(
                    context = context,
                    callId = callId,
                    conversationId = conversationId,
                    callerName = callerName,
                    isVideo = isVideo,
                    hidePreview = false
                )
            }
        }

        fun showTestIncoming(context: Context) {
            val intent = Intent(context, LinkoCallService::class.java).apply {
                action = ACTION_TEST_INCOMING
                putExtra(EXTRA_CALL_ID, TEST_CALL_ID)
                putExtra(EXTRA_CALL_NAME, "LINKO Test Call")
                putExtra(EXTRA_IS_VIDEO, false)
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

        fun showActive(context: Context, peerName: String, isVideo: Boolean, callId: String = "") {
            val intent = Intent(context, LinkoCallService::class.java).apply {
                action = ACTION_ACTIVE_CALL
                putExtra(EXTRA_CALL_NAME, peerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
                if (callId.isNotBlank()) putExtra(EXTRA_CALL_ID, callId)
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

        fun stopIfMatching(context: Context, callId: String) {
            if (callId.isBlank()) return
            LinkoNotificationHelper.cancelIncomingCallPushNotification(context, callId)
            if (currentRingingCallId == callId) {
                try {
                    context.startService(
                        Intent(context, LinkoCallService::class.java).apply {
                            action = ACTION_STOP
                            putExtra(EXTRA_CALL_ID, callId)
                        }
                    )
                } catch (_: Exception) {
                }
            }
        }

        fun stop(context: Context) {
            currentRingingCallId = null
            try {
                context.startService(
                    Intent(context, LinkoCallService::class.java).apply { action = ACTION_STOP }
                )
            } catch (_: Exception) {
            }
        }
    }
}
