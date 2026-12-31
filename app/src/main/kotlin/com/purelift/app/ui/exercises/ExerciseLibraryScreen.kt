package com.purelift.app.ui.exercises

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.purelift.app.AppContainer
import com.purelift.app.ui.components.*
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
    var showCreateSheet by remember { mutableStateOf(false) }

    val filtered = remember(exercises, query, phaseFilter) {
        exercises.filter { ex ->
            (phaseFilter == null || ex.defaultPhase == phaseFilter) &&
                (query.isBlank() || ex.name.contains(query, ignoreCase = true) ||
                    ex.primaryMuscle.label.contains(query, ignoreCase = true) ||
                    ex.equipment.label.contains(query, ignoreCase = true))
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                TopAppBar(
                    title = { Text("Library · ${exercises.size}", style = MaterialTheme.typography.titleLarge) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    navigationIcon = {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                    },
                    actions = {
                        Button(
                            onClick = { showCreateSheet = true },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                            modifier = Modifier.padding(end = 12.dp).height(34.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                        ) { Text("+ Custom", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search exercises, muscles, equipment…") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") }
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
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 32.dp)) {
                items(filtered, key = { it.id }) { ex ->
                    EditorialHairlineRow(
                        indexLabel = ex.defaultPhase.shortLabel.uppercase(),
                        title = ex.name,
                        subtitle = "${ex.primaryMuscle.label} · ${ex.equipment.label}" + if (ex.isCustom) " · Custom" else "",
                        onClick = { onOpenChart(ex.id) },
                        trailing = {
                            IconButton(onClick = { scope.launch { container.exerciseRepo.setFavorite(ex.id, !ex.isFavorite) } }, modifier = Modifier.size(32.dp)) {
                                Icon(
                                    if (ex.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Favorite",
                                    tint = if (ex.isFavorite) PureLiftColors.Vermilion else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        },
                    )
                }
            }
        }
    }

    if (showCreateSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var name by remember { mutableStateOf("") }
        var primary by remember { mutableStateOf(MuscleGroup.CHEST) }
        var equipment by remember { mutableStateOf(EquipmentType.MACHINE) }
        var phase by remember { mutableStateOf(WorkoutPhase.MAIN) }
        var sideMode by remember { mutableStateOf(SideMode.BILATERAL) }

        ModalBottomSheet(onDismissRequest = { showCreateSheet = false }, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Create Custom Exercise", style = MaterialTheme.typography.headlineSmall)
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Exercise Name") }, singleLine = true, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth())
                PureLiftSegmentedControl(WorkoutPhase.entries, phase, { it.label }, { phase = it }, Modifier.fillMaxWidth())
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MuscleGroup.entries.take(18)) { m -> SelectableChipPill(m.label, primary == m, { primary = m }) }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EquipmentType.entries.take(10)) { e -> SelectableChipPill(e.label, equipment == e, { equipment = e }) }
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Track Per Side (L/R)", style = MaterialTheme.typography.bodyMedium)
                    SwissSwitch(checked = sideMode == SideMode.PER_SIDE, onCheckedChange = { sideMode = if (it) SideMode.PER_SIDE else SideMode.BILATERAL })
                }
                Button(
                    onClick = {
                        val trimmed = name.trim()
                        if (trimmed.isNotEmpty()) {
                            scope.launch {
                                container.exerciseRepo.upsert(
                                    Exercise("custom_${UUID.randomUUID()}", trimmed, listOf(trimmed), primary, equipment = equipment, category = if (phase == WorkoutPhase.MAIN) ExerciseCategory.WEIGHT_REPS else ExerciseCategory.DURATION, defaultPhase = phase, sideMode = sideMode, isCustom = true, createdAtEpochMs = System.currentTimeMillis()),
                                )
                            }
                            showCreateSheet = false
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PureLiftColors.Vermilion, contentColor = Color.White),
                ) { Text("Create Exercise", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
