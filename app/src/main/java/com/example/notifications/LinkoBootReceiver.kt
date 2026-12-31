package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.LinkoPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Restarts the free background alert service after device reboot or app update
 * when the user is signed in and has background alerts enabled.
 */
class LinkoBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (Firebase.auth.currentUser == null) return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val ctx = context.applicationContext
                val uid = Firebase.auth.currentUser?.uid
                if (!uid.isNullOrBlank()) {
                    com.example.schedule.LinkoScheduleAlarm.rescheduleAll(ctx, uid)
                }
                val enabled = LinkoPreferences(ctx).pushNotificationsEnabled.first()
                if (enabled) {
                    LinkoBackgroundSyncService.start(ctx)
                }
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
