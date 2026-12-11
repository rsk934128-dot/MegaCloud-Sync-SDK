package com.example.manager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private const val TAG = "DeviceFileManager"
private const val PREFS_NAME = "apppulse_device_folders"
private const val KEY_SAVED_TREES = "saved_tree_uris"

data class DeviceFolderRoot(
    val id: String,
    val displayName: String,
    val uriString: String? = null,
    val localPath: String? = null,
    val isAppVault: Boolean = false,
    val subtitle: String = ""
)

data class DeviceFileItem(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val sizeBytes: Long,
    val lastModifiedMs: Long,
    val mimeType: String,
    val uri: Uri? = null,
    val localFile: File? = null
)

class DeviceFileManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Persists read access to a folder selected via ActivityResultContracts.OpenDocumentTree()
     * so the folder stays available in the user's File Manager browser across sessions.
     */
    suspend fun persistTreeUri(treeUri: Uri): DeviceFolderRoot? = withContext(Dispatchers.IO) {
        try {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            try {
                context.contentResolver.takePersistableUriPermission(treeUri, takeFlags)
            } catch (se: SecurityException) {
                Log.w(TAG, "Persistable permission not granted, continuing with session access: ${se.message}")
            }

            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
            val resolvedName = queryDisplayName(docUri)
                ?: treeUri.lastPathSegment?.substringAfterLast(':')?.ifBlank { "Device Folder" }
                ?: "Device Folder"

            val newRoot = DeviceFolderRoot(
                id = treeUri.toString(),
                displayName = resolvedName,
                uriString = treeUri.toString(),
                isAppVault = false,
                subtitle = "Phone Storage Folder"
            )

            saveFolderMetadata(newRoot)
            newRoot
        } catch (e: Exception) {
            Log.e(TAG, "Failed to persist tree URI: $treeUri", e)
            null
        }
    }

    private fun queryDisplayName(docUri: Uri): String? {
        return try {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idx != -1) cursor.getString(idx) else null
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun saveFolderMetadata(root: DeviceFolderRoot) {
        val existing = loadSavedSafRoots().filterNot { it.id == root.id }.toMutableList()
        existing.add(0, root)
        val array = JSONArray()
        existing.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("displayName", item.displayName)
                put("uriString", item.uriString ?: "")
                put("subtitle", item.subtitle)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_SAVED_TREES, array.toString()).apply()
    }

    fun removeFolderRoot(rootId: String) {
        val current = loadSavedSafRoots().filterNot { it.id == rootId }
        val array = JSONArray()
        current.forEach { item ->
            val obj = JSONObject().apply {
                put("id", item.id)
                put("displayName", item.displayName)
                put("uriString", item.uriString ?: "")
                put("subtitle", item.subtitle)
            }
            array.put(obj)
        }
        prefs.edit().putString(KEY_SAVED_TREES, array.toString()).apply()

        try {
            val uri = Uri.parse(rootId)
            context.contentResolver.releasePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {
        }
    }

    private fun loadSavedSafRoots(): List<DeviceFolderRoot> {
        val raw = prefs.getString(KEY_SAVED_TREES, null) ?: return emptyList()
        val list = mutableListOf<DeviceFolderRoot>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val uriStr = obj.optString("uriString")
                if (uriStr.isNotBlank()) {
                    list.add(
                        DeviceFolderRoot(
                            id = obj.optString("id", uriStr),
                            displayName = obj.optString("displayName", "Phone Folder"),
                            uriString = uriStr,
                            isAppVault = false,
                            subtitle = obj.optString("subtitle", "Phone Storage Folder")
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to parse saved SAF folders", e)
        }
        return list
    }

    suspend fun getAllFolderRoots(): List<DeviceFolderRoot> = withContext(Dispatchers.IO) {
        val roots = mutableListOf<DeviceFolderRoot>()
        roots.addAll(loadSavedSafRoots())

        // Also expose AppPulse's internal storage directories so users can inspect local vaults immediately
        val cloudVault = File(context.filesDir, "cloud_vault").apply { mkdirs() }
        val offlineVault = File(context.filesDir, "offline_vault").apply { mkdirs() }
        val megaCache = File(context.filesDir, "mega_downloads").apply { mkdirs() }

        roots.add(
            DeviceFolderRoot(
                id = "local_cloud_vault",
                displayName = "AppPulse Cloud Vault",
                localPath = cloudVault.absolutePath,
                isAppVault = true,
                subtitle = "${countChildren(cloudVault)} items • Internal Storage"
            )
        )
        roots.add(
            DeviceFolderRoot(
                id = "local_offline_vault",
                displayName = "Offline Vault",
                localPath = offlineVault.absolutePath,
                isAppVault = true,
                subtitle = "${countChildren(offlineVault)} items • Cached Files"
            )
        )
        roots.add(
            DeviceFolderRoot(
                id = "local_mega_downloads",
                displayName = "Downloaded APKs & Files",
                localPath = megaCache.absolutePath,
                isAppVault = true,
                subtitle = "${countChildren(megaCache)} items • Local Downloads"
            )
        )
        roots
    }

    private fun countChildren(dir: File): Int {
        return dir.listFiles()?.size ?: 0
    }

    suspend fun listSafDirectory(treeUri: Uri, documentId: String? = null): Result<List<DeviceFileItem>> =
        withContext(Dispatchers.IO) {
            try {
                val targetDocId = documentId ?: DocumentsContract.getTreeDocumentId(treeUri)
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, targetDocId)

                val projection = arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                )

                val items = mutableListOf<DeviceFileItem>()
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                    val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                    val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                    while (cursor.moveToNext()) {
                        val docId = if (idCol != -1) cursor.getString(idCol) else continue
                        val name = if (nameCol != -1) cursor.getString(nameCol) ?: "Unknown" else "Unknown"
                        val mime = if (mimeCol != -1) cursor.getString(mimeCol) ?: "application/octet-stream" else "application/octet-stream"
                        val size = if (sizeCol != -1 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                        val modified = if (modCol != -1 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                        val isFolder = mime == DocumentsContract.Document.MIME_TYPE_DIR

                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        items.add(
                            DeviceFileItem(
                                id = docId,
                                name = name,
                                isFolder = isFolder,
                                sizeBytes = if (isFolder) 0L else size,
                                lastModifiedMs = modified,
                                mimeType = mime,
                                uri = docUri
                            )
                        )
                    }
                }

                items.sortWith { a, b ->
                    if (a.isFolder != b.isFolder) {
                        if (a.isFolder) -1 else 1
                    } else {
                        a.name.compareTo(b.name, ignoreCase = true)
                    }
                }
                Result.success(items)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to list SAF directory", e)
                Result.failure(e)
            }
        }

    suspend fun listLocalDirectory(dir: File): Result<List<DeviceFileItem>> = withContext(Dispatchers.IO) {
        try {
            if (!dir.exists() || !dir.isDirectory) {
                return@withContext Result.success(emptyList())
            }
            val items = dir.listFiles()?.map { file ->
                DeviceFileItem(
                    id = file.absolutePath,
                    name = file.name,
                    isFolder = file.isDirectory,
                    sizeBytes = if (file.isDirectory) 0L else file.length(),
                    lastModifiedMs = file.lastModified(),
                    mimeType = if (file.isDirectory) DocumentsContract.Document.MIME_TYPE_DIR else detectMimeType(file.name),
                    localFile = file
                )
            }?.sortedWith { a, b ->
                if (a.isFolder != b.isFolder) {
                    if (a.isFolder) -1 else 1
                } else {
                    a.name.compareTo(b.name, ignoreCase = true)
                }
            } ?: emptyList()

            Result.success(items)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to list local directory", e)
            Result.failure(e)
        }
    }

    suspend fun copyItemToTempFile(item: DeviceFileItem): File? = withContext(Dispatchers.IO) {
        if (item.localFile != null && item.localFile.exists()) {
            return@withContext item.localFile
        }
        val uri = item.uri ?: return@withContext null
        try {
            val tempFile = File(context.cacheDir, item.name)
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            tempFile
        } catch (e: Exception) {
            Log.e(TAG, "Failed to copy SAF item to cache", e)
            null
        }
    }

    suspend fun readBytesForUpload(item: DeviceFileItem): ByteArray? = withContext(Dispatchers.IO) {
        try {
            if (item.localFile != null && item.localFile.exists()) {
                return@withContext item.localFile.readBytes()
            }
            val uri = item.uri ?: return@withContext null
            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read file bytes", e)
            null
        }
    }

    suspend fun readTextPreview(item: DeviceFileItem): String? = withContext(Dispatchers.IO) {
        try {
            val isText = item.name.endsWith(".json", true) ||
                item.name.endsWith(".txt", true) ||
                item.name.endsWith(".log", true) ||
                item.name.endsWith(".xml", true) ||
                item.name.endsWith(".md", true) ||
                item.mimeType.startsWith("text/")
            if (!isText) return@withContext null

            val maxBytes = 16 * 1024
            val stream = when {
                item.localFile != null && item.localFile.exists() -> item.localFile.inputStream()
                item.uri != null -> context.contentResolver.openInputStream(item.uri)
                else -> null
            } ?: return@withContext null

            stream.use { input ->
                val buffer = ByteArray(maxBytes)
                val read = input.read(buffer)
                if (read > 0) String(buffer, 0, read, Charsets.UTF_8) else ""
            }
        } catch (e: Exception) {
            null
        }
    }

    suspend fun readBytesFromUriOrPath(uriOrPath: String): ByteArray? = withContext(Dispatchers.IO) {
        if (uriOrPath.isBlank()) return@withContext null
        try {
            if (uriOrPath.startsWith("content://")) {
                context.contentResolver.openInputStream(Uri.parse(uriOrPath))?.use { it.readBytes() }
            } else {
                val file = File(uriOrPath)
                if (file.exists() && file.isFile) file.readBytes() else null
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read bytes from $uriOrPath", e)
            null
        }
    }

    fun buildStableFileKey(folderName: String, idOrPath: String): String {
        val raw = "$folderName::$idOrPath"
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8))
        return digest.take(20).joinToString("") { "%02x".format(it) }
    }

    private fun detectMimeType(fileName: String): String {
        return when {
            fileName.endsWith(".json", true) -> "application/json"
            fileName.endsWith(".apk", true) -> "application/vnd.android.package-archive"
            fileName.endsWith(".m4a", true) -> "audio/mp4"
            fileName.endsWith(".mp3", true) -> "audio/mpeg"
            fileName.endsWith(".wav", true) -> "audio/wav"
            fileName.endsWith(".txt", true) -> "text/plain"
            fileName.endsWith(".pdf", true) -> "application/pdf"
            fileName.endsWith(".png", true) -> "image/png"
            fileName.endsWith(".jpg", true) || fileName.endsWith(".jpeg", true) -> "image/jpeg"
            else -> "application/octet-stream"
        }
    }
}
