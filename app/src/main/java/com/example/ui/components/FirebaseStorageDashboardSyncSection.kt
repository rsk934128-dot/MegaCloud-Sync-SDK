package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.FirebaseStorageItem
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.ElectricPurple
import com.example.ui.theme.MegaRed
import com.example.ui.theme.SecurityAmber
import com.example.ui.theme.SecurityGreen
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dashboard UI component displaying:
 * 1. Current real-time synchronization status of files with Firebase Storage
 * 2. Visual animated progress bar & glowing sync state
 * 3. Telemetry metrics (total bucket storage, items synced, sync health)
 * 4. List of recently synced files with interactive preview, tags, and quick-action shortcuts
 */
@Composable
fun FirebaseStorageDashboardSyncSection(
    items: List<FirebaseStorageItem>,
    isSyncing: Boolean,
    bucketName: String,
    isCloudOnline: Boolean,
    onRefreshSync: () -> Unit,
    onViewAllFiles: () -> Unit,
    onPreviewItem: (FirebaseStorageItem) -> Unit,
    onQuickUpload: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fileItems = remember(items) {
        items.filter { !it.isFolder }.sortedByDescending { it.updatedEpochMs }
    }
    val recentFiles = remember(fileItems) { fileItems.take(5) }
    val totalSyncedBytes = remember(fileItems) { fileItems.sumOf { it.sizeBytes } }

    // Quota baseline: 5 GB for standard Firebase Storage Free Tier
    val totalQuotaBytes = 5_368_709_120L
    val storageRatio = (totalSyncedBytes.toFloat() / totalQuotaBytes.toFloat()).coerceIn(0f, 1f)

    // Animated progress state
    val animatedProgress by animateFloatAsState(
        targetValue = if (isSyncing) 0.65f else storageRatio.coerceAtLeast(0.04f),
        animationSpec = tween(durationMillis = 700, easing = FastOutSlowInEasing),
        label = "firebase_storage_progress_anim"
    )

    // Pulse & Rotation animations for active sync
    val infiniteTransition = rememberInfiniteTransition(label = "firebase_sync_animations")

    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.05f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "firebase_pulse_scale"
    )

    val rotateAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "firebase_rotate_angle"
    )

    val shimmerOffset by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "firebase_shimmer_offset"
    )

    // Animated text ticker for secondary status messaging
    var tickerIndex by remember { mutableIntStateOf(0) }
    LaunchedEffect(isSyncing, items.size) {
        while (true) {
            delay(3200)
            tickerIndex = (tickerIndex + 1) % 3
        }
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.5.dp,
                if (isSyncing) CyanPrimary.copy(alpha = 0.6f) else SecurityAmber.copy(alpha = 0.4f),
                RoundedCornerShape(18.dp)
            )
            .testTag("firebase_storage_dashboard_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row: Status Icon, Title, Animated Sync Badge & Refresh Button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (isSyncing) CyanPrimary.copy(alpha = 0.18f) else SecurityAmber.copy(alpha = 0.18f)
                        )
                        .border(
                            1.dp,
                            if (isSyncing) CyanPrimary.copy(alpha = 0.5f) else SecurityAmber.copy(alpha = 0.4f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isSyncing) Icons.Default.CloudUpload else Icons.Default.Cloud,
                        contentDescription = "Firebase Storage Sync Status",
                        tint = if (isSyncing) CyanPrimary else SecurityAmber,
                        modifier = Modifier
                            .size(24.dp)
                            .scale(if (isSyncing) pulseScale else 1f)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Firebase Storage Sync",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        // Real-Time Animated Sync Badge
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (isSyncing) CyanPrimary.copy(alpha = 0.2f) else SecurityGreen.copy(alpha = 0.2f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                if (isSyncing) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = null,
                                        tint = CyanPrimary,
                                        modifier = Modifier
                                            .size(10.dp)
                                            .rotate(rotateAngle)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(SecurityGreen)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = if (isSyncing) "SYNCING..." else if (isCloudOnline) "CONNECTED" else "VAULT READY",
                                    color = if (isSyncing) CyanPrimary else SecurityGreen,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }

                    // Secondary Subtitle with Animated Ticker
                    AnimatedContent(
                        targetState = if (isSyncing) {
                            "Syncing files with remote storage bucket..."
                        } else {
                            when (tickerIndex) {
                                0 -> "${fileItems.size} files verified in $bucketName"
                                1 -> "Stored: ${formatBytes(totalSyncedBytes)} of ${formatBytes(totalQuotaBytes)}"
                                else -> "AES-256 Cloud Encrypted • Auto-Sync Active"
                            }
                        },
                        transitionSpec = {
                            (slideInVertically { height -> height } + fadeIn()) togetherWith
                                    (slideOutVertically { height -> -height } + fadeOut())
                        },
                        label = "firebase_storage_ticker"
                    ) { animatedSubtitle ->
                        Text(
                            text = animatedSubtitle,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1
                        )
                    }
                }

                // Interactive Refresh Button
                IconButton(
                    onClick = onRefreshSync,
                    modifier = Modifier.testTag("refresh_firebase_storage_sync_btn")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = CyanPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh Firebase Storage",
                            tint = CyanPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Synchronization Progress Indicator Bar with Gradient Shimmer
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag("firebase_storage_progress_indicator")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(animatedProgress)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (isSyncing) {
                                Brush.horizontalGradient(
                                    colors = listOf(CyanPrimary, ElectricPurple, CyanPrimary),
                                    startX = shimmerOffset * 400f,
                                    endX = (shimmerOffset + 1f) * 400f
                                )
                            } else {
                                Brush.horizontalGradient(
                                    listOf(SecurityAmber, CyanPrimary)
                                )
                            }
                        )
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Telemetry Status Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSyncing) "Real-time sync in progress" else "Storage Usage: ${(storageRatio * 100).coerceAtLeast(0.1f).formatPercent()}% of 5GB",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${formatBytes(totalSyncedBytes)} Synced",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = CyanPrimary
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Header for Recently Synced Files
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CloudDone,
                        contentDescription = null,
                        tint = SecurityGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Recently Synced Files",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${recentFiles.size}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = CyanPrimary
                        )
                    }
                }

                TextButton(
                    onClick = onViewAllFiles,
                    modifier = Modifier.testTag("view_all_firebase_files_btn")
                ) {
                    Text(
                        text = "View All",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = CyanPrimary
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = CyanPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // List of Recently Synced Files
            if (recentFiles.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Cloud,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "No files synced to Firebase Storage yet",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    recentFiles.forEach { fileItem ->
                        RecentFirebaseFileItemRow(
                            item = fileItem,
                            onClick = { onPreviewItem(fileItem) }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick Operations Footer Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onQuickUpload,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_firebase_upload_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Upload File", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = onViewAllFiles,
                    colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_explore_bucket_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = Color(0xFF00202E),
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Open Bucket",
                        color = Color(0xFF00202E),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentFirebaseFileItemRow(
    item: FirebaseStorageItem,
    onClick: () -> Unit
) {
    val isApk = item.name.endsWith(".apk", ignoreCase = true)
    val isJson = item.name.endsWith(".json", ignoreCase = true)
    val isAudio = item.name.endsWith(".m4a", true) || item.name.endsWith(".mp3", true) || item.name.endsWith(".wav", true)
    val dateStr = SimpleDateFormat("MMM dd, HH:mm", Locale.US).format(Date(item.updatedEpochMs))

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("recent_synced_file_${item.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        when {
                            isApk -> SecurityAmber.copy(alpha = 0.15f)
                            isJson -> MegaRed.copy(alpha = 0.15f)
                            isAudio -> SecurityGreen.copy(alpha = 0.15f)
                            else -> CyanPrimary.copy(alpha = 0.15f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = when {
                        isApk -> Icons.Default.Android
                        isJson -> Icons.Default.Security
                        isAudio -> Icons.Default.Mic
                        else -> Icons.AutoMirrored.Filled.InsertDriveFile
                    },
                    contentDescription = null,
                    tint = when {
                        isApk -> SecurityAmber
                        isJson -> MegaRed
                        isAudio -> SecurityGreen
                        else -> CyanPrimary
                    },
                    modifier = Modifier.size(18.dp)
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    FileTagBadge(fileName = item.name)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatBytes(item.sizeBytes),
                        fontSize = 10.sp,
                        color = CyanPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = " • $dateStr",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(
                onClick = onClick,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = "Preview file",
                    tint = CyanPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

private fun Float.formatPercent(): String {
    return String.format(Locale.US, "%.1f", this)
}
