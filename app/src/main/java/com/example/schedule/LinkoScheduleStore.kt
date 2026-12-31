package com.example.schedule

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

object LinkoScheduleStore {
    private const val META_PREFS = "linko_schedule_meta"
    private const val KEY_ACTIVE_UID = "active_uid"
    private const val MAX_ITEMS = 200
    private val inFlightMessageIds = mutableSetOf<String>()

    @Synchronized
    fun tryClaimMessage(msgId: String): Boolean = inFlightMessageIds.add(msgId)

    @Synchronized
    fun releaseMessageClaim(msgId: String) {
        inFlightMessageIds.remove(msgId)
    }

    private fun safeUid(uid: String): String =
        uid.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "default" }

    private fun fileFor(context: Context, uid: String): File =
        File(context.filesDir, "linko_schedule_${safeUid(uid)}.json")

    fun setActiveUid(context: Context, uid: String) {
        if (uid.isBlank()) return
        context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_UID, uid)
            .apply()
    }

    fun getActiveUid(context: Context): String? =
        context.getSharedPreferences(META_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_UID, null)
            ?.takeIf { it.isNotBlank() }

    @Synchronized
    fun loadEvents(context: Context, uid: String): List<LinkoEvent> {
        val root = readRoot(context, uid)
        val arr = root.optJSONArray("events") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                LinkoEvent.fromJson(obj)?.let { add(it) }
            }
        }.sortedBy { it.dateTimeMs }
    }

    @Synchronized
    fun loadScheduledMessages(context: Context, uid: String): List<ScheduledMessage> {
        val root = readRoot(context, uid)
        val arr = root.optJSONArray("scheduledMessages") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                ScheduledMessage.fromJson(obj)?.let { add(it) }
            }
        }.sortedBy { it.scheduledAtMs }
    }

    @Synchronized
    fun saveEvents(context: Context, uid: String, events: List<LinkoEvent>) {
        val root = readRoot(context, uid)
        val arr = JSONArray()
        events.sortedBy { it.dateTimeMs }.takeLast(MAX_ITEMS).forEach { arr.put(it.toJson()) }
        root.put("events", arr)
        writeRoot(context, uid, root)
    }

    @Synchronized
    fun saveScheduledMessages(context: Context, uid: String, messages: List<ScheduledMessage>) {
        val root = readRoot(context, uid)
        val arr = JSONArray()
        messages.sortedBy { it.scheduledAtMs }.takeLast(MAX_ITEMS).forEach { arr.put(it.toJson()) }
        root.put("scheduledMessages", arr)
        writeRoot(context, uid, root)
    }

    @Synchronized
    fun upsertEvent(context: Context, uid: String, event: LinkoEvent): List<LinkoEvent> {
        val current = loadEvents(context, uid).filterNot { it.id == event.id } + event
        val sorted = current.sortedBy { it.dateTimeMs }
        saveEvents(context, uid, sorted)
        return sorted
    }

    @Synchronized
    fun deleteEvent(context: Context, uid: String, eventId: String): List<LinkoEvent> {
        val next = loadEvents(context, uid).filterNot { it.id == eventId }
        saveEvents(context, uid, next)
        return next
    }

    @Synchronized
    fun upsertScheduledMessage(context: Context, uid: String, msg: ScheduledMessage): List<ScheduledMessage> {
        val current = loadScheduledMessages(context, uid).filterNot { it.id == msg.id } + msg
        val sorted = current.sortedBy { it.scheduledAtMs }
        saveScheduledMessages(context, uid, sorted)
        return sorted
    }

    @Synchronized
    fun deleteScheduledMessage(context: Context, uid: String, msgId: String): List<ScheduledMessage> {
        val next = loadScheduledMessages(context, uid).filterNot { it.id == msgId }
        saveScheduledMessages(context, uid, next)
        return next
    }

    private fun readRoot(context: Context, uid: String): JSONObject {
        val f = fileFor(context, uid)
        if (!f.exists()) return JSONObject()
        return runCatching { JSONObject(f.readText(Charsets.UTF_8)) }.getOrElse { JSONObject() }
    }

    private fun writeRoot(context: Context, uid: String, root: JSONObject) {
        runCatching {
            fileFor(context, uid).writeText(root.toString(), Charsets.UTF_8)
        }
    }
}
