package com.purelift.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.purelift.app.AppContainer
import com.purelift.app.ui.analytics.AnalyticsScreen
import com.purelift.app.ui.analytics.ExerciseChartScreen
import com.purelift.app.ui.body.BodyScreen
import com.purelift.app.ui.exercises.ExerciseLibraryScreen
import com.purelift.app.ui.history.HistoryScreen
import com.purelift.app.ui.history.WorkoutDetailScreen
import com.purelift.app.ui.routine.RoutineEditorScreen
import com.purelift.app.ui.settings.SettingsScreen
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.app.ui.workout.ActiveWorkoutScreen
import com.purelift.app.ui.workout.WorkoutHubScreen
import com.purelift.core.domain.UnitConverter

private data class NavTab(val route: String, val label: String, val icon: ImageVector)

private val bottomTabs = listOf(
    NavTab("hub", "Workout", Icons.Default.FitnessCenter),
    NavTab("history", "History", Icons.Default.History),
    NavTab("analytics", "Analytics", Icons.Default.QueryStats),
    NavTab("body", "Body", Icons.Default.MonitorWeight),
    NavTab("settings", "Settings", Icons.Default.Settings),
)

@Composable
fun PureLiftApp(container: AppContainer, activity: FragmentActivity) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "hub"
    val activeWorkout by container.workoutRepo.observeActiveWorkout().collectAsState(initial = null)
    val restTimer by container.restTimer.state.collectAsState()
    val isSeeded by container.isSeeded.collectAsState()
    val startupError by container.startupError.collectAsState()

    val showBottomBar = bottomTabs.any { it.route == currentRoute }

    startupError?.let { errorText ->
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text("Startup Error", style = MaterialTheme.typography.headlineSmall, color = PureLiftColors.DangerRed, fontWeight = FontWeight.Bold)
                Text(
                    errorText.take(1600),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { clipboard.setText(androidx.compose.ui.text.AnnotatedString(errorText)) },
                        modifier = Modifier.weight(1f),
                    ) { Text("Copy Error") }
                    Button(
                        onClick = { container.retryStartup() },
                        modifier = Modifier.weight(1f),
                    ) { Text("Retry") }
                }
            }
        }
        return
    }

    if (!isSeeded) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CircularProgressIndicator(color = PureLiftColors.ElectricBlue)
                Text("Preparing PureLift catalog...", style = MaterialTheme.typography.bodyMedium)
            }
        }
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(modifier = Modifier.navigationBarsPadding()) {
                // Rest Timer Bar visible across active workout or main tabs
                AnimatedVisibility(visible = restTimer.isRunning && currentRoute != "active_workout") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(PureLiftColors.AmberDim)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Timer, contentDescription = null, tint = PureLiftColors.Amber)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${restTimer.label}: ${UnitConverter.formatDuration(restTimer.remainingSeconds)}",
                            color = PureLiftColors.Amber,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { container.restTimer.adjust(-15) }) { Text("-15s") }
                        TextButton(onClick = { container.restTimer.adjust(15) }) { Text("+15s") }
                        TextButton(onClick = { container.restTimer.skip() }) { Text("Skip") }
                    }
                }

                // Bottom-anchored Resume Active Workout pill (S25 Ultra one-handed ergonomics)
                AnimatedVisibility(visible = activeWorkout != null && showBottomBar) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(PureLiftColors.ElectricBlue)
                            .clickable { navController.navigate("active_workout") }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                activeWorkout?.workout?.title ?: "Active Workout",
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Tap to resume session",
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }

                if (showBottomBar) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest) {
                        bottomTabs.forEach { tab ->
                            NavigationBarItem(
                                selected = currentRoute == tab.route,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo("hub") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = "hub",
            modifier = Modifier.padding(innerPadding),
        ) {
            composable("hub") {
                WorkoutHubScreen(
                    container = container,
                    onOpenActiveWorkout = { navController.navigate("active_workout") },
                    onEditRoutine = { id -> navController.navigate("routine_editor/${id ?: "new"}") },
                    onOpenExercises = { navController.navigate("exercises") },
                )
            }
            composable("active_workout") {
                ActiveWorkoutScreen(
                    container = container,
                    onExit = { navController.popBackStack() },
                )
            }
            composable(
                route = "routine_editor/{routineId}",
                arguments = listOf(navArgument("routineId") { type = NavType.StringType }),
            ) { entry ->
                val rawId = entry.arguments?.getString("routineId")
                RoutineEditorScreen(
                    container = container,
                    routineId = if (rawId == "new") null else rawId,
                    onDone = { navController.popBackStack() },
                )
            }
            composable("exercises") {
                ExerciseLibraryScreen(
                    container = container,
                    onOpenChart = { id -> navController.navigate("exercise_chart/$id") },
                    onBack = { navController.popBackStack() },
                )
            }
            composable("history") {
                HistoryScreen(
                    container = container,
                    onOpenWorkout = { id -> navController.navigate("workout_detail/$id") },
                )
            }
            composable(
                route = "workout_detail/{workoutId}",
                arguments = listOf(navArgument("workoutId") { type = NavType.StringType }),
            ) { entry ->
                val workoutId = entry.arguments?.getString("workoutId").orEmpty()
                WorkoutDetailScreen(
                    container = container,
                    workoutId = workoutId,
                    onBack = { navController.popBackStack() },
                    onOpenExerciseChart = { exId -> navController.navigate("exercise_chart/$exId") },
                )
            }
            composable("analytics") {
                AnalyticsScreen(
                    container = container,
                    onOpenExerciseChart = { exId -> navController.navigate("exercise_chart/$exId") },
                    onOpenExercises = { navController.navigate("exercises") },
                )
            }
            composable(
                route = "exercise_chart/{exerciseId}",
                arguments = listOf(navArgument("exerciseId") { type = NavType.StringType }),
            ) { entry ->
                ExerciseChartScreen(
                    container = container,
                    exerciseId = entry.arguments?.getString("exerciseId").orEmpty(),
                    onBack = { navController.popBackStack() },
                )
            }
            composable("body") {
                BodyScreen(container = container, activity = activity)
            }
            composable("settings") {
                SettingsScreen(container = container)
            }
        }
    }
}
