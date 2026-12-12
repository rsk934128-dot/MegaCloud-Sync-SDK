package com.example.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.data.firebase.FirebaseStorageManager
import com.example.data.local.MegaPreferencesStore
import com.example.data.model.FirestoreDeviceFile
import com.example.data.repository.FirebaseRepository
import com.example.manager.ApkSecurityScanner
import com.example.manager.DeviceFileItem
import com.example.manager.DeviceFileManager
import com.example.manager.MegaCloudManager
import com.example.manager.TransferQueueManager
import com.example.model.AppAuditItem
import com.example.model.CloudAccount
import com.example.model.CloudFileItem
import com.example.model.CloudSyncSettings
import com.example.model.MegaSdkInitState
import com.example.model.ThreatAuditReport
import com.example.model.ThreatLevel
import com.example.model.TransferItem
import com.example.auth.AuthManager
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.io.File

class AppPulseRepository(
    private val context: Context,
    parentScope: CoroutineScope
) {
    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable !is CancellationException) {
            android.util.Log.e("AppPulseRepository", "Handled background coroutine error safely", throwable)
        }
    }
    private val scope = CoroutineScope(
        parentScope.coroutineContext + SupervisorJob(parentScope.coroutineContext[Job]) + exceptionHandler
    )

    val megaCloudManager = MegaCloudManager(context)
    val apkSecurityScanner = ApkSecurityScanner(context)
    val transferQueueManager = TransferQueueManager(megaCloudManager, scope)
    val firebaseRepository = FirebaseRepository(context)
    val deviceFileManager = DeviceFileManager(context)
    val firebaseStorageManager = FirebaseStorageManager(context)
    private val megaPreferencesStore = MegaPreferencesStore(context)

    private val _installedApps = MutableStateFlow<List<AppAuditItem>>(emptyList())
    val installedApps: StateFlow<List<AppAuditItem>> = _installedApps.asStateFlow()

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _cloudFiles = MutableStateFlow<List<CloudFileItem>>(emptyList())
    val cloudFiles: StateFlow<List<CloudFileItem>> = _cloudFiles.asStateFlow()

    private val _currentCloudPath = MutableStateFlow("/")
    val currentCloudPath: StateFlow<String> = _currentCloudPath.asStateFlow()

    private val _auditReports = MutableStateFlow<List<ThreatAuditReport>>(emptyList())
    val auditReports: StateFlow<List<ThreatAuditReport>> = _auditReports.asStateFlow()

    private val _cloudAccount = MutableStateFlow(CloudAccount())
    val cloudAccount: StateFlow<CloudAccount> = _cloudAccount.asStateFlow()

    private val _settings = MutableStateFlow(CloudSyncSettings())
    val settings: StateFlow<CloudSyncSettings> = _settings.asStateFlow()

    private val _megaSdkInitState = MutableStateFlow<MegaSdkInitState>(MegaSdkInitState.Idle)
    val megaSdkInitState: StateFlow<MegaSdkInitState> = _megaSdkInitState.asStateFlow()

    val transfers: StateFlow<List<TransferItem>> = transferQueueManager.transfers

    private val _syncedDeviceFiles = MutableStateFlow<List<FirestoreDeviceFile>>(emptyList())
    val syncedDeviceFiles: StateFlow<List<FirestoreDeviceFile>> = _syncedDeviceFiles.asStateFlow()

    private val inFlightWebUploads = mutableSetOf<String>()
    private var firestoreObservationJob: Job? = null
    private var deviceFilesObservationJob: Job? = null
    private var hasObservedSavedPrefs = false
    private var activeSignedInUid: String? = null

    init {
        // Hydrate persisted MEGA credentials and sync preferences
        scope.launch {
            megaPreferencesStore.configFlow
                .catch { err ->
                    if (err is CancellationException) throw err
                    android.util.Log.w("AppPulseRepository", "Skipping unreadable saved MEGA prefs", err)
                }
                .collect { stored ->
                    if (!hasObservedSavedPrefs) {
                        hasObservedSavedPrefs = true
                        if (stored.hasSavedConfig) {
                            _cloudAccount.value = stored.account
                            _settings.value = stored.settings
                            val host = try {
                                android.net.Uri.parse(stored.settings.liveEndpointUrl).host ?: "g.api.mega.co.nz"
                            } catch (_: Exception) {
                                "g.api.mega.co.nz"
                            }
                            _megaSdkInitState.value = MegaSdkInitState.Initialized(
                                sessionId = "mega_saved_${stored.account.sessionToken.take(4)}",
                                provider = stored.account.provider,
                                endpointHost = host,
                                encrypted = stored.settings.clientSideAesEncryption,
                                latencyMs = 0L,
                                initializedAtMs = stored.account.lastSyncTime,
                                reachable = stored.account.isConnected
                            )
                        }
                    }
                }
        }

        // Initial load
        refreshApps()
        loadCloudFiles("/")

        AuthManager.safeCurrentUser(context)?.let { user ->
            onUserSignedIn(user)
        }
    }

    fun onUserSignedIn(user: FirebaseUser) {
        if (activeSignedInUid == user.uid && firestoreObservationJob?.isActive == true) {
            return
        }
        activeSignedInUid = user.uid
        _cloudAccount.value = _cloudAccount.value.copy(
            email = user.email ?: _cloudAccount.value.email,
            provider = "Google Cloud & MEGA Sync"
        )
        scope.launch {
            try {
                firebaseRepository.syncUserProfile(user)
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                android.util.Log.e("AppPulseRepository", "syncUserProfile failed safely", t)
            }
            startObservingFirestore()
        }
    }

    private fun startObservingFirestore() {
        firestoreObservationJob?.cancel()
        firestoreObservationJob = scope.launch {
            firebaseRepository.observeAuditReports()
                .catch { err ->
                    if (err is CancellationException) throw err
                    android.util.Log.e("AppPulseRepository", "auditReports observation stopped safely", err)
                }
                .collect { firestoreReports ->
                    if (firestoreReports.isNotEmpty()) {
                        val converted = firestoreReports.map { fs ->
                            ThreatAuditReport(
                                reportId = fs.reportId,
                                scanDateEpochMs = fs.scanDateEpochMs,
                                totalAppsScanned = fs.totalAppsScanned,
                                safeCount = fs.safeCount,
                                lowRiskCount = fs.lowRiskCount,
                                mediumRiskCount = fs.mediumRiskCount,
                                criticalRiskCount = fs.criticalRiskCount,
                                overallThreatScore = fs.overallThreatScore,
                                keyFindings = fs.keyFindings,
                                isSyncedToCloud = true,
                                cloudSyncUrl = fs.cloudSyncUrl
                            )
                        }
                        _auditReports.value = converted
                    }
                }
        }

        deviceFilesObservationJob?.cancel()
        deviceFilesObservationJob = scope.launch {
            firebaseRepository.observeDeviceFiles()
                .catch { err ->
                    if (err is CancellationException) throw err
                    android.util.Log.e("AppPulseRepository", "deviceFiles observation stopped safely", err)
                }
                .collect { deviceFiles ->
                    _syncedDeviceFiles.value = deviceFiles

                    // Real-time fulfillment: if a web dashboard sets uploadRequested = true,
                    // automatically upload the file from the phone and update downloadUrl in Firestore.
                    deviceFiles
                        .filter { it.uploadRequested && !it.folder && it.localUriOrPath.isNotBlank() }
                        .forEach { requestedFile ->
                            if (inFlightWebUploads.add(requestedFile.fileKey)) {
                                scope.launch {
                                    try {
                                        val bytes = deviceFileManager.readBytesFromUriOrPath(requestedFile.localUriOrPath)
                                        if (bytes != null) {
                                            val uploadResult = firebaseStorageManager.uploadToRemoteStorage(
                                                fileName = requestedFile.fileName,
                                                content = bytes,
                                                contentType = requestedFile.mimeType,
                                                destinationFolder = "device_sync/${requestedFile.folderName}"
                                            )
                                            uploadResult.onSuccess { uploaded ->
                                                firebaseRepository.markDeviceFileUploaded(
                                                    fileKey = requestedFile.fileKey,
                                                    downloadUrl = uploaded.downloadUrl ?: "",
                                                    storagePath = uploaded.path
                                                )
                                            }
                                        }
                                    } finally {
                                        inFlightWebUploads.remove(requestedFile.fileKey)
                                    }
                                }
                            }
                        }
                }
        }
    }

    fun stopObservingFirestore() {
        activeSignedInUid = null
        firestoreObservationJob?.cancel()
        deviceFilesObservationJob?.cancel()
        _syncedDeviceFiles.value = emptyList()
    }

    suspend fun syncDeviceFolderSnapshot(
        folderName: String,
        items: List<DeviceFileItem>
    ): Result<Int> {
        val uid = AuthManager.safeCurrentUser(context)?.uid
            ?: return Result.failure(IllegalStateException("Sign in to enable real-time Web Sync."))
        val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
        val mapped = items.map { item ->
            val uriOrPath = item.uri?.toString() ?: item.localFile?.absolutePath ?: ""
            val fileKey = deviceFileManager.buildStableFileKey(folderName, item.id)
            FirestoreDeviceFile(
                userId = uid,
                fileKey = fileKey,
                fileName = item.name,
                folderName = folderName,
                relativePath = "$folderName/${item.name}",
                mimeType = item.mimeType,
                sizeBytes = item.sizeBytes,
                lastModifiedMs = item.lastModifiedMs,
                folder = item.isFolder,
                uploadRequested = false,
                syncedToStorage = false,
                deviceName = deviceModel,
                localUriOrPath = uriOrPath
            )
        }
        return firebaseRepository.syncDeviceFiles(mapped)
    }

    suspend fun uploadDeviceFileToCloudAndIndex(
        folderName: String,
        item: DeviceFileItem
    ): Result<String> {
        val bytes = deviceFileManager.readBytesForUpload(item)
            ?: return Result.failure(IllegalStateException("Unable to read ${item.name}"))
        val uploadResult = firebaseStorageManager.uploadToRemoteStorage(
            fileName = item.name,
            content = bytes,
            contentType = item.mimeType,
            destinationFolder = "device_sync/$folderName"
        )
        return uploadResult.fold(
            onSuccess = { uploaded ->
                val uid = AuthManager.safeCurrentUser(context)?.uid
                if (uid != null) {
                    val fileKey = deviceFileManager.buildStableFileKey(folderName, item.id)
                    val uriOrPath = item.uri?.toString() ?: item.localFile?.absolutePath ?: ""
                    val deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                    firebaseRepository.syncDeviceFiles(
                        listOf(
                            FirestoreDeviceFile(
                                userId = uid,
                                fileKey = fileKey,
                                fileName = item.name,
                                folderName = folderName,
                                relativePath = "$folderName/${item.name}",
                                mimeType = item.mimeType,
                                sizeBytes = item.sizeBytes,
                                lastModifiedMs = item.lastModifiedMs,
                                folder = item.isFolder,
                                uploadRequested = false,
                                syncedToStorage = true,
                                downloadUrl = uploaded.downloadUrl ?: "",
                                storagePath = uploaded.path,
                                deviceName = deviceModel,
                                localUriOrPath = uriOrPath
                            )
                        )
                    )
                }
                Result.success(uploaded.path)
            },
            onFailure = { Result.failure(it) }
        )
    }

    fun refreshApps() {
        scope.launch {
            _isScanning.value = true
            val apps = apkSecurityScanner.scanInstalledApps()
            _installedApps.value = apps
            _isScanning.value = false

            // Auto-generate current baseline report if empty
            if (_auditReports.value.isEmpty()) {
                val report = apkSecurityScanner.generateThreatReport(apps)
                _auditReports.value = listOf(report)
            }
        }
    }

    fun runFullAudit() {
        scope.launch {
            _isScanning.value = true
            val apps = apkSecurityScanner.scanInstalledApps()
            _installedApps.value = apps
            val report = apkSecurityScanner.generateThreatReport(apps)
            _auditReports.value = listOf(report) + _auditReports.value
            _isScanning.value = false

            if (_settings.value.autoBackupThreatReports) {
                syncAuditReportToCloud(report)
            }
        }
    }

    fun loadCloudFiles(path: String = _currentCloudPath.value) {
        scope.launch {
            _currentCloudPath.value = path
            val files = megaCloudManager.getCloudFiles(path)
            _cloudFiles.value = files
        }
    }

    fun navigateToFolder(path: String) {
        loadCloudFiles(path)
    }

    fun navigateUp() {
        val current = _currentCloudPath.value
        if (current == "/") return
        val parent = current.substringBeforeLast("/")
        val target = if (parent.isEmpty()) "/" else parent
        loadCloudFiles(target)
    }

    fun createCloudFolder(name: String) {
        scope.launch {
            megaCloudManager.createFolder(name, _currentCloudPath.value)
            loadCloudFiles(_currentCloudPath.value)
        }
    }

    fun deleteCloudFile(id: String) {
        scope.launch {
            megaCloudManager.deleteFile(id)
            loadCloudFiles(_currentCloudPath.value)
        }
    }

    fun backupApkToCloud(app: AppAuditItem) {
        scope.launch {
            val apkFile = apkSecurityScanner.extractApkToCache(app)
            transferQueueManager.enqueueUpload(
                file = apkFile,
                remoteDirectory = "/APK_Vault",
                category = "APK",
                authToken = _cloudAccount.value.sessionToken,
                uploadEndpoint = _settings.value.liveEndpointUrl
            ) { uploadedItem ->
                if (uploadedItem != null) {
                    _installedApps.value = _installedApps.value.map {
                        if (it.packageName == app.packageName) {
                            it.copy(
                                isBackedUpToCloud = true,
                                cloudBackupUrl = uploadedItem.publicShareUrl
                            )
                        } else it
                    }
                    loadCloudFiles(_currentCloudPath.value)

                    // Also mirror to Firebase Firestore if authenticated
                    if (AuthManager.safeCurrentUser(context) != null) {
                        scope.launch {
                            try {
                                firebaseRepository.saveBackedUpApk(app, uploadedItem.publicShareUrl ?: "")
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }
                }
            }
        }
    }

    fun syncAuditReportToCloud(report: ThreatAuditReport) {
        scope.launch {
            val file = apkSecurityScanner.exportReportToFile(report, _installedApps.value)
            transferQueueManager.enqueueUpload(
                file = file,
                remoteDirectory = "/Security_Audits",
                category = "AUDIT",
                authToken = _cloudAccount.value.sessionToken,
                uploadEndpoint = _settings.value.liveEndpointUrl
            ) { uploadedItem ->
                if (uploadedItem != null) {
                    _auditReports.value = _auditReports.value.map {
                        if (it.reportId == report.reportId) {
                            it.copy(isSyncedToCloud = true, cloudSyncUrl = uploadedItem.publicShareUrl)
                        } else it
                    }
                    loadCloudFiles(_currentCloudPath.value)

                    // Also mirror to Firebase Firestore if authenticated
                    if (AuthManager.safeCurrentUser(context) != null) {
                        scope.launch {
                            try {
                                firebaseRepository.saveAuditReport(report.copy(isSyncedToCloud = true, cloudSyncUrl = uploadedItem.publicShareUrl))
                            } catch (e: Exception) {
                                e.printStackTrace()
                            }
                        }
                    }
                }
            }
        }
    }

    fun syncAllCriticalApks() {
        val criticalApps = _installedApps.value.filter { it.threatLevel == ThreatLevel.CRITICAL && !it.isBackedUpToCloud }
        criticalApps.forEach { backupApkToCloud(it) }
    }

    fun downloadAndInstallApk(item: CloudFileItem, onReadyToInstall: (File) -> Unit) {
        scope.launch {
            val downloadsDir = File(context.filesDir, "cloud_downloads").apply { mkdirs() }
            val destFile = File(downloadsDir, item.name)
            transferQueueManager.enqueueDownload(item, destFile) { downloadedFile ->
                if (downloadedFile != null) {
                    onReadyToInstall(downloadedFile)
                }
            }
        }
    }

    fun installApk(file: File) {
        try {
            val contentUri: Uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun updateAccount(account: CloudAccount) {
        _cloudAccount.value = account
        scope.launch {
            megaPreferencesStore.saveConfiguration(account, _settings.value)
        }
    }

    fun updateSettings(settings: CloudSyncSettings) {
        _settings.value = settings
        scope.launch {
            megaPreferencesStore.saveConfiguration(_cloudAccount.value, settings)
        }
    }

    suspend fun initializeMegaSdk(
        account: CloudAccount,
        settings: CloudSyncSettings
    ): Result<MegaSdkInitState.Initialized> {
        _megaSdkInitState.value = MegaSdkInitState.Initializing
        val result = megaCloudManager.initializeSdk(account, settings)
        result.onSuccess { initialized ->
            val updatedAccount = account.copy(
                isConnected = true,
                isEncrypted = settings.clientSideAesEncryption,
                lastSyncTime = initialized.initializedAtMs
            )
            _cloudAccount.value = updatedAccount
            _settings.value = settings
            megaPreferencesStore.saveConfiguration(updatedAccount, settings)
            _megaSdkInitState.value = initialized
        }.onFailure { err ->
            _megaSdkInitState.value = MegaSdkInitState.Error(
                err.message ?: "Failed to initialize MEGA SDK."
            )
        }
        return result
    }

    suspend fun resetMegaSdkConfig() {
        val defaultAccount = CloudAccount()
        val defaultSettings = CloudSyncSettings(webDashboardUrl = _settings.value.webDashboardUrl)
        _cloudAccount.value = defaultAccount
        _settings.value = defaultSettings
        megaPreferencesStore.clearConfiguration()
        _megaSdkInitState.value = MegaSdkInitState.Idle
    }
}
