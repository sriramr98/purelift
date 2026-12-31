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

@Composable
fun phaseAccent(phase: WorkoutPhase): Color = when (phase) {
    WorkoutPhase.WARMUP -> PureLiftColors.WarmupOrange
    WorkoutPhase.MAIN -> PureLiftColors.Vermilion
    WorkoutPhase.COOLDOWN -> MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
fun phaseContainer(phase: WorkoutPhase): Color = when (phase) {
    WorkoutPhase.WARMUP -> PureLiftColors.warmupTint()
    WorkoutPhase.MAIN -> PureLiftColors.mainTint()
    WorkoutPhase.COOLDOWN -> MaterialTheme.colorScheme.surfaceContainerHigh
}

@Composable
fun PhaseBadge(phase: WorkoutPhase, modifier: Modifier = Modifier) {
    val label = when (phase) {
        WorkoutPhase.WARMUP -> "01 · WARM-UP"
        WorkoutPhase.MAIN -> "02 · MAIN"
        WorkoutPhase.COOLDOWN -> "03 · COOL-DOWN"
    }
    PureLiftPillBadge(
        text = label,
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
 * Swiss Editorial Mobility Hold Timer sheet matching Board 2:
 * warm alabaster surface, LEFT — 5S SWAP — RIGHT node bar, ink/vermilion ring,
 * jet-black Pause button & hairline Log Done button.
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

    val total = if (stage == "SWAP") 5f else durationSeconds.coerceAtLeast(1).toFloat()
    val fraction = (remaining / total).coerceIn(0f, 1f)
    val trackInk = MaterialTheme.colorScheme.onBackground

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PureLiftPillBadge(
                text = buildString {
                    append(if (phase == WorkoutPhase.WARMUP) "01 · WARM-UP" else "03 · COOL-DOWN")
                    if (perSide) append(" · PER SIDE")
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            Text(
                text = exerciseName,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (perSide) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf("LEFT" to "LEFT", "SWAP" to "5S SWAP", "RIGHT" to "RIGHT").forEachIndexed { idx, (key, label) ->
                        val active = stage == key
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(if (active) PureLiftColors.Vermilion else Color.Transparent)
                                    .border(
                                        1.5.dp,
                                        if (active) PureLiftColors.Vermilion else MaterialTheme.colorScheme.outline,
                                        CircleShape,
                                    ),
                            )
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) PureLiftColors.Vermilion else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (idx < 2) {
                            HorizontalDivider(
                                modifier = Modifier.weight(1f).padding(bottom = 16.dp, start = 4.dp, end = 4.dp),
                                thickness = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier.size(204.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                    drawArc(
                        color = trackInk,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = PureLiftColors.Vermilion,
                        startAngle = -90f,
                        sweepAngle = 360f * fraction,
                        useCenter = false,
                        style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = UnitConverter.formatDuration(remaining),
                        fontSize = 42.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        style = MaterialTheme.typography.labelMedium.copy(fontSize = 42.sp, lineHeight = 46.sp),
                    )
                    Text(
                        text = when (stage) {
                            "LEFT" -> "LEFT SIDE · ${durationSeconds}S"
                            "SWAP" -> "SWITCH SIDES"
                            "RIGHT" -> "RIGHT SIDE · ${durationSeconds}S"
                            else -> "HOLD ${durationSeconds} SECONDS"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Button(
                onClick = {
                    triggerLightHaptic(context)
                    running = !running
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) {
                Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (running) "Pause Hold" else "Start Hold", fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    triggerLightHaptic(context)
                    onComplete(durationSeconds.coerceAtLeast(5))
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(999.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Text("Log Done", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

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
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("UTILITY · BARBELL", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Plate Calculator", style = MaterialTheme.typography.headlineSmall)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StepCircleButton("−") {
                    targetText = formatPlateNum((targetValue - step).coerceAtLeast(barWeight))
                }
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Total (${unit.symbol})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                StepCircleButton("+") {
                    targetText = formatPlateNum(targetValue + step)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PureLiftPillBadge(
                    text = "BAR ${formatPlateNum(barWeight)} ${unit.symbol}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                PureLiftPillBadge(
                    text = "LOADED ${formatPlateNum(breakdown.achievedWeight)} ${unit.symbol}",
                    color = PureLiftColors.Vermilion,
                    containerColor = PureLiftColors.vermilionTint(),
                )
            }

            MonolithHeroCard(cornerRadius = 18.dp, contentPadding = PaddingValues(16.dp)) {
                BarbellSleeveCanvas(
                    platesPerSide = breakdown.platesPerSide,
                    modifier = Modifier.fillMaxWidth().height(106.dp),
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
                Text("PER SIDE (COLLAR → OUTSIDE)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(breakdown.platesPerSide.withIndex().toList()) { (_, plate) ->
                        val plateColor = plateColorFor(plate, unit)
                        Box(
                            modifier = Modifier
                                .height(46.dp)
                                .widthIn(min = 46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(plateColor)
                                .padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = formatPlateNum(plate),
                                color = if (plateColor == Color(0xFFEAB308)) Color.Black else Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }

            if (kotlin.math.abs(breakdown.delta) > 0.05) {
                PureLiftPillBadge(
                    text = "Nearest differs by ${String.format("%.2f", breakdown.delta)} ${unit.symbol}",
                    color = PureLiftColors.Vermilion,
                    containerColor = PureLiftColors.vermilionTint(),
                )
            }

            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
            ) { Text("Done", fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun BarbellSleeveCanvas(platesPerSide: List<Double>, modifier: Modifier = Modifier) {
    val barBrush = Brush.verticalGradient(listOf(Color(0xFF9CA3AF), Color(0xFFD1D5DB), Color(0xFF4B5563)))
    Canvas(modifier = modifier) {
        val cy = size.height / 2f
        val shaftH = 10.dp.toPx()
        val sleeveH = 16.dp.toPx()
        val collarW = 14.dp.toPx()
        val startX = 8.dp.toPx()
        drawRect(brush = barBrush, topLeft = Offset(0f, cy - shaftH / 2f), size = Size(startX + 26.dp.toPx(), shaftH))
        val collarX = startX + 22.dp.toPx()
        drawRoundRect(Color(0xFF6B7280), Offset(collarX, cy - 22.dp.toPx()), Size(collarW, 44.dp.toPx()), CornerRadius(4.dp.toPx(), 4.dp.toPx()))
        val sleeveStartX = collarX + collarW
        drawRoundRect(barBrush, Offset(sleeveStartX, cy - sleeveH / 2f), Size((size.width - sleeveStartX - 8.dp.toPx()).coerceAtLeast(10f), sleeveH), CornerRadius(3.dp.toPx(), 3.dp.toPx()))

        var curX = sleeveStartX + 4.dp.toPx()
        val maxPlateCount = platesPerSide.size.coerceAtLeast(1)
        val availW = (size.width - curX - 24.dp.toPx()).coerceAtLeast(40f)
        val gap = 3.dp.toPx()
        val basePlateW = minOf(18.dp.toPx(), (availW - gap * maxPlateCount) / maxPlateCount).coerceAtLeast(8.dp.toPx())

        platesPerSide.forEach { plate ->
            val h = when {
                plate >= 20 -> 88.dp.toPx()
                plate >= 15 -> 76.dp.toPx()
                plate >= 10 -> 64.dp.toPx()
                plate >= 5 -> 48.dp.toPx()
                else -> 38.dp.toPx()
            }.coerceAtMost(size.height - 6.dp.toPx())
            val plateW = if (plate >= 15) basePlateW else (basePlateW * 0.78f).coerceAtLeast(7.dp.toPx())
            val color = when {
                plate >= 25 || plate >= 45 -> PureLiftColors.Vermilion
                plate >= 20 || plate >= 35 -> Color(0xFFF5F4F0)
                plate >= 15 -> Color(0xFFEAB308)
                plate >= 10 -> Color(0xFF16A34A)
                else -> Color(0xFF6B7280)
            }
            if (curX + plateW <= size.width - 6.dp.toPx()) {
                drawRoundRect(color, Offset(curX, cy - h / 2f), Size(plateW, h), CornerRadius(4.dp.toPx(), 4.dp.toPx()))
                curX += plateW + gap
            }
        }
    }
}

private fun plateColorFor(plate: Double, unit: WeightUnit): Color = when {
    (unit == WeightUnit.KG && plate >= 25) || (unit == WeightUnit.LB && plate >= 45) -> PureLiftColors.Vermilion
    (unit == WeightUnit.KG && plate >= 20) || (unit == WeightUnit.LB && plate >= 35) -> Color(0xFF111214)
    (unit == WeightUnit.KG && plate >= 15) || (unit == WeightUnit.LB && plate >= 25) -> Color(0xFFEAB308)
    plate >= 10 -> Color(0xFF16A34A)
    else -> Color(0xFF6B6A65)
}

private fun formatPlateNum(v: Double): String =
    if (v % 1.0 == 0.0) v.toInt().toString() else String.format("%.2g", v)

@Composable
private fun StepCircleButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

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
        containerColor = MaterialTheme.colorScheme.background,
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
                Text("WARM-UP RAMP", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(exerciseName, style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StepCircleButton("−") { weightText = formatPlateNum((workingValue - step).coerceAtLeast(0.0)) }
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text("Working Weight (${unit.symbol})") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f),
                )
                StepCircleButton("+") { weightText = formatPlateNum(workingValue + step) }
            }
            generated.forEachIndexed { idx, s ->
                EditorialHairlineRow(
                    indexLabel = "W${idx + 1}",
                    title = "${UnitConverter.formatWeight(s.weightKg, unit, true)} × ${s.reps} reps",
                    subtitle = s.percentLabel,
                    trailing = {},
                )
            }
            Button(
                onClick = { onInsertSets(generated) },
                enabled = generated.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
            ) {
                Text("Insert ${generated.size} Warm-up Sets", fontWeight = FontWeight.Bold)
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
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Add Exercise", style = MaterialTheme.typography.headlineSmall)
                Text("${filtered.size} FOUND", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises, muscles…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            PureLiftSegmentedControl(
                options = listOf<WorkoutPhase?>(null) + WorkoutPhase.entries,
                selected = phaseFilter,
                label = { it?.shortLabel ?: "All" },
                onSelect = { phaseFilter = it },
                modifier = Modifier.fillMaxWidth(),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { SelectableChipPill("Any", muscleFilter == null, { muscleFilter = null }) }
                items(MuscleGroup.entries.take(18)) { m ->
                    SelectableChipPill(m.label, muscleFilter == m, { muscleFilter = if (muscleFilter == m) null else m })
                }
            }
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(filtered, key = { it.id }) { ex ->
                    EditorialHairlineRow(
                        indexLabel = ex.defaultPhase.shortLabel.uppercase(),
                        title = ex.name,
                        subtitle = "${ex.primaryMuscle.label} · ${ex.equipment.label}" + if (ex.sideMode == SideMode.PER_SIDE) " · L/R" else "",
                        onClick = { onSelect(ex) },
                        trailing = {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = "Add", tint = PureLiftColors.Vermilion, modifier = Modifier.size(20.dp))
                        },
                    )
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
    val bg = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val border = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.outlineVariant

    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = fg, maxLines = 1)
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background,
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
                Text("${phase.label} Presets", style = MaterialTheme.typography.headlineSmall)
                PhaseBadge(phase)
            }
            if (matching.isEmpty()) {
                Text("No saved ${phase.label.lowercase()} presets yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                matching.forEachIndexed { idx, preset ->
                    EditorialHairlineRow(
                        indexLabel = "0${idx + 1}",
                        title = preset.preset.name,
                        subtitle = "${preset.items.size} drills · ${preset.items.take(2).joinToString(", ") { it.exercise.name }}",
                        onClick = { onSelect(preset) },
                    )
                }
            }
        }
    }
}
