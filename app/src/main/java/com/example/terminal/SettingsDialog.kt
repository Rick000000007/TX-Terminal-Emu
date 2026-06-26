package com.example.terminal

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Info
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showCrashReports by remember { mutableStateOf(false) }
    var showPackageManager by remember { mutableStateOf(false) }

    var showTerminalSettings by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (showCrashReports) {
                CrashReportsScreen(onBack = { showCrashReports = false })
            } else if (showPackageManager) {
                PackageManagerScreen(onBack = { showPackageManager = false })
            } else if (showTerminalSettings) {
                TerminalSettingsScreen(onBack = { showTerminalSettings = false })
            } else {
                Column {
                    TopAppBar(
                        title = { Text("Settings") },
                        navigationIcon = {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Close")
                            }
                        }
                    )
                    ListItem(
                        headlineContent = { Text("Terminal Appearance") },
                        supportingContent = { Text("Cursor style, scrollback limit, and other terminal settings") },
                        modifier = Modifier.clickable { showTerminalSettings = true }
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text("Crash Reports") },
                        supportingContent = { Text("View diagnostic logs and export data") },
                        modifier = Modifier.clickable { showCrashReports = true }
                    )
                    HorizontalDivider()
                    ListItem(
                        headlineContent = { Text("Package Manager") },
                        supportingContent = { Text("Configure repositories, update index, manage cache and installed packages") },
                        modifier = Modifier.clickable { showPackageManager = true }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val sharedPrefs = remember { context.getSharedPreferences("terminal_prefs", Context.MODE_PRIVATE) }
    var cursorStyle by remember { mutableStateOf(sharedPrefs.getString("cursor_style", "BAR") ?: "BAR") }
    var scrollbackLimit by remember { mutableStateOf(sharedPrefs.getInt("scrollback_limit", 10000).toString()) }

    var backgroundSessions by remember { mutableStateOf(sharedPrefs.getBoolean("background_sessions_enabled", true)) }
    var persistentNotification by remember { mutableStateOf(sharedPrefs.getBoolean("persistent_notification_enabled", true)) }
    var restoreSessions by remember { mutableStateOf(sharedPrefs.getBoolean("restore_sessions_on_launch", true)) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Terminal Settings") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Cursor Style", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    listOf("BAR", "BLOCK", "UNDERLINE").forEach { style ->
                        FilterChip(
                            selected = cursorStyle == style,
                            onClick = {
                                cursorStyle = style
                                sharedPrefs.edit().putString("cursor_style", style).apply()
                            },
                            label = { Text(style) }
                        )
                    }
                }
            }

            item {
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))
                Text("Scrollback Limit", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = scrollbackLimit,
                    onValueChange = { newValue ->
                        if (newValue.all { it.isDigit() }) {
                            scrollbackLimit = newValue
                            val limitInt = newValue.toIntOrNull() ?: 10000
                            sharedPrefs.edit().putInt("scrollback_limit", limitInt).apply()
                        }
                    },
                    label = { Text("Number of lines") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text(
                    text = "A higher limit retains more history but may consume more memory.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Background Sessions", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Keep terminal sessions alive when the app is in the background",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = backgroundSessions,
                        onCheckedChange = { checked ->
                            backgroundSessions = checked
                            sharedPrefs.edit().putBoolean("background_sessions_enabled", checked).apply()
                            SessionManager.updateService(context)
                        }
                    )
                }
            }

            item {
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Persistent Notification", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Show a persistent notification when sessions are running in the background",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = persistentNotification,
                        onCheckedChange = { checked ->
                            persistentNotification = checked
                            sharedPrefs.edit().putBoolean("persistent_notification_enabled", checked).apply()
                            SessionManager.updateService(context)
                        }
                    )
                }
            }

            item {
                HorizontalDivider()
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Restore Sessions on Launch", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text(
                            "Automatically restore active tabs and contents when launching the app",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = restoreSessions,
                        onCheckedChange = { checked ->
                            restoreSessions = checked
                            sharedPrefs.edit().putBoolean("restore_sessions_on_launch", checked).apply()
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrashReportsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val internalDir = File(context.filesDir, "internal")
    DiagnosticsManager.init(internalDir)
    
    var crashFiles by remember { mutableStateOf(DiagnosticsManager.crashDir.listFiles()?.filter { it.name.endsWith(".txt") }?.sortedByDescending { it.lastModified() } ?: emptyList()) }
    var selectedCrash by remember { mutableStateOf<File?>(null) }
    
    if (selectedCrash != null) {
        CrashReportDetail(
            file = selectedCrash!!,
            onBack = { selectedCrash = null }
        )
        return
    }

    Column {
        TopAppBar(
            title = { Text("Crash Reports") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.Close, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = {
                    val zip = DiagnosticsManager.exportDiagnosticsZip(internalDir, context.cacheDir)
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", zip)
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "application/zip"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Export Diagnostics"))
                }) {
                    Icon(Icons.Default.Share, contentDescription = "Export ZIP")
                }
                IconButton(onClick = {
                    DiagnosticsManager.crashDir.listFiles()?.forEach { it.delete() }
                    crashFiles = emptyList()
                }) {
                    Icon(Icons.Default.Delete, contentDescription = "Clear All")
                }
            }
        )
        
        if (crashFiles.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No crash reports found.")
            }
        } else {
            LazyColumn {
                items(crashFiles) { file ->
                    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
                    ListItem(
                        headlineContent = { Text(file.name) },
                        supportingContent = { Text("${sdf.format(Date(file.lastModified()))} - ${file.length() / 1024} KB") },
                        modifier = Modifier.clickable { selectedCrash = file }
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrashReportDetail(file: File, onBack: () -> Unit) {
    val content = remember { file.readText() }
    val context = LocalContext.current
    
    Column {
        TopAppBar(
            title = { Text("Report Detail") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.Close, contentDescription = "Back")
                }
            },
            actions = {
                IconButton(onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, content)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share Report"))
                }) {
                    Icon(Icons.Default.Share, contentDescription = "Share")
                }
            }
        )
        Surface(modifier = Modifier.weight(1f).padding(8.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
            LazyColumn(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                item {
                    Text(text = content, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackageManagerScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var repoUrl by remember { mutableStateOf(PackageManager.getRepoUrl()) }
    var repoChannel by remember { mutableStateOf(PackageManager.getRepoChannel()) }
    var lastUpdate by remember { mutableStateOf(PackageManager.getLastUpdateDate()) }
    var cacheSize by remember { mutableStateOf(PackageManager.getCacheSize()) }
    var installedPkgs by remember { mutableStateOf(PackageManager.getInstalledPackages()) }

    var isUpdating by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Package Manager (tx-pkg)") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back")
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Repository Configuration Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Repository Configuration",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        OutlinedTextField(
                            value = repoUrl,
                            onValueChange = { repoUrl = it },
                            label = { Text("Repository URL") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = repoChannel,
                            onValueChange = { repoChannel = it },
                            label = { Text("Channel") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                        Button(
                            onClick = {
                                PackageManager.setRepoSettings(repoUrl, repoChannel)
                                statusMessage = "Repository configuration saved successfully!"
                            },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Save")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Save")
                        }
                    }
                }
            }

            // 2. Status & Cache Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Status & Cache Information",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Last Update:")
                            Text(lastUpdate, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Cache Size:")
                            Text(cacheSize, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        
                        HorizontalDivider()

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Button(
                                onClick = {
                                    if (!isUpdating) {
                                        coroutineScope.launch(Dispatchers.IO) {
                                            isUpdating = true
                                            statusMessage = "Connecting to GitHub repository..."
                                            val success = PackageManager.updateRepository()
                                            isUpdating = false
                                            lastUpdate = PackageManager.getLastUpdateDate()
                                            statusMessage = if (success) {
                                                "Repository database updated successfully!"
                                            } else {
                                                "Failed to update repository database. Check your internet connection."
                                            }
                                        }
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                enabled = !isUpdating
                            ) {
                                if (isUpdating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Updating...")
                                } else {
                                    Icon(Icons.Default.Refresh, contentDescription = "Update Index")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Update Index")
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    PackageManager.clearCache()
                                    cacheSize = PackageManager.getCacheSize()
                                    statusMessage = "Package cache cleared."
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Clear Cache")
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Clear Cache")
                            }
                        }
                    }
                }
            }

            // 3. Status Toast / Feedback Message
            if (statusMessage != null) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Info, contentDescription = "Status", tint = MaterialTheme.colorScheme.onSecondaryContainer)
                            Text(
                                text = statusMessage!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { statusMessage = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // 4. Installed Packages Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Installed Packages (${installedPkgs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        
                        if (installedPkgs.isEmpty()) {
                            Text(
                                "No additional packages installed. Run 'tx install <package>' in the terminal to install packages.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            installedPkgs.forEachIndexed { index, pkg ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = pkg.first,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontFamily = FontFamily.Monospace
                                    )
                                    Text(
                                        text = "v${pkg.second}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (index < installedPkgs.lastIndex) {
                                    HorizontalDivider()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

