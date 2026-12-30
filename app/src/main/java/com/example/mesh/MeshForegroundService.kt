package com.example.mesh

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

class MeshForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val statusText = intent?.getStringExtra(EXTRA_STATUS) ?: "Listening for nearby LINKO nodes…"
        val notif = buildServiceNotification(this, statusText)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    SERVICE_NOTIF_ID,
                    notif,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING
                    } else {
                        0
                    }
                )
            } else {
                startForeground(SERVICE_NOTIF_ID, notif)
            }
        }
        return START_STICKY
    }

    companion object {
        private const val CHANNEL_SERVICE = "linko_mesh_service"
        private const val CHANNEL_ALERTS = "linko_mesh_alerts"
        private const val CHANNEL_SOS = "linko_mesh_sos"
        private const val SERVICE_NOTIF_ID = 4101
        private const val ACTION_STOP = "com.example.mesh.STOP_SERVICE"
        private const val EXTRA_STATUS = "extra_status"

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_SERVICE,
                    "Offline Mesh Status",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps Offline Bluetooth & Wi-Fi Direct Mesh active"
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ALERTS,
                    "Offline Mesh Messages",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alerts for incoming offline mesh messages, photos & voice clips"
                    enableVibration(true)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_SOS,
                    "Mesh Emergency SOS",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Urgent SOS alerts received over Offline Mesh"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 150, 400, 150, 600)
                }
            )
        }

        fun startOrUpdate(context: Context, statusText: String) {
            ensureChannels(context)
            val intent = Intent(context, MeshForegroundService::class.java).apply {
                putExtra(EXTRA_STATUS, statusText)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, MeshForegroundService::class.java))
            }
        }

        fun notifyIncoming(context: Context, packet: MeshPacket, decryptedPreview: String) {
            ensureChannels(context)
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(com.example.notifications.LinkoNotificationHelper.EXTRA_OPEN_TAB, 2)
            }
            val pi = PendingIntent.getActivity(
                context,
                packet.id.hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val title = if (packet.targetId == MeshPacket.TARGET_BROADCAST) {
                "${packet.originName} · Mesh"
            } else {
                "${packet.originName} · Private Mesh DM"
            }
            val body = when (packet.kind) {
                MeshPacket.KIND_IMAGE -> "Sent a photo offline"
                MeshPacket.KIND_VOICE -> "Sent a walkie-talkie voice clip"
                MeshPacket.KIND_FILE -> "Sent file: ${packet.mediaName ?: "attachment"}"
                else -> decryptedPreview
            }
            val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(title)
                .setContentText(body)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            runCatching {
                NotificationManagerCompat.from(context).notify(packet.id.hashCode(), notif)
            }
        }

        fun notifySos(context: Context, packet: MeshPacket) {
            ensureChannels(context)
            vibrateUrgent(context)
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(com.example.notifications.LinkoNotificationHelper.EXTRA_OPEN_TAB, 2)
            }
            val pi = PendingIntent.getActivity(
                context,
                911911,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_SOS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("SOS ALERT · ${packet.originName}")
                .setContentText(packet.text.ifBlank { "Emergency beacon received via Offline Mesh!" })
                .setStyle(NotificationCompat.BigTextStyle().bigText(packet.text))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setAutoCancel(true)
                .setContentIntent(pi)
                .build()
            runCatching {
                NotificationManagerCompat.from(context).notify(911911, notif)
            }
        }

        fun vibrateUrgent(context: Context) {
            runCatching {
                val pattern = longArrayOf(0, 350, 120, 350, 120, 500)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                    vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                } else {
                    @Suppress("DEPRECATION")
                    val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        v?.vibrate(VibrationEffect.createWaveform(pattern, -1))
                    } else {
                        @Suppress("DEPRECATION")
                        v?.vibrate(pattern, -1)
                    }
                }
            }
        }

        private fun buildServiceNotification(context: Context, statusText: String): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(com.example.notifications.LinkoNotificationHelper.EXTRA_OPEN_TAB, 2)
            }
            val pi = PendingIntent.getActivity(
                context,
                SERVICE_NOTIF_ID,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, CHANNEL_SERVICE)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("LINKO Offline Mesh Active")
                .setContentText(statusText)
                .setOngoing(true)
                .setSilent(true)
                .setContentIntent(pi)
                .build()
        }
    }
}
