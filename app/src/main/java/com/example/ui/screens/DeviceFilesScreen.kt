package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.FirestoreDeviceFile
import com.example.manager.DeviceFileItem
import com.example.manager.DeviceFileManager
import com.example.manager.DeviceFolderRoot
import com.example.ui.components.FileCategoryFilter
import com.example.ui.components.FileSortOrder
import com.example.ui.components.FileTagBadge
import com.example.ui.components.SmartSearchFilterBar
import com.example.ui.components.formatBytes
import com.example.ui.dialogs.FilePreviewDialog
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.MegaRed
import com.example.ui.theme.SecurityAmber
import com.example.ui.theme.SecurityGreen
import com.example.viewmodel.AppPulseViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class FolderBreadcrumb(
    val title: String,
    val safDocumentId: String? = null,
    val localDir: File? = null
)

@Composable
fun DeviceFilesScreen(
    viewModel: AppPulseViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val deviceFileManager = remember { DeviceFileManager(context) }

    val syncedDeviceFiles by viewModel.syncedDeviceFiles.collectAsStateWithLifecycle()
    val isWebSyncing by viewModel.isWebSyncing.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val webDashboardUrl by viewModel.webDashboardUrl.collectAsStateWithLifecycle()
    val syncedByKey = remember(syncedDeviceFiles) { syncedDeviceFiles.associateBy { it.fileKey } }

    var folderRoots by remember { mutableStateOf<List<DeviceFolderRoot>>(emptyList()) }
    var activeRoot by remember { mutableStateOf<DeviceFolderRoot?>(null) }
    val breadcrumbs = remember { mutableStateListOf<FolderBreadcrumb>() }
    var currentItems by remember { mutableStateOf<List<DeviceFileItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(FileCategoryFilter.ALL) }
    var sortOrder by remember { mutableStateOf(FileSortOrder.NAME) }

    var previewItem by remember { mutableStateOf<DeviceFileItem?>(null) }
    var previewText by remember { mutableStateOf<String?>(null) }
    var uploadTargetItem by remember { mutableStateOf<DeviceFileItem?>(null) }
    var showWebConnectDialog by remember { mutableStateOf(false) }

    val currentFolderPath = breadcrumbs.joinToString("/") { it.title }

    fun loadRoots() {
        scope.launch {
            isLoading = true
            folderRoots = deviceFileManager.getAllFolderRoots()
            isLoading = false
        }
    }

    fun loadActiveDirectory() {
        val root = activeRoot ?: return
        val topCrumb = breadcrumbs.lastOrNull() ?: return
        val folderPath = breadcrumbs.joinToString("/") { it.title }
        scope.launch {
            isLoading = true
            val result = if (root.uriString != null) {
                deviceFileManager.listSafDirectory(
                    treeUri = Uri.parse(root.uriString),
                    documentId = topCrumb.safDocumentId
                )
            } else {
                deviceFileManager.listLocalDirectory(topCrumb.localDir ?: File(root.localPath ?: ""))
            }
            result.onSuccess { items ->
                currentItems = items
                if (folderPath.isNotBlank() && viewModel.currentUser.value != null && items.isNotEmpty()) {
                    viewModel.syncDeviceFolderToWeb(folderPath, items, silent = true)
                }
            }.onFailure { err ->
                viewModel.showSnackbar("Could not open folder: ${err.localizedMessage}")
                currentItems = emptyList()
            }
            isLoading = false
        }
    }

    fun openFolderRoot(root: DeviceFolderRoot) {
        activeRoot = root
        breadcrumbs.clear()
        searchQuery = ""
        selectedCategory = FileCategoryFilter.ALL
        if (root.uriString != null) {
            val treeUri = Uri.parse(root.uriString)
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            breadcrumbs.add(FolderBreadcrumb(title = root.displayName, safDocumentId = rootDocId))
        } else if (root.localPath != null) {
            breadcrumbs.add(FolderBreadcrumb(title = root.displayName, localDir = File(root.localPath)))
        }
        loadActiveDirectory()
    }

    fun navigateIntoSubfolder(item: DeviceFileItem) {
        if (!item.isFolder) return
        searchQuery = ""
        if (item.localFile != null) {
            breadcrumbs.add(FolderBreadcrumb(title = item.name, localDir = item.localFile))
        } else {
            breadcrumbs.add(FolderBreadcrumb(title = item.name, safDocumentId = item.id))
        }
        loadActiveDirectory()
    }

    fun navigateUpOneLevel() {
        if (breadcrumbs.size > 1) {
            breadcrumbs.removeAt(breadcrumbs.lastIndex)
            loadActiveDirectory()
        } else {
            activeRoot = null
            breadcrumbs.clear()
            currentItems = emptyList()
            loadRoots()
        }
    }

    // Handle system Back button inside folder hierarchy
    BackHandler(enabled = activeRoot != null) {
        navigateUpOneLevel()
    }

    LaunchedEffect(Unit) {
        loadRoots()
    }

    // SAF OpenDocumentTree Launcher (zero-permission system File Manager folder picker)
    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            scope.launch {
                val added = deviceFileManager.persistTreeUri(treeUri)
                if (added != null) {
                    viewModel.showSnackbar("Added phone folder: ${added.displayName}")
                    loadRoots()
                    openFolderRoot(added)
                } else {
                    viewModel.showSnackbar("Could not access the selected folder.")
                }
            }
        }
    }

    val filteredItems = remember(currentItems, searchQuery, selectedCategory, sortOrder) {
        currentItems.filter { item ->
            val matchesQuery = searchQuery.isBlank() || item.name.contains(searchQuery, ignoreCase = true)
            val matchesCategory = when (selectedCategory) {
                FileCategoryFilter.ALL -> true
                FileCategoryFilter.APK -> item.name.endsWith(".apk", true)
                FileCategoryFilter.AUDIO -> item.name.endsWith(".m4a", true) || item.name.endsWith(".mp3", true) || item.name.endsWith(".wav", true) || item.mimeType.startsWith("audio/")
                FileCategoryFilter.DOCS -> item.name.endsWith(".pdf", true) || item.name.endsWith(".txt", true) || item.name.endsWith(".json", true) || item.name.endsWith(".doc", true) || item.name.endsWith(".docx", true)
                FileCategoryFilter.IMAGES -> item.name.endsWith(".png", true) || item.name.endsWith(".jpg", true) || item.name.endsWith(".jpeg", true) || item.name.endsWith(".webp", true) || item.mimeType.startsWith("image/")
            }
            if (item.isFolder) {
                if (selectedCategory == FileCategoryFilter.ALL) matchesQuery else matchesQuery
            } else {
                matchesQuery && matchesCategory
            }
        }.sortedWith { a, b ->
            if (a.isFolder != b.isFolder) {
                if (a.isFolder) -1 else 1
            } else {
                when (sortOrder) {
                    FileSortOrder.NEWEST -> b.lastModifiedMs.compareTo(a.lastModifiedMs)
                    FileSortOrder.NAME -> a.name.compareTo(b.name, ignoreCase = true)
                    FileSortOrder.SIZE -> b.sizeBytes.compareTo(a.sizeBytes)
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("device_files_screen")
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        // Header Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, CyanPrimary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(CyanPrimary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhoneAndroid,
                            contentDescription = "Mobile File Manager",
                            tint = CyanPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mobile File Manager",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (activeRoot == null) {
                                "${folderRoots.count { !it.isAppVault }} phone folders • ${folderRoots.count { it.isAppVault }} app vaults"
                            } else {
                                breadcrumbs.joinToString(" › ") { it.title }
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = { if (activeRoot == null) loadRoots() else loadActiveDirectory() },
                        modifier = Modifier.size(48.dp).testTag("refresh_device_files_btn")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = CyanPrimary
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Refresh",
                                tint = CyanPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { openFolderLauncher.launch(null) },
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("add_phone_folder_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CreateNewFolder,
                            contentDescription = null,
                            tint = Color(0xFF00202E),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Open Phone Folder",
                            color = Color(0xFF00202E),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }

                    if (activeRoot != null) {
                        OutlinedButton(
                            onClick = { navigateUpOneLevel() },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("device_folder_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = CyanPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Up", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Live Web Sync Status Banner
        val isSignedIn = currentUser != null
        val cloudUploadedCount = syncedDeviceFiles.count { it.syncedToStorage }
        val statusColor = if (isSignedIn) SecurityGreen else SecurityAmber
        val portalHost = remember(webDashboardUrl) {
            try {
                Uri.parse(webDashboardUrl).host ?: webDashboardUrl
            } catch (_: Exception) {
                webDashboardUrl
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, statusColor.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .testTag("live_web_sync_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isSignedIn) "LIVE WEB SYNC ACTIVE" else "SIGN IN FOR WEB SYNC",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor
                        )
                        Text(
                            text = if (isSignedIn) {
                                "${syncedDeviceFiles.size} files live • $cloudUploadedCount in cloud • $portalHost"
                            } else {
                                "Portal: $portalHost • Sign in to sync live"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }

                    IconButton(
                        onClick = { showWebConnectDialog = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("web_connect_info_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Language,
                            contentDescription = "Web Connect Info",
                            tint = CyanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { viewModel.openWebDashboard(context) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_vercel_web_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.OpenInNew,
                            contentDescription = "Open Vercel Web Portal",
                            tint = CyanPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Web Portal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    if (activeRoot != null && isSignedIn) {
                        Button(
                            onClick = {
                                if (currentFolderPath.isNotBlank()) {
                                    viewModel.syncDeviceFolderToWeb(currentFolderPath, currentItems, silent = false)
                                }
                            },
                            enabled = !isWebSyncing,
                            colors = ButtonDefaults.buttonColors(containerColor = SecurityGreen),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sync_folder_web_btn")
                        ) {
                            if (isWebSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Color(0xFF00202E)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Sync,
                                    contentDescription = "Sync Folder to Web",
                                    tint = Color(0xFF00202E),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sync Folder", color = Color(0xFF00202E), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (activeRoot == null) {
            // Root Folders List (Phone SAF Folders + App Local Vaults)
            val phoneFolders = folderRoots.filter { !it.isAppVault }
            val appVaults = folderRoots.filter { it.isAppVault }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Text(
                        text = "Phone Storage Folders",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = CyanPrimary
                    )
                }

                if (phoneFolders.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
                                .clickable { openFolderLauncher.launch(null) }
                                .testTag("empty_phone_folders_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    tint = CyanPrimary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Browse Mobile File Manager Folders",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Tap 'Open Phone Folder' to pick Downloads, Documents, DCIM, or any folder from your phone's File Manager.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(phoneFolders, key = { it.id }) { root ->
                        FolderRootCard(
                            root = root,
                            onOpen = { openFolderRoot(root) },
                            onRemove = {
                                deviceFileManager.removeFolderRoot(root.id)
                                viewModel.showSnackbar("Removed folder: ${root.displayName}")
                                loadRoots()
                            }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Local App Storage Folders",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = SecurityAmber
                    )
                }

                items(appVaults, key = { it.id }) { vault ->
                    FolderRootCard(
                        root = vault,
                        onOpen = { openFolderRoot(vault) },
                        onRemove = null
                    )
                }

                item {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        } else {
            // Inside Selected Folder: Search/Filter + Subfolders & Files
            SmartSearchFilterBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                selectedCategory = selectedCategory,
                onCategorySelected = { selectedCategory = it },
                sortOrder = sortOrder,
                onCycleSortOrder = {
                    sortOrder = when (sortOrder) {
                        FileSortOrder.NEWEST -> FileSortOrder.NAME
                        FileSortOrder.NAME -> FileSortOrder.SIZE
                        FileSortOrder.SIZE -> FileSortOrder.NEWEST
                    }
                },
                totalCount = currentItems.size,
                filteredCount = filteredItems.size,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            if (filteredItems.isEmpty() && !isLoading) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier.size(52.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "This folder is empty",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "No matching files or subfolders found here.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredItems, key = { it.id }) { item ->
                        val syncKey = if (currentFolderPath.isNotBlank()) {
                            deviceFileManager.buildStableFileKey(currentFolderPath, item.id)
                        } else ""
                        val syncedRecord = if (syncKey.isNotBlank()) syncedByKey[syncKey] else null
                        DeviceFileRow(
                            item = item,
                            syncedRecord = syncedRecord,
                            onClick = {
                                if (item.isFolder) {
                                    navigateIntoSubfolder(item)
                                } else {
                                    scope.launch {
                                        previewText = deviceFileManager.readTextPreview(item)
                                        previewItem = item
                                    }
                                }
                            },
                            onUploadClick = { uploadTargetItem = item }
                        )
                    }

                    item {
                        Spacer(modifier = Modifier.height(24.dp))
                    }
                }
            }
        }
    }

    // Preview Modal for Files
    previewItem?.let { item ->
        val openExternal: () -> Unit = {
            try {
                val targetUri = item.uri ?: item.localFile?.let { file ->
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
                if (targetUri != null) {
                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(targetUri, item.mimeType.ifBlank { "*/*" })
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(viewIntent, "Open ${item.name}"))
                }
            } catch (e: Exception) {
                viewModel.showSnackbar("No app found to open ${item.name}")
            }
        }

        val isAudio = item.name.endsWith(".m4a", true) || item.name.endsWith(".mp3", true) || item.name.endsWith(".wav", true)
        val isText = previewText != null

        if (isText || isAudio || item.localFile != null) {
            FilePreviewDialog(
                fileName = item.name,
                filePath = item.id,
                fileSize = item.sizeBytes,
                contentType = item.mimeType,
                downloadUrl = null,
                previewContent = previewText ?: "{\n  \"fileName\": \"${item.name}\",\n  \"mimeType\": \"${item.mimeType}\",\n  \"sizeBytes\": ${item.sizeBytes}\n}",
                localFile = item.localFile,
                onDismiss = {
                    previewItem = null
                    previewText = null
                },
                onSaveOffline = {
                    scope.launch {
                        val cached = deviceFileManager.copyItemToTempFile(item)
                        if (cached != null) {
                            val offlineDir = File(context.filesDir, "offline_vault").apply { mkdirs() }
                            cached.copyTo(File(offlineDir, item.name), overwrite = true)
                            viewModel.showSnackbar("Saved ${item.name} to Offline Vault.")
                        }
                    }
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { previewItem = null },
                title = { Text(text = item.name, fontSize = 15.sp, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Type: ${item.mimeType}", fontSize = 12.sp)
                        Text("Size: ${formatBytes(item.sizeBytes)}", fontSize = 12.sp)
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        previewItem = null
                        openExternal()
                    }) {
                        Icon(imageVector = Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open With App")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { previewItem = null }) { Text("Close") }
                }
            )
        }
    }

    // Cloud Upload Destination Dialog (MEGA Drive vs Firebase Storage)
    uploadTargetItem?.let { item ->
        AlertDialog(
            onDismissRequest = { uploadTargetItem = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Upload to Cloud", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = "Choose where to sync \"${item.name}\" (${formatBytes(item.sizeBytes)}):",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = item
                        val folderPath = currentFolderPath.ifBlank { "Device" }
                        uploadTargetItem = null
                        viewModel.uploadDeviceFileAndIndex(folderPath, target)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SecurityAmber)
                ) {
                    Text("Firebase Bucket", color = Color(0xFF00202E), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { uploadTargetItem = null }) {
                        Text("Cancel")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        onClick = {
                            val target = item
                            uploadTargetItem = null
                            scope.launch {
                                val file = deviceFileManager.copyItemToTempFile(target)
                                if (file != null) {
                                    viewModel.uploadLocalFile(file = file, remoteName = target.name)
                                } else {
                                    viewModel.showSnackbar("Could not read ${target.name} for upload.")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = MegaRed)
                    ) {
                        Text("MEGA Drive", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }

    if (showWebConnectDialog) {
        val databaseId = stringResource(R.string.firestore_database_id)
        val uidText = currentUser?.uid ?: "<sign-in-required>"
        val emailText = currentUser?.email ?: "Not signed in"
        val collectionPath = "users/$uidText/deviceFiles"
        val portalHost = try {
            Uri.parse(webDashboardUrl).host ?: "megacloud-sync-sdk.vercel.app"
        } catch (_: Exception) {
            "megacloud-sync-sdk.vercel.app"
        }
        val copyPayload = buildString {
            appendLine("Web Portal URL: $webDashboardUrl")
            appendLine("Firebase Project ID: gen-lang-client-0558514707")
            appendLine("Firestore Database ID: $databaseId")
            appendLine("Storage Bucket: gen-lang-client-0558514707.firebasestorage.app")
            appendLine("Account Email: $emailText")
            appendLine("User UID: $uidText")
            append("Realtime Collection Path: $collectionPath")
        }

        AlertDialog(
            onDismissRequest = { showWebConnectDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Web Dashboard Sync Info", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Sign in on $portalHost with the same account ($emailText) to view synced mobile folders in real time via Firestore onSnapshot.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Portal: $webDashboardUrl", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = CyanPrimary)
                    Text("Project ID: gen-lang-client-0558514707", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Text("Database ID: $databaseId", fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    Text("Path: $collectionPath", fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = CyanPrimary)
                    Text(
                        text = "Tip: Add $portalHost to Firebase Console → Auth → Settings → Authorized domains so Google Sign-In works seamlessly on Vercel.",
                        fontSize = 11.sp,
                        color = SecurityGreen
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.copyToClipboard(copyPayload, "Web Sync Info")
                        showWebConnectDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                    modifier = Modifier.testTag("copy_web_connect_info_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = null,
                        tint = Color(0xFF00202E),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Info", color = Color(0xFF00202E), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { showWebConnectDialog = false }) {
                        Text("Close")
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    OutlinedButton(
                        onClick = {
                            showWebConnectDialog = false
                            viewModel.openWebDashboard(context)
                        },
                        modifier = Modifier.testTag("dialog_open_web_btn")
                    ) {
                        Text("Open Web")
                    }
                }
            }
        )
    }
}

@Composable
private fun FolderRootCard(
    root: DeviceFolderRoot,
    onOpen: () -> Unit,
    onRemove: (() -> Unit)?
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .testTag("folder_root_${root.displayName}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (root.isAppVault) SecurityAmber.copy(alpha = 0.16f) else CyanPrimary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (root.isAppVault) Icons.Default.FolderSpecial else Icons.Default.Folder,
                    contentDescription = null,
                    tint = if (root.isAppVault) SecurityAmber else CyanPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = root.displayName,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = root.subtitle,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (onRemove != null) {
                IconButton(
                    onClick = onRemove,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Remove Folder",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Open Folder",
                tint = CyanPrimary,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun DeviceFileRow(
    item: DeviceFileItem,
    syncedRecord: FirestoreDeviceFile?,
    onClick: () -> Unit,
    onUploadClick: () -> Unit
) {
    val isApk = item.name.endsWith(".apk", true)
    val isAudio = item.name.endsWith(".m4a", true) || item.name.endsWith(".mp3", true) || item.name.endsWith(".wav", true)
    val isImage = item.name.endsWith(".png", true) || item.name.endsWith(".jpg", true) || item.name.endsWith(".jpeg", true) || item.mimeType.startsWith("image/")
    val isDoc = item.name.endsWith(".pdf", true) || item.name.endsWith(".txt", true) || item.name.endsWith(".json", true)

    val dateStr = if (item.lastModifiedMs > 0L) {
        SimpleDateFormat("MMM dd, yyyy", Locale.US).format(Date(item.lastModifiedMs))
    } else ""

    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag("device_item_${item.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            item.isFolder -> CyanPrimary.copy(alpha = 0.16f)
                            isApk -> SecurityAmber.copy(alpha = 0.16f)
                            isAudio -> ElectricPurple.copy(alpha = 0.16f)
                            isImage -> SecurityGreen.copy(alpha = 0.16f)
                            isDoc -> MegaRed.copy(alpha = 0.14f)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        item.isFolder -> Icons.Default.Folder
                        isApk -> Icons.Default.Android
                        isAudio -> Icons.Default.Mic
                        isImage -> Icons.Default.Image
                        isDoc -> Icons.Default.Description
                        else -> Icons.AutoMirrored.Filled.InsertDriveFile
                    },
                    contentDescription = null,
                    tint = when {
                        item.isFolder -> CyanPrimary
                        isApk -> SecurityAmber
                        isAudio -> ElectricPurple
                        isImage -> SecurityGreen
                        isDoc -> MegaRed
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!item.isFolder) {
                        Spacer(modifier = Modifier.width(6.dp))
                        FileTagBadge(fileName = item.name)
                    }
                }
                Text(
                    text = if (item.isFolder) {
                        if (dateStr.isNotBlank()) "Folder • $dateStr" else "Folder"
                    } else {
                        val sizeStr = formatBytes(item.sizeBytes)
                        if (dateStr.isNotBlank()) "$sizeStr • $dateStr" else sizeStr
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!item.isFolder && syncedRecord != null) {
                    Spacer(modifier = Modifier.height(3.dp))
                    val (badgeText, badgeColor) = when {
                        syncedRecord.syncedToStorage -> "Cloud Ready" to SecurityGreen
                        syncedRecord.uploadRequested -> "Uploading for Web..." to SecurityAmber
                        else -> "Web Live" to CyanPrimary
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (syncedRecord.syncedToStorage) Icons.Default.CloudDone else Icons.Default.Language,
                            contentDescription = badgeText,
                            tint = badgeColor,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = badgeText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = badgeColor
                        )
                    }
                }
            }

            if (item.isFolder) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open Subfolder",
                    tint = CyanPrimary,
                    modifier = Modifier.size(22.dp)
                )
            } else {
                IconButton(
                    onClick = onClick,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = "Preview File",
                        tint = CyanPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onUploadClick,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = "Upload to Cloud",
                        tint = SecurityGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
