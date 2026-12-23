package com.purelift.app.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.PhaseBadge
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.core.model.*
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseLibraryScreen(
    container: AppContainer,
    onOpenChart: (String) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val exercises by container.exerciseRepo.observeAll().collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }
    var phaseFilter by remember { mutableStateOf<WorkoutPhase?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filtered = remember(exercises, query, phaseFilter) {
        exercises.filter { ex ->
            (phaseFilter == null || ex.defaultPhase == phaseFilter) &&
                (query.isBlank() || ex.name.contains(query, ignoreCase = true) ||
                    ex.primaryMuscle.label.contains(query, ignoreCase = true))
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Exercise Library (${exercises.size})") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Back") } },
                actions = {
                    IconButton(onClick = { showCreateDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Create Custom Exercise")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises, muscles...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(selected = phaseFilter == null, onClick = { phaseFilter = null }, label = { Text("All") }) }
                items(WorkoutPhase.entries) { p ->
                    FilterChip(selected = phaseFilter == p, onClick = { phaseFilter = p }, label = { Text(p.label) })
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
                            .clickable { onOpenChart(ex.id) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(ex.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${ex.primaryMuscle.label} • ${ex.equipment.label}" + if (ex.isCustom) " • Custom" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (ex.defaultPhase != WorkoutPhase.MAIN) {
                            PhaseBadge(ex.defaultPhase)
                        }
                        IconButton(onClick = { scope.launch { container.exerciseRepo.setFavorite(ex.id, !ex.isFavorite) } }) {
                            Icon(
                                if (ex.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "Favorite",
                                tint = if (ex.isFavorite) PureLiftColors.Amber else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var primary by remember { mutableStateOf(MuscleGroup.CHEST) }
        var equipment by remember { mutableStateOf(EquipmentType.MACHINE) }
        var phase by remember { mutableStateOf(WorkoutPhase.MAIN) }
        var sideMode by remember { mutableStateOf(SideMode.BILATERAL) }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create Custom Exercise") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name") }, singleLine = true)
                    Text("Phase", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(WorkoutPhase.entries) { p ->
                            FilterChip(selected = phase == p, onClick = { phase = p }, label = { Text(p.shortLabel) })
                        }
                    }
                    Text("Primary Muscle", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(MuscleGroup.entries.take(18)) { m ->
                            FilterChip(selected = primary == m, onClick = { primary = m }, label = { Text(m.label) })
                        }
                    }
                    Text("Equipment", style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(EquipmentType.entries.take(10)) { e ->
                            FilterChip(selected = equipment == e, onClick = { equipment = e }, label = { Text(e.label) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = sideMode == SideMode.PER_SIDE, onCheckedChange = { sideMode = if (it) SideMode.PER_SIDE else SideMode.BILATERAL })
                        Text("Track Per Side (L/R)")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        scope.launch {
                            container.exerciseRepo.upsert(
                                Exercise(
                                    id = "custom_${UUID.randomUUID()}",
                                    name = trimmed,
                                    hevyAliases = listOf(trimmed),
                                    primaryMuscle = primary,
                                    equipment = equipment,
                                    category = if (phase == WorkoutPhase.MAIN) ExerciseCategory.WEIGHT_REPS else ExerciseCategory.DURATION,
                                    defaultPhase = phase,
                                    sideMode = sideMode,
                                    isCustom = true,
                                    createdAtEpochMs = System.currentTimeMillis(),
                                ),
                            )
                        }
                    }
                    showCreateDialog = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } },
        )
    }
}
