package com.premraj.safeshake.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.premraj.safeshake.emergency.SosState
import com.premraj.safeshake.sensor.Sensitivity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.catch
import java.io.IOException
import com.premraj.safeshake.core.SafetyRuntime

internal val Context.safeShakeDataStore by preferencesDataStore(name = "safe_shake_settings")

data class AppSettings(
    val isArmed: Boolean = false,
    val flashlightGestureEnabled: Boolean = true,
    val sensitivity: Sensitivity = Sensitivity.NORMAL,
    val sosSirenEnabled: Boolean = true,
    val sosStrobeEnabled: Boolean = true,
    val sosState: SosState = SosState.IDLE,
    val sosCountdownEndsAtEpochMs: Long = 0L,
    val sosDeliverySummary: String = "",
    val sosLocationLink: String = "",
    val sosSmsEnabled: Boolean = false,
    val sosLocationEnabled: Boolean = false,
    val liveTrackingEnabled: Boolean = false,
    val trackingEndpoint: String = "",
    val safeSmsEnabled: Boolean = false,
    val recordingEnabled: Boolean = false,
    val recordingBackupEnabled: Boolean = false,
)

private data class SessionStatus(val armed: Boolean = false, val sos: SosState = SosState.IDLE, val deadline: Long = 0L)
private val sessionStatus = MutableStateFlow(SessionStatus())

class SettingsRepository(context: Context) {
    private val dataStore = context.applicationContext.safeShakeDataStore

    private val preferences = dataStore.data.catch { error ->
        if (error !is IOException) throw error
        SafetyRuntime.message.value = "Settings could not be read. Optional alerts are unavailable; check phone storage and reopen SafeShake."
        emit(emptyPreferences())
    }
    val settings: Flow<AppSettings> = combine(preferences, sessionStatus) { preferences, session ->
        AppSettings(
            isArmed = session.armed,
            flashlightGestureEnabled = preferences[FLASHLIGHT_ENABLED] ?: true,
            sensitivity = Sensitivity.fromStoredValue(preferences[SENSITIVITY]),
            sosSirenEnabled = preferences[SOS_SIREN_ENABLED] ?: true,
            sosStrobeEnabled = preferences[SOS_STROBE_ENABLED] ?: true,
            sosState = session.sos,
            sosCountdownEndsAtEpochMs = session.deadline,
            sosDeliverySummary = preferences[SOS_DELIVERY_SUMMARY].orEmpty(),
            sosLocationLink = preferences[SOS_LOCATION_LINK].orEmpty(),
            sosSmsEnabled = preferences[SOS_SMS_ENABLED] ?: false,
            sosLocationEnabled = preferences[SOS_LOCATION_ENABLED] ?: false,
            liveTrackingEnabled = preferences[LIVE_TRACKING_ENABLED] ?: false,
            trackingEndpoint = preferences[TRACKING_ENDPOINT].orEmpty(),
            safeSmsEnabled = preferences[SAFE_SMS_ENABLED] ?: false,
            recordingEnabled = preferences[RECORDING_ENABLED] ?: false,
            recordingBackupEnabled = preferences[RECORDING_BACKUP_ENABLED] ?: false,
        )
    }

    fun setArmed(armed: Boolean) {
        sessionStatus.update { it.copy(armed = armed) }
    }

    suspend fun setFlashlightGestureEnabled(enabled: Boolean) {
        dataStore.edit { it[FLASHLIGHT_ENABLED] = enabled }
    }

    suspend fun setSensitivity(sensitivity: Sensitivity) {
        dataStore.edit { it[SENSITIVITY] = sensitivity.name }
    }

    suspend fun setSosSirenEnabled(enabled: Boolean) {
        dataStore.edit { it[SOS_SIREN_ENABLED] = enabled }
    }

    suspend fun setSosStrobeEnabled(enabled: Boolean) {
        dataStore.edit { it[SOS_STROBE_ENABLED] = enabled }
    }

    fun setSosState(state: SosState, countdownEndsAtEpochMs: Long = 0L) {
        sessionStatus.update { it.copy(sos = state, deadline = countdownEndsAtEpochMs) }
    }

    suspend fun setSosSmsEnabled(enabled: Boolean) {
        dataStore.edit { it[SOS_SMS_ENABLED] = enabled }
    }

    suspend fun setSosLocationEnabled(enabled: Boolean) {
        dataStore.edit { it[SOS_LOCATION_ENABLED] = enabled }
    }

    suspend fun setLiveTrackingEnabled(enabled: Boolean) { dataStore.edit { it[LIVE_TRACKING_ENABLED] = enabled } }
    suspend fun setTrackingEndpoint(endpoint: String) { dataStore.edit { it[TRACKING_ENDPOINT] = endpoint; it[LIVE_TRACKING_ENABLED] = false } }
    suspend fun setSafeSmsEnabled(enabled: Boolean) { dataStore.edit { it[SAFE_SMS_ENABLED] = enabled } }
    suspend fun setRecordingEnabled(enabled: Boolean) { dataStore.edit { it[RECORDING_ENABLED] = enabled; if (!enabled) it[RECORDING_BACKUP_ENABLED] = false } }
    suspend fun setRecordingBackupEnabled(enabled: Boolean) { dataStore.edit { it[RECORDING_BACKUP_ENABLED] = enabled } }

    suspend fun setSosDeliveryStatus(summary: String, locationLink: String = "") {
        dataStore.edit {
            it[SOS_DELIVERY_SUMMARY] = summary
            it[SOS_LOCATION_LINK] = locationLink
        }
    }

    suspend fun clearSosDeliveryStatus() {
        setSosDeliveryStatus("")
    }

    private companion object {
        val FLASHLIGHT_ENABLED = booleanPreferencesKey("flashlight_gesture_enabled")
        val SENSITIVITY = stringPreferencesKey("shake_sensitivity")
        val SOS_SIREN_ENABLED = booleanPreferencesKey("sos_siren_enabled")
        val SOS_STROBE_ENABLED = booleanPreferencesKey("sos_strobe_enabled")
        val SOS_SMS_ENABLED = booleanPreferencesKey("sos_sms_enabled")
        val SOS_LOCATION_ENABLED = booleanPreferencesKey("sos_location_enabled")
        val LIVE_TRACKING_ENABLED = booleanPreferencesKey("live_tracking_enabled")
        val TRACKING_ENDPOINT = stringPreferencesKey("tracking_endpoint")
        val SAFE_SMS_ENABLED = booleanPreferencesKey("safe_sms_enabled")
        val RECORDING_ENABLED = booleanPreferencesKey("recording_enabled")
        val RECORDING_BACKUP_ENABLED = booleanPreferencesKey("recording_backup_enabled")
        val SOS_DELIVERY_SUMMARY = stringPreferencesKey("sos_delivery_summary")
        val SOS_LOCATION_LINK = stringPreferencesKey("sos_location_link")
    }
}
