package com.example.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

object LinkoScheduleAlarm {
    const val ACTION_EVENT_REMINDER = "com.example.schedule.ACTION_EVENT_REMINDER"
    const val ACTION_SEND_SCHEDULED_MESSAGE = "com.example.schedule.ACTION_SEND_SCHEDULED_MESSAGE"
    const val EXTRA_ITEM_ID = "extra_item_id"
    const val EXTRA_UID = "extra_uid"

    fun scheduleEventReminder(context: Context, uid: String, event: LinkoEvent) {
        cancelEventReminder(context, event.id)
        val triggerMs = event.reminderTriggerMs ?: return
        if (event.reminderSent || triggerMs <= System.currentTimeMillis() - 60_000L) return
        val fireAt = triggerMs.coerceAtLeast(System.currentTimeMillis() + 1_500L)
        val pi = eventPendingIntent(context, uid, event.id)
        setAlarm(context, fireAt, pi)
    }

    fun cancelEventReminder(context: Context, eventId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = eventPendingIntent(context, "", eventId)
        am.cancel(pi)
    }

    fun scheduleMessageAlarm(context: Context, uid: String, msg: ScheduledMessage) {
        cancelMessageAlarm(context, msg.id)
        if (msg.status != ScheduledMessage.STATUS_PENDING) return
        val fireAt = msg.scheduledAtMs.coerceAtLeast(System.currentTimeMillis() + 1_500L)
        val pi = messagePendingIntent(context, uid, msg.id)
        setAlarm(context, fireAt, pi)
    }

    fun cancelMessageAlarm(context: Context, msgId: String) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = messagePendingIntent(context, "", msgId)
        am.cancel(pi)
    }

    fun rescheduleAll(context: Context, uid: String) {
        if (uid.isBlank()) return
        val now = System.currentTimeMillis()
        LinkoScheduleStore.loadEvents(context, uid).forEach { ev ->
            val trig = ev.reminderTriggerMs
            if (!ev.reminderSent && trig != null && trig > now - 5 * 60_000L) {
                scheduleEventReminder(context, uid, ev)
            }
        }
        LinkoScheduleStore.loadScheduledMessages(context, uid).forEach { msg ->
            if (msg.status == ScheduledMessage.STATUS_PENDING && msg.scheduledAtMs > now - 60_000L) {
                scheduleMessageAlarm(context, uid, msg)
            }
        }
    }

    private fun setAlarm(context: Context, triggerMs: Long, pi: PendingIntent) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                am.set(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        }
    }

    private fun eventPendingIntent(context: Context, uid: String, eventId: String): PendingIntent {
        val intent = Intent(context, LinkoScheduleReceiver::class.java).apply {
            action = ACTION_EVENT_REMINDER
            putExtra(EXTRA_ITEM_ID, eventId)
            putExtra(EXTRA_UID, uid)
        }
        val reqCode = (("evt_$eventId").hashCode() and 0x3FFFFFFF) + 10_000
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun messagePendingIntent(context: Context, uid: String, msgId: String): PendingIntent {
        val intent = Intent(context, LinkoScheduleReceiver::class.java).apply {
            action = ACTION_SEND_SCHEDULED_MESSAGE
            putExtra(EXTRA_ITEM_ID, msgId)
            putExtra(EXTRA_UID, uid)
        }
        val reqCode = (("sch_$msgId").hashCode() and 0x3FFFFFFF) + 20_000
        return PendingIntent.getBroadcast(
            context,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
