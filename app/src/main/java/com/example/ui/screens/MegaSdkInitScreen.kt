package com.example.ui.screens

import android.util.Patterns
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.model.MegaSdkInitState
import com.example.ui.theme.CyanPrimary
import com.example.ui.theme.MegaRed
import com.example.ui.theme.SecurityAmber
import com.example.ui.theme.SecurityGreen
import com.example.viewmodel.AppPulseViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SUPPORTED_PROVIDERS = listOf(
    "MEGA Cloud",
    "MEGA S4 / S3",
    "Custom WebDAV"
)

@Composable
fun MegaSdkInitScreen(
    viewModel: AppPulseViewModel,
    modifier: Modifier = Modifier
) {
    val account by viewModel.cloudAccount.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val initState by viewModel.megaSdkInitState.collectAsStateWithLifecycle()

    BackHandler {
        viewModel.navigateBackFromMegaSdkSetup()
    }

    var providerInput by rememberSaveable { mutableStateOf(account.provider) }
    var emailInput by rememberSaveable { mutableStateOf(account.email) }
    var sessionTokenInput by rememberSaveable { mutableStateOf(account.sessionToken) }
    var apiKeyInput by rememberSaveable { mutableStateOf(settings.apiKey) }
    var endpointInput by rememberSaveable { mutableStateOf(settings.liveEndpointUrl) }

    var syncWifiOnly by rememberSaveable { mutableStateOf(settings.syncOnWifiOnly) }
    var autoBackupReports by rememberSaveable { mutableStateOf(settings.autoBackupThreatReports) }
    var autoBackupHighRiskApks by rememberSaveable { mutableStateOf(settings.autoBackupHighRiskApks) }
    var clientSideAes by rememberSaveable { mutableStateOf(settings.clientSideAesEncryption) }

    var showToken by rememberSaveable { mutableStateOf(false) }
    var showApiKey by rememberSaveable { mutableStateOf(false) }
    var attemptedSubmit by rememberSaveable { mutableStateOf(false) }

    // Keep local form aligned if repository resets or hydrates from DataStore
    LaunchedEffect(account.provider, account.email, account.sessionToken, settings) {
        providerInput = account.provider
        emailInput = account.email
        sessionTokenInput = account.sessionToken
        apiKeyInput = settings.apiKey
        endpointInput = settings.liveEndpointUrl
        syncWifiOnly = settings.syncOnWifiOnly
        autoBackupReports = settings.autoBackupThreatReports
        autoBackupHighRiskApks = settings.autoBackupHighRiskApks
        clientSideAes = settings.clientSideAesEncryption
    }

    val isEmailValid = remember(emailInput) {
        val trimmed = emailInput.trim()
        trimmed.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()
    }
    val isTokenValid = remember(sessionTokenInput) {
        sessionTokenInput.trim().length >= 6
    }
    val isApiKeyValid = remember(apiKeyInput) {
        apiKeyInput.trim().isNotBlank()
    }
    val isEndpointValid = remember(endpointInput) {
        val trimmed = endpointInput.trim()
        trimmed.startsWith("https://", ignoreCase = true) ||
            trimmed.startsWith("http://", ignoreCase = true)
    }

    val isInitializing = initState is MegaSdkInitState.Initializing

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top Header & Back Button
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { viewModel.navigateBackFromMegaSdkSetup() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .testTag("mega_init_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Navigate back",
                            tint = CyanPrimary
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MEGA Cloud SDK Initialization",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Configure user credentials, endpoint & sync engine",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // SDK Initialization Status Card
            item {
                SdkStatusHeroCard(initState = initState)
            }

            // User Credentials Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("mega_credentials_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = null,
                                tint = CyanPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "User Credentials & Endpoint",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "Storage Provider",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SUPPORTED_PROVIDERS.forEach { provider ->
                                val selected = providerInput == provider
                                FilterChip(
                                    selected = selected,
                                    onClick = { providerInput = provider },
                                    label = {
                                        Text(
                                            text = provider,
                                            fontSize = 12.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = CyanPrimary.copy(alpha = 0.2f),
                                        selectedLabelColor = CyanPrimary
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("provider_chip_${provider.lowercase().replace("[^a-z0-9]".toRegex(), "_")}")
                                )
                            }
                        }

                        // Email Input
                        OutlinedTextField(
                            value = emailInput,
                            onValueChange = { emailInput = it },
                            label = { Text("Account Email / User ID") },
                            placeholder = { Text("user@mega.nz") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Email,
                                    contentDescription = null,
                                    tint = CyanPrimary
                                )
                            },
                            singleLine = true,
                            isError = attemptedSubmit && !isEmailValid,
                            supportingText = if (attemptedSubmit && !isEmailValid) {
                                { Text("Enter a valid email address (e.g. user@mega.nz).") }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mega_email_input")
                        )

                        // Session Token / Master Key
                        OutlinedTextField(
                            value = sessionTokenInput,
                            onValueChange = { sessionTokenInput = it },
                            label = { Text("Session Token / Master Key") },
                            placeholder = { Text("Minimum 6 characters") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Password,
                                    contentDescription = null,
                                    tint = CyanPrimary
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showToken = !showToken },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("mega_token_visibility_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showToken) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showToken) "Hide session token" else "Show session token"
                                    )
                                }
                            },
                            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            isError = attemptedSubmit && !isTokenValid,
                            supportingText = if (attemptedSubmit && !isTokenValid) {
                                { Text("Session token must be at least 6 characters.") }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mega_token_input")
                        )

                        // SDK API Key
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text("MEGA SDK App / API Key") },
                            placeholder = { Text("apppulse-mega-v3-enterprise") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Key,
                                    contentDescription = null,
                                    tint = CyanPrimary
                                )
                            },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showApiKey = !showApiKey },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("mega_apikey_visibility_btn")
                                ) {
                                    Icon(
                                        imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showApiKey) "Hide API key" else "Show API key"
                                    )
                                }
                            },
                            visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            singleLine = true,
                            isError = attemptedSubmit && !isApiKeyValid,
                            supportingText = if (attemptedSubmit && !isApiKeyValid) {
                                { Text("SDK API key cannot be empty.") }
                            } else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mega_apikey_input")
                        )

                        // Live Endpoint URL
                        OutlinedTextField(
                            value = endpointInput,
                            onValueChange = { endpointInput = it },
                            label = { Text("Live SDK Endpoint URL") },
                            placeholder = { Text("https://g.api.mega.co.nz/cs") },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Link,
                                    contentDescription = null,
                                    tint = CyanPrimary
                                )
                            },
                            singleLine = true,
                            isError = attemptedSubmit && !isEndpointValid,
                            supportingText = if (attemptedSubmit && !isEndpointValid) {
                                { Text("Endpoint URL must start with https:// or http://") }
                            } else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("mega_endpoint_input")
                        )
                    }
                }
            }

            // Sync Preferences Card
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline,
                            RoundedCornerShape(16.dp)
                        )
                        .testTag("mega_sync_prefs_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Security,
                                contentDescription = null,
                                tint = SecurityGreen,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sync & Encryption Preferences",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        SdkPreferenceToggleRow(
                            icon = Icons.Default.Wifi,
                            iconTint = CyanPrimary,
                            title = "Sync on Wi-Fi Only",
                            subtitle = "Defer large APK and archive uploads on cellular data",
                            checked = syncWifiOnly,
                            onCheckedChange = { syncWifiOnly = it },
                            testTag = "pref_wifi_only_switch"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        SdkPreferenceToggleRow(
                            icon = Icons.Default.Security,
                            iconTint = SecurityGreen,
                            title = "Auto-Backup Threat Reports",
                            subtitle = "Automatically upload scan JSON reports to /Security_Audits",
                            checked = autoBackupReports,
                            onCheckedChange = { autoBackupReports = it },
                            testTag = "pref_auto_reports_switch"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        SdkPreferenceToggleRow(
                            icon = Icons.Default.Android,
                            iconTint = SecurityAmber,
                            title = "Auto-Backup High-Risk APKs",
                            subtitle = "Mirror critical-risk APKs to encrypted /APK_Vault",
                            checked = autoBackupHighRiskApks,
                            onCheckedChange = { autoBackupHighRiskApks = it },
                            testTag = "pref_auto_apks_switch"
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

                        SdkPreferenceToggleRow(
                            icon = Icons.Default.Lock,
                            iconTint = SecurityGreen,
                            title = "Client-Side Zero-Knowledge AES-256",
                            subtitle = "Encrypt file payloads locally before SDK transmission",
                            checked = clientSideAes,
                            onCheckedChange = { clientSideAes = it },
                            testTag = "pref_aes_encryption_switch"
                        )
                    }
                }
            }

            // Initialize & Reset Buttons
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Button(
                        onClick = {
                            attemptedSubmit = true
                            viewModel.initializeMegaSdk(
                                provider = providerInput,
                                email = emailInput,
                                sessionToken = sessionTokenInput,
                                apiKey = apiKeyInput,
                                liveEndpointUrl = endpointInput,
                                syncOnWifiOnly = syncWifiOnly,
                                autoBackupThreatReports = autoBackupReports,
                                autoBackupHighRiskApks = autoBackupHighRiskApks,
                                clientSideAesEncryption = clientSideAes
                            )
                        },
                        enabled = !isInitializing,
                        colors = ButtonDefaults.buttonColors(containerColor = CyanPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("init_mega_sdk_btn")
                    ) {
                        if (isInitializing) {
                            CircularProgressIndicator(
                                color = Color(0xFF00202E),
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Initializing MEGA SDK...",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00202E)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.RocketLaunch,
                                contentDescription = null,
                                tint = Color(0xFF00202E),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Initialize & Save SDK",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF00202E)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            attemptedSubmit = false
                            viewModel.resetMegaSdkConfiguration()
                        },
                        enabled = !isInitializing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("reset_mega_sdk_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = null,
                            tint = MegaRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Reset Defaults",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MegaRed
                        )
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SdkStatusHeroCard(initState: MegaSdkInitState) {
    val (borderColor, badgeColor, statusTitle, statusSubtitle, statusIcon) = when (initState) {
        MegaSdkInitState.Idle -> StatusVisuals(
            borderColor = CyanPrimary.copy(alpha = 0.45f),
            badgeColor = CyanPrimary,
            title = "READY TO INITIALIZE",
            subtitle = "Verify credentials and sync policies to initialize the MEGA SDK client.",
            icon = Icons.Default.CloudQueue
        )

        MegaSdkInitState.Initializing -> StatusVisuals(
            borderColor = SecurityAmber.copy(alpha = 0.6f),
            badgeColor = SecurityAmber,
            title = "INITIALIZING SDK",
            subtitle = "Validating credentials, cipher mode, and endpoint reachability...",
            icon = Icons.Default.CloudQueue
        )

        is MegaSdkInitState.Initialized -> {
            val timestamp = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.US)
                .format(Date(initState.initializedAtMs))
            val reachText = if (initState.reachable) {
                "Verified (${initState.latencyMs} ms)"
            } else {
                "Offline Standby (Saved)"
            }
            StatusVisuals(
                borderColor = SecurityGreen.copy(alpha = 0.6f),
                badgeColor = SecurityGreen,
                title = "SDK INITIALIZED • ${initState.provider.uppercase()}",
                subtitle = "Host: ${initState.endpointHost} • $reachText\n" +
                    "Session: ${initState.sessionId} • AES-256: ${if (initState.encrypted) "ON" else "OFF"} • $timestamp",
                icon = Icons.Default.CloudDone
            )
        }

        is MegaSdkInitState.Error -> StatusVisuals(
            borderColor = MegaRed.copy(alpha = 0.7f),
            badgeColor = MegaRed,
            title = "INITIALIZATION FAILED",
            subtitle = initState.message,
            icon = Icons.Default.ErrorOutline
        )
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .testTag("mega_sdk_status_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(badgeColor.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                if (initState is MegaSdkInitState.Initializing) {
                    CircularProgressIndicator(
                        color = badgeColor,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier.size(22.dp)
                    )
                } else {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = statusTitle,
                        tint = badgeColor,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(badgeColor)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = statusTitle,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = badgeColor,
                        fontFamily = FontFamily.Monospace
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusSubtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (initState is MegaSdkInitState.Initialized) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "SDK Active",
                    tint = SecurityGreen,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

private data class StatusVisuals(
    val borderColor: Color,
    val badgeColor: Color,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

@Composable
private fun SdkPreferenceToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CyanPrimary,
                checkedTrackColor = CyanPrimary.copy(alpha = 0.3f)
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
