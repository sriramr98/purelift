package com.purelift.app.ui.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.purelift.app.AppContainer
import com.purelift.app.crash.CrashTracker
import com.purelift.app.ui.components.*
import com.purelift.app.ui.onboarding.installStarterPplRoutines
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.HevyCsvImporter
import com.purelift.core.health.HealthConnectAvailability
import com.purelift.core.health.HealthConnectPermissions
import com.purelift.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    container: AppContainer,
    onReplayOnboarding: () -> Unit = {},
) {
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

    val hcPermissionLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        scope.launch {
            hcGranted = container.healthConnect.hasAllPermissions()
            statusMessage = if (hcGranted) "Health Connect connected!" else "Some permissions were not granted"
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
                statusMessage = "Imported ${result.workouts.size} workouts & ${result.newCustomExercises.size} custom exercises"
            }
        }
    }

    val exportZipLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { container.backupManager.exportZip(it) }
                    statusMessage = "Full ZIP backup exported"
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
                    context.contentResolver.openOutputStream(uri)?.use { container.backupManager.exportHevyCsv(it, includeMobilityPhases = true) }
                    statusMessage = "CSV exported"
                }.onFailure { statusMessage = "CSV export failed: ${it.message}" }
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftEditorialHeader(
            kicker = "05 · PREFERENCES",
            title = "Settings",
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 140.dp),
        ) {
            statusMessage?.let { msg ->
                item {
                    PureLiftCard(containerColor = PureLiftColors.emeraldTint(), borderColor = PureLiftColors.Emerald.copy(alpha = 0.35f), cornerRadius = 12.dp, contentPadding = PaddingValues(12.dp)) {
                        Text(msg, color = PureLiftColors.Emerald, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Hairline-separated Swiss Editorial Preferences (Board 3)
            item {
                Column {
                    SettingsSectionKicker("TRAINING & APPEARANCE")
                    EditorialControlRow("WEIGHT UNIT") {
                        PureLiftSegmentedControl(
                            options = WeightUnit.entries,
                            selected = prefs.defaultWeightUnit,
                            label = { it.symbol },
                            onSelect = { u -> scope.launch { container.prefsRepo.update { it.copy(defaultWeightUnit = u, defaultMeasurementUnit = if (u == WeightUnit.KG) MeasurementUnit.CM else MeasurementUnit.IN) } } },
                            modifier = Modifier.width(120.dp),
                            height = 34.dp,
                        )
                    }
                    EditorialControlRow("INTENSITY METRIC") {
                        PureLiftSegmentedControl(
                            options = EffortMetric.entries,
                            selected = prefs.effortMetric,
                            label = { it.label },
                            onSelect = { m -> scope.launch { container.prefsRepo.update { it.copy(effortMetric = m) } } },
                            modifier = Modifier.width(164.dp),
                            height = 34.dp,
                        )
                    }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("APPEARANCE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                        PureLiftSegmentedControl(
                            options = listOf(ThemeMode.LIGHT, ThemeMode.AMOLED_DARK, ThemeMode.SYSTEM),
                            selected = prefs.themeMode,
                            label = {
                                when (it) {
                                    ThemeMode.LIGHT -> "Swiss Light"
                                    ThemeMode.AMOLED_DARK -> "Monolith"
                                    ThemeMode.SYSTEM -> "System"
                                }
                            },
                            onSelect = { t -> scope.launch { container.prefsRepo.update { it.copy(themeMode = t, swissThemeApplied = true) } } },
                            modifier = Modifier.fillMaxWidth(),
                            height = 36.dp,
                        )
                    }
                    Hairline()
                    EditorialControlRow("WEEKLY GOAL") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PureLiftIconCircleButton(Icons.Default.Remove, "Decrease", size = 32.dp, onClick = {
                                scope.launch { container.prefsRepo.update { it.copy(weeklyWorkoutGoal = (it.weeklyWorkoutGoal - 1).coerceAtLeast(1)) } }
                            })
                            Text("${prefs.weeklyWorkoutGoal}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, modifier = Modifier.width(20.dp))
                            PureLiftIconCircleButton(Icons.Default.Add, "Increase", size = 32.dp, onClick = {
                                scope.launch { container.prefsRepo.update { it.copy(weeklyWorkoutGoal = (it.weeklyWorkoutGoal + 1).coerceAtMost(7)) } }
                            })
                        }
                    }
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("DEFAULT REST TIMER", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                        PureLiftSegmentedControl(
                            options = listOf(60, 90, 120, 180),
                            selected = listOf(60, 90, 120, 180).minByOrNull { kotlin.math.abs(it - prefs.defaultRestSeconds) } ?: 90,
                            label = { if (it < 120) "${it}s" else "${it / 60}m" },
                            onSelect = { sec -> scope.launch { container.prefsRepo.update { it.copy(defaultRestSeconds = sec) } } },
                            modifier = Modifier.fillMaxWidth(),
                            height = 34.dp,
                        )
                    }
                    Hairline()
                    EditorialSwitchRow("Auto-start Rest Timer", prefs.autoStartRestTimer) { v -> scope.launch { container.prefsRepo.update { it.copy(autoStartRestTimer = v) } } }
                    EditorialSwitchRow("Auto-suggest Mobility", prefs.autoSuggestMobility) { v -> scope.launch { container.prefsRepo.update { it.copy(autoSuggestMobility = v) } } }
                    EditorialSwitchRow("Biometric Photo Lock", prefs.biometricLockPhotos) { v -> scope.launch { container.prefsRepo.update { it.copy(biometricLockPhotos = v) } } }
                }
            }

            // Wear OS Companion
            item {
                Column {
                    SettingsSectionKicker("WEAR OS COMPANION")
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(connectedWatch ?: "No watch detected", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        PureLiftPillBadge(
                            if (connectedWatch != null) "LINKED" else "OFFLINE",
                            if (connectedWatch != null) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            if (connectedWatch != null) PureLiftColors.emeraldTint() else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                    Hairline()
                    EditorialControlRow("WATCH ± STEP") {
                        PureLiftSegmentedControl(
                            options = listOf(1.25, 2.5, 5.0),
                            selected = listOf(1.25, 2.5, 5.0).minByOrNull { kotlin.math.abs(it - prefs.watchWeightStepKg) } ?: 2.5,
                            label = { "$it" },
                            onSelect = { step -> scope.launch { container.prefsRepo.update { it.copy(watchWeightStepKg = step) } } },
                            modifier = Modifier.width(164.dp),
                            height = 34.dp,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = { scope.launch { container.wearSync.pushAllNow(); statusMessage = "Pushed routines & stats to watch" } },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) { Text("Push Routines to Watch", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold) }
                }
            }

            // Health Connect
            item {
                Column {
                    SettingsSectionKicker("HEALTH CONNECT")
                    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        val label = when {
                            hcStatus != HealthConnectAvailability.AVAILABLE -> "Status: ${hcStatus.name}"
                            hcGranted -> "Workout & body permissions active"
                            else -> "Disconnected"
                        }
                        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        PureLiftPillBadge(
                            if (hcGranted) "ACTIVE" else "OFF",
                            if (hcGranted) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            if (hcGranted) PureLiftColors.emeraldTint() else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                    Hairline()
                    EditorialSwitchRow("Auto-sync finished workouts", prefs.healthConnectAutoSync) { v -> scope.launch { container.prefsRepo.update { it.copy(healthConnectAutoSync = v) } } }
                    if (hcStatus == HealthConnectAvailability.AVAILABLE) {
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { hcPermissionLauncher.launch(HealthConnectPermissions.allPermissions) },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                        ) { Text(if (hcGranted) "Manage Permissions" else "Connect Health Connect", fontWeight = FontWeight.Bold) }
                    }
                }
            }

            // Data, Migration & Backups
            item {
                Column {
                    SettingsSectionKicker("DATA & BACKUPS")
                    EditorialActionRow(Icons.Default.AutoAwesome, "Load Starter PPL Routines") {
                        scope.launch {
                            val added = installStarterPplRoutines(container)
                            statusMessage = if (added > 0) "Added $added Starter PPL routines" else "Starter PPL already installed"
                        }
                    }
                    EditorialActionRow(Icons.Default.UploadFile, "Import Hevy CSV") { importHevyLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) }
                    EditorialActionRow(Icons.Default.FolderZip, "Export Full Backup (.zip)") { exportZipLauncher.launch("purelift_backup.zip") }
                    EditorialActionRow(Icons.Default.Restore, "Restore Backup (.zip)") { restoreZipLauncher.launch(arrayOf("application/zip", "*/*")) }
                    EditorialActionRow(Icons.Default.TableView, "Export Workouts (.csv)") { exportCsvLauncher.launch("purelift_workouts.csv") }
                    EditorialActionRow(Icons.Default.WavingHand, "Replay Welcome Setup") {
                        scope.launch { container.prefsRepo.update { it.copy(hasCompletedOnboarding = false) }; onReplayOnboarding() }
                    }
                }
            }

            // Diagnostics
            item {
                var dsnInput by remember { mutableStateOf(CrashTracker.getConfiguredDsn(context)) }
                var showCrashLog by remember { mutableStateOf(false) }
                val sentryActive = CrashTracker.isSentryActive()

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsSectionKicker("DIAGNOSTICS · SENTRY")
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (sentryActive) "Remote crash tracking active" else "Local crash log only", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        PureLiftPillBadge(
                            if (sentryActive) "ON" else "LOCAL",
                            if (sentryActive) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            if (sentryActive) PureLiftColors.emeraldTint() else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                    OutlinedTextField(value = dsnInput, onValueChange = { dsnInput = it }, label = { Text("Sentry DSN") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            val enabled = CrashTracker.saveUserDsn(context, dsnInput)
                            scope.launch { container.wearSync.pushAllNow() }
                            statusMessage = if (enabled) "Sentry DSN saved & synced" else "Sentry disabled"
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                    ) { Text("Save DSN", fontWeight = FontWeight.Bold) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { statusMessage = if (CrashTracker.sendTestError()) "Sent test event" else "Configure Sentry DSN first" },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(999.dp),
                        ) { Text("Test Error", color = MaterialTheme.colorScheme.onBackground) }
                        OutlinedButton(
                            onClick = { showCrashLog = true },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(999.dp),
                        ) { Text("Crash Log", color = MaterialTheme.colorScheme.onBackground) }
                    }
                }

                if (showCrashLog) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    val lastCrash = remember(showCrashLog) { CrashTracker.readLastCrash(context) ?: "No crashes recorded locally." }
                    ModalBottomSheet(onDismissRequest = { showCrashLog = false }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
                        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Last Crash Log", style = MaterialTheme.typography.headlineSmall)
                            Box(modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()).background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp)).padding(12.dp)) {
                                Text(lastCrash.take(4000), style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { copyToClipboard(context, "Crash Log", lastCrash); statusMessage = "Copied" }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(999.dp)) { Text("Copy") }
                                OutlinedButton(onClick = { CrashTracker.clearCrashLogs(context); showCrashLog = false; statusMessage = "Cleared" }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(999.dp)) { Text("Clear", color = PureLiftColors.DangerRed) }
                                Button(onClick = { showCrashLog = false }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(999.dp)) { Text("Close") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSectionKicker(title: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Vermilion, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Hairline()
    }
}

@Composable
private fun Hairline() {
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun EditorialControlRow(label: String, control: @Composable () -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
            control()
        }
        Hairline()
    }
}

@Composable
private fun EditorialSwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            SwissSwitch(checked = checked, onCheckedChange = onCheckedChange)
        }
        Hairline()
    }
}

@Composable
private fun EditorialActionRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Column {
        Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(18.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
        Hairline()
    }
}
