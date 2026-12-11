package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.FirestoreAuditReport
import com.example.data.model.FirestoreBackedUpApk
import com.example.data.model.FirestoreUserProfile
import com.example.model.AppAuditItem
import com.example.model.ThreatAuditReport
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
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    // CRITICAL: Always initialize with R.string.firestore_database_id
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun getCurrentUser(): FirebaseUser? = auth.currentUser

    fun requireUserId(): String {
        return auth.currentUser?.uid ?: "demo_operator_uid"
    }

    suspend fun syncUserProfile(user: FirebaseUser) {
        val uid = user.uid
        val docRef = db.collection("users").document(uid)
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
        val uid = requireUserId()
        val path = "users/$uid/auditReports"
        emitAll(
            db.collection("users").document(uid).collection("auditReports")
                .snapshots()
                .map { snapshot -> snapshot.toObjects<FirestoreAuditReport>() }
                .catch { error ->
                    if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveAuditReport(report: ThreatAuditReport) {
        val uid = requireUserId()
        val collectionRef = db.collection("users").document(uid).collection("auditReports")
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
            throw e
        }
    }

    fun observeBackedUpApks(): Flow<List<FirestoreBackedUpApk>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/backedUpApks"
        emitAll(
            db.collection("users").document(uid).collection("backedUpApks")
                .snapshots()
                .map { snapshot -> snapshot.toObjects<FirestoreBackedUpApk>() }
                .catch { error ->
                    if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun saveBackedUpApk(app: AppAuditItem, cloudUrl: String) {
        val uid = requireUserId()
        val docId = app.packageName.replace(".", "_")
        val docRef = db.collection("users").document(uid).collection("backedUpApks").document(docId)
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
            throw e
        }
    }

    fun observeDeviceFiles(): Flow<List<com.example.data.model.FirestoreDeviceFile>> = flow {
        val currentUser = auth.currentUser ?: run {
            emit(emptyList())
            return@flow
        }
        val uid = currentUser.uid
        val path = "users/$uid/deviceFiles"
        emitAll(
            db.collection("users").document(uid).collection("deviceFiles")
                .snapshots()
                .map { snapshot -> snapshot.toObjects<com.example.data.model.FirestoreDeviceFile>() }
                .catch { error ->
                    if (error is Exception) handleFirestoreError(error, OperationType.LIST, path)
                    throw error
                }
        )
    }

    suspend fun syncDeviceFiles(files: List<com.example.data.model.FirestoreDeviceFile>): Result<Int> {
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in with Google or Email to enable Web Sync."))
        val uid = currentUser.uid
        if (files.isEmpty()) return Result.success(0)

        return try {
            val collectionRef = db.collection("users").document(uid).collection("deviceFiles")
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
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val uid = currentUser.uid
        val docRef = db.collection("users").document(uid).collection("deviceFiles").document(fileKey)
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
