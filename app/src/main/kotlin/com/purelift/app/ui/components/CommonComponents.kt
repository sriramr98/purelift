package com.purelift.app.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.GeneratedWarmupSet
import com.purelift.core.domain.PlateCalculator
import com.purelift.core.domain.UnitConverter
import com.purelift.core.domain.WarmupSetGenerator
import com.purelift.core.model.*
import kotlinx.coroutines.delay

fun phaseAccent(phase: WorkoutPhase): Color = when (phase) {
    WorkoutPhase.WARMUP -> PureLiftColors.WarmupOrange
    WorkoutPhase.MAIN -> PureLiftColors.ElectricBlue
    WorkoutPhase.COOLDOWN -> PureLiftColors.CooldownViolet
}

fun phaseContainer(phase: WorkoutPhase): Color = when (phase) {
    WorkoutPhase.WARMUP -> PureLiftColors.WarmupOrangeDim
    WorkoutPhase.MAIN -> PureLiftColors.ElectricBlueDim
    WorkoutPhase.COOLDOWN -> PureLiftColors.CooldownVioletDim
}

@Composable
fun PhaseBadge(phase: WorkoutPhase, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(phaseContainer(phase))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = phase.label.uppercase(),
            color = phaseAccent(phase),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
        )
    }
}

private fun pulseHaptic(context: Context, strong: Boolean = false) {
    runCatching {
        val effect = if (strong) {
            VibrationEffect.createWaveform(longArrayOf(0, 180, 90, 180), -1)
        } else {
            VibrationEffect.createOneShot(120, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)?.vibrate(effect)
        }
    }
}

/**
 * Interactive countdown hold timer supporting L/R unilateral per-side drills with automatic
 * haptic transition from Left side -> brief swap countdown -> Right side -> Complete.
 */
