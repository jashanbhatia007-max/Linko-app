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

    suspend fun clearAll() {
        context.linkoDataStore.edit { it.clear() }
    }
}
