package com.example.schedule

import android.util.Base64
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import org.json.JSONObject

data class LinkoEvent(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val dateTimeMs: Long,
    val location: String = "",
    val note: String = "",
    val colorHex: String = "#EF4444",
    val reminderMinutesBefore: Int = 15, // -1=none, 0=at time, 15, 60, 1440
    val reminderSent: Boolean = false,
    val createdByName: String = "",
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val isPast: Boolean
        get() = dateTimeMs <= System.currentTimeMillis()

    val reminderTriggerMs: Long?
        get() = if (reminderMinutesBefore < 0) null
        else dateTimeMs - reminderMinutesBefore * 60_000L

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("dateTimeMs", dateTimeMs)
        put("location", location)
        put("note", note)
        put("colorHex", colorHex)
        put("reminderMinutesBefore", reminderMinutesBefore)
        put("reminderSent", reminderSent)
        put("createdByName", createdByName)
        put("createdAtMs", createdAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): LinkoEvent? {
            val title = obj.optString("title").trim()
            val dt = obj.optLong("dateTimeMs", 0L)
            if (title.isBlank() || dt <= 0L) return null
            return LinkoEvent(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                title = title,
                dateTimeMs = dt,
                location = obj.optString("location", ""),
                note = obj.optString("note", ""),
                colorHex = obj.optString("colorHex", "#EF4444").ifBlank { "#EF4444" },
                reminderMinutesBefore = obj.optInt("reminderMinutesBefore", 15),
                reminderSent = obj.optBoolean("reminderSent", false),
                createdByName = obj.optString("createdByName", ""),
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
            )
        }
    }
}

data class ScheduledMessage(
    val id: String = UUID.randomUUID().toString(),
    val conversationId: String,
    val conversationTitle: String,
    val text: String,
    val scheduledAtMs: Long,
    val status: String = STATUS_PENDING,
    val errorMessage: String? = null,
    val sentAtMs: Long? = null,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("conversationId", conversationId)
        put("conversationTitle", conversationTitle)
        put("text", text)
        put("scheduledAtMs", scheduledAtMs)
        put("status", status)
        if (!errorMessage.isNullOrBlank()) put("errorMessage", errorMessage)
        if (sentAtMs != null) put("sentAtMs", sentAtMs)
        put("createdAtMs", createdAtMs)
    }

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_SENT = "sent"
        const val STATUS_FAILED = "failed"

        fun fromJson(obj: JSONObject): ScheduledMessage? {
            val convId = obj.optString("conversationId").trim()
            val text = obj.optString("text").trim()
            val at = obj.optLong("scheduledAtMs", 0L)
            if (convId.isBlank() || text.isBlank() || at <= 0L) return null
            return ScheduledMessage(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                conversationId = convId,
                conversationTitle = obj.optString("conversationTitle", "Chat"),
                text = text,
                scheduledAtMs = at,
                status = obj.optString("status", STATUS_PENDING),
                errorMessage = obj.optString("errorMessage", "").ifBlank { null },
                sentAtMs = if (obj.has("sentAtMs") && !obj.isNull("sentAtMs")) obj.optLong("sentAtMs") else null,
                createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())
            )
        }
    }
}

object LinkoEventCodec {
    private const val MARKER_PREFIX = "[linko-event:"
    private const val MARKER_SUFFIX = "]"