@Composable
fun HoldTimerDialog(
    exerciseName: String,
    durationSeconds: Int,
    perSide: Boolean,
    phase: WorkoutPhase,
    onComplete: (actualDurationSeconds: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var running by remember { mutableStateOf(false) }
    var stage by remember { mutableStateOf(if (perSide) "LEFT" else "HOLD") }
    var remaining by remember { mutableIntStateOf(durationSeconds.coerceAtLeast(5)) }

    LaunchedEffect(running, stage) {
        if (!running) return@LaunchedEffect
        while (remaining > 0) {
            delay(1000L)
            remaining -= 1
            if (remaining in 1..3 && stage != "SWAP") pulseHaptic(context, false)
        }
        when (stage) {
            "LEFT" -> {
                pulseHaptic(context, true)
                stage = "SWAP"
                remaining = 5
            }
            "SWAP" -> {
                pulseHaptic(context, false)
                stage = "RIGHT"
                remaining = durationSeconds.coerceAtLeast(5)
            }
            else -> {
                pulseHaptic(context, true)
                running = false
                onComplete(durationSeconds.coerceAtLeast(5))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(exerciseName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PhaseBadge(phase)
                val label = when (stage) {
                    "LEFT" -> "Left Side"
                    "SWAP" -> "Switch Sides"
                    "RIGHT" -> "Right Side"
                    else -> "Hold"
                }
                Text(label, style = MaterialTheme.typography.titleMedium, color = phaseAccent(phase))
                Text(
                    text = UnitConverter.formatDuration(remaining),
                    fontSize = 52.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val total = if (stage == "SWAP") 5f else durationSeconds.coerceAtLeast(1).toFloat()
                LinearProgressIndicator(
                    progress = { (remaining / total).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                    color = phaseAccent(phase),
                )
                if (perSide) {
                    Text(
                        "Auto-transitions Left → 5s switch → Right with haptic buzz",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onComplete(durationSeconds) }) { Text("Log Done") }
                Button(onClick = { running = !running }) {
                    Text(if (running) "Pause" else "Start")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
fun PlateCalculatorDialog(
    initialWeightKg: Double,
    unit: WeightUnit,
    prefs: UserPreferences,
    onDismiss: () -> Unit,
) {
    val barWeight = if (unit == WeightUnit.KG) prefs.barWeightKg else prefs.barWeightLb
    val plates = if (unit == WeightUnit.KG) prefs.availablePlatesKg else prefs.availablePlatesLb
    var targetText by remember {
        val init = if (initialWeightKg > 0.0) UnitConverter.formatWeight(initialWeightKg, unit) else barWeight.toString()
        mutableStateOf(init)
    }
    val targetValue = targetText.toDoubleOrNull() ?: barWeight
    val breakdown = remember(targetValue, barWeight, plates, unit) {
        PlateCalculator.calculate(targetValue, barWeight, plates, unit)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Barbell Plate Calculator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Target Total (${unit.symbol})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Bar: ${String.format("%.2g", barWeight)} ${unit.symbol}  •  Achieved: ${String.format("%.2f", breakdown.achievedWeight)} ${unit.symbol}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (breakdown.platesPerSide.isEmpty()) {
                    Text("Empty bar — no plates needed.", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("Per side (inside → outside):", style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(breakdown.platesPerSide.withIndex().toList()) { (_, plate) ->
                            val color = when {
                                plate >= 25 || plate >= 45 -> Color(0xFFDC2626)
                                plate >= 20 || plate >= 35 -> Color(0xFF2563EB)
                                plate >= 15 -> Color(0xFFEAB308)
                                plate >= 10 -> Color(0xFF16A34A)
                                else -> Color(0xFF64748B)
                            }
                            Box(
                                modifier = Modifier
                                    .height(54.dp)
                                    .widthIn(min = 38.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(color)
                                    .padding(horizontal = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (plate % 1.0 == 0.0) plate.toInt().toString() else plate.toString(),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                    if (kotlin.math.abs(breakdown.delta) > 0.05) {
                        Text(
                            "Note: nearest achievable differs by ${String.format("%.2f", breakdown.delta)} ${unit.symbol}",
                            color = PureLiftColors.Amber,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Done") }
        },
    )
}

@Composable
fun WarmupGeneratorDialog(
    exerciseName: String,
    initialWorkingWeightKg: Double,
    unit: WeightUnit,
    prefs: UserPreferences,
    onInsertSets: (List<GeneratedWarmupSet>) -> Unit,
    onDismiss: () -> Unit,
) {
    var weightText by remember {
        val init = if (initialWorkingWeightKg > 0.0) UnitConverter.formatWeight(initialWorkingWeightKg, unit) else "100"
        mutableStateOf(init)
    }
    val workingKg = UnitConverter.weightToKg(weightText.toDoubleOrNull() ?: 0.0, unit)
    val generated = remember(workingKg, unit, prefs.barWeightKg, prefs.barWeightLb) {
        WarmupSetGenerator.generate(workingKg, unit, prefs.barWeightKg, prefs.barWeightLb)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Warm-up Ramp Generator") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(exerciseName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Working Set Weight (${unit.symbol})") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                generated.forEachIndexed { idx, s ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("W${idx + 1} (${s.percentLabel})", color = PureLiftColors.WarmupOrange, fontWeight = FontWeight.Bold)
                        Text("${UnitConverter.formatWeight(s.weightKg, unit, true)} × ${s.reps} reps")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onInsertSets(generated) },
                enabled = generated.isNotEmpty(),
            ) {
                Text("Insert ${generated.size} Sets")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerSheet(
    exercises: List<Exercise>,
    initialPhaseFilter: WorkoutPhase? = null,
    onSelect: (Exercise) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var phaseFilter by remember { mutableStateOf(initialPhaseFilter) }
    var muscleFilter by remember { mutableStateOf<MuscleGroup?>(null) }

    val filtered = remember(exercises, query, phaseFilter, muscleFilter) {
        exercises.filter { ex ->
            (phaseFilter == null || ex.defaultPhase == phaseFilter) &&
                (muscleFilter == null || ex.primaryMuscle == muscleFilter || muscleFilter in ex.secondaryMuscles) &&
                (query.isBlank() || ex.name.contains(query, ignoreCase = true) ||
                    ex.primaryMuscle.label.contains(query, ignoreCase = true) ||
                    ex.equipment.label.contains(query, ignoreCase = true))
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Add Exercise", style = MaterialTheme.typography.titleLarge)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search ~500 exercises & drills...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(selected = phaseFilter == null, onClick = { phaseFilter = null }, label = { Text("All") })
                }
                items(WorkoutPhase.entries) { p ->
                    FilterChip(selected = phaseFilter == p, onClick = { phaseFilter = p }, label = { Text(p.label) })
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(selected = muscleFilter == null, onClick = { muscleFilter = null }, label = { Text("Any Muscle") })
                }
                items(MuscleGroup.entries.take(18)) { m ->
                    FilterChip(
                        selected = muscleFilter == m,
                        onClick = { muscleFilter = if (muscleFilter == m) null else m },
                        label = { Text(m.label) },
                    )
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(filtered, key = { it.id }) { ex ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer)
                            .clickable { onSelect(ex) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ex.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${ex.primaryMuscle.label} • ${ex.equipment.label}" +
                                    if (ex.sideMode == SideMode.PER_SIDE) " • L/R" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (ex.defaultPhase != WorkoutPhase.MAIN) {
                            PhaseBadge(ex.defaultPhase)
                        }
                        if (ex.isFavorite) {
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Default.Star, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MobilityPresetPickerDialog(
    presets: List<MobilityPresetWithItems>,
    phase: WorkoutPhase,
    onSelect: (MobilityPresetWithItems) -> Unit,
    onDismiss: () -> Unit,
) {
    val matching = remember(presets, phase) { presets.filter { it.preset.phase == phase } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Attach ${phase.label} Preset") },
        text = {
            if (matching.isEmpty()) {
                Text("No saved ${phase.label.lowercase()} presets yet.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    matching.forEach { preset ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                .clickable { onSelect(preset) }
                                .padding(12.dp),
                        ) {
                            Text(preset.preset.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${preset.items.size} drills • ${preset.preset.description}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
