package com.purelift.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.purelift.app.AppContainer
import com.purelift.app.ui.analytics.AnalyticsScreen
import com.purelift.app.ui.analytics.ExerciseChartScreen
import com.purelift.app.ui.body.BodyScreen
import com.purelift.app.ui.components.PureLiftProgressBar
import com.purelift.app.ui.components.copyToClipboard
import com.purelift.app.ui.exercises.ExerciseLibraryScreen
import com.purelift.app.ui.history.HistoryScreen
import com.purelift.app.ui.history.WorkoutDetailScreen
import com.purelift.app.ui.onboarding.OnboardingScreen
import com.purelift.app.ui.routine.RoutineEditorScreen
import com.purelift.app.ui.settings.SettingsScreen
import com.purelift.app.ui.theme.PureLiftColors
import com.purelift.app.ui.workout.ActiveWorkoutScreen
import com.purelift.app.ui.workout.WorkoutHubScreen
import com.purelift.core.domain.UnitConverter
import com.purelift.core.model.UserPreferences
import kotlinx.coroutines.delay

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
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "hub"
    val activeWorkout by container.workoutRepo.observeActiveWorkout().collectAsState(initial = null)
    val completedWorkouts by container.workoutRepo.observeCompletedWorkouts().collectAsState(initial = null)
    val routines by container.routineRepo.observeRoutines().collectAsState(initial = null)
    val prefsNullable by container.prefsRepo.preferences.collectAsState(initial = null)
    val restTimer by container.restTimer.state.collectAsState()
    val isSeeded by container.isSeeded.collectAsState()
    val startupError by container.startupError.collectAsState()

    val showBottomBar = bottomTabs.any { it.route == currentRoute }

    startupError?.let { errorText ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Startup Error",
                    style = MaterialTheme.typography.headlineSmall,
                    color = PureLiftColors.DangerRed,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    errorText.take(1600),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { copyToClipboard(context, "PureLift Startup Error", errorText) },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Copy Error") }
                    Button(
                        onClick = { container.retryStartup() },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                    ) { Text("Retry") }
                }
            }
        }
        return
    }

    if (!isSeeded || prefsNullable == null || completedWorkouts == null || routines == null) {
        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 3.dp)
                Text("Preparing PureLift…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        return
    }

    val prefs: UserPreferences = prefsNullable ?: UserPreferences()
    var forceOnboarding by remember { mutableStateOf(false) }
    val shouldShowOnboarding = forceOnboarding || (
        !prefs.hasCompletedOnboarding &&
            completedWorkouts.orEmpty().isEmpty() &&
            routines.orEmpty().isEmpty() &&
            activeWorkout == null
        )

    if (shouldShowOnboarding) {
        OnboardingScreen(
            container = container,
            initialPrefs = prefs,
            onFinish = { forceOnboarding = false },
        )
        return
    }

    // Live elapsed ticking for the minimized Active Workout resume bar
    var miniElapsedSec by remember { mutableIntStateOf(0) }
    LaunchedEffect(activeWorkout?.workout?.id, activeWorkout?.workout?.startedAtEpochMs) {
        val startMs = activeWorkout?.workout?.startedAtEpochMs ?: return@LaunchedEffect
        while (true) {
            miniElapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt().coerceAtLeast(0)
            delay(1000L)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .navigationBarsPadding(),
            ) {
                // Cross-tab Rest Timer Bar with progress indicator
                AnimatedVisibility(visible = restTimer.isRunning && currentRoute != "active_workout") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, PureLiftColors.Amber.copy(alpha = 0.45f)),
                    ) {
                        Column {
                            val total = restTimer.totalSeconds.coerceAtLeast(1).toFloat()
                            PureLiftProgressBar(
                                progress = (restTimer.remainingSeconds / total).coerceIn(0f, 1f),
                                color = PureLiftColors.Amber,
                                trackColor = PureLiftColors.AmberDim,
                                height = 4.dp,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(Icons.Default.Timer, contentDescription = null, tint = PureLiftColors.Amber, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        UnitConverter.formatDuration(restTimer.remainingSeconds),
                                        color = PureLiftColors.Amber,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Text(
                                        restTimer.label,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                MiniTimerPill("-15") { container.restTimer.adjust(-15) }
                                MiniTimerPill("+15") { container.restTimer.adjust(15) }
                                MiniTimerPill("Skip", accent = true) { container.restTimer.skip() }
                            }
                        }
                    }
                }

                // Minimized Active Workout resume bar with pulsing live indicator + elapsed clock
                AnimatedVisibility(visible = activeWorkout != null && showBottomBar) {
                    val aw = activeWorkout
                    val doneSets = aw?.exercises?.sumOf { ex -> ex.sets.count { it.isCompleted } } ?: 0
                    val totalSets = aw?.exercises?.sumOf { it.sets.size } ?: 0
                    val pulse = rememberInfiniteTransition(label = "liveDot")
                    val dotAlpha by pulse.animateFloat(
                        initialValue = 1f,
                        targetValue = 0.35f,
                        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                        label = "dotAlpha",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primary)
                            .clickable { navController.navigate("active_workout") }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .alpha(dotAlpha)
                                .clip(CircleShape)
                                .background(PureLiftColors.Emerald),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                aw?.workout?.title ?: "Active Workout",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${UnitConverter.formatDuration(miniElapsedSec)} · $doneSets/$totalSets sets done",
                                color = Color.White.copy(alpha = 0.85f),
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = "Resume", tint = Color.White)
                    }
                }

                if (showBottomBar) {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        windowInsets = WindowInsets(0, 0, 0, 0),
                        tonalElevation = 0.dp,
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo("hub") { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(tab.icon, contentDescription = tab.label) },
                                label = {
                                    Text(
                                        tab.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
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
                SettingsScreen(
                    container = container,
                    onReplayOnboarding = {
                        // Replay sets hasCompletedOnboarding = false only when user explicitly asks
                    },
                )
            }
        }
    }
}

@Composable
private fun MiniTimerPill(label: String, accent: Boolean = false, onClick: () -> Unit) {
    val bg = if (accent) PureLiftColors.Amber else MaterialTheme.colorScheme.surfaceContainerHigh
    val fg = if (accent) Color.Black else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = fg)
    }
}
