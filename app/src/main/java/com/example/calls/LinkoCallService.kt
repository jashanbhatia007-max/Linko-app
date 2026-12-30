package com.example.calls

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R

/**
 * Foreground Service powering LINKO incoming/active voice & video calls,
 * ringtone/vibration alerts, and full-screen incoming call notifications.
 */
class LinkoCallService : Service() {

    private var ringtone: Ringtone? = null
    private var vibrator: Vibrator? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels()
        when (intent?.action) {
            ACTION_INCOMING_CALL -> {
                val callId = intent.getStringExtra(EXTRA_CALL_ID).orEmpty()
                val callerName = intent.getStringExtra(EXTRA_CALL_NAME).orEmpty().ifBlank { "LINKO Contact" }
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                val notif = buildIncomingNotification(callId, callerName, isVideo)
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                } else 0
                try {
                    ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
                } catch (_: Exception) {
                    try {
                        stopSelf()
                    } catch (_: Exception) {
                    }
                }
                startRinging()
            }
            ACTION_ACTIVE_CALL -> {
                stopRinging()
                val peerName = intent.getStringExtra(EXTRA_CALL_NAME).orEmpty().ifBlank { "LINKO Contact" }
                val isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, false)
                val notif = buildOngoingNotification(peerName, isVideo)
                val hasMic = androidx.core.content.ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.RECORD_AUDIO
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                val hasCam = androidx.core.content.ContextCompat.checkSelfPermission(
                    this, android.Manifest.permission.CAMERA
                ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    var t = 0
                    if (hasMic) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    if (isVideo && hasCam) t = t or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    if (t == 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                    } else t
                } else 0
                try {
                    ServiceCompat.startForeground(this, NOTIF_ID, notif, type)
                } catch (_: Exception) {
                    try {
                        stopSelf()
                    } catch (_: Exception) {
                    }
                }
            }
            ACTION_STOP -> {
                stopRinging()
                try {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                } catch (_: Exception) {
                }
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        stopRinging()
        super.onDestroy()
    }

    private fun startRinging() {
        stopRinging()
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ringtone = RingtoneManager.getRingtone(this, uri)?.apply {
                audioAttributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                play()
            }
        } catch (_: Exception) {
        }
        try {
            vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)
            }
            val pattern = longArrayOf(0, 600, 600, 600, 1200)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, 0)
            }
        } catch (_: Exception) {
        }
    }

    private fun stopRinging() {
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

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val incoming = NotificationChannel(
                CHANNEL_INCOMING,
                "Incoming Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen alerts for incoming LINKO voice and video calls."
                setSound(null, null)
                enableVibration(true)
            }
            val ongoing = NotificationChannel(
                CHANNEL_ONGOING,
                "Ongoing Calls",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active encrypted LINKO call indicator."
            }
            nm.createNotificationChannel(incoming)
            nm.createNotificationChannel(ongoing)
        }
    }

    private fun buildIncomingNotification(callId: String, callerName: String, isVideo: Boolean): Notification {
        val fullIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_CALL_ID, callId)
        }
        val fullPending = PendingIntent.getActivity(
            this, 101, fullIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_INCOMING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(if (isVideo) "Incoming video call" else "Incoming voice call")
            .setContentText("$callerName · DTLS-SRTP encrypted")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullPending, true)
            .setContentIntent(fullPending)
            .build()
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
            .setContentTitle(if (isVideo) "LINKO Video Call" else "LINKO Voice Call")
            .setContentText("Connected with $peerName · Encrypted")
            .setOngoing(true)
            .setContentIntent(pending)
            .build()
    }

    companion object {
        const val CHANNEL_INCOMING = "linko_incoming_calls"
        const val CHANNEL_ONGOING = "linko_ongoing_calls"
        const val NOTIF_ID = 4201
        const val ACTION_INCOMING_CALL = "com.example.action.INCOMING_CALL"
        const val ACTION_ACTIVE_CALL = "com.example.action.ACTIVE_CALL"
        const val ACTION_STOP = "com.example.action.STOP_CALL"
        const val EXTRA_CALL_ID = "extra_call_id"
        const val EXTRA_CALL_NAME = "extra_call_name"
        const val EXTRA_IS_VIDEO = "extra_is_video"

        fun showIncoming(context: Context, callId: String, callerName: String, isVideo: Boolean) {
            val intent = Intent(context, LinkoCallService::class.java).apply {
                action = ACTION_INCOMING_CALL
                putExtra(EXTRA_CALL_ID, callId)
                putExtra(EXTRA_CALL_NAME, callerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun showActive(context: Context, peerName: String, isVideo: Boolean) {
            val intent = Intent(context, LinkoCallService::class.java).apply {
                action = ACTION_ACTIVE_CALL
                putExtra(EXTRA_CALL_NAME, peerName)
                putExtra(EXTRA_IS_VIDEO, isVideo)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(intent)
                else context.startService(intent)
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            try {
                context.startService(
                    Intent(context, LinkoCallService::class.java).apply { action = ACTION_STOP }
                )
            } catch (_: Exception) {
            }
        }
    }
}
