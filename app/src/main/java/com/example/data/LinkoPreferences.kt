package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.linkoDataStore: DataStore<Preferences> by preferencesDataStore(name = "linko_prefs")

class LinkoPreferences(private val context: Context) {
    private val keyDarkTheme = booleanPreferencesKey("dark_theme_enabled")
    private val keyHasBackupKey = booleanPreferencesKey("has_backup_key")
    private val keyBackupHint = stringPreferencesKey("backup_key_hint")
    private val keyDismissedMissedCallId = stringPreferencesKey("dismissed_missed_call_id")
    private val keyAppLockPinHash = stringPreferencesKey("app_lock_pin_hash")
    private val keyBlockScreenshots = booleanPreferencesKey("block_screenshots")
    private val keyFcmToken = stringPreferencesKey("fcm_token")
    private val keyPushEnabled = booleanPreferencesKey("push_notifications_enabled")
    private val keyHidePreviews = booleanPreferencesKey("hide_notification_previews")
    private val keyChatWallpaper = stringPreferencesKey("chat_wallpaper")
    private val keyOpenedViewOnce = stringPreferencesKey("opened_view_once_ids")
    private val keyNicknamesJson = stringPreferencesKey("contact_nicknames_json")
    private val keyNotesJson = stringPreferencesKey("contact_notes_json")
    private val keyRingtoneId = stringPreferencesKey("selected_ringtone_id")
    private val keyCustomRingtoneUri = stringPreferencesKey("custom_ringtone_uri")
    private val keyCustomRingtoneName = stringPreferencesKey("custom_ringtone_name")
    private val keyVibrationPreset = stringPreferencesKey("vibration_preset_id")
    private val keyFadeInRingtone = booleanPreferencesKey("fade_in_ringtone")
    private val keyCallerTuneId = stringPreferencesKey("selected_caller_tune_id")
    private val keyCustomCallerTunePath = stringPreferencesKey("custom_caller_tune_path")
    private val keyCustomCallerTuneName = stringPreferencesKey("custom_caller_tune_name")
    private val keyContactRingtonesJson = stringPreferencesKey("contact_ringtones_json")
    private val keyAiHelpersEnabled = booleanPreferencesKey("ai_helpers_enabled")
    private val keyChatWallpaperOverridesJson = stringPreferencesKey("chat_wallpaper_overrides_json")
    private val keyGlobalWallpaperPhotoPath = stringPreferencesKey("global_wallpaper_photo_path")
    private val keyGlobalWallpaperDim = androidx.datastore.preferences.core.floatPreferencesKey("global_wallpaper_dim")

    val darkTheme: Flow<Boolean> = context.linkoDataStore.data.map { prefs ->
        prefs[keyDarkTheme] ?: true
    }

    val hasBackupKey: Flow<Boolean> = context.linkoDataStore.data.map { prefs ->
        prefs[keyHasBackupKey] ?: false
    }

