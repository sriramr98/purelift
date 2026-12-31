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
import androidx.compose.ui.draw.shadow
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
import com.purelift.core.model.ThemeMode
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

    // One-time migration from v0.2.0 dark default to Swiss Light default
    LaunchedEffect(prefsNullable?.swissThemeApplied) {
        val current = prefsNullable ?: return@LaunchedEffect
        if (!current.swissThemeApplied) {
            container.prefsRepo.update { it.copy(themeMode = ThemeMode.LIGHT, swissThemeApplied = true) }
        }
    }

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
                Text("Startup Error", style = MaterialTheme.typography.headlineSmall, color = PureLiftColors.DangerRed)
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
                        shape = RoundedCornerShape(999.dp),
                    ) { Text("Copy Error") }
                    Button(
                        onClick = { container.retryStartup() },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(999.dp),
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
                CircularProgressIndicator(color = PureLiftColors.Vermilion, strokeWidth = 2.5.dp)
                Text("PURELIFT", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

    var miniElapsedSec by remember { mutableIntStateOf(0) }
    LaunchedEffect(activeWorkout?.workout?.id, activeWorkout?.workout?.startedAtEpochMs) {
        val startMs = activeWorkout?.workout?.startedAtEpochMs ?: return@LaunchedEffect
        while (true) {
            miniElapsedSec = ((System.currentTimeMillis() - startMs) / 1000L).toInt().coerceAtLeast(0)
            delay(1000L)
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        NavHost(
            navController = navController,
            startDestination = "hub",
            modifier = Modifier.fillMaxSize(),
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
                    onReplayOnboarding = { forceOnboarding = true },
                )
            }
        }

        // Floating Bottom Overlay: Cross-tab Rest Strip + Resume Pill + Signature Floating Capsule Dock
        if (showBottomBar) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedVisibility(visible = restTimer.isRunning && currentRoute != "active_workout") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = PureLiftColors.MonolithBlack,
                        border = BorderStroke(1.dp, PureLiftColors.MonolithBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column {
                            val total = restTimer.totalSeconds.coerceAtLeast(1).toFloat()
                            PureLiftProgressBar(
                                progress = (restTimer.remainingSeconds / total).coerceIn(0f, 1f),
                                color = PureLiftColors.Vermilion,
                                trackColor = PureLiftColors.MonolithSurface,
                                height = 3.dp,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    UnitConverter.formatDuration(restTimer.remainingSeconds),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PureLiftColors.MonolithText,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    "REST · ${restTimer.label}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PureLiftColors.MonolithMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                MiniDarkPill("-15") { container.restTimer.adjust(-15) }
                                MiniDarkPill("+15") { container.restTimer.adjust(15) }
                                MiniDarkPill("Skip", accent = true) { container.restTimer.skip() }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = activeWorkout != null) {
                    val aw = activeWorkout
                    val pulse = rememberInfiniteTransition(label = "liveDot")
                    val dotAlpha by pulse.animateFloat(
                        initialValue = 1f,
                        targetValue = 0.3f,
                        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
                        label = "dotAlpha",
                    )
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = PureLiftColors.MonolithBlack,
                        border = BorderStroke(1.dp, PureLiftColors.MonolithBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(10.dp, RoundedCornerShape(999.dp))
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { navController.navigate("active_workout") },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .alpha(dotAlpha)
                                    .clip(CircleShape)
                                    .background(PureLiftColors.Vermilion),
                            )
                            Text(
                                aw?.workout?.title ?: "Active Workout",
                                color = PureLiftColors.MonolithText,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                UnitConverter.formatDuration(miniElapsedSec),
                                color = PureLiftColors.Vermilion,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            Icon(Icons.Default.ChevronRight, contentDescription = "Resume", tint = PureLiftColors.MonolithMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Floating Capsule Bottom Navigation Dock
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .shadow(elevation = 14.dp, shape = RoundedCornerShape(999.dp), ambientColor = Color.Black.copy(alpha = 0.08f), spotColor = Color.Black.copy(alpha = 0.12f))
                        .height(60.dp)
                        .fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        bottomTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable {
                                        navController.navigate(tab.route) {
                                            popUpTo("hub") { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp),
                                )
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(if (selected) PureLiftColors.Vermilion else Color.Transparent),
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
private fun MiniDarkPill(label: String, accent: Boolean = false, onClick: () -> Unit) {
    val bg = if (accent) PureLiftColors.Vermilion else PureLiftColors.MonolithSurface
    Box(
        modifier = Modifier
            .height(30.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White)
    }
}
