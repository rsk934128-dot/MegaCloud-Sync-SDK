package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.auth.AuthManager
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.FirestoreAuditReport
import com.example.data.model.FirestoreBackedUpApk
import com.example.data.model.FirestoreUserProfile
import com.example.model.AppAuditItem
import com.example.model.ThreatAuditReport
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.google.firebase.firestore.toObjects
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirebaseRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth? = AuthManager.safeFirebaseAuth()
) {
    // CRITICAL: Always initialize with R.string.firestore_database_id
    constructor(context: Context) : this(
        db = safeFirestore(context),
        auth = AuthManager.safeFirebaseAuth(context)
    )

    companion object {
        private const val TAG = "FirebaseRepository"

        fun safeFirestore(context: Context): FirebaseFirestore? {
            return try {
                val appContext = context.applicationContext ?: context
                if (FirebaseApp.getApps(appContext).isEmpty()) {
                    FirebaseApp.initializeApp(appContext)
                }
                val databaseId = appContext.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(databaseId)
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to initialize FirebaseFirestore safely", t)
                null
            }
        }
    }

    fun getCurrentUser(): FirebaseUser? = try {
        auth?.currentUser
    } catch (_: Throwable) {
        null
    }

    fun requireUserId(): String {
        return getCurrentUser()?.uid ?: "demo_operator_uid"
    }

    suspend fun syncUserProfile(user: FirebaseUser) {
        val firestore = db ?: return
        val uid = user.uid
        val docRef = firestore.collection("users").document(uid)
        try {
            val profile = FirestoreUserProfile(
                userId = uid,
                email = user.email ?: "",
                displayName = user.displayName ?: ""
            )
            docRef.set(profile).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
        }
    }

    fun observeAuditReports(): Flow<List<FirestoreAuditReport>> = flow {
        val firestore = db ?: run {
            emit(emptyList())
            return@flow
        }
        val currentUser = getCurrentUser() ?: run {
            emit(emptyList())
            return@flow
        }
        val uid = currentUser.uid
        val path = "users/$uid/auditReports"
        emitAll(
            firestore.collection("users").document(uid).collection("auditReports")
                .snapshots()
                .map { snapshot -> snapshot.toObjects<FirestoreAuditReport>() }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                    else Log.e(TAG, "Non-fatal Firestore auditReports listener error", error)
                    emit(emptyList())
                }
        )
    }

    suspend fun saveAuditReport(report: ThreatAuditReport) {
        val firestore = db ?: return
        val currentUser = getCurrentUser() ?: return
        val uid = currentUser.uid
        val collectionRef = firestore.collection("users").document(uid).collection("auditReports")
        val docRef = collectionRef.document(report.reportId)
        val payload = mapOf(
            "userId" to uid,
            "reportId" to report.reportId,
            "scanDateEpochMs" to report.scanDateEpochMs,
            "totalAppsScanned" to report.totalAppsScanned,
            "safeCount" to report.safeCount,
            "lowRiskCount" to report.lowRiskCount,
            "mediumRiskCount" to report.mediumRiskCount,
            "criticalRiskCount" to report.criticalRiskCount,
            "overallThreatScore" to report.overallThreatScore,
            "keyFindings" to report.keyFindings,
            "isSyncedToCloud" to report.isSyncedToCloud,
            "cloudSyncUrl" to (report.cloudSyncUrl ?: ""),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
    }

    fun observeBackedUpApks(): Flow<List<FirestoreBackedUpApk>> = flow {
        val firestore = db ?: run {
            emit(emptyList())
            return@flow
        }
        val currentUser = getCurrentUser() ?: run {
            emit(emptyList())
            return@flow
        }
        val uid = currentUser.uid
        val path = "users/$uid/backedUpApks"
        emitAll(
            firestore.collection("users").document(uid).collection("backedUpApks")
                .snapshots()
                .map { snapshot -> snapshot.toObjects<FirestoreBackedUpApk>() }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                    else Log.e(TAG, "Non-fatal Firestore backedUpApks listener error", error)
                    emit(emptyList())
                }
        )
    }

    suspend fun saveBackedUpApk(app: AppAuditItem, cloudUrl: String) {
        val firestore = db ?: return
        val currentUser = getCurrentUser() ?: return
        val uid = currentUser.uid
        val docId = app.packageName.replace(".", "_")
        val docRef = firestore.collection("users").document(uid).collection("backedUpApks").document(docId)
        val payload = mapOf(
            "userId" to uid,
            "packageName" to app.packageName,
            "appName" to app.appName,
            "versionName" to app.versionName,
            "apkSizeBytes" to app.apkSizeBytes,
            "threatScore" to app.threatScore,
            "threatLevel" to app.threatLevel.name,
            "cloudStorageUrl" to cloudUrl,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        try {
            docRef.set(payload).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
        }
    }

    fun observeDeviceFiles(): Flow<List<com.example.data.model.FirestoreDeviceFile>> = flow {
        val firestore = db ?: run {
            emit(emptyList())
            return@flow
        }
        val currentUser = getCurrentUser() ?: run {
            emit(emptyList())
            return@flow
        }
        val uid = currentUser.uid
        val path = "users/$uid/deviceFiles"
        emitAll(
            firestore.collection("users").document(uid).collection("deviceFiles")
                .snapshots()
                .map { snapshot -> snapshot.toObjects<com.example.data.model.FirestoreDeviceFile>() }
                .catch { error ->
                    if (error is CancellationException) throw error
                    if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                    else Log.e(TAG, "Non-fatal Firestore deviceFiles listener error", error)
                    emit(emptyList())
                }
        )
    }

    suspend fun syncDeviceFiles(files: List<com.example.data.model.FirestoreDeviceFile>): Result<Int> {
        val firestore = db
            ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
        val currentUser = getCurrentUser()
            ?: return Result.failure(IllegalStateException("Sign in with Google or Email to enable Web Sync."))
        val uid = currentUser.uid
        if (files.isEmpty()) return Result.success(0)

        return try {
            val collectionRef = firestore.collection("users").document(uid).collection("deviceFiles")
            val existingSnapshot = collectionRef.get().await()
            val existingByKey = existingSnapshot.documents.associateBy { it.id }

            // Process in chunks of 400 to respect Firestore 500-op batch limit
            files.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { file ->
                    val existingDoc = existingByKey[file.fileKey]
                    val docRef = collectionRef.document(file.fileKey)

                    if (existingDoc != null) {
                        val existingSynced = existingDoc.getBoolean("syncedToStorage") ?: false
                        val existingUrl = existingDoc.getString("downloadUrl") ?: ""
                        val existingStoragePath = existingDoc.getString("storagePath") ?: ""
                        val existingReq = existingDoc.getBoolean("uploadRequested") ?: false

                        val updateMap = mapOf(
                            "userId" to uid,
                            "fileKey" to file.fileKey,
                            "fileName" to file.fileName.take(256),
                            "folderName" to file.folderName,
                            "relativePath" to file.relativePath,
                            "mimeType" to file.mimeType,
                            "sizeBytes" to file.sizeBytes.coerceAtLeast(0L),
                            "lastModifiedMs" to file.lastModifiedMs,
                            "folder" to file.folder,
                            "uploadRequested" to (file.uploadRequested || existingReq),
                            "syncedToStorage" to (file.syncedToStorage || existingSynced),
                            "downloadUrl" to file.downloadUrl.ifBlank { existingUrl },
                            "storagePath" to file.storagePath.ifBlank { existingStoragePath },
                            "deviceName" to file.deviceName,
                            "localUriOrPath" to file.localUriOrPath,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.update(docRef, updateMap)
                    } else {
                        val createMap = mapOf(
                            "userId" to uid,
                            "fileKey" to file.fileKey,
                            "fileName" to file.fileName.take(256),
                            "folderName" to file.folderName,
                            "relativePath" to file.relativePath,
                            "mimeType" to file.mimeType,
                            "sizeBytes" to file.sizeBytes.coerceAtLeast(0L),
                            "lastModifiedMs" to file.lastModifiedMs,
                            "folder" to file.folder,
                            "uploadRequested" to file.uploadRequested,
                            "syncedToStorage" to file.syncedToStorage,
                            "downloadUrl" to file.downloadUrl,
                            "storagePath" to file.storagePath,
                            "deviceName" to file.deviceName,
                            "localUriOrPath" to file.localUriOrPath,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        batch.set(docRef, createMap)
                    }
                }
                batch.commit().await()
            }
            Result.success(files.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/deviceFiles")
            Result.failure(e)
        }
    }

    suspend fun markDeviceFileUploaded(
        fileKey: String,
        downloadUrl: String,
        storagePath: String
    ): Result<Unit> {
        val firestore = db
            ?: return Result.failure(IllegalStateException("Firestore service is unavailable."))
        val currentUser = getCurrentUser()
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val uid = currentUser.uid
        val docRef = firestore.collection("users").document(uid).collection("deviceFiles").document(fileKey)
        return try {
            val updates = mapOf(
                "syncedToStorage" to true,
                "uploadRequested" to false,
                "downloadUrl" to downloadUrl,
                "storagePath" to storagePath,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }
}
