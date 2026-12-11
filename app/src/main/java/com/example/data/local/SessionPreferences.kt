package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sessionDataStore by preferencesDataStore(name = "civictax_session")

class SessionPreferences(private val context: Context) {

    private val keyOfficerId = stringPreferencesKey("signed_in_officer_id")
    private val keyOfflineFieldMode = booleanPreferencesKey("offline_field_mode")
    private val keyAccessToken = stringPreferencesKey("auth_access_token")
    private val keyRefreshToken = stringPreferencesKey("auth_refresh_token")

    val signedInOfficerId: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[keyOfficerId]
    }

    val offlineFieldMode: Flow<Boolean> = context.sessionDataStore.data.map { prefs ->
        prefs[keyOfflineFieldMode] ?: false
    }

    val accessToken: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[keyAccessToken]
    }

    val refreshToken: Flow<String?> = context.sessionDataStore.data.map { prefs ->
        prefs[keyRefreshToken]
    }

    suspend fun setSignedInOfficer(officerId: String?) {
        context.sessionDataStore.edit { prefs ->
            if (officerId == null) {
                prefs.remove(keyOfficerId)
                prefs.remove(keyAccessToken)
                prefs.remove(keyRefreshToken)
            } else {
                prefs[keyOfficerId] = officerId
            }
        }
    }

    suspend fun setTokens(accessToken: String?, refreshToken: String?) {
        context.sessionDataStore.edit { prefs ->
            if (accessToken != null) prefs[keyAccessToken] = accessToken else prefs.remove(keyAccessToken)
            if (refreshToken != null) prefs[keyRefreshToken] = refreshToken else prefs.remove(keyRefreshToken)
        }
    }

    suspend fun setOfflineFieldMode(enabled: Boolean) {
        context.sessionDataStore.edit { prefs ->
            prefs[keyOfflineFieldMode] = enabled
        }
    }
}
