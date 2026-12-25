package com.purelift.app.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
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
    PureLiftPillBadge(
        text = phase.label.uppercase(),
        color = phaseAccent(phase),
        containerColor = phaseContainer(phase),
        modifier = modifier,
    )
}

fun triggerLightHaptic(context: Context) {
    runCatching {
        val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        } else {
            VibrationEffect.createOneShot(28, 120)
        }
        vibrateWith(context, effect)
    }
}

fun pulseHaptic(context: Context, strong: Boolean = false) {
    runCatching {
        val effect = if (strong) {
            VibrationEffect.createWaveform(longArrayOf(0, 180, 90, 180), -1)
        } else {
            VibrationEffect.createOneShot(110, VibrationEffect.DEFAULT_AMPLITUDE)
        }
        vibrateWith(context, effect)
    }
}

private fun vibrateWith(context: Context, effect: VibrationEffect) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(effect)
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)?.vibrate(effect)
    }
}

/**
 * Interactive countdown hold timer bottom sheet with a large circular progress ring and
 * L/R unilateral per-side automatic transition with haptic cues.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

    val accent = if (stage == "SWAP") PureLiftColors.Amber else phaseAccent(phase)
    val total = if (stage == "SWAP") 5f else durationSeconds.coerceAtLeast(1).toFloat()
    val fraction = (remaining / total).coerceIn(0f, 1f)
    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PhaseBadge(phase)
            Text(
                text = exerciseName,
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (perSide) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("LEFT" to "Left", "SWAP" to "Switch", "RIGHT" to "Right").forEach { (key, label) ->
                        val active = stage == key
                        PureLiftPillBadge(
                            text = label.uppercase(),
                            color = if (active) Color.Black else MaterialTheme.colorScheme.onSurfaceVariant,
                            containerColor = if (active) accent else MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                }
            }

            Box(
                modifier = Modifier.size(196.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                    val strokeWidth = 14.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = accent,
                        startAngle = -90f,
                        sweepAngle = 360f * fraction,
                        useCenter = false,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = UnitConverter.formatDuration(remaining),
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        text = when (stage) {
                            "LEFT" -> "LEFT SIDE"
                            "SWAP" -> "SWITCH SIDES"
                            "RIGHT" -> "RIGHT SIDE"
                            else -> "HOLD"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Button(
                onClick = {
                    triggerLightHaptic(context)
                    running = !running
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = Color.Black,
                ),
            ) {
                Icon(
                    imageVector = if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = null,
                )
                Spacer(Modifier.width(8.dp))
                Text(if (running) "Pause Timer" else "Start Hold", fontWeight = FontWeight.Bold)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Text("Close", color = MaterialTheme.colorScheme.onSurface)
                }
                FilledTonalButton(
                    onClick = {
                        triggerLightHaptic(context)
                        onComplete(durationSeconds.coerceAtLeast(5))
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp),
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Log Done", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Barbell Plate Calculator bottom sheet with a visual barbell sleeve illustration
 * and quick weight steppers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlateCalculatorDialog(
    initialWeightKg: Double,
    unit: WeightUnit,
    prefs: UserPreferences,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val barWeight = if (unit == WeightUnit.KG) prefs.barWeightKg else prefs.barWeightLb
    val plates = if (unit == WeightUnit.KG) prefs.availablePlatesKg else prefs.availablePlatesLb
    val step = if (unit == WeightUnit.KG) 2.5 else 5.0

    var targetText by remember {
        val init = if (initialWeightKg > 0.0) UnitConverter.formatWeight(initialWeightKg, unit) else formatPlateNum(barWeight)
        mutableStateOf(init)
    }
    val targetValue = targetText.toDoubleOrNull() ?: barWeight
    val breakdown = remember(targetValue, barWeight, plates, unit) {
        PlateCalculator.calculate(targetValue, barWeight, plates, unit)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Plate Calculator", style = MaterialTheme.typography.titleLarge)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StepCircleButton(label = "−", onClick = {
                    val next = (targetValue - step).coerceAtLeast(barWeight)
                    targetText = formatPlateNum(next)
                })
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Target Total (${unit.symbol})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                StepCircleButton(label = "+", onClick = {
                    targetText = formatPlateNum(targetValue + step)
                })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                PureLiftPillBadge(
                    text = "Bar ${formatPlateNum(barWeight)} ${unit.symbol}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                PureLiftPillBadge(
                    text = "Loaded ${formatPlateNum(breakdown.achievedWeight)} ${unit.symbol}",
                    color = PureLiftColors.Emerald,
                    containerColor = PureLiftColors.EmeraldDim,
                )
            }

            // Visual Barbell Sleeve Illustration
            PureLiftCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                contentPadding = PaddingValues(16.dp),
            ) {
                BarbellSleeveCanvas(
                    platesPerSide = breakdown.platesPerSide,
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                )
            }

            if (breakdown.platesPerSide.isEmpty()) {
                Text(
                    "Empty bar — no plates needed.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    "Per side (collar → outside)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(breakdown.platesPerSide.withIndex().toList()) { (_, plate) ->
                        val plateColor = plateColorFor(plate, unit)
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .widthIn(min = 44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(plateColor)
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = formatPlateNum(plate),
                                color = if (plateColor == Color(0xFFEAB308)) Color.Black else Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            if (kotlin.math.abs(breakdown.delta) > 0.05) {
                PureLiftPillBadge(
                    text = "Nearest achievable differs by ${String.format("%.2f", breakdown.delta)} ${unit.symbol}",
                    color = PureLiftColors.Amber,
                    containerColor = PureLiftColors.AmberDim,
                )
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) { Text("Done", fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
private fun BarbellSleeveCanvas(
    platesPerSide: List<Double>,
    modifier: Modifier = Modifier,
) {
    val barBrush = Brush.verticalGradient(
        listOf(Color(0xFF94A3B8), Color(0xFFCBD5E1), Color(0xFF475569)),
    )
    val collarColor = Color(0xFF64748B)
    Canvas(modifier = modifier) {
        val cy = size.height / 2f
        val shaftH = 10.dp.toPx()
        val sleeveH = 16.dp.toPx()
        val collarW = 14.dp.toPx()
        val startX = 8.dp.toPx()

        // Inner shaft extending from left edge
        drawRect(
            brush = barBrush,
            topLeft = Offset(0f, cy - shaftH / 2f),
            size = Size(startX + 26.dp.toPx(), shaftH),
        )
        // Collar stop
        val collarX = startX + 22.dp.toPx()
        drawRoundRect(
            color = collarColor,
            topLeft = Offset(collarX, cy - 22.dp.toPx()),
            size = Size(collarW, 44.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        )
        // Sleeve bar
        val sleeveStartX = collarX + collarW
        drawRoundRect(
            brush = barBrush,
            topLeft = Offset(sleeveStartX, cy - sleeveH / 2f),
            size = Size((size.width - sleeveStartX - 8.dp.toPx()).coerceAtLeast(10f), sleeveH),
            cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
        )

        // Stacked plates left-to-right from collar
        var curX = sleeveStartX + 4.dp.toPx()
        val maxPlateCount = platesPerSide.size.coerceAtLeast(1)
        val availW = (size.width - curX - 24.dp.toPx()).coerceAtLeast(40f)
        val gap = 3.dp.toPx()
        val basePlateW = minOf(18.dp.toPx(), (availW - gap * maxPlateCount) / maxPlateCount).coerceAtLeast(8.dp.toPx())

        platesPerSide.forEach { plate ->
            val ratio = (plate / 25.0).coerceIn(0.38, 1.0).toFloat()
            val h = when {
                plate >= 20 -> 90.dp.toPx()
                plate >= 15 -> 78.dp.toPx()
                plate >= 10 -> 66.dp.toPx()
                plate >= 5 -> 50.dp.toPx()
                else -> (38f + ratio * 12f).dp.toPx()
            }.coerceAtMost(size.height - 6.dp.toPx())
            val plateW = if (plate >= 15) basePlateW else (basePlateW * 0.78f).coerceAtLeast(7.dp.toPx())
            val color = when {
                plate >= 25 || plate >= 45 -> Color(0xFFDC2626)
                plate >= 20 || plate >= 35 -> Color(0xFF2563EB)
                plate >= 15 -> Color(0xFFEAB308)
                plate >= 10 -> Color(0xFF16A34A)
                else -> Color(0xFF64748B)
            }
            if (curX + plateW <= size.width - 6.dp.toPx()) {
                drawRoundRect(
                    color = color,
                    topLeft = Offset(curX, cy - h / 2f),
                    size = Size(plateW, h),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.18f),
                    topLeft = Offset(curX + 1.dp.toPx(), cy - h / 2f + 2.dp.toPx()),
                    size = Size((plateW - 2.dp.toPx()).coerceAtLeast(2f), 4.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
                )
                curX += plateW + gap
            }
        }
    }
}

private fun plateColorFor(plate: Double, unit: WeightUnit): Color = when {
    (unit == WeightUnit.KG && plate >= 25) || (unit == WeightUnit.LB && plate >= 45) -> Color(0xFFDC2626)
    (unit == WeightUnit.KG && plate >= 20) || (unit == WeightUnit.LB && plate >= 35) -> Color(0xFF2563EB)
    (unit == WeightUnit.KG && plate >= 15) || (unit == WeightUnit.LB && plate >= 25) -> Color(0xFFEAB308)
    plate >= 10 -> Color(0xFF16A34A)
    else -> Color(0xFF475569)
}

private fun formatPlateNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.2g", v)

@Composable
private fun StepCircleButton(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * Warm-up Ramp Generator bottom sheet with quick steppers and preview cards.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WarmupGeneratorDialog(
    exerciseName: String,
    initialWorkingWeightKg: Double,
    unit: WeightUnit,
    prefs: UserPreferences,
    onInsertSets: (List<GeneratedWarmupSet>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val step = if (unit == WeightUnit.KG) 5.0 else 10.0
    var weightText by remember {
        val init = if (initialWorkingWeightKg > 0.0) UnitConverter.formatWeight(initialWorkingWeightKg, unit) else "100"
        mutableStateOf(init)
    }
    val workingValue = weightText.toDoubleOrNull() ?: 0.0
    val workingKg = UnitConverter.weightToKg(workingValue, unit)
    val generated = remember(workingKg, unit, prefs.barWeightKg, prefs.barWeightLb) {
        WarmupSetGenerator.generate(workingKg, unit, prefs.barWeightKg, prefs.barWeightLb)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Warm-up Ramp Generator", style = MaterialTheme.typography.titleLarge)
                Text(exerciseName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StepCircleButton(label = "−", onClick = {
                    weightText = formatPlateNum((workingValue - step).coerceAtLeast(0.0))
                })
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Working Set Weight (${unit.symbol})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                StepCircleButton(label = "+", onClick = {
                    weightText = formatPlateNum(workingValue + step)
                })
            }

            generated.forEachIndexed { idx, s ->
                PureLiftCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    cornerRadius = 12.dp,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PureLiftPillBadge(
                                text = "W${idx + 1}",
                                color = PureLiftColors.WarmupOrange,
                                containerColor = PureLiftColors.WarmupOrangeDim,
                            )
                            Text(s.percentLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(
                            "${UnitConverter.formatWeight(s.weightKg, unit, true)} × ${s.reps} reps",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            Button(
                onClick = { onInsertSets(generated) },
                enabled = generated.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
            ) {
                Text("Insert ${generated.size} Warm-up Sets", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerSheet(
    exercises: List<Exercise>,
    initialPhaseFilter: WorkoutPhase? = null,
    onSelect: (Exercise) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Add Exercise", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${filtered.size} found",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises, muscles, equipment...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            val phaseOptions = listOf<WorkoutPhase?>(null) + WorkoutPhase.entries
            PureLiftSegmentedControl(
                options = phaseOptions,
                selected = phaseFilter,
                label = { it?.shortLabel ?: "All" },
                onSelect = { phaseFilter = it },
                modifier = Modifier.fillMaxWidth(),
            )

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    SelectableChipPill(
                        label = "Any Muscle",
                        selected = muscleFilter == null,
                        onClick = { muscleFilter = null },
                    )
                }
                items(MuscleGroup.entries.take(18)) { m ->
                    SelectableChipPill(
                        label = m.label,
                        selected = muscleFilter == m,
                        onClick = { muscleFilter = if (muscleFilter == m) null else m },
                    )
                }
            }

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "No exercises match \"$query\".\nTry clearing filters or create a custom exercise from the Library.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 24.dp),
                ) {
                    items(filtered, key = { it.id }) { ex ->
                        PureLiftCard(
                            onClick = { onSelect(ex) },
                            cornerRadius = 12.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(phaseAccent(ex.defaultPhase)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        ex.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        "${ex.primaryMuscle.label} · ${ex.equipment.label}" +
                                            if (ex.sideMode == SideMode.PER_SIDE) " · L/R" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (ex.defaultPhase != WorkoutPhase.MAIN) {
                                    PhaseBadge(ex.defaultPhase)
                                }
                                if (ex.isFavorite) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        tint = PureLiftColors.Amber,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                                Icon(
                                    Icons.Default.AddCircleOutline,
                                    contentDescription = "Add",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SelectableChipPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(999.dp)
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .height(34.dp)
            .clip(shape)
            .background(bg)
            .border(1.dp, border, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = fg,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobilityPresetPickerDialog(
    presets: List<MobilityPresetWithItems>,
    phase: WorkoutPhase,
    onSelect: (MobilityPresetWithItems) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val matching = remember(presets, phase) { presets.filter { it.preset.phase == phase } }
    val accent = phaseAccent(phase)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Attach ${phase.label} Preset", style = MaterialTheme.typography.titleLarge)
                PhaseBadge(phase)
            }
            if (matching.isEmpty()) {
                Text(
                    "No saved ${phase.label.lowercase()} presets yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                matching.forEach { preset ->
                    PureLiftCard(
                        onClick = { onSelect(preset) },
                        cornerRadius = 14.dp,
                        contentPadding = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                preset.preset.name,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            PureLiftPillBadge(
                                text = "${preset.items.size} drills",
                                color = accent,
                                containerColor = phaseContainer(phase),
                            )
                        }
                        if (preset.preset.description.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                preset.preset.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            preset.items.joinToString(" · ") { it.exercise.name },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
