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
                statusMessage = "Imported ${result.workouts.size} workouts & ${result.newCustomExercises.size} custom exercises"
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

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftScreenHeader(
            title = "Settings",
            subtitle = "Training preferences, watch & backups",
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
        ) {
            statusMessage?.let { msg ->
                item {
                    PureLiftCard(
                        containerColor = PureLiftColors.EmeraldDim.copy(alpha = 0.7f),
                        borderColor = PureLiftColors.Emerald.copy(alpha = 0.4f),
                        cornerRadius = 12.dp,
                        contentPadding = PaddingValues(12.dp),
                    ) {
                        Text(msg, color = PureLiftColors.Emerald, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Training & Units
            item {
                SettingsGroup("Training & Units") {
                    LabeledControlBlock("Default Weight Unit") {
                        PureLiftSegmentedControl(
                            options = WeightUnit.entries,
                            selected = prefs.defaultWeightUnit,
                            label = { if (it == WeightUnit.KG) "kg / cm" else "lb / in" },
                            onSelect = { u ->
                                scope.launch {
                                    container.prefsRepo.update {
                                        it.copy(
                                            defaultWeightUnit = u,
                                            defaultMeasurementUnit = if (u == WeightUnit.KG) MeasurementUnit.CM else MeasurementUnit.IN,
                                        )
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    HairlineDivider()
                    LabeledControlBlock("Effort Column (Main Sets)") {
                        PureLiftSegmentedControl(
                            options = EffortMetric.entries,
                            selected = prefs.effortMetric,
                            label = { it.label },
                            onSelect = { m -> scope.launch { container.prefsRepo.update { it.copy(effortMetric = m) } } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    HairlineDivider()
                    LabeledControlBlock("Appearance") {
                        PureLiftSegmentedControl(
                            options = ThemeMode.entries,
                            selected = prefs.themeMode,
                            label = { if (it == ThemeMode.AMOLED_DARK) "AMOLED" else it.label },
                            onSelect = { t -> scope.launch { container.prefsRepo.update { it.copy(themeMode = t) } } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    HairlineDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column {
                            Text("Weekly Workout Goal", style = MaterialTheme.typography.bodyMedium)
                            Text("Shown on Workout Hub & Analytics", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PureLiftIconCircleButton(Icons.Default.Remove, "Decrease", size = 34.dp, onClick = {
                                scope.launch { container.prefsRepo.update { it.copy(weeklyWorkoutGoal = (it.weeklyWorkoutGoal - 1).coerceAtLeast(1)) } }
                            })
                            Text("${prefs.weeklyWorkoutGoal}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(20.dp))
                            PureLiftIconCircleButton(Icons.Default.Add, "Increase", size = 34.dp, onClick = {
                                scope.launch { container.prefsRepo.update { it.copy(weeklyWorkoutGoal = (it.weeklyWorkoutGoal + 1).coerceAtMost(7)) } }
                            })
                        }
                    }
                    HairlineDivider()
                    LabeledControlBlock("Default Rest Timer") {
                        PureLiftSegmentedControl(
                            options = listOf(60, 90, 120, 180),
                            selected = listOf(60, 90, 120, 180).minByOrNull { kotlin.math.abs(it - prefs.defaultRestSeconds) } ?: 90,
                            label = { if (it < 120) "${it}s" else "${it / 60}m" },
                            onSelect = { sec -> scope.launch { container.prefsRepo.update { it.copy(defaultRestSeconds = sec) } } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    HairlineDivider()
                    SwitchRow(
                        title = "Auto-start Rest Timer",
                        subtitle = "Start countdown right after checking off a set",
                        checked = prefs.autoStartRestTimer,
                        onCheckedChange = { v -> scope.launch { container.prefsRepo.update { it.copy(autoStartRestTimer = v) } } },
                    )
                    HairlineDivider()
                    SwitchRow(
                        title = "Auto-suggest Warm-up & Cool-down",
                        subtitle = "Tailor mobility drills when starting a routine",
                        checked = prefs.autoSuggestMobility,
                        onCheckedChange = { v -> scope.launch { container.prefsRepo.update { it.copy(autoSuggestMobility = v) } } },
                    )
                    HairlineDivider()
                    SwitchRow(
                        title = "Biometric Lock on Photos",
                        subtitle = "Require fingerprint or PIN for progress photos",
                        checked = prefs.biometricLockPhotos,
                        onCheckedChange = { v -> scope.launch { container.prefsRepo.update { it.copy(biometricLockPhotos = v) } } },
                    )
                }
            }

            // Wear OS Watch Companion
            item {
                SettingsGroup("Wear OS Watch Companion") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            connectedWatch?.let { "Connected: $it" } ?: "No watch detected right now",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        PureLiftPillBadge(
                            text = if (connectedWatch != null) "Linked" else "Offline",
                            color = if (connectedWatch != null) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            containerColor = if (connectedWatch != null) PureLiftColors.EmeraldDim else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                    LabeledControlBlock("Watch ± Weight Step (${prefs.defaultWeightUnit.symbol})") {
                        PureLiftSegmentedControl(
                            options = listOf(1.25, 2.5, 5.0),
                            selected = listOf(1.25, 2.5, 5.0).minByOrNull { kotlin.math.abs(it - prefs.watchWeightStepKg) } ?: 2.5,
                            label = { "$it" },
                            onSelect = { step -> scope.launch { container.prefsRepo.update { it.copy(watchWeightStepKg = step) } } },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                container.wearSync.pushAllNow()
                                statusMessage = "Pushed routines, quick exercises & stats to watch"
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Default.Watch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Push Routines to Watch")
                    }
                }
            }

            // Health Connect
            item {
                SettingsGroup("Android Health Connect") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val label = when {
                            hcStatus != HealthConnectAvailability.AVAILABLE -> "Status: ${hcStatus.name}"
                            hcGranted -> "Workout & body permissions active"
                            else -> "Permissions not granted yet"
                        }
                        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        PureLiftPillBadge(
                            text = if (hcGranted) "Active" else "Off",
                            color = if (hcGranted) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            containerColor = if (hcGranted) PureLiftColors.EmeraldDim else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                    SwitchRow(
                        title = "Auto-sync finished workouts",
                        subtitle = "Share sessions, HR & calories to Samsung Health",
                        checked = prefs.healthConnectAutoSync,
                        onCheckedChange = { v -> scope.launch { container.prefsRepo.update { it.copy(healthConnectAutoSync = v) } } },
                    )
                    if (hcStatus == HealthConnectAvailability.AVAILABLE) {
                        Button(
                            onClick = { hcPermissionLauncher.launch(HealthConnectPermissions.allPermissions) },
                            modifier = Modifier.fillMaxWidth().height(44.dp),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text(if (hcGranted) "Manage Permissions" else "Connect Health Connect") }
                    }
                }
            }

            // Data, Migration & Backups
            item {
                SettingsGroup("Data, Migration & Backups") {
                    SettingsActionRow(
                        icon = Icons.Default.AutoAwesome,
                        title = "Load Starter PPL Routines",
                        subtitle = "Add Push, Pull & Leg templates with mobility",
                        tint = PureLiftColors.WarmupOrange,
                        onClick = {
                            scope.launch {
                                val added = installStarterPplRoutines(container)
                                statusMessage = if (added > 0) "Added $added Starter PPL routines" else "Starter PPL routines already installed"
                            }
                        },
                    )
                    HairlineDivider()
                    SettingsActionRow(
                        icon = Icons.Default.UploadFile,
                        title = "Import Hevy CSV",
                        subtitle = "Bring over workouts.csv history",
                        onClick = { importHevyLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) },
                    )
                    HairlineDivider()
                    SettingsActionRow(
                        icon = Icons.Default.FolderZip,
                        title = "Export Full Backup (.zip)",
                        subtitle = "Includes database + progress photos",
                        onClick = { exportZipLauncher.launch("purelift_backup.zip") },
                    )
                    HairlineDivider()
                    SettingsActionRow(
                        icon = Icons.Default.Restore,
                        title = "Restore Backup (.zip)",
                        subtitle = "Replace data from a PureLift archive",
                        onClick = { restoreZipLauncher.launch(arrayOf("application/zip", "*/*")) },
                    )
                    HairlineDivider()
                    SettingsActionRow(
                        icon = Icons.Default.TableView,
                        title = "Export Workouts (.csv)",
                        subtitle = "Portable spreadsheet including mobility phases",
                        onClick = { exportCsvLauncher.launch("purelift_workouts.csv") },
                    )
                    HairlineDivider()
                    SettingsActionRow(
                        icon = Icons.Default.WavingHand,
                        title = "Replay Welcome Setup",
                        subtitle = "Revisit onboarding preferences",
                        onClick = {
                            scope.launch {
                                container.prefsRepo.update { it.copy(hasCompletedOnboarding = false) }
                                onReplayOnboarding()
                            }
                        },
                    )
                }
            }

            // Diagnostics & Crash Reporting
            item {
                var dsnInput by remember { mutableStateOf(CrashTracker.getConfiguredDsn(context)) }
                var showCrashLog by remember { mutableStateOf(false) }
                val sentryActive = CrashTracker.isSentryActive()

                SettingsGroup("Diagnostics & Crash Reporting") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            if (sentryActive) "Sentry remote reporting enabled" else "Local crash logs only",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        PureLiftPillBadge(
                            text = if (sentryActive) "Sentry On" else "Local",
                            color = if (sentryActive) PureLiftColors.Emerald else PureLiftColors.Amber,
                            containerColor = if (sentryActive) PureLiftColors.EmeraldDim else PureLiftColors.AmberDim,
                        )
                    }
                    OutlinedTextField(
                        value = dsnInput,
                        onValueChange = { dsnInput = it },
                        label = { Text("Sentry DSN (Optional)") },
                        placeholder = { Text("https://...@sentry.io/...") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            val enabled = CrashTracker.saveUserDsn(context, dsnInput)
                            scope.launch { container.wearSync.pushAllNow() }
                            statusMessage = if (enabled) "Sentry DSN saved & synced to watch" else "Sentry disabled (local logs only)"
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Save DSN") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val ok = CrashTracker.sendTestError()
                                statusMessage = if (ok) "Sent test event to Sentry" else "Configure a valid Sentry DSN first"
                            },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) { Text("Test Error", color = MaterialTheme.colorScheme.onSurface) }
                        OutlinedButton(
                            onClick = { showCrashLog = true },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) { Text("Crash Log", color = MaterialTheme.colorScheme.onSurface) }
                    }
                }

                if (showCrashLog) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    val lastCrash = remember(showCrashLog) {
                        CrashTracker.readLastCrash(context) ?: "No crashes recorded locally."
                    }
                    ModalBottomSheet(
                        onDismissRequest = { showCrashLog = false },
                        sheetState = sheetState,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 20.dp)
                                .padding(bottom = 24.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("Last Crash Log", style = MaterialTheme.typography.titleLarge)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 320.dp)
                                    .verticalScroll(rememberScrollState())
                                    .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(12.dp))
                                    .padding(12.dp),
                            ) {
                                Text(lastCrash.take(4000), style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = {
                                        copyToClipboard(context, "PureLift Crash Log", lastCrash)
                                        statusMessage = "Crash log copied"
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                ) { Text("Copy") }
                                OutlinedButton(
                                    onClick = {
                                        CrashTracker.clearCrashLogs(context)
                                        showCrashLog = false
                                        statusMessage = "Crash logs cleared"
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                ) { Text("Clear", color = PureLiftColors.DangerRed) }
                                Button(
                                    onClick = { showCrashLog = false },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(12.dp),
                                ) { Text("Close") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        PureLiftCard(contentPadding = PaddingValues(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
        }
    }
}

@Composable
private fun HairlineDivider() {
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
}

@Composable
private fun LabeledControlBlock(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        content()
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
    }
}