    fun encodeInviteMessage(event: LinkoEvent, senderName: String = ""): String {
        val meta = JSONObject().apply {
            put("title", event.title.take(80))
            put("dt", event.dateTimeMs)
            if (event.location.isNotBlank()) put("loc", event.location.take(100))
            if (event.note.isNotBlank()) put("note", event.note.take(240))
            put("color", event.colorHex)
            if (senderName.isNotBlank()) put("by", senderName.take(40))
        }
        val b64 = Base64.encodeToString(
            meta.toString().toByteArray(Charsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        return buildString {
            append("📅 ${event.title}")
            append("\nWhen: ${ScheduleTimeUtils.formatDateTime(event.dateTimeMs)}")
            if (event.location.isNotBlank()) append("\nWhere: ${event.location}")
            if (event.note.isNotBlank()) append("\nNote: ${event.note}")
            append("\n$MARKER_PREFIX$b64$MARKER_SUFFIX")
        }
    }

    fun parseInviteMessage(body: String): LinkoEvent? {
        val start = body.indexOf(MARKER_PREFIX)
        if (start < 0) return null
        val end = body.indexOf(MARKER_SUFFIX, start + MARKER_PREFIX.length)
        if (end < 0) return null
        val b64 = body.substring(start + MARKER_PREFIX.length, end).trim()
        if (b64.isBlank()) return null
        return runCatching {
            val raw = String(
                Base64.decode(b64, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING),
                Charsets.UTF_8
            )
            val obj = JSONObject(raw)
            val title = obj.optString("title").trim()
            val dt = obj.optLong("dt", 0L)
            if (title.isBlank() || dt <= 0L) return null
            LinkoEvent(
                id = UUID.randomUUID().toString(),
                title = title,
                dateTimeMs = dt,
                location = obj.optString("loc", ""),
                note = obj.optString("note", ""),
                colorHex = obj.optString("color", "#EF4444").ifBlank { "#EF4444" },
                reminderMinutesBefore = 15,
                createdByName = obj.optString("by", "")
            )
        }.getOrNull()
    }

    fun isEventInvite(body: String): Boolean = body.contains(MARKER_PREFIX)
}

object ScheduleTimeUtils {
    private val dateTimeFmt get() = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US)
    private val dateFmt get() = SimpleDateFormat("EEE, MMM d, yyyy", Locale.US)
    private val shortDateFmt get() = SimpleDateFormat("MMM d", Locale.US)
    private val timeFmt get() = SimpleDateFormat("h:mm a", Locale.US)

    fun formatDateTime(ms: Long): String = dateTimeFmt.format(Date(ms))
    fun formatDate(ms: Long): String = dateFmt.format(Date(ms))
    fun formatShortDate(ms: Long): String = shortDateFmt.format(Date(ms))
    fun formatTime(ms: Long): String = timeFmt.format(Date(ms))

    fun reminderLabel(minutesBefore: Int): String = when (minutesBefore) {
        -1 -> "No reminder"
        0 -> "At event time"
        15 -> "15 min before"
        60 -> "1 hour before"
        1440 -> "1 day before"
        else -> "$minutesBefore min before"
    }

    fun formatCountdown(targetMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diff = targetMs - nowMs
        if (diff <= 0L) {
            val agoMin = (-diff) / 60_000L
            return when {
                agoMin < 2 -> "Now"
                agoMin < 60 -> "${agoMin}m ago"
                agoMin < 1440 -> "${agoMin / 60}h ago"
                else -> "Past"
            }
        }
        val totalMin = diff / 60_000L
        if (totalMin < 1) return "In <1 min"
        if (totalMin < 60) return "In ${totalMin}m"
        val totalHours = totalMin / 60
        val remMin = totalMin % 60
        if (isSameDay(targetMs, nowMs)) {
            return if (remMin == 0L) "Today · In ${totalHours}h" else "Today · In ${totalHours}h ${remMin}m"
        }
        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = nowMs
            add(Calendar.DAY_OF_YEAR, 1)
        }.timeInMillis
        if (isSameDay(targetMs, tomorrow)) {
            return "Tomorrow · ${formatTime(targetMs)}"
        }
        val days = (totalHours / 24).coerceAtLeast(1)
        return "In ${days} day${if (days == 1L) "" else "s"}"
    }

    fun isSameDay(aMs: Long, bMs: Long): Boolean {
        val a = Calendar.getInstance().apply { timeInMillis = aMs }
        val b = Calendar.getInstance().apply { timeInMillis = bMs }
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    fun combineDateAndTime(dateUtcMidnightMs: Long, hour24: Int, minute: Int): Long {
        val utcCal = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = dateUtcMidnightMs
        }
        return Calendar.getInstance().apply {
            set(Calendar.YEAR, utcCal.get(Calendar.YEAR))
            set(Calendar.MONTH, utcCal.get(Calendar.MONTH))
            set(Calendar.DAY_OF_MONTH, utcCal.get(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun localDateToUtcPickerMillis(localMs: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = localMs }
        return Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }
}
