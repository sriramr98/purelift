package com.purelift.app.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.onboarding.installStarterPplRoutines
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.RoutineFolder
import com.purelift.core.model.RoutineWithDetails
import com.purelift.core.model.UserPreferences
import com.purelift.core.model.WorkoutPhase
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutHubScreen(
    container: AppContainer,
    onOpenActiveWorkout: () -> Unit,
    onEditRoutine: (String?) -> Unit,
    onOpenExercises: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val folders by container.routineRepo.observeFolders().collectAsState(initial = emptyList())
    val routines by container.routineRepo.observeRoutines().collectAsState(initial = emptyList())
    val completedWorkouts by container.workoutRepo.observeCompletedWorkouts().collectAsState(initial = emptyList())
    val mobilityPresets by container.routineRepo.observeMobilityPresets().collectAsState(initial = emptyList())
    val exercises by container.exerciseRepo.observeAll().collectAsState(initial = emptyList())
    val prefs by container.prefsRepo.preferences.collectAsState(initial = UserPreferences())
    val connectedWatch by container.wearSync.connectedWatchName.collectAsState()

    var showNewFolderSheet by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameFolderTarget by remember { mutableStateOf<RoutineFolder?>(null) }
    var showPresetsSheet by remember { mutableStateOf(false) }

    val weekAgoMs = remember(completedWorkouts) { System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000 }
    val weeklyWorkouts = remember(completedWorkouts, weekAgoMs) {
        completedWorkouts.filter { it.workout.startedAtEpochMs >= weekAgoMs }
    }
    val weeklyVolumeKg = remember(weeklyWorkouts) { weeklyWorkouts.sumOf { it.workingVolumeKg } }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftScreenHeader(
            title = "PureLift",
            subtitleContent = if (connectedWatch != null) {
                {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(PureLiftColors.Emerald),
                        )
                        Text(
                            "Watch connected",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureLiftColors.Emerald,
                        )
                    }
                }
            } else null,
            actions = {
                PureLiftIconCircleButton(
                    icon = Icons.Default.SelfImprovement,
                    contentDescription = "Mobility Presets",
                    tint = PureLiftColors.WarmupOrange,
                    onClick = { showPresetsSheet = true },
                )
                PureLiftIconCircleButton(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = "Exercise Library",
                    onClick = onOpenExercises,
                )
            },
        )

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 120.dp),
        ) {
            // Weekly Momentum Hero Card
            item(key = "hero_card") {
                PureLiftCard(
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        val goal = prefs.weeklyWorkoutGoal.coerceAtLeast(1)
                        val progress = (weeklyWorkouts.size.toFloat() / goal).coerceIn(0f, 1f)
                        val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        val ringColor = if (weeklyWorkouts.size >= goal) PureLiftColors.Emerald else MaterialTheme.colorScheme.primary

                        Box(modifier = Modifier.size(66.dp), contentAlignment = Alignment.Center) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                                val stroke = 6.dp.toPx()
                                drawArc(
                                    color = trackColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(stroke, cap = StrokeCap.Round),
                                )
                                if (progress > 0f) {
                                    drawArc(
                                        color = ringColor,
                                        startAngle = -90f,
                                        sweepAngle = 360f * progress,
                                        useCenter = false,
                                        style = Stroke(stroke, cap = StrokeCap.Round),
                                    )
                                }
                            }
                            Text(
                                "${weeklyWorkouts.size}/$goal",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }

                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                if (weeklyWorkouts.size >= goal) "Weekly goal hit" else "This week's momentum",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                "${UnitConverter.formatVolume(weeklyVolumeKg, prefs.defaultWeightUnit)} lifted · ${completedWorkouts.size} total sessions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Button(
                        onClick = {
                            scope.launch {
                                container.workoutRepo.startEmptyWorkout()
                                onOpenActiveWorkout()
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Start Empty Workout", fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Routines Header
            item(key = "routines_hdr") {
                Spacer(Modifier.height(4.dp))
                PureLiftSectionHeader(
                    title = "Routines",
                    subtitle = if (routines.isNotEmpty()) "${routines.size} saved" else null,
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            PureLiftIconCircleButton(
                                icon = Icons.Default.CreateNewFolder,
                                contentDescription = "New Folder",
                                size = 38.dp,
                                onClick = { showNewFolderSheet = true },
                            )
                            FilledTonalButton(
                                onClick = { onEditRoutine(null) },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                modifier = Modifier.height(38.dp),
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New Routine", style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    },
                )
            }

            val unfiled = routines.filter { it.routine.folderId == null }
            if (unfiled.isNotEmpty()) {
                items(unfiled, key = { it.routine.id }) { rw ->
                    RoutineCard(
                        routine = rw,
                        onStart = {
                            scope.launch {
                                container.workoutRepo.startWorkoutFromRoutine(
                                    rw,
                                    autoSuggestMobility = prefs.autoSuggestMobility,
                                    catalog = exercises,
                                )
                                onOpenActiveWorkout()
                            }
                        },
                        onEdit = { onEditRoutine(rw.routine.id) },
                        onToggleFavorite = {
                            scope.launch { container.routineRepo.setRoutineFavorite(rw.routine.id, !rw.routine.isFavorite) }
                        },
                    )
                }
            }

            folders.forEach { folder ->
                val folderRoutines = routines.filter { it.routine.folderId == folder.id }
                item(key = "folder_${folder.id}") {
                    var menuOpen by remember { mutableStateOf(false) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .clickable {
                                scope.launch { container.routineRepo.setFolderCollapsed(folder.id, !folder.isCollapsed) }
                            }
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (folder.isCollapsed) Icons.Default.Folder else Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            folder.name,
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        PureLiftPillBadge(
                            text = "${folderRoutines.size}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        Box {
                            IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.MoreVert, contentDescription = "Folder actions", modifier = Modifier.size(18.dp))
                            }
                            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text("Rename Folder") },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    onClick = { menuOpen = false; renameFolderTarget = folder },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete Folder", color = PureLiftColors.DangerRed) },
                                    leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = PureLiftColors.DangerRed) },
                                    onClick = {
                                        menuOpen = false
                                        scope.launch { container.routineRepo.deleteFolder(folder.id) }
                                    },
                                )
                            }
                        }
                        Icon(
                            if (folder.isCollapsed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }
                if (!folder.isCollapsed) {
                    items(folderRoutines, key = { it.routine.id }) { rw ->
                        RoutineCard(
                            routine = rw,
                            onStart = {
                                scope.launch {
                                    container.workoutRepo.startWorkoutFromRoutine(
                                        rw,
                                        autoSuggestMobility = prefs.autoSuggestMobility,
                                        catalog = exercises,
                                    )
                                    onOpenActiveWorkout()
                                }
                            },
                            onEdit = { onEditRoutine(rw.routine.id) },
                            onToggleFavorite = {
                                scope.launch { container.routineRepo.setRoutineFavorite(rw.routine.id, !rw.routine.isFavorite) }
                            },
                        )
                    }
                }
            }

            if (routines.isEmpty()) {
                item(key = "empty_routines") {
                    PureLiftEmptyState(
                        icon = Icons.Default.FitnessCenter,
                        title = "No routines yet",
                        subtitle = "Load our balanced Push / Pull / Legs starter split (with tailored Warm-up & Cool-down phases), or build your own.",
                        primaryActionLabel = "Load Starter PPL Routines",
                        onPrimaryAction = {
                            scope.launch { installStarterPplRoutines(container) }
                        },
                        secondaryActionLabel = "Create Custom Routine",
                        onSecondaryAction = { onEditRoutine(null) },
                    )
                }
            }
        }
    }

    if (showNewFolderSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showNewFolderSheet = false },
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
                Text("New Routine Folder", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name (e.g. PPL, Upper/Lower)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val name = newFolderName.trim()
                        if (name.isNotEmpty()) {
                            scope.launch {
                                container.routineRepo.saveFolder(
                                    RoutineFolder(UUID.randomUUID().toString(), name, folders.size),
                                )
                            }
                        }
                        newFolderName = ""
                        showNewFolderSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Create Folder", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    renameFolderTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { renameFolderTarget = null },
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
                Text("Rename Folder", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Folder name") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val trimmed = text.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch { container.routineRepo.saveFolder(target.copy(name = trimmed)) }
                        }
                        renameFolderTarget = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Save Name", fontWeight = FontWeight.SemiBold) }
            }
        }
    }

    if (showPresetsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showPresetsSheet = false },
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
                Text("Mobility Presets", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Attach reusable Warm-up & Cool-down packs inside any routine or live workout.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                mobilityPresets.forEach { preset ->
                    PureLiftCard(cornerRadius = 14.dp, contentPadding = PaddingValues(14.dp)) {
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
                            PhaseBadge(preset.preset.phase)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            preset.items.joinToString(" · ") { it.exercise.name },
                            style = MaterialTheme.typography.bodySmall,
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

@Composable
private fun RoutineCard(
    routine: RoutineWithDetails,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val preview = remember(routine) {
        routine.mainExercises.take(3).joinToString(" · ") { it.exercise.name }
            .ifBlank { routine.exercises.take(3).joinToString(" · ") { it.exercise.name } }
    }
    PureLiftCard(onClick = onEdit, contentPadding = PaddingValues(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                routine.routine.name,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            IconButton(onClick = onToggleFavorite, modifier = Modifier.size(32.dp)) {
                Icon(
                    if (routine.routine.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (routine.routine.isFavorite) PureLiftColors.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        if (preview.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                preview,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (routine.warmupExercises.isNotEmpty()) {
                PureLiftPillBadge("WU ${routine.warmupExercises.size}", PureLiftColors.WarmupOrange, PureLiftColors.WarmupOrangeDim)
            }
            PureLiftPillBadge("Main ${routine.mainExercises.size}", PureLiftColors.ElectricBlue, PureLiftColors.ElectricBlueDim)
            if (routine.cooldownExercises.isNotEmpty()) {
                PureLiftPillBadge("CD ${routine.cooldownExercises.size}", PureLiftColors.CooldownViolet, PureLiftColors.CooldownVioletDim)
            }
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                formatRelativePerformed(routine.routine.lastPerformedEpochMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onStart,
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier.height(38.dp),
                shape = RoundedCornerShape(10.dp),
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Start", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun formatRelativePerformed(epochMs: Long?): String {
    if (epochMs == null) return "Never performed"
    val days = ((System.currentTimeMillis() - epochMs) / (24L * 60 * 60 * 1000)).coerceAtLeast(0)
    return when (days) {
        0L -> "Performed today"
        1L -> "Performed yesterday"
        in 2L..29L -> "$days days ago"
        else -> "${days / 30} mo ago"
    }
}
