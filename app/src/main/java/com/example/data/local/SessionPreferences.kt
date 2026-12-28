package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.datastore.preferences.core.longPreferencesKey
import com.example.data.model.OfficerProfile
import org.json.JSONObject

private val Context.sessionDataStore by preferencesDataStore(name = "civictax_session")

class SessionPreferences(private val context: Context) {

    private val keyOfficerId = stringPreferencesKey("signed_in_officer_id")
    private val keyOfflineFieldMode = booleanPreferencesKey("offline_field_mode")

    val signedInOfficerId: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[keyOfficerId]
    }

    val offlineFieldMode: Flow<Boolean> = context.sessionDataStore.data.map { prefs ->
        prefs[keyOfflineFieldMode] ?: false
    }

    suspend fun setSignedInOfficer(officerId: String?) {
        context.sessionDataStore.edit { prefs ->
            if (officerId == null) {
                prefs.remove(keyOfficerId)
            } else {
                prefs[keyOfficerId] = officerId
            }
        }
    }

    suspend fun setOfflineFieldMode(enabled: Boolean) {
        context.sessionDataStore.edit { prefs ->
            prefs[keyOfflineFieldMode] = enabled
        }
    }

    private val keyRemoteOfficer = stringPreferencesKey("remote_officer")
    private val keyRefreshToken = stringPreferencesKey("refresh_token")

    val refreshToken: Flow<String?> get() = context.sessionDataStore.data.map { it[keyRefreshToken] }

    val remoteOfficer: Flow<OfficerProfile?> get() = context.sessionDataStore.data.map { prefs ->
        prefs[keyRemoteOfficer]?.let {
            val o = JSONObject(it)
            OfficerProfile(
                id = o.getString("id"), username = o.getString("email"), fullName = o.getString("name"),
                badgeNumber = o.getString("badge"), email = o.getString("email"),
                assignedZone = o.getString("zone"), demoPin = ""
            )
        }
    }

    suspend fun setRemoteSession(officer: OfficerProfile, refreshToken: String) {
        val json = JSONObject().put("id", officer.id).put("email", officer.email)
            .put("name", officer.fullName).put("badge", officer.badgeNumber).put("zone", officer.assignedZone)
        context.sessionDataStore.edit {
            it[keyRemoteOfficer] = json.toString()
            it[keyRefreshToken] = refreshToken
        }
    }

    suspend fun setRefreshToken(token: String) {
        context.sessionDataStore.edit { it[keyRefreshToken] = token }
    }

    suspend fun clearRemoteSession() {
        context.sessionDataStore.edit {
            it.remove(keyRemoteOfficer)
            it.remove(keyRefreshToken)
        }
    }

    private val keyAccessOk = longPreferencesKey("last_access_ok")
    private fun deviceKey(officerId: String) = stringPreferencesKey("device_$officerId")
    private fun codeKey(officerId: String) = stringPreferencesKey("pair_code_$officerId")

    val lastAccessOk: Flow<Long> get() = context.sessionDataStore.data.map { it[keyAccessOk] ?: 0L }
    fun deviceId(officerId: String): Flow<String?> = context.sessionDataStore.data.map { it[deviceKey(officerId)] }
    fun pairingCode(officerId: String): Flow<String?> = context.sessionDataStore.data.map { it[codeKey(officerId)] }

    suspend fun setLastAccessOk(millis: Long) {
        context.sessionDataStore.edit { it[keyAccessOk] = millis }
    }

    suspend fun setPairingCode(officerId: String, code: String) {
        context.sessionDataStore.edit { it[codeKey(officerId)] = code }
    }

    suspend fun setDeviceId(officerId: String, deviceId: String) {
        context.sessionDataStore.edit {
            it[deviceKey(officerId)] = deviceId
            it.remove(codeKey(officerId))
        }
    }
}
