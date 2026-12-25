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
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import androidx.compose.ui.platform.LocalContext
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.PureLiftCard
import com.purelift.app.ui.components.PureLiftPillBadge
import com.purelift.app.ui.components.PureLiftSegmentedControl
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

    LaunchedEffect(Unit) {
        hcGranted = container.healthConnect.hasAllPermissions()
    }

    val hcPermissionLauncher = rememberLauncherForActivityResult(
        PermissionController.createRequestPermissionResultContract(),
    ) {
        scope.launch {
            hcGranted = container.healthConnect.hasAllPermissions()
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
                importStatus = "Imported ${result.workouts.size} workouts from Hevy CSV"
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
                )
            }
            if (!skipStarters && installStarterPpl) {
                runCatching { installStarterPplRoutines(container) }
            }
            onFinish()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        // Top bar with Back / Progress Dots / Skip
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(modifier = Modifier.width(64.dp)) {
                if (step > 0) {
                    IconButton(onClick = { step -= 1 }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .height(6.dp)
                            .width(if (idx == step) 26.dp else 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (idx == step) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceContainerHighest,
                            ),
                    )
                }
            }
            Box(modifier = Modifier.width(64.dp), contentAlignment = Alignment.CenterEnd) {
                TextButton(onClick = { completeOnboarding(skipStarters = true) }) {
                    Text("Skip", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        // Scrollable step content
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "onboardingStep",
        ) { currentStep ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                when (currentStep) {
                    0 -> {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(PureLiftColors.ElectricBlueDim)
                                .border(1.dp, PureLiftColors.ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Default.FitnessCenter,
                                contentDescription = null,
                                tint = PureLiftColors.ElectricBlue,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Pure training.\nZero noise.",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                "Track Warm-up, Main, and Cool-down phases offline on phone & Wear OS watch, with optional Health Connect sync. No feeds, no ads, no accounts.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PureLiftPillBadge("Warm-up", PureLiftColors.WarmupOrange, PureLiftColors.WarmupOrangeDim)
                            PureLiftPillBadge("Main", PureLiftColors.ElectricBlue, PureLiftColors.ElectricBlueDim)
                            PureLiftPillBadge("Cool-down", PureLiftColors.CooldownViolet, PureLiftColors.CooldownVioletDim)
                        }

                        PureLiftCard {
                            Text("Default Units", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Weights & body measurements default to your pick. You can still override kg/lb per exercise.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            PureLiftSegmentedControl(
                                options = WeightUnit.entries,
                                selected = unit,
                                label = { if (it == WeightUnit.KG) "kg / cm" else "lb / in" },
                                onSelect = { unit = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        PureLiftCard {
                            Text("Effort Column", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "Optionally track RPE (perceived effort) or RIR (reps in reserve) on Main working sets.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(10.dp))
                            PureLiftSegmentedControl(
                                options = EffortMetric.entries,
                                selected = effortMetric,
                                label = { it.label },
                                onSelect = { effortMetric = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Set your rhythm",
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            Text(
                                "Pick a realistic weekly goal and start immediately with structured Push / Pull / Legs templates.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        PureLiftCard {
                            Text("Weekly Workout Goal", style = MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                IconButton(
                                    onClick = { weeklyGoal = (weeklyGoal - 1).coerceAtLeast(2) },
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = "Decrease")
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        "$weeklyGoal",
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    Text(
                                        "workouts / week",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                IconButton(
                                    onClick = { weeklyGoal = (weeklyGoal + 1).coerceAtMost(7) },
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = "Increase")
                                }
                            }
                        }

                        PureLiftCard(
                            onClick = { installStarterPpl = !installStarterPpl },
                            borderColor = if (installStarterPpl) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant,
                            containerColor = if (installStarterPpl) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceContainer,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(PureLiftColors.ElectricBlueDim),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = PureLiftColors.ElectricBlue)
                                }
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Starter Push / Pull / Legs", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Creates 3 balanced routines with muscle-matched Warm-up & Cool-down drills ready to launch.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Checkbox(
                                    checked = installStarterPpl,
                                    onCheckedChange = { installStarterPpl = it },
                                )
                            }
                        }
                    }

                    else -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Connect your data",
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            Text(
                                "Everything works fully offline. Optionally connect Health Connect or bring over your existing Hevy workout history.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (hcStatus == HealthConnectAvailability.AVAILABLE) {
                            PureLiftCard {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(
                                        Icons.Default.Favorite,
                                        contentDescription = null,
                                        tint = if (hcGranted) PureLiftColors.Emerald else PureLiftColors.DangerRed,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Android Health Connect", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            if (hcGranted) "Connected & ready to sync" else "Share workouts, HR, calories & bodyweight",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (hcGranted) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    if (hcGranted) {
                                        PureLiftPillBadge("Active", PureLiftColors.Emerald, PureLiftColors.EmeraldDim)
                                    }
                                }
                                if (!hcGranted) {
                                    Spacer(Modifier.height(12.dp))
                                    OutlinedButton(
                                        onClick = { hcPermissionLauncher.launch(HealthConnectPermissions.allPermissions) },
                                        modifier = Modifier.fillMaxWidth().height(44.dp),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    ) {
                                        Text("Connect Health Connect", color = MaterialTheme.colorScheme.onSurface)
                                    }
                                }
                            }
                        }

                        PureLiftCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, tint = PureLiftColors.ElectricBlue)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Switching from Hevy?", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        importStatus ?: "Import your exported workouts.csv anytime.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (importStatus != null) PureLiftColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            OutlinedButton(
                                onClick = { importHevyLauncher.launch(arrayOf("text/*", "application/csv", "*/*")) },
                                modifier = Modifier.fillMaxWidth().height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            ) {
                                Text("Import Hevy CSV", color = MaterialTheme.colorScheme.onSurface)
                            }
                        }

                        Text(
                            "You can update any of these choices later in Settings.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Bottom CTA
        Box(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp, top = 8.dp)) {
            Button(
                onClick = {
                    if (step < 2) step += 1 else completeOnboarding()
                },
                enabled = !isFinishing,
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                if (isFinishing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        if (step < 2) "Continue" else "Start Training",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
