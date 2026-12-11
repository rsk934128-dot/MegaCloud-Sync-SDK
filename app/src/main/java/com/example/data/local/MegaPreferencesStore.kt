package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.CloudAccount
import com.example.model.CloudSyncSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.megaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mega_sdk_preferences"
)

data class StoredMegaConfig(
    val account: CloudAccount,
    val settings: CloudSyncSettings,
    val hasSavedConfig: Boolean
)

class MegaPreferencesStore(private val context: Context) {

    private object Keys {
        val HAS_SAVED_CONFIG = booleanPreferencesKey("mega_has_saved_config")
        val PROVIDER = stringPreferencesKey("mega_provider")
        val EMAIL = stringPreferencesKey("mega_email")
        val SESSION_TOKEN = stringPreferencesKey("mega_session_token")
        val IS_CONNECTED = booleanPreferencesKey("mega_is_connected")
        val IS_ENCRYPTED = booleanPreferencesKey("mega_is_encrypted")
        val LAST_SYNC_TIME = longPreferencesKey("mega_last_sync_time")

        val SYNC_WIFI_ONLY = booleanPreferencesKey("mega_sync_wifi_only")
        val AUTO_BACKUP_REPORTS = booleanPreferencesKey("mega_auto_backup_reports")
        val AUTO_BACKUP_HIGH_RISK_APKS = booleanPreferencesKey("mega_auto_backup_high_risk_apks")
        val CLIENT_SIDE_AES = booleanPreferencesKey("mega_client_side_aes")
        val LIVE_ENDPOINT_URL = stringPreferencesKey("mega_live_endpoint_url")
        val API_KEY = stringPreferencesKey("mega_api_key")
        val WEB_DASHBOARD_URL = stringPreferencesKey("mega_web_dashboard_url")
    }

    val configFlow: Flow<StoredMegaConfig> = context.megaPrefsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val defaultAccount = CloudAccount()
            val defaultSettings = CloudSyncSettings()
            val hasSaved = prefs[Keys.HAS_SAVED_CONFIG] ?: false

            val account = CloudAccount(
                provider = prefs[Keys.PROVIDER] ?: defaultAccount.provider,
                email = prefs[Keys.EMAIL] ?: defaultAccount.email,
                sessionToken = prefs[Keys.SESSION_TOKEN] ?: defaultAccount.sessionToken,
                quotaUsedBytes = defaultAccount.quotaUsedBytes,
                quotaTotalBytes = defaultAccount.quotaTotalBytes,
                isConnected = prefs[Keys.IS_CONNECTED] ?: defaultAccount.isConnected,
                isEncrypted = prefs[Keys.IS_ENCRYPTED] ?: defaultAccount.isEncrypted,
                lastSyncTime = prefs[Keys.LAST_SYNC_TIME] ?: defaultAccount.lastSyncTime
            )

            val settings = CloudSyncSettings(
                syncOnWifiOnly = prefs[Keys.SYNC_WIFI_ONLY] ?: defaultSettings.syncOnWifiOnly,
                autoBackupThreatReports = prefs[Keys.AUTO_BACKUP_REPORTS] ?: defaultSettings.autoBackupThreatReports,
                autoBackupHighRiskApks = prefs[Keys.AUTO_BACKUP_HIGH_RISK_APKS] ?: defaultSettings.autoBackupHighRiskApks,
                clientSideAesEncryption = prefs[Keys.CLIENT_SIDE_AES] ?: defaultSettings.clientSideAesEncryption,
                liveEndpointUrl = prefs[Keys.LIVE_ENDPOINT_URL] ?: defaultSettings.liveEndpointUrl,
                apiKey = prefs[Keys.API_KEY] ?: defaultSettings.apiKey,
                webDashboardUrl = prefs[Keys.WEB_DASHBOARD_URL] ?: defaultSettings.webDashboardUrl
            )

            StoredMegaConfig(
                account = account,
                settings = settings,
                hasSavedConfig = hasSaved
            )
        }

    suspend fun saveConfiguration(account: CloudAccount, settings: CloudSyncSettings) {
        context.megaPrefsDataStore.edit { prefs ->
            prefs[Keys.HAS_SAVED_CONFIG] = true
            prefs[Keys.PROVIDER] = account.provider
            prefs[Keys.EMAIL] = account.email
            prefs[Keys.SESSION_TOKEN] = account.sessionToken
            prefs[Keys.IS_CONNECTED] = account.isConnected
            prefs[Keys.IS_ENCRYPTED] = account.isEncrypted
            prefs[Keys.LAST_SYNC_TIME] = account.lastSyncTime

            prefs[Keys.SYNC_WIFI_ONLY] = settings.syncOnWifiOnly
            prefs[Keys.AUTO_BACKUP_REPORTS] = settings.autoBackupThreatReports
            prefs[Keys.AUTO_BACKUP_HIGH_RISK_APKS] = settings.autoBackupHighRiskApks
            prefs[Keys.CLIENT_SIDE_AES] = settings.clientSideAesEncryption
            prefs[Keys.LIVE_ENDPOINT_URL] = settings.liveEndpointUrl
            prefs[Keys.API_KEY] = settings.apiKey
            prefs[Keys.WEB_DASHBOARD_URL] = settings.webDashboardUrl
        }
    }

    suspend fun clearConfiguration() {
        context.megaPrefsDataStore.edit { prefs ->
            prefs.clear()
        }
    }
}
