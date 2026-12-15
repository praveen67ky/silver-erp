package com.example.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.HeritageCrimsonButton
import com.example.ui.components.heritageCardBorder
import com.example.ui.components.heritageCardContainerBrush
import com.example.ui.localization.AppLanguage
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FolderOpen
import com.example.data.backup.BackupFileInfo
import com.example.data.backup.GoogleDriveAccountState
import com.example.ui.localization.LocalAppStrings
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.GoldAntique
import com.example.ui.theme.GoldChampagne
import com.example.ui.theme.HeritageCharcoal
import com.example.ui.theme.HeritageCharcoalDeep
import com.example.ui.theme.adaptiveGoldColor
import com.example.ui.theme.adaptiveReturnColor
import com.example.ui.viewmodel.User

@Composable
fun SettingsScreen(
    currentUser: User?,
    currentLanguage: AppLanguage,
    currentThemeMode: AppThemeMode,
    isDarkTheme: Boolean,
    onToggleLanguage: () -> Unit,
    onSelectLanguage: (AppLanguage) -> Unit,
    onToggleDarkMode: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onLogout: () -> Unit,
    backupInfo: BackupFileInfo? = null,
    backupMessage: String? = null,
    googleDriveState: GoogleDriveAccountState? = null,
    onExportBackup: (() -> Unit)? = null,
    onRestoreBackup: (() -> Unit)? = null,
    onExportToUri: ((android.net.Uri) -> Unit)? = null,
    onImportFromUri: ((android.net.Uri) -> Unit)? = null,
    onConnectGoogleDrive: ((String) -> Unit)? = null,
    onDisconnectGoogleDrive: (() -> Unit)? = null,
    onSyncToGoogleDriveNow: (() -> Unit)? = null,
    onRestoreFromGoogleDriveNow: (() -> Unit)? = null,
    onClearBackupMessage: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val returnColor = adaptiveReturnColor()
    val goldColor = adaptiveGoldColor()
    val subtleTextColor = MaterialTheme.colorScheme.onSurfaceVariant

    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportToUri?.invoke(uri)
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportFromUri?.invoke(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // User Profile Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = heritageCardBorder()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = heritageCardContainerBrush())
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(
                            brush = Brush.verticalGradient(listOf(HeritageCharcoal, HeritageCharcoalDeep))
                        )
                        .border(1.5.dp, Brush.linearGradient(listOf(GoldChampagne, GoldAntique)), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = GoldChampagne,
                        modifier = Modifier.size(30.dp)
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column {
                    Text(
                        text = currentUser?.name ?: "Silver Wholesale Manager",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = currentUser?.email ?: "admin@silvererp.com",
                        style = MaterialTheme.typography.bodyMedium,
                        color = subtleTextColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = currentUser?.role ?: "Admin Owner",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Appearance & Dark Mode Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = heritageCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = heritageCardContainerBrush())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                            contentDescription = null,
                            tint = goldColor
                        )
                        Column {
                            Text(
                                text = strings.themeTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = strings.themeCurrentSubtitle(currentThemeMode, isDarkTheme),
                                style = MaterialTheme.typography.bodySmall,
                                color = subtleTextColor
                            )
                        }
                    }

                    Switch(
                        checked = isDarkTheme,
                        onCheckedChange = { onToggleDarkMode() }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppThemeMode.entries.forEach { mode ->
                        val selected = currentThemeMode == mode
                        val label = when (mode) {
                            AppThemeMode.SYSTEM -> strings.themeModeSystem
                            AppThemeMode.LIGHT -> strings.themeModeLight
                            AppThemeMode.DARK -> strings.themeModeDark
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectThemeMode(mode) },
                            label = {
                                Text(
                                    text = label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Language Toggle Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = heritageCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = heritageCardContainerBrush())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = goldColor
                    )
                    Column {
                        Text(
                            text = strings.languageTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.languageSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = subtleTextColor
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    AppLanguage.entries.forEach { lang ->
                        val selected = currentLanguage == lang
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectLanguage(lang) },
                            label = {
                                Text(
                                    text = lang.nativeName,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                HeritageCrimsonButton(
                    text = strings.toggleLanguageButton,
                    icon = Icons.Default.Translate,
                    onClick = onToggleLanguage,
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 10.dp
                )
            }
        }

        // Local SQLite Database Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = heritageCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = heritageCardContainerBrush())
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        tint = returnColor
                    )
                    Text(
                        text = strings.localStorageTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                

                Spacer(modifier = Modifier.height(10.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Database Name: silver_erp_database",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            color = subtleTextColor
                        )
                        Text(
                            text = "Engine: Android Room SQLite (100% Offline)",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = goldColor
                        )
                        Text(
                            text = "Image Directory: app_images (Compressed file://)",
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 12.sp,
                            color = subtleTextColor
                        )
                    }
                }
            }
        }

        // Auto JSON Backup & Data Recovery Card
        var showRestoreDialog by remember { mutableStateOf(false) }

        if (showRestoreDialog) {
            AlertDialog(
                onDismissRequest = { showRestoreDialog = false },
                title = { Text(text = strings.restoreConfirmTitle, fontWeight = FontWeight.Bold) },
                text = { Text(text = strings.restoreConfirmMessage) },
                confirmButton = {
                    Button(
                        onClick = {
                            showRestoreDialog = false
                            onRestoreBackup?.invoke()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = goldColor)
                    ) {
                        Text("Restore", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showRestoreDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = heritageCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = heritageCardContainerBrush())
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Storage,
                        contentDescription = null,
                        tint = goldColor
                    )
                    Text(
                        text = strings.backupSectionTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = strings.backupSectionSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtleTextColor,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                )

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = returnColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = strings.backupAutoStatusLabel,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = returnColor
                            )
                        }

                        if (backupInfo != null) {
                            Text(
                                text = "${strings.backupPathLabel} ${backupInfo.filePath}",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = subtleTextColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${strings.lastBackupDateLabel} ${backupInfo.formattedDate} (${backupInfo.fileSizeFormatted})",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = strings.backupStatsLabel(
                                    backupInfo.shopCount,
                                    backupInfo.productCount,
                                    backupInfo.transactionCount,
                                    backupInfo.imageCount
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = goldColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (!backupMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = goldColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = backupMessage,
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { onClearBackupMessage?.invoke() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("OK", fontSize = 12.sp)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onExportBackup?.invoke() },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = strings.exportBackupButton,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = { showRestoreDialog = true },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = goldColor)
                    ) {
                        Text(
                            text = strings.restoreBackupButton,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            createDocumentLauncher.launch("silver_erp_backup_${System.currentTimeMillis()}.json")
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = strings.exportCustomFolderButton,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            openDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = strings.importCustomFileButton,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Google Drive Cloud Backup Card
        var showConnectDriveDialog by remember { mutableStateOf(false) }
        var googleEmailInput by remember { mutableStateOf("") }

        if (showConnectDriveDialog) {
            AlertDialog(
                onDismissRequest = { showConnectDriveDialog = false },
                title = { Text(text = strings.enterGoogleEmailTitle, fontWeight = FontWeight.Bold) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(text = strings.enterGoogleEmailMsg, style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(
                            value = googleEmailInput,
                            onValueChange = { googleEmailInput = it },
                            label = { Text(strings.googleEmailLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (googleEmailInput.isNotBlank()) {
                                showConnectDriveDialog = false
                                onConnectGoogleDrive?.invoke(googleEmailInput)
                            }
                        },
                        enabled = googleEmailInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = goldColor)
                    ) {
                        Text(strings.connectButton, color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showConnectDriveDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = heritageCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = heritageCardContainerBrush())
                    .padding(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = goldColor
                    )
                    Text(
                        text = strings.googleDriveTitle,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = strings.googleDriveSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtleTextColor,
                    modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
                )

                val driveState = googleDriveState ?: GoogleDriveAccountState()

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (driveState.isConnected) Icons.Default.CheckCircle else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (driveState.isConnected) returnColor else subtleTextColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (driveState.isConnected) strings.googleDriveConnectedStatus(driveState.userEmail) else strings.googleDriveNotConnectedStatus,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (driveState.isConnected) returnColor else subtleTextColor
                            )
                        }

                        if (driveState.isConnected) {
                            Text(
                                text = "${strings.googleDriveLastSyncLabel} ${driveState.lastSyncTime}",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Cloud Backup File: ${driveState.cloudFileName} (${driveState.cloudFileSize})",
                                style = MaterialTheme.typography.bodySmall,
                                fontSize = 11.sp,
                                color = goldColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (!driveState.isConnected) {
                    Button(
                        onClick = {
                            googleEmailInput = ""
                            showConnectDriveDialog = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = goldColor)
                    ) {
                        Text(
                            text = strings.connectDriveButton,
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onSyncToGoogleDriveNow?.invoke() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = strings.syncDriveNowButton,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Button(
                            onClick = { onRestoreFromGoogleDriveNow?.invoke() },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = goldColor)
                        ) {
                            Text(
                                text = strings.restoreDriveNowButton,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = Color.Black,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    TextButton(
                        onClick = { onDisconnectGoogleDrive?.invoke() },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            text = strings.disconnectDriveButton,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }

        // Pure Weight Formula Reference Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = heritageCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = heritageCardContainerBrush())
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Calculate,
                        contentDescription = null,
                        tint = goldColor
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = strings.formulaCardTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = strings.formulaCardEquation,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = goldColor,
                        modifier = Modifier.padding(12.dp)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = strings.formulaCardHold,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtleTextColor
                )
            }
        }

        // Actions List
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            border = heritageCardBorder()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(brush = heritageCardContainerBrush())
            ) {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(strings.systemVersionTitle) },
                    supportingContent = { Text("KKY v1.0.0 (Kotlin + Room + Compose)") },
                    leadingContent = {
                        Icon(imageVector = Icons.Default.Info, contentDescription = null, tint = goldColor)
                    }
                )

                HorizontalDivider()

                ListItem(
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    headlineContent = { Text(strings.signOutTitle, color = MaterialTheme.colorScheme.error) },
                    leadingContent = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = onLogout,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(strings.logoutButton)
                }
            }
        }
    }
}
