package com.purelift.app.ui.workout

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
import com.purelift.app.ui.onboarding.installStarterPplRoutines
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.RoutineFolder
import com.purelift.core.model.RoutineWithDetails
import com.purelift.core.model.UserPreferences
import kotlinx.coroutines.launch
import java.util.Calendar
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

    val weekOfYear = remember { Calendar.getInstance().get(Calendar.WEEK_OF_YEAR) }
    val weekAgoMs = remember(completedWorkouts) { System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000 }
    val weeklyWorkouts = remember(completedWorkouts, weekAgoMs) {
        completedWorkouts.filter { it.workout.startedAtEpochMs >= weekAgoMs }
    }
    val weeklyVolumeKg = remember(weeklyWorkouts) { weeklyWorkouts.sumOf { it.workingVolumeKg } }

    // Feature the favorite routine or first routine in the signature Jet-Black Monolith Hero Card
    val featuredRoutine = remember(routines) {
        routines.firstOrNull { it.routine.isFavorite } ?: routines.firstOrNull()
    }
    val remainingRoutines = remember(routines, featuredRoutine) {
        if (featuredRoutine == null) emptyList() else routines.filter { it.routine.id != featuredRoutine.routine.id }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        PureLiftEditorialHeader(
            kicker = "PURELIFT · STRENGTH",
            title = "Week $weekOfYear",
            trailingMetric = "${String.format("%02d", weeklyWorkouts.size)}/${String.format("%02d", prefs.weeklyWorkoutGoal)}",
            subtitleContent = if (connectedWatch != null) {
                {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(PureLiftColors.Emerald))
                        Text("WATCH", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.Emerald)
                    }
                }
            } else null,
            actions = {
                PureLiftIconCircleButton(
                    icon = Icons.Default.SelfImprovement,
                    contentDescription = "Mobility Presets",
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
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Signature Jet-Black Monolith Hero Card
            item(key = "hero_monolith") {
                if (featuredRoutine != null) {
                    val totalSets = featuredRoutine.exercises.sumOf { it.sets.size }
                    val volHint = if (weeklyVolumeKg > 0.0) {
                        " · ${UnitConverter.formatVolume(weeklyVolumeKg, prefs.defaultWeightUnit)} WK VOL"
                    } else ""
                    MonolithHeroCard(contentPadding = PaddingValues(22.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "SESSION 01 · ${if (featuredRoutine.routine.isFavorite) "PINNED" else "NEXT UP"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = PureLiftColors.MonolithMuted,
                            )
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit Routine",
                                tint = PureLiftColors.MonolithMuted,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .clickable { onEditRoutine(featuredRoutine.routine.id) },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            featuredRoutine.routine.name,
                            style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp, lineHeight = 34.sp),
                            color = PureLiftColors.MonolithText,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "01 WU (${featuredRoutine.warmupExercises.size}) · 02 MAIN (${featuredRoutine.mainExercises.size}) · 03 CD (${featuredRoutine.cooldownExercises.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureLiftColors.MonolithMuted,
                        )
                        Spacer(Modifier.height(22.dp))
                        Text(
                            "${featuredRoutine.exercises.size} EXERCISES · $totalSets SETS$volHint",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureLiftColors.MonolithText.copy(alpha = 0.8f),
                        )
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    container.workoutRepo.startWorkoutFromRoutine(
                                        featuredRoutine,
                                        autoSuggestMobility = prefs.autoSuggestMobility,
                                        catalog = exercises,
                                    )
                                    onOpenActiveWorkout()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PureLiftColors.Vermilion,
                                contentColor = Color.White,
                            ),
                        ) {
                            Text("Start", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    MonolithHeroCard(contentPadding = PaddingValues(22.dp)) {
                        Text("PURELIFT · SESSION 01", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted)
                        Spacer(Modifier.height(8.dp))
                        Text("Ready to train", style = MaterialTheme.typography.displaySmall.copy(fontSize = 30.sp), color = PureLiftColors.MonolithText)
                        Spacer(Modifier.height(6.dp))
                        Text("01 WARM-UP · 02 MAIN · 03 COOL-DOWN", style = MaterialTheme.typography.labelSmall, color = PureLiftColors.MonolithMuted)
                        Spacer(Modifier.height(22.dp))
                        Button(
                            onClick = {
                                scope.launch {
                                    container.workoutRepo.startEmptyWorkout()
                                    onOpenActiveWorkout()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PureLiftColors.Vermilion,
                                contentColor = Color.White,
                            ),
                        ) {
                            Text("Start Empty Workout", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Numbered Editorial Routine List
            if (remainingRoutines.isNotEmpty()) {
                item(key = "routines_list_block") {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        remainingRoutines.forEachIndexed { idx, rw ->
                            EditorialHairlineRow(
                                indexLabel = String.format("%02d", idx + 2),
                                title = rw.routine.name,
                                subtitle = "${rw.warmupExercises.size} WU · ${rw.mainExercises.size} MAIN · ${rw.cooldownExercises.size} CD",
                                onClick = { onEditRoutine(rw.routine.id) },
                                trailing = {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                                .clickable {
                                                    scope.launch {
                                                        container.workoutRepo.startWorkoutFromRoutine(
                                                            rw,
                                                            autoSuggestMobility = prefs.autoSuggestMobility,
                                                            catalog = exercises,
                                                        )
                                                        onOpenActiveWorkout()
                                                    }
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = "Start ${rw.routine.name}", tint = PureLiftColors.Vermilion, modifier = Modifier.size(18.dp))
                                        }
                                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Empty routines onboarding nudge
            if (routines.isEmpty()) {
                item(key = "empty_routines") {
                    PureLiftEmptyState(
                        icon = Icons.Default.FitnessCenter,
                        title = "No saved routines yet",
                        subtitle = "Load our Push / Pull / Legs starter split with Warm-up & Cool-down drills, or build your own.",
                        primaryActionLabel = "Load Starter PPL",
                        onPrimaryAction = { scope.launch { installStarterPplRoutines(container) } },
                        secondaryActionLabel = "Create Custom Routine",
                        onSecondaryAction = { onEditRoutine(null) },
                    )
                }
            }

            // Editorial Quick Actions row
            item(key = "quick_actions") {
                Spacer(Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (featuredRoutine != null) {
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    container.workoutRepo.startEmptyWorkout()
                                    onOpenActiveWorkout()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onBackground)
                            Spacer(Modifier.width(6.dp))
                            Text("Start Empty Workout", color = MaterialTheme.colorScheme.onBackground, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { onEditRoutine(null) },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text("+ Routine", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.labelLarge)
                        }
                        OutlinedButton(
                            onClick = { showNewFolderSheet = true },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Text("+ Folder", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (folders.isNotEmpty()) {
                item(key = "folders_hdr") {
                    Spacer(Modifier.height(4.dp))
                    PureLiftSectionHeader(title = "Folders")
                }
                itemsIndexed(folders, key = { _, f -> "folder_${f.id}" }) { idx, folder ->
                    val count = routines.count { it.routine.folderId == folder.id }
                    var menuOpen by remember { mutableStateOf(false) }
                    EditorialHairlineRow(
                        indexLabel = String.format("%02d", idx + 1),
                        title = folder.name,
                        subtitle = "$count routines",
                        onClick = { renameFolderTarget = folder },
                        trailing = {
                            Box {
                                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "Folder actions", modifier = Modifier.size(18.dp))
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menuOpen = false; renameFolderTarget = folder })
                                    DropdownMenuItem(
                                        text = { Text("Delete", color = PureLiftColors.DangerRed) },
                                        onClick = {
                                            menuOpen = false
                                            scope.launch { container.routineRepo.deleteFolder(folder.id) }
                                        },
                                    )
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    if (showNewFolderSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showNewFolderSheet = false }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("New Folder", style = MaterialTheme.typography.headlineSmall)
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
                            scope.launch { container.routineRepo.saveFolder(RoutineFolder(UUID.randomUUID().toString(), name, folders.size)) }
                        }
                        newFolderName = ""
                        showNewFolderSheet = false
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                ) { Text("Create Folder", fontWeight = FontWeight.Bold) }
            }
        }
    }

    renameFolderTarget?.let { target ->
        var text by remember(target.id) { mutableStateOf(target.name) }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { renameFolderTarget = null }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Rename Folder", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("Folder name") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        val trimmed = text.trim()
                        if (trimmed.isNotEmpty()) scope.launch { container.routineRepo.saveFolder(target.copy(name = trimmed)) }
                        renameFolderTarget = null
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer),
                ) { Text("Save Name", fontWeight = FontWeight.Bold) }
            }
        }
    }

    if (showPresetsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showPresetsSheet = false }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("Mobility Presets", style = MaterialTheme.typography.headlineSmall)
                Text("Reusable Warm-up & Cool-down packs for any workout.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                mobilityPresets.forEachIndexed { idx, preset ->
                    EditorialHairlineRow(
                        indexLabel = preset.preset.phase.shortLabel.uppercase(),
                        title = preset.preset.name,
                        subtitle = preset.items.joinToString(" · ") { it.exercise.name },
                        trailing = {},
                    )
                }
            }
        }
    }
}
