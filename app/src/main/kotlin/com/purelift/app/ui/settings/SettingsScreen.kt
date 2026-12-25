package com.purelift.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.purelift.app.AppContainer
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.HevyCsvImporter
import com.purelift.core.health.HealthConnectAvailability
import com.purelift.core.health.HealthConnectPermissions
import com.purelift.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val connectedWatch by container.wearSync.connectedWatchName.collectAsState()
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var hcStatus by remember { mutableStateOf(container.healthConnect.availability()) }
    var hcGranted by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        hcStatus = container.healthConnect.availability()
        hcGranted = container.healthConnect.hasAllPermissions()
    }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) {
        scope.launch {
            hcGranted = container.healthConnect.hasAllPermissions()
            statusMessage = if (hcGranted) "Health Connect connected!" else "Some Health Connect permissions were not granted"
        }
    }

    val importHevyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }
                val catalog = container.exerciseRepo.getAll()
                val result = HevyCsvImporter.importCsv(text, catalog)
                container.workoutRepo.importWorkouts(result.workouts, result.newCustomExercises)
                statusMessage = "Imported ${result.workouts.size} workouts & ${result.newCustomExercises.size} custom exercises (skipped ${result.skippedRows})"
            }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        container.backupManager.exportZip(out)
                    }
                    statusMessage = "Full ZIP backup exported (DB + progress photos)"
                }.onFailure { statusMessage = "Backup failed: ${it.message}" }
            }
        }
    }

    val restoreZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val snap = container.backupManager.importZip(input)
                        statusMessage = "Restored ${snap.workouts.size} workouts & ${snap.routines.size} routines"
                    }
                }.onFailure { statusMessage = "Restore failed: ${it.message}" }
            }
        }
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        container.backupManager.exportHevyCsv(out, includeMobilityPhases = true)
                    }
                    statusMessage = "CSV exported"
                }.onFailure { statusMessage = "CSV export failed: ${it.message}" }
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 110.dp),
    ) {
        item {
            Text("Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        statusMessage?.let { msg ->
            item {
                Text(
                    msg,
                    color = PureLiftColors.Emerald,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(PureLiftColors.EmeraldDim).padding(12.dp),
                )
            }
        }

        // Units & Logging
        item {
            SettingsCard("Units & Logging") {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Default Weight Unit")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WeightUnit.entries.forEach { u ->
                            FilterChip(
                                selected = prefs.defaultWeightUnit == u,
                                onClick = { scope.launch { container.prefsRepo.update { it.copy(defaultWeightUnit = u) } } },
                                label = { Text(u.symbol) },
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Effort Column")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        EffortMetric.entries.forEach { m ->
                            FilterChip(
                                selected = prefs.effortMetric == m,
                                onClick = { scope.launch { container.prefsRepo.update { it.copy(effortMetric = m) } } },
                                label = { Text(m.label) },
                            )
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Theme")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ThemeMode.entries.forEach { t ->
                            FilterChip(
                                selected = prefs.themeMode == t,
                                onClick = { scope.launch { container.prefsRepo.update { it.copy(themeMode = t) } } },
                                label = { Text(if (t == ThemeMode.AMOLED_DARK) "AMOLED" else t.label) },
                            )
                        }
                    }
                }
                SwitchRow(
                    title = "Auto-start Rest Timer",
                    checked = prefs.autoStartRestTimer,
                    onCheckedChange = { v -> scope.launch { container.prefsRepo.update { it.copy(autoStartRestTimer = v) } } },
                )
                SwitchRow(
                    title = "Auto-suggest Warm-up & Cool-down",
                    checked = prefs.autoSuggestMobility,
                    onCheckedChange = { v -> scope.launch { container.prefsRepo.update { it.copy(autoSuggestMobility = v) } } },
                )
                SwitchRow(
                    title = "Biometric Lock on Progress Photos",
                    checked = prefs.biometricLockPhotos,
                    onCheckedChange = { v -> scope.launch { container.prefsRepo.update { it.copy(biometricLockPhotos = v) } } },
                )
            }
        }

        // Watch Ultra Companion
        item {
            SettingsCard("Galaxy Watch Ultra Companion") {
                Text(
                    connectedWatch?.let { "Connected: $it" } ?: "No watch detected right now (open PureLift on Watch Ultra)",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (connectedWatch != null) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Watch ± Step (${prefs.defaultWeightUnit.symbol})")
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1.25, 2.5, 5.0).forEach { step ->
                            FilterChip(
                                selected = kotlin.math.abs(prefs.watchWeightStepKg - step) < 0.01,
                                onClick = { scope.launch { container.prefsRepo.update { it.copy(watchWeightStepKg = step) } } },
                                label = { Text("$step") },
                            )
                        }
                    }
                }
                Button(
                    onClick = {
                        scope.launch {
                            container.wearSync.pushAllNow()
                            statusMessage = "Pushed routines, quick exercises & stats to Watch Ultra"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Push Routines to Watch Now") }
            }
        }

        // Health Connect
        item {
            SettingsCard("Android Health Connect (Samsung Health Bridge)") {
                val label = when {
                    hcStatus != HealthConnectAvailability.AVAILABLE -> "Health Connect status: ${hcStatus.name}"
                    hcGranted -> "All workout & body permissions granted"
                    else -> "Permissions not granted yet"
                }
                Text(label, style = MaterialTheme.typography.bodySmall, color = if (hcGranted) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant)
                SwitchRow(
                    title = "Auto-sync finished workouts",
                    checked = prefs.healthConnectAutoSync,
                    onCheckedChange = { v -> scope.launch { container.prefsRepo.update { it.copy(healthConnectAutoSync = v) } } },
                )
                if (hcStatus == HealthConnectAvailability.AVAILABLE) {
                    Button(
                        onClick = { hcPermissionLauncher.launch(HealthConnectPermissions.allPermissions) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(if (hcGranted) "Manage Permissions" else "Grant Health Connect Permissions") }
                }
            }
        }

        // Data & Migration
        item {
            SettingsCard("Data, Hevy Migration & Backups") {
                Button(
                    onClick = { importHevyLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Import Hevy workouts.csv") }
                OutlinedButton(
                    onClick = { exportZipLauncher.launch("purelift_backup.zip") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Export Full Backup (.zip incl. Photos)") }
                OutlinedButton(
                    onClick = { restoreZipLauncher.launch(arrayOf("application/zip", "*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Restore Backup (.zip)") }
                OutlinedButton(
                    onClick = { exportCsvLauncher.launch("purelift_workouts.csv") },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Export Workouts (.csv)") }
            }
        }

        // Crash Reporting & Diagnostics
        item {
            var dsnInput by remember { mutableStateOf(com.purelift.app.crash.CrashTracker.getConfiguredDsn(context)) }
            var showCrashLog by remember { mutableStateOf(false) }
            val sentryActive = com.purelift.app.crash.CrashTracker.isSentryActive()

            SettingsCard("Crash Reporting & Diagnostics (Sentry)") {
                Text(
                    if (sentryActive) "Sentry active (DSN configured)" else "Local crash screen only — paste your Sentry DSN below to track crashes remotely",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (sentryActive) PureLiftColors.Emerald else PureLiftColors.Amber,
                )
                OutlinedTextField(
                    value = dsnInput,
                    onValueChange = { dsnInput = it },
                    label = { Text("Sentry DSN") },
                    placeholder = { Text("https://...@sentry.io/...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val enabled = com.purelift.app.crash.CrashTracker.saveUserDsn(context, dsnInput)
                        scope.launch { container.wearSync.pushAllNow() }
                        statusMessage = if (enabled) {
                            "Sentry DSN saved & synced to Watch Ultra"
                        } else {
                            "Sentry disabled (using local crash log only)"
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Save DSN") }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            val ok = com.purelift.app.crash.CrashTracker.sendTestError()
                            statusMessage = if (ok) "Sent test event to Sentry" else "Configure a valid Sentry DSN first"
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Send Test Error") }
                    OutlinedButton(
                        onClick = { showCrashLog = true },
                        modifier = Modifier.weight(1f),
                    ) { Text("Last Crash Log") }
                }
            }

            if (showCrashLog) {
                val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                val lastCrash = remember(showCrashLog) {
                    com.purelift.app.crash.CrashTracker.readLastCrash(context) ?: "No crashes recorded locally."
                }
                AlertDialog(
                    onDismissRequest = { showCrashLog = false },
                    title = { Text("Last Crash Log") },
                    text = {
                        Text(
                            lastCrash.take(3000),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.heightIn(max = 360.dp),
                        )
                    },
                    confirmButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(lastCrash))
                                statusMessage = "Crash log copied to clipboard"
                            }) { Text("Copy") }
                            TextButton(onClick = {
                                com.purelift.app.crash.CrashTracker.clearCrashLogs(context)
                                showCrashLog = false
                                statusMessage = "Crash logs cleared"
                            }) { Text("Clear") }
                            Button(onClick = { showCrashLog = false }) { Text("Close") }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = PureLiftColors.ElectricBlue)
        content()
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
