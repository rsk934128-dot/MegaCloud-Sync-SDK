package com.example.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.model.AppAuditItem
import com.example.model.CloudAccount
import com.example.model.CloudFileItem
import com.example.model.CloudSyncSettings
import com.example.model.ThreatAuditReport
import com.example.model.TransferItem
import com.example.repository.AppPulseRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class NavTab(val title: String) {
    DASHBOARD("Dashboard"),
    CLOUD_DRIVE("MEGA Drive"),
    FIREBASE_STORAGE("Firebase Bucket"),
    DEVICE_FILES("Phone Files"),
    APK_AUDIT("Security Audit"),
    GEMINI_AI("Gemini AI"),
    TRANSFERS("Transfers"),
    SETTINGS("Settings"),
    MEGA_SDK_INIT("MEGA SDK Setup")
}

class AppPulseViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = AppPulseRepository(application, viewModelScope)

    val isScanning: StateFlow<Boolean> = repository.isScanning
    val cloudFiles: StateFlow<List<CloudFileItem>> = repository.cloudFiles
    val currentCloudPath: StateFlow<String> = repository.currentCloudPath
    val auditReports: StateFlow<List<ThreatAuditReport>> = repository.auditReports
    val cloudAccount: StateFlow<CloudAccount> = repository.cloudAccount
    val settings: StateFlow<CloudSyncSettings> = repository.settings
    val megaSdkInitState: StateFlow<com.example.model.MegaSdkInitState> = repository.megaSdkInitState
    val transfers: StateFlow<List<TransferItem>> = repository.transfers
    val syncedDeviceFiles: StateFlow<List<com.example.data.model.FirestoreDeviceFile>> = repository.syncedDeviceFiles
    val isWebSyncing = MutableStateFlow(false)

    private val webPrefs = application.getSharedPreferences("apppulse_web_prefs", Context.MODE_PRIVATE)
    private val _webDashboardUrl = MutableStateFlow(
        webPrefs.getString("web_dashboard_url", "https://megacloud-sync-sdk.vercel.app/")
            ?.ifBlank { "https://megacloud-sync-sdk.vercel.app/" }
            ?: "https://megacloud-sync-sdk.vercel.app/"
    )
    val webDashboardUrl: StateFlow<String> = _webDashboardUrl.asStateFlow()

    // Firebase Auth user session
    val currentUser = MutableStateFlow<com.google.firebase.auth.FirebaseUser?>(
        com.example.auth.AuthManager.safeCurrentUser(application)
    )
    private var lastNotifiedSignedInUid: String? = currentUser.value?.uid
    val isDemoMode = MutableStateFlow(false)

    fun enterDemoMode() {
        isDemoMode.value = true
        showSnackbar("Entered AppPulse as Demo Operator (Test Mode active).")
    }

    // Theme & Personalization State
    val selectedAccentOption = MutableStateFlow(com.example.ui.theme.AccentColorOption.CYAN)
    val isOledMode = MutableStateFlow(false)

    // Security & Vault Manager
    val vaultSecurityManager = com.example.manager.VaultSecurityManager(application)
    val isPinProtectionEnabled = MutableStateFlow(vaultSecurityManager.isPinProtectionEnabled())

    // UI State
    val selectedTab = MutableStateFlow(NavTab.DASHBOARD)
    private val previousTabBeforeSetup = MutableStateFlow(NavTab.SETTINGS)
    val appSearchQuery = MutableStateFlow("")
    val filterCriticalOnly = MutableStateFlow(false)
    val selectedAppForDetail = MutableStateFlow<AppAuditItem?>(null)
    val shareLinkDialogUrl = MutableStateFlow<String?>(null)
    val showCreateFolderDialog = MutableStateFlow(false)
    val showUploadDialog = MutableStateFlow(false)
    val showAccountDialog = MutableStateFlow(false)
    val showReportDetail = MutableStateFlow<ThreatAuditReport?>(null)
    val snackbarMessage = MutableStateFlow<String?>(null)

    // Gemini AI Logic Integration
    private val geminiManager = com.example.ai.GeminiAiManager()

    sealed interface AiUiState {
        data object Idle : AiUiState
        data object Loading : AiUiState
        data class Streaming(val text: String) : AiUiState
        data class Success(val text: String) : AiUiState
        data class StructuredAuditSuccess(val result: com.example.ai.AiSecurityAuditResult) : AiUiState
        data class Error(val message: String) : AiUiState
    }

    val aiUiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiSelectedApp = MutableStateFlow<AppAuditItem?>(null)

    fun askGemini(prompt: String) {
        if (prompt.isBlank()) return
        viewModelScope.launch {
            aiUiState.value = AiUiState.Loading
            val accumulated = StringBuilder()
            try {
                geminiManager.streamAskGemini(prompt).collect { chunk ->
                    accumulated.append(chunk)
                    aiUiState.value = AiUiState.Streaming(accumulated.toString())
                }
                if (accumulated.isNotBlank()) {
                    aiUiState.value = AiUiState.Success(accumulated.toString())
                } else {
                    aiUiState.value = AiUiState.Error("Gemini returned an empty response.")
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                aiUiState.value = AiUiState.Error("Gemini request timed out after 60 seconds.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("AppPulseViewModel", "Gemini stream error", e)
                aiUiState.value = AiUiState.Error(e.localizedMessage ?: "Failed to generate AI response.")
            }
        }
    }

    fun auditAppWithGemini(app: AppAuditItem) {
        viewModelScope.launch {
            aiUiState.value = AiUiState.Loading
            aiSelectedApp.value = app
            try {
                val result = geminiManager.auditAppWithGemini(app)
                aiUiState.value = AiUiState.StructuredAuditSuccess(result)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                aiUiState.value = AiUiState.Error("Security audit timed out after 60 seconds.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("AppPulseViewModel", "Gemini audit error", e)
                aiUiState.value = AiUiState.Error(e.localizedMessage ?: "Failed to audit application.")
            }
        }
    }

    fun auditSystemPosture() {
        viewModelScope.launch {
            aiUiState.value = AiUiState.Loading
            try {
                val apps = repository.installedApps.value
                val criticalCount = apps.count { it.threatScore >= 45 }
                val highRisk = apps.filter { it.threatScore >= 45 }.map { it.appName }
                val reportsCount = repository.auditReports.value.size
                val summary = geminiManager.generateSystemAuditSummary(
                    totalApps = apps.size,
                    criticalCount = criticalCount,
                    highRiskAppNames = highRisk,
                    reportsCount = reportsCount
                )
                aiUiState.value = AiUiState.Success(summary)
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                aiUiState.value = AiUiState.Error("System posture audit timed out.")
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("AppPulseViewModel", "System posture error", e)
                aiUiState.value = AiUiState.Error(e.localizedMessage ?: "Failed to analyze system posture.")
            }
        }
    }

    fun resetAiState() {
        aiUiState.value = AiUiState.Idle
    }

    fun setAccentColor(option: com.example.ui.theme.AccentColorOption) {
        selectedAccentOption.value = option
        showSnackbar("Applied accent theme: ${option.label}")
    }

    fun setOledMode(enabled: Boolean) {
        isOledMode.value = enabled
        showSnackbar(if (enabled) "OLED Pure Black enabled" else "Cyber Dark theme enabled")
    }

    fun togglePinProtection(enabled: Boolean) {
        vaultSecurityManager.setPinProtectionEnabled(enabled)
        isPinProtectionEnabled.value = enabled
        showSnackbar(if (enabled) "Vault PIN protection activated" else "Vault PIN protection disabled")
    }

    fun changeVaultPin(newPin: String): Boolean {
        val success = vaultSecurityManager.updatePin(newPin)
        if (success) {
            showSnackbar("Vault security PIN updated successfully.")
        } else {
            showSnackbar("Invalid PIN. Must be 4 digits.")
        }
        return success
    }

    // Filtered apps
    val filteredApps: StateFlow<List<AppAuditItem>> = combine(
        repository.installedApps,
        appSearchQuery,
        filterCriticalOnly
    ) { apps, query, criticalOnly ->
        apps.filter { app ->
            val matchesQuery = query.isBlank() ||
                    app.appName.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true)
            val matchesCritical = !criticalOnly || app.threatScore >= 45
            matchesQuery && matchesCritical
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectTab(tab: NavTab) {
        if (tab == NavTab.MEGA_SDK_INIT && selectedTab.value != NavTab.MEGA_SDK_INIT) {
            previousTabBeforeSetup.value = selectedTab.value
        }
        selectedTab.value = tab
    }

    fun navigateBackFromMegaSdkSetup() {
        selectedTab.value = previousTabBeforeSetup.value
    }

    fun showSnackbar(msg: String) {
        snackbarMessage.value = msg
    }

    fun clearSnackbar() {
        snackbarMessage.value = null
    }

    fun refreshApps() {
        repository.refreshApps()
        showSnackbar("Scanning installed applications...")
    }

    fun runFullThreatAudit() {
        repository.runFullAudit()
        showSnackbar("Running in-depth APK security & permission audit...")
    }

    fun backupApkToCloud(app: AppAuditItem) {
        repository.backupApkToCloud(app)
        showSnackbar("Backing up ${app.appName} to MEGA Cloud (/APK_Vault)...")
    }

    fun syncAllCriticalApks() {
        repository.syncAllCriticalApks()
        showSnackbar("Enqueued all high-risk APKs for cloud backup.")
    }

    fun syncAuditReportToCloud(report: ThreatAuditReport) {
        repository.syncAuditReportToCloud(report)
        showSnackbar("Syncing Audit Report ${report.reportId} to MEGA Drive...")
    }

    fun navigateToFolder(path: String) {
        repository.navigateToFolder(path)
    }

    fun navigateUp() {
        repository.navigateUp()
    }

    fun createFolder(name: String) {
        if (name.isNotBlank()) {
            repository.createCloudFolder(name)
            showSnackbar("Folder created: $name")
        }
        showCreateFolderDialog.value = false
    }

    fun deleteCloudFile(id: String) {
        repository.deleteCloudFile(id)
        showSnackbar("Item removed from cloud drive.")
    }

    fun pauseTransfer(id: String) {
        repository.transferQueueManager.pauseTransfer(id)
    }

    fun resumeTransfer(id: String) {
        repository.transferQueueManager.resumeTransfer(id)
    }

    fun cancelTransfer(id: String) {
        repository.transferQueueManager.cancelTransfer(id)
        showSnackbar("Transfer canceled.")
    }

    fun clearCompletedTransfers() {
        repository.transferQueueManager.clearCompleted()
        showSnackbar("Cleared completed transfers.")
    }

    fun downloadAndInstallApk(item: CloudFileItem) {
        showSnackbar("Downloading ${item.name} from MEGA Cloud...")
        repository.downloadAndInstallApk(item) { downloadedFile ->
            showSnackbar("Downloaded ${downloadedFile.name}. Opening installer...")
            repository.installApk(downloadedFile)
        }
    }

    fun uploadCustomFile(fileName: String, content: String) {
        viewModelScope.launch {
            val tempFile = File(getApplication<Application>().cacheDir, fileName)
            tempFile.writeText(content)
            repository.transferQueueManager.enqueueUpload(
                file = tempFile,
                remoteDirectory = repository.currentCloudPath.value,
                category = "GENERAL",
                authToken = repository.cloudAccount.value.sessionToken,
                uploadEndpoint = repository.settings.value.liveEndpointUrl
            ) {
                repository.loadCloudFiles(repository.currentCloudPath.value)
                showSnackbar("Uploaded $fileName to MEGA Drive.")
            }
        }
    }

    fun uploadLocalFile(file: File, remoteName: String = file.name, category: String = "GENERAL") {
        viewModelScope.launch {
            repository.transferQueueManager.enqueueUpload(
                file = file,
                remoteDirectory = repository.currentCloudPath.value,
                category = category,
                authToken = repository.cloudAccount.value.sessionToken,
                uploadEndpoint = repository.settings.value.liveEndpointUrl
            ) {
                repository.loadCloudFiles(repository.currentCloudPath.value)
                showSnackbar("Uploaded $remoteName to MEGA Drive.")
            }
        }
    }

    fun generateShareLink(item: CloudFileItem) {
        val link = item.publicShareUrl ?: repository.megaCloudManager.generateShareLink(item.id, item.name)
        shareLinkDialogUrl.value = link
    }

    fun copyToClipboard(text: String, label: String = "Link") {
        val clipboard = getApplication<Application>().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        clipboard.setPrimaryClip(clip)
        showSnackbar("Copied to clipboard: $text")
    }

    fun updateAccount(account: CloudAccount) {
        repository.updateAccount(account)
        showSnackbar("MEGA Cloud account settings updated.")
        showAccountDialog.value = false
    }

    fun updateSettings(settings: CloudSyncSettings) {
        repository.updateSettings(settings)
        showSnackbar("Sync preferences saved.")
    }

    fun initializeMegaSdk(
        provider: String,
        email: String,
        sessionToken: String,
        apiKey: String,
        liveEndpointUrl: String,
        syncOnWifiOnly: Boolean,
        autoBackupThreatReports: Boolean,
        autoBackupHighRiskApks: Boolean,
        clientSideAesEncryption: Boolean
    ) {
        viewModelScope.launch {
            val currentAcc = repository.cloudAccount.value
            val currentPrefs = repository.settings.value

            val newAccount = currentAcc.copy(
                provider = provider.trim().ifBlank { "MEGA Cloud" },
                email = email.trim(),
                sessionToken = sessionToken.trim(),
                isEncrypted = clientSideAesEncryption
            )
            val newSettings = currentPrefs.copy(
                syncOnWifiOnly = syncOnWifiOnly,
                autoBackupThreatReports = autoBackupThreatReports,
                autoBackupHighRiskApks = autoBackupHighRiskApks,
                clientSideAesEncryption = clientSideAesEncryption,
                liveEndpointUrl = liveEndpointUrl.trim(),
                apiKey = apiKey.trim()
            )

            val result = repository.initializeMegaSdk(newAccount, newSettings)
            result.onSuccess { initialized ->
                val modeLabel = if (initialized.reachable) {
                    "Endpoint verified (${initialized.latencyMs}ms)"
                } else {
                    "Offline standby"
                }
                showSnackbar("MEGA SDK initialized ($modeLabel) & preferences saved.")
            }.onFailure { err ->
                showSnackbar(err.message ?: "MEGA SDK initialization failed.")
            }
        }
    }

    fun resetMegaSdkConfiguration() {
        viewModelScope.launch {
            repository.resetMegaSdkConfig()
            showSnackbar("MEGA SDK credentials and sync preferences reset to defaults.")
        }
    }

    fun syncDeviceFolderToWeb(
        folderName: String,
        items: List<com.example.manager.DeviceFileItem>,
        silent: Boolean = false
    ) {
        if (currentUser.value == null) {
            if (!silent) {
                showSnackbar("Sign in with Google or Email to sync files to Web Dashboard.")
            }
            return
        }
        viewModelScope.launch {
            isWebSyncing.value = true
            val res = repository.syncDeviceFolderSnapshot(folderName, items)
            isWebSyncing.value = false
            res.onSuccess { count ->
                if (!silent) {
                    showSnackbar("Synced $count items from '$folderName' to Real-Time Web Index!")
                }
            }.onFailure { err ->
                if (!silent) {
                    showSnackbar("Web sync failed: ${err.localizedMessage}")
                }
            }
        }
    }

    fun updateWebDashboardUrl(rawUrl: String) {
        val trimmed = rawUrl.trim()
        val normalized = when {
            trimmed.isBlank() -> "https://megacloud-sync-sdk.vercel.app/"
            trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true) -> trimmed
            else -> "https://$trimmed"
        }
        webPrefs.edit().putString("web_dashboard_url", normalized).apply()
        _webDashboardUrl.value = normalized
        showSnackbar("Web Dashboard URL updated: $normalized")
    }

    fun openWebDashboard(context: Context) {
        val url = _webDashboardUrl.value
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            showSnackbar("Could not open browser for $url")
        }
    }

    fun uploadDeviceFileAndIndex(
        folderName: String,
        item: com.example.manager.DeviceFileItem
    ) {
        viewModelScope.launch {
            isWebSyncing.value = true
            showSnackbar("Uploading ${item.name} to Firebase Bucket & Web Sync...")
            val res = repository.uploadDeviceFileToCloudAndIndex(folderName, item)
            isWebSyncing.value = false
            res.onSuccess {
                showSnackbar("${item.name} is now live on Web & Firebase Storage!")
            }.onFailure { err ->
                showSnackbar("Upload failed: ${err.localizedMessage}")
            }
        }
    }

    fun onUserSignedIn(user: com.google.firebase.auth.FirebaseUser) {
        val isNewSignIn = lastNotifiedSignedInUid != user.uid
        lastNotifiedSignedInUid = user.uid
        currentUser.value = user
        repository.onUserSignedIn(user)
        if (isNewSignIn) {
            showSnackbar("Signed in as ${user.email}. Firebase Firestore sync active!")
        }
    }

    fun signOut() {
        lastNotifiedSignedInUid = null
        val credentialManager = com.example.auth.AuthManager.safeCreateCredentialManager(getApplication())
        repository.stopObservingFirestore()
        com.example.auth.AuthManager.signOut(
            credentialManager = credentialManager,
            onSignOutComplete = {
                currentUser.value = null
                isDemoMode.value = false
                showSnackbar("Signed out of account.")
            },
            scope = viewModelScope
        )
    }
}
