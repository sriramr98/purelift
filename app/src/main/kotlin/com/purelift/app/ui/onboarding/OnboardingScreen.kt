package com.purelift.app.ui.onboarding

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.HevyCsvImporter
import com.purelift.core.health.HealthConnectAvailability
import com.purelift.core.health.HealthConnectPermissions
import com.purelift.core.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun OnboardingScreen(
    container: AppContainer,
    initialPrefs: UserPreferences,
    onFinish: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var step by remember { mutableIntStateOf(0) }
    var unit by remember { mutableStateOf(initialPrefs.defaultWeightUnit) }
    var effortMetric by remember { mutableStateOf(initialPrefs.effortMetric) }
    var weeklyGoal by remember { mutableIntStateOf(initialPrefs.weeklyWorkoutGoal) }
    var installStarterPpl by remember { mutableStateOf(true) }
    var isFinishing by remember { mutableStateOf(false) }

    val hcStatus = remember { container.healthConnect.availability() }
    var hcGranted by remember { mutableStateOf(false) }
    var importStatus by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { hcGranted = container.healthConnect.hasAllPermissions() }

    val hcPermissionLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) {
        scope.launch { hcGranted = container.healthConnect.hasAllPermissions() }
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
                importStatus = "Imported ${result.workouts.size} workouts"
            }
        }
    }

    fun completeOnboarding(skipStarters: Boolean = false) {
        if (isFinishing) return
        isFinishing = true
        scope.launch {
            container.prefsRepo.update {
                it.copy(
                    defaultWeightUnit = unit,
                    defaultMeasurementUnit = if (unit == WeightUnit.KG) MeasurementUnit.CM else MeasurementUnit.IN,
                    effortMetric = effortMetric,
                    weeklyWorkoutGoal = weeklyGoal,
                    hasCompletedOnboarding = true,
                    swissThemeApplied = true,
                )
            }
            if (!skipStarters && installStarterPpl) runCatching { installStarterPplRoutines(container) }
            onFinish()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(modifier = Modifier.width(64.dp)) {
                if (step > 0) IconButton(onClick = { step -= 1 }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(if (idx == step) 28.dp else 10.dp)
                            .clip(CircleShape)
                            .background(if (idx == step) PureLiftColors.Vermilion else MaterialTheme.colorScheme.outlineVariant),
                    )
                }
            }
            Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = { completeOnboarding(skipStarters = true) }) {
                    Text("Skip", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        AnimatedContent(targetState = step, transitionSpec = { fadeIn() togetherWith fadeOut() }, modifier = Modifier.weight(1f), label = "onboard") { current ->
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                when (current) {
                    0 -> {
                        Text("01 · PURELIFT", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Vermilion, fontWeight = FontWeight.Bold)
                        Text("Pure training.\nZero noise.", style = MaterialTheme.typography.displaySmall)
                        Text(
                            "Structured Warm-up, Main, and Cool-down phases built for fast offline logging on phone and Wear OS.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        MonolithHeroCard(cornerRadius = 20.dp, contentPadding = PaddingValues(18.dp)) {
                            Text("DEFAULT UNITS", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted)
                            Spacer(Modifier.height(10.dp))
                            PureLiftSegmentedControl(WeightUnit.entries, unit, { if (it == WeightUnit.KG) "kg / cm" else "lb / in" }, { unit = it }, Modifier.fillMaxWidth())
                            Spacer(Modifier.height(16.dp))
                            Text("EFFORT COLUMN", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted)
                            Spacer(Modifier.height(10.dp))
                            PureLiftSegmentedControl(EffortMetric.entries, effortMetric, { it.label }, { effortMetric = it }, Modifier.fillMaxWidth())
                        }
                    }
                    1 -> {
                        Text("02 · RHYTHM", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Vermilion, fontWeight = FontWeight.Bold)
                        Text("Set your\nweekly pace.", style = MaterialTheme.typography.displaySmall)
                        PureLiftCard {
                            Text("WEEKLY WORKOUT GOAL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(16.dp))
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                PureLiftIconCircleButton(Icons.Default.Remove, "Decrease", size = 46.dp, onClick = { weeklyGoal = (weeklyGoal - 1).coerceAtLeast(2) })
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("$weeklyGoal", style = MaterialTheme.typography.displaySmall, color = PureLiftColors.Vermilion)
                                    Text("DAYS / WEEK", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                PureLiftIconCircleButton(Icons.Default.Add, "Increase", size = 46.dp, onClick = { weeklyGoal = (weeklyGoal + 1).coerceAtMost(7) })
                            }
                        }
                        PureLiftCard(
                            onClick = { installStarterPpl = !installStarterPpl },
                            borderColor = if (installStarterPpl) PureLiftColors.InkBlack else MaterialTheme.colorScheme.outlineVariant,
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("Starter Push / Pull / Legs", style = MaterialTheme.typography.titleMedium)
                                    Text("Pre-loads 3 routines with tailored Warm-up & Cool-down phases.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                SwissSwitch(checked = installStarterPpl, onCheckedChange = { installStarterPpl = it })
                            }
                        }
                    }
                    else -> {
                        Text("03 · CONNECT", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Vermilion, fontWeight = FontWeight.Bold)
                        Text("Bring your\ntraining data.", style = MaterialTheme.typography.displaySmall)
                        if (hcStatus == HealthConnectAvailability.AVAILABLE) {
                            PureLiftCard {
                                Text("Android Health Connect", style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(if (hcGranted) "Connected & ready to sync" else "Optionally sync workouts, HR & bodyweight.", style = MaterialTheme.typography.bodySmall, color = if (hcGranted) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant)
                                if (!hcGranted) {
                                    Spacer(Modifier.height(12.dp))
                                    OutlinedButton(onClick = { hcPermissionLauncher.launch(HealthConnectPermissions.allPermissions) }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(999.dp)) {
                                        Text("Connect Health Connect", color = MaterialTheme.colorScheme.onBackground)
                                    }
                                }
                            }
                        }
                        PureLiftCard {
                            Text("Switching from Hevy?", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(importStatus ?: "Import your exported workouts.csv anytime.", style = MaterialTheme.typography.bodySmall, color = if (importStatus != null) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(onClick = { importHevyLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) }, modifier = Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(999.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
                                Text("Import Hevy CSV", color = MaterialTheme.colorScheme.onBackground)
                            }
                        }
                        Text("Everything stays local and offline by default.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        Box(modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp)) {
            Button(
                onClick = { if (step < 2) step += 1 else completeOnboarding() },
                enabled = !isFinishing,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
            ) {
                if (isFinishing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Color.White)
                else Text(if (step < 2) "Continue" else "Start Training", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}
