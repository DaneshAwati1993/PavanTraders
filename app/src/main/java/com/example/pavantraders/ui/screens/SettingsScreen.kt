
package com.example.pavantraders.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.pavantraders.data.backup.DatabaseBackupManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val backupManager = remember {
        DatabaseBackupManager(context)
    }

    var backupUri by remember {
        mutableStateOf<Uri?>(null)
    }

    var isWorking by remember {
        mutableStateOf(false)
    }

    var showRestoreConfirmation by remember {
        mutableStateOf(false)
    }

    var statusMessage by remember {
        mutableStateOf("")
    }

    var lastAutomaticBackup by remember {
        mutableStateOf<Long?>(null)
    }

    var isCheckingBackup by remember {
        mutableStateOf(true)
    }

    // Check notification permission.
    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < 33 ||
                    ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
        )
    }

    // Request notification permission when the user taps the button.
    val notificationPermissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->

            hasNotificationPermission = granted

            statusMessage = if (granted) {
                "Notification permission enabled. Weekly backup reminders can now be displayed."
            } else {
                "Notification permission was not granted. Enable notifications in Android app settings to receive weekly reminders."
            }
        }

    fun refreshAutomaticBackupStatus() {

        scope.launch {

            isCheckingBackup = true

            lastAutomaticBackup = withContext(Dispatchers.IO) {

                val directory = File(
                    context.getExternalFilesDir(null)
                        ?: context.filesDir,
                    "PavanTradersBackups"
                )

                directory.listFiles { file ->
                    file.isFile &&
                            file.name.startsWith("PAVAN_TRADERS_AUTO_") &&
                            file.name.endsWith(".db") &&
                            file.length() > 0
                }?.maxByOrNull {
                    it.lastModified()
                }?.lastModified()
            }

            isCheckingBackup = false
        }
    }

    LaunchedEffect(Unit) {
        refreshAutomaticBackupStatus()
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            "application/octet-stream"
        )
    ) { uri ->

        if (uri != null) {

            scope.launch {

                isWorking = true
                statusMessage = "Creating backup..."

                val result = backupManager.createBackup(uri)

                result.onSuccess {

                    backupUri = uri
                    statusMessage = "Backup created successfully."

                    Toast.makeText(
                        context,
                        "Backup created successfully",
                        Toast.LENGTH_LONG
                    ).show()

                    refreshAutomaticBackupStatus()
                }

                result.onFailure { error ->

                    statusMessage =
                        "Backup failed: ${error.localizedMessage ?: "Unknown error"}"
                }

                isWorking = false
            }
        }
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->

        if (uri != null) {

            scope.launch {

                isWorking = true
                statusMessage = "Validating and restoring backup..."

                val result = backupManager.restoreBackup(uri)

                result.onSuccess {

                    backupUri = null

                    statusMessage =
                        "Database restored successfully. Please verify your business records."

                    refreshAutomaticBackupStatus()
                }

                result.onFailure { error ->

                    statusMessage =
                        "Restore failed: ${error.localizedMessage ?: "Unknown error"}"
                }

                isWorking = false
            }
        }
    }

    if (showRestoreConfirmation) {

        AlertDialog(
            onDismissRequest = {
                showRestoreConfirmation = false
            },
            title = {
                Text(
                    "Restore Database?",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    "Restoring a backup will replace your current business " +
                            "data with the data in the selected backup file. " +
                            "Please make sure you have a recent backup of your current data."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRestoreConfirmation = false
                        restoreLauncher.launch(arrayOf("*/*"))
                    }
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRestoreConfirmation = false
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    val backupTimeText = lastAutomaticBackup?.let { time ->

        SimpleDateFormat(
            "dd MMM yyyy, hh:mm a",
            Locale.getDefault()
        ).format(Date(time))
    }

    val backupIsOld = lastAutomaticBackup?.let { time ->

        System.currentTimeMillis() - time > 48 * 60 * 60 * 1000L

    } ?: false

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {

        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Manage your business data and database backups.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider()

        // Notification permission section.
        if (Build.VERSION.SDK_INT >= 33) {

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    Icon(
                        imageVector = Icons.Default.Backup,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )

                    Text(
                        text = "Weekly Backup Reminder",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    if (hasNotificationPermission) {

                        Text(
                            text = "Notification permission is enabled. Weekly backup reminders can be displayed.",
                            color = MaterialTheme.colorScheme.primary
                        )

                    } else {

                        Text(
                            text = "Allow notifications so the app can remind you to create and share your weekly business database backup."
                        )

                        Button(
                            onClick = {

                                notificationPermissionLauncher.launch(
                                    Manifest.permission.POST_NOTIFICATIONS
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Enable Notifications")
                        }
                    }
                }
            }
        }

        // Automatic backup status.
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Icon(
                    imageVector = Icons.Default.Backup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = "Automatic Backup Status",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                when {

                    isCheckingBackup -> {
                        Text("Checking automatic backup...")
                    }

                    lastAutomaticBackup == null -> {

                        Text(
                            text = "No automatic backup found yet. " +
                                    "The daily backup will run when Android schedules it.",
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    backupIsOld -> {

                        Text(
                            text = "Warning: Your latest automatic backup may be outdated.",
                            color = MaterialTheme.colorScheme.error
                        )

                        Text("Last automatic backup: $backupTimeText")
                    }

                    else -> {

                        Text(
                            text = "Your automatic backup is recent.",
                            color = MaterialTheme.colorScheme.primary
                        )

                        Text("Last automatic backup: $backupTimeText")
                    }
                }

                OutlinedButton(
                    onClick = {
                        refreshAutomaticBackupStatus()
                    },
                    enabled = !isCheckingBackup,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Refresh Backup Status")
                }

                Text(
                    text = "Automatic backups are stored locally on this device. " +
                            "Android may delay scheduled backups due to battery or system restrictions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Manual backup section.
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Icon(
                    imageVector = Icons.Default.Backup,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = "Create Database Backup",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Save all products, parties, purchases, sales, " +
                            "stock records, stock movements, ledgers and cash-flow entries."
                )

                Button(
                    onClick = {

                        val timestamp = SimpleDateFormat(
                            "yyyyMMdd_HHmmss",
                            Locale.getDefault()
                        ).format(Date())

                        backupLauncher.launch(
                            "PAVAN_TRADERS_BACKUP_$timestamp.db"
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isWorking
                ) {

                    Icon(
                        Icons.Default.CloudUpload,
                        contentDescription = null
                    )

                    Spacer(Modifier.width(8.dp))

                    Text("Create Backup")
                }
            }
        }

        // Share section.
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = "Share Database Backup",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = if (backupUri != null) {
                        "Your latest manual backup is ready to share."
                    } else {
                        "Create a manual backup first. You can then share it using WhatsApp, Gmail or another app."
                    }
                )

                OutlinedButton(
                    onClick = {

                        val uri = backupUri

                        if (uri != null) {

                            try {

                                val shareIntent = Intent(
                                    Intent.ACTION_SEND
                                ).apply {

                                    type = "application/octet-stream"

                                    putExtra(
                                        Intent.EXTRA_STREAM,
                                        uri
                                    )

                                    addFlags(
                                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    )
                                }

                                context.startActivity(
                                    Intent.createChooser(
                                        shareIntent,
                                        "Share PAVAN TRADER'S Backup"
                                    )
                                )

                            } catch (e: Exception) {

                                statusMessage =
                                    "Unable to share backup: ${e.localizedMessage}"
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = backupUri != null && !isWorking
                ) {

                    Icon(
                        Icons.Default.Share,
                        contentDescription = null
                    )

                    Spacer(Modifier.width(8.dp))

                    Text("Share Backup")
                }
            }
        }

        // Restore section.
        Card(
            modifier = Modifier.fillMaxWidth()
        ) {

            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                Icon(
                    imageVector = Icons.Default.Restore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )

                Text(
                    text = "Restore Database",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = "Select a previously created PAVAN TRADER'S database backup. " +
                            "The backup will be validated before restoration."
                )

                OutlinedButton(
                    onClick = {
                        showRestoreConfirmation = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isWorking
                ) {

                    Icon(
                        Icons.Default.Restore,
                        contentDescription = null
                    )

                    Spacer(Modifier.width(8.dp))

                    Text("Restore Backup")
                }
            }
        }

        if (isWorking) {

            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (statusMessage.isNotBlank()) {

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer
                )
            ) {

                Text(
                    text = statusMessage,
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Text(
            text = "Important: Keep backup files in a safe location. " +
                    "Restoring a backup replaces the current database.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }
}
