package org.home.ccl.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.home.ccl.domain.model.AccountSettings

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

class SettingsStore(
    private val context: Context,
) {
    private val serverUrlKey = stringPreferencesKey("server_url")
    private val usernameKey = stringPreferencesKey("username")
    private val catalogListModeKey = booleanPreferencesKey("catalog_list_mode")

    val accountFlow: Flow<AccountSettings> = context.settingsDataStore.data.map { prefs ->
        AccountSettings(
            serverUrl = prefs[serverUrlKey].orEmpty(),
            username = prefs[usernameKey].orEmpty(),
        )
    }

    val catalogListModeFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[catalogListModeKey] ?: false
    }

    suspend fun account(): AccountSettings = accountFlow.first()

    suspend fun saveAccount(serverUrl: String, username: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[serverUrlKey] = serverUrl
            prefs[usernameKey] = username
        }
    }

    suspend fun clearAccount() {
        context.settingsDataStore.edit { prefs ->
            prefs.remove(serverUrlKey)
            prefs.remove(usernameKey)
        }
    }

    suspend fun setCatalogListMode(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[catalogListModeKey] = enabled
        }
    }
}
