package org.home.ccl.data.local

import android.content.Context
import java.util.UUID
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.home.ccl.domain.model.AccountSettings
import org.home.ccl.domain.model.EpubReaderSettings
import org.home.ccl.domain.model.EpubReaderTheme
import org.home.ccl.domain.model.PdfReaderSettings

private val Context.settingsDataStore by preferencesDataStore(name = "settings")

class SettingsStore(
    private val context: Context,
) {
    private val serverUrlKey = stringPreferencesKey("server_url")
    private val usernameKey = stringPreferencesKey("username")
    private val catalogListModeKey = booleanPreferencesKey("catalog_list_mode")
    private val catalogReadFilterKey = stringPreferencesKey("catalog_read_filter")
    private val pdfAutoCropKey = booleanPreferencesKey("pdf_auto_crop")
    private val pdfContinuousKey = booleanPreferencesKey("pdf_continuous_scroll")
    private val pdfRightToLeftKey = booleanPreferencesKey("pdf_right_to_left")
    private val epubContinuousKey = booleanPreferencesKey("epub_continuous_scroll")
    private val epubFontSizeKey = doublePreferencesKey("epub_font_size")
    private val epubThemeKey = stringPreferencesKey("epub_theme")
    private val koSyncDeviceIdKey = stringPreferencesKey("kosync_device_id")

    val accountFlow: Flow<AccountSettings> = context.settingsDataStore.data.map { prefs ->
        AccountSettings(
            serverUrl = prefs[serverUrlKey].orEmpty(),
            username = prefs[usernameKey].orEmpty(),
        )
    }

    val catalogListModeFlow: Flow<Boolean> = context.settingsDataStore.data.map { prefs ->
        prefs[catalogListModeKey] ?: false
    }

    /** Stored library read-status filter; a plain string keeps data free of UI enums. */
    suspend fun catalogReadFilter(): String =
        context.settingsDataStore.data.first()[catalogReadFilterKey] ?: "all"

    suspend fun setCatalogReadFilter(value: String) {
        context.settingsDataStore.edit { prefs -> prefs[catalogReadFilterKey] = value }
    }

    val pdfReaderSettingsFlow: Flow<PdfReaderSettings> = context.settingsDataStore.data.map { prefs ->
        PdfReaderSettings(
            autoCrop = prefs[pdfAutoCropKey] ?: false,
            continuousScroll = prefs[pdfContinuousKey] ?: false,
            rightToLeft = prefs[pdfRightToLeftKey] ?: false,
        )
    }

    val epubReaderSettingsFlow: Flow<EpubReaderSettings> = context.settingsDataStore.data.map { prefs ->
        EpubReaderSettings(
            continuousScroll = prefs[epubContinuousKey] ?: false,
            fontSize = prefs[epubFontSizeKey]?.takeIf { it.isFinite() }?.coerceIn(0.8, 2.0) ?: 1.0,
            theme = prefs[epubThemeKey]?.let { value ->
                runCatching { EpubReaderTheme.valueOf(value) }.getOrDefault(EpubReaderTheme.LIGHT)
            } ?: EpubReaderTheme.LIGHT,
        )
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

    suspend fun koSyncDeviceId(): String {
        var resolvedId: String? = null
        context.settingsDataStore.edit { prefs ->
            val existing = prefs[koSyncDeviceIdKey]?.takeIf { it.isNotBlank() }
            resolvedId = existing ?: UUID.randomUUID().toString().also { prefs[koSyncDeviceIdKey] = it }
        }
        return requireNotNull(resolvedId)
    }

    suspend fun setCatalogListMode(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[catalogListModeKey] = enabled
        }
    }

    suspend fun setPdfAutoCrop(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[pdfAutoCropKey] = enabled }
    }

    suspend fun setPdfContinuousScroll(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[pdfContinuousKey] = enabled }
    }

    suspend fun setPdfRightToLeft(enabled: Boolean) {
        context.settingsDataStore.edit { prefs -> prefs[pdfRightToLeftKey] = enabled }
    }

    suspend fun saveEpubReaderSettings(settings: EpubReaderSettings) {
        context.settingsDataStore.edit { prefs ->
            prefs[epubContinuousKey] = settings.continuousScroll
            prefs[epubFontSizeKey] = settings.fontSize.coerceIn(0.8, 2.0)
            prefs[epubThemeKey] = settings.theme.name
        }
    }
}