    val backupKeyHint: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyBackupHint] ?: ""
    }

    val dismissedMissedCallId: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyDismissedMissedCallId] ?: ""
    }

    val appLockPinHash: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyAppLockPinHash] ?: ""
    }

    val blockScreenshots: Flow<Boolean> = context.linkoDataStore.data.map { prefs ->
        prefs[keyBlockScreenshots] ?: false
    }

    val fcmToken: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyFcmToken] ?: ""
    }

    val pushNotificationsEnabled: Flow<Boolean> = context.linkoDataStore.data.map { prefs ->
        prefs[keyPushEnabled] ?: true
    }

    val hideNotificationPreviews: Flow<Boolean> = context.linkoDataStore.data.map { prefs ->
        prefs[keyHidePreviews] ?: false
    }

    val chatWallpaper: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyChatWallpaper] ?: "default"
    }

    val openedViewOnceIds: Flow<Set<String>> = context.linkoDataStore.data.map { prefs ->
        prefs[keyOpenedViewOnce]?.split(',')?.filter { it.isNotBlank() }?.toSet() ?: emptySet()
    }

    val contactNicknames: Flow<Map<String, String>> = context.linkoDataStore.data.map { prefs ->
        decodeStringMap(prefs[keyNicknamesJson])
    }

    val contactNotes: Flow<Map<String, String>> = context.linkoDataStore.data.map { prefs ->
        decodeStringMap(prefs[keyNotesJson])
    }

    val selectedRingtoneId: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyRingtoneId] ?: "device_default"
    }

    val customRingtoneUri: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyCustomRingtoneUri] ?: ""
    }

    val customRingtoneName: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyCustomRingtoneName] ?: ""
    }

    val vibrationPresetId: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyVibrationPreset] ?: "standard"
    }

    val fadeInRingtone: Flow<Boolean> = context.linkoDataStore.data.map { prefs ->
        prefs[keyFadeInRingtone] ?: false
    }

    val selectedCallerTuneId: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyCallerTuneId] ?: "classic_ringback"
    }

    val customCallerTunePath: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyCustomCallerTunePath] ?: ""
    }

    val customCallerTuneName: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyCustomCallerTuneName] ?: ""
    }

    val contactRingtones: Flow<Map<String, String>> = context.linkoDataStore.data.map { prefs ->
        decodeStringMap(prefs[keyContactRingtonesJson])
    }

    val aiHelpersEnabled: Flow<Boolean> = context.linkoDataStore.data.map { prefs ->
        prefs[keyAiHelpersEnabled] ?: true
    }

    val chatWallpaperOverrides: Flow<Map<String, String>> = context.linkoDataStore.data.map { prefs ->
        decodeStringMap(prefs[keyChatWallpaperOverridesJson])
    }

    val globalWallpaperPhotoPath: Flow<String> = context.linkoDataStore.data.map { prefs ->
        prefs[keyGlobalWallpaperPhotoPath] ?: ""
    }

    val globalWallpaperDim: Flow<Float> = context.linkoDataStore.data.map { prefs ->
        prefs[keyGlobalWallpaperDim] ?: 0.58f
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.linkoDataStore.edit { it[keyDarkTheme] = enabled }
    }

    suspend fun saveBackupKeyHint(hint: String) {
        context.linkoDataStore.edit {
            it[keyHasBackupKey] = hint.isNotBlank()
            it[keyBackupHint] = hint
        }
    }

    suspend fun setDismissedMissedCallId(callId: String) {
        context.linkoDataStore.edit { it[keyDismissedMissedCallId] = callId }
    }

    suspend fun setAppLockPinHash(hash: String) {
        context.linkoDataStore.edit { it[keyAppLockPinHash] = hash }
    }

    suspend fun setBlockScreenshots(enabled: Boolean) {
        context.linkoDataStore.edit { it[keyBlockScreenshots] = enabled }
    }

    suspend fun setFcmToken(token: String) {
        context.linkoDataStore.edit { it[keyFcmToken] = token }
    }

    suspend fun setPushNotificationsEnabled(enabled: Boolean) {
        context.linkoDataStore.edit { it[keyPushEnabled] = enabled }
    }

    suspend fun setHideNotificationPreviews(enabled: Boolean) {
        context.linkoDataStore.edit { it[keyHidePreviews] = enabled }
    }

    suspend fun setChatWallpaper(wallpaperId: String) {
        context.linkoDataStore.edit { it[keyChatWallpaper] = wallpaperId }
    }

    suspend fun markViewOnceOpened(messageId: String) {
        if (messageId.isBlank()) return
        context.linkoDataStore.edit { prefs ->
            val current = prefs[keyOpenedViewOnce]?.split(',')?.filter { it.isNotBlank() }?.toMutableSet() ?: mutableSetOf()
            current.add(messageId)
            prefs[keyOpenedViewOnce] = current.toList().takeLast(500).joinToString(",")
        }
    }

    suspend fun setContactNickname(peerUid: String, nickname: String) {
        if (peerUid.isBlank()) return
        context.linkoDataStore.edit { prefs ->
            val map = decodeStringMap(prefs[keyNicknamesJson]).toMutableMap()
            val clean = nickname.trim().take(40)
            if (clean.isBlank()) map.remove(peerUid) else map[peerUid] = clean
            prefs[keyNicknamesJson] = encodeStringMap(map)
        }
    }

    suspend fun setContactNote(peerUid: String, note: String) {
        if (peerUid.isBlank()) return
        context.linkoDataStore.edit { prefs ->
            val map = decodeStringMap(prefs[keyNotesJson]).toMutableMap()
            val clean = note.trim().take(300)
            if (clean.isBlank()) map.remove(peerUid) else map[peerUid] = clean
            prefs[keyNotesJson] = encodeStringMap(map)
        }
    }

    suspend fun setSelectedRingtoneId(id: String) {
        context.linkoDataStore.edit { it[keyRingtoneId] = id.ifBlank { "device_default" } }
    }

    suspend fun setCustomRingtone(uri: String, displayName: String) {
        context.linkoDataStore.edit {
            it[keyCustomRingtoneUri] = uri
            it[keyCustomRingtoneName] = displayName.trim().take(80)
            if (uri.isNotBlank()) it[keyRingtoneId] = "custom_audio"
        }
    }

    suspend fun setVibrationPresetId(id: String) {
        context.linkoDataStore.edit { it[keyVibrationPreset] = id.ifBlank { "standard" } }
    }

    suspend fun setFadeInRingtone(enabled: Boolean) {
        context.linkoDataStore.edit { it[keyFadeInRingtone] = enabled }
    }

    suspend fun setSelectedCallerTuneId(id: String) {
        context.linkoDataStore.edit { it[keyCallerTuneId] = id.ifBlank { "classic_ringback" } }
    }

    suspend fun setCustomCallerTune(localClipPath: String, displayName: String) {
        context.linkoDataStore.edit {
            it[keyCustomCallerTunePath] = localClipPath
            it[keyCustomCallerTuneName] = displayName.trim().take(80)
            if (localClipPath.isNotBlank()) it[keyCallerTuneId] = "custom_audio"
        }
    }

    suspend fun setContactRingtone(peerUid: String, ringtoneId: String) {
        if (peerUid.isBlank()) return
        context.linkoDataStore.edit { prefs ->
            val map = decodeStringMap(prefs[keyContactRingtonesJson]).toMutableMap()
            val clean = ringtoneId.trim()
            if (clean.isBlank()) map.remove(peerUid) else map[peerUid] = clean
            prefs[keyContactRingtonesJson] = encodeStringMap(map)
        }
    }

    suspend fun setAiHelpersEnabled(enabled: Boolean) {
        context.linkoDataStore.edit { it[keyAiHelpersEnabled] = enabled }
    }

    /** Encodes per-chat wallpaper spec as "presetId|photoPath|dimAlpha" or removes if blank. */
    suspend fun setChatWallpaperOverride(conversationId: String, encodedSpec: String) {
        if (conversationId.isBlank()) return
        context.linkoDataStore.edit { prefs ->
            val map = decodeStringMap(prefs[keyChatWallpaperOverridesJson]).toMutableMap()
            if (encodedSpec.isBlank()) map.remove(conversationId) else map[conversationId] = encodedSpec
            prefs[keyChatWallpaperOverridesJson] = encodeStringMap(map)
        }
    }

    suspend fun setGlobalWallpaperPhoto(photoPath: String, dimAlpha: Float) {
        context.linkoDataStore.edit {
            it[keyGlobalWallpaperPhotoPath] = photoPath
            it[keyGlobalWallpaperDim] = dimAlpha.coerceIn(0.25f, 0.90f)
            if (photoPath.isNotBlank()) it[keyChatWallpaper] = "custom_photo"
        }
    }

    suspend fun clearAll() {
        context.linkoDataStore.edit { it.clear() }
    }

    private fun decodeStringMap(raw: String?): Map<String, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        return try {
            val obj = org.json.JSONObject(raw)
            buildMap {
                obj.keys().forEach { k -> put(k, obj.optString(k, "")) }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun encodeStringMap(map: Map<String, String>): String {
        val obj = org.json.JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }
}
