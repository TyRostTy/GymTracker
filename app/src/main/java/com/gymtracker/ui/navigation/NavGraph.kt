package com.gymtracker.ui.navigation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.gymtracker.GymTrackerApp
import com.gymtracker.data.model.Exercise
import com.gymtracker.ui.analytics.AnalyticsScreen
import com.gymtracker.ui.analytics.AnalyticsViewModel
import com.gymtracker.ui.equipment.EquipmentScreen
import com.gymtracker.ui.equipment.EquipmentViewModel
import com.gymtracker.ui.home.HomeScreen
import com.gymtracker.ui.home.HomeViewModel
import com.gymtracker.ui.progress.ProgressScreen
import com.gymtracker.ui.progress.ProgressViewModel
import com.gymtracker.ui.session.ActiveSessionScreen
import com.gymtracker.ui.session.SessionHistoryScreen
import com.gymtracker.ui.session.SessionViewModel
import com.gymtracker.ui.settings.PreferencesScreen
import com.gymtracker.ui.settings.SettingsScreen
import com.gymtracker.ui.settings.SettingsViewModel
import com.gymtracker.ui.timer.TimerScreen
import com.gymtracker.ui.timer.TimerViewModel
import com.gymtracker.ui.weight.WeightTrackerScreen
import com.gymtracker.ui.weight.WeightViewModel
import com.gymtracker.ui.workout.*

data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun GymTrackerNavGraph() {
    val navController = rememberNavController()
    val app = LocalContext.current.applicationContext as GymTrackerApp

    val bottomNavItems = listOf(
        BottomNavItem(Screen.Home.route, "Home", Icons.Default.Home),
        BottomNavItem(Screen.Plans.route, "Plans", Icons.Default.FitnessCenter),
        BottomNavItem(Screen.Timer.route, "Timer", Icons.Default.Timer),
        BottomNavItem(Screen.Weight.route, "Weight", Icons.Default.MonitorWeight),
        BottomNavItem(Screen.Analytics.route, "Analytics", Icons.Default.BarChart)
    )

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val showBottomBar = bottomNavItems.any { it.route == currentDest?.route }

    val workoutVm: WorkoutViewModel = viewModel(factory = WorkoutViewModel.factory(app.workoutRepository, app.exerciseRepository, app.equipmentRepository))
    val sessionVm: SessionViewModel = viewModel(factory = SessionViewModel.factory(app.workoutRepository))

    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavItems.forEach { item ->
                        val selected = currentDest?.hierarchy?.any { it.route == item.route } == true
                        NavigationBarItem(
                            icon = { Icon(item.icon, item.label) },
                            label = { Text(item.label) },
                            selected = selected,
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            // consumeWindowInsets stops each screen adding the status bar space a second time.
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding)
        ) {
            // Home
            composable(Screen.Home.route) {
                val vm: HomeViewModel = viewModel(factory = HomeViewModel.factory(app.workoutRepository, app.weightRepository, app.userRepository))
                HomeScreen(
                    viewModel = vm,
                    onNavigateToSession = { id -> navController.navigate(Screen.ActiveSession.createRoute(id)) },
                    onNavigateToPlans = { navController.navigate(Screen.Plans.route) },
                    onNavigateToWeight = { navController.navigate(Screen.Weight.route) },
                    onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                    onNavigateToAnalytics = { navController.navigate(Screen.Analytics.route) },
                    onNavigateToHistory = { navController.navigate(Screen.Sessions.route) }
                )
            }

            // Plans
            composable(Screen.Plans.route) {
                WorkoutPlansScreen(
                    viewModel = workoutVm,
                    onNavigateToPlanDetail = { id -> navController.navigate(Screen.PlanDetail.createRoute(id)) },
                    onNavigateToAddPlan = { navController.navigate(Screen.AddPlan.route) },
                    onNavigateToTemplates = { navController.navigate(Screen.Templates.route) }
                )
            }
            composable(Screen.Templates.route) {
                RoutineTemplatesScreen(
                    viewModel = workoutVm,
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.AddPlan.route) {
                AddEditPlanScreen(
                    viewModel = workoutVm,
                    onBack = { navController.popBackStack() },
                    onPlanSaved = { id ->
                        navController.popBackStack()
                        navController.navigate(Screen.PlanDetail.createRoute(id))
                    }
                )
            }
            composable(
                Screen.PlanDetail.route,
                arguments = listOf(navArgument("planId") { type = NavType.LongType })
            ) { backStack ->
                val planId = backStack.arguments?.getLong("planId") ?: return@composable
                val allPlans by workoutVm.plans.collectAsState(initial = emptyList())
                PlanDetailScreen(
                    planId = planId,
                    viewModel = workoutVm,
                    onBack = { navController.popBackStack() },
                    onAddExercise = { navController.navigate(Screen.ExercisePicker.createRoute(planId)) },
                    onStartSession = { _ ->
                        val planName = allPlans.firstOrNull { it.id == planId }?.name ?: "Workout"
                        workoutVm.startPlanSession(planId, planName) { sid ->
                            navController.navigate(Screen.ActiveSession.createRoute(sid))
                        }
                    }
                )
            }
            composable(
                Screen.ExercisePicker.route,
                arguments = listOf(navArgument("planId") { type = NavType.LongType })
            ) { backStack ->
                val planId = backStack.arguments?.getLong("planId") ?: return@composable
                ExercisePickerScreen(
                    planId = planId,
                    viewModel = workoutVm,
                    onBack = { navController.popBackStack() }
                )
            }

            // Sessions / History
            composable(Screen.Sessions.route) {
                SessionHistoryScreen(
                    viewModel = sessionVm,
                    onNavigateToActive = { id -> navController.navigate(Screen.ActiveSession.createRoute(id)) },
                    onNavigateToProgress = { navController.navigate(Screen.ProgressList.route) },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(
                Screen.ActiveSession.route,
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
            ) { backStack ->
                val sessionId = backStack.arguments?.getLong("sessionId") ?: return@composable
                ActiveSessionScreen(
                    sessionId = sessionId,
                    viewModel = sessionVm,
                    workoutVm = workoutVm,
                    onBack = { navController.navigate(Screen.Home.route) { popUpTo(Screen.Home.route) { inclusive = true } } },
                    onAddExercise = { navController.navigate("session_picker/$sessionId") },
                    onBackToHistory = { navController.popBackStack() }
                )
            }
            composable(
                "session_picker/{sessionId}",
                arguments = listOf(navArgument("sessionId") { type = NavType.LongType })
            ) { backStack ->
                val sessionId = backStack.arguments?.getLong("sessionId") ?: return@composable
                SessionExercisePickerScreen(
                    sessionId = sessionId,
                    workoutVm = workoutVm,
                    sessionVm = sessionVm,
                    onBack = { navController.popBackStack() }
                )
            }

            // Timer
            composable(Screen.Timer.route) {
                val vm: TimerViewModel = viewModel()
                TimerScreen(viewModel = vm)
            }

            // Weight
            composable(Screen.Weight.route) {
                val vm: WeightViewModel = viewModel(factory = WeightViewModel.factory(app.weightRepository, app.userRepository))
                WeightTrackerScreen(viewModel = vm)
            }

            // Analytics
            composable(Screen.Analytics.route) {
                val vm: AnalyticsViewModel = viewModel(factory = AnalyticsViewModel.factory(app.workoutRepository, app.weightRepository, app.exerciseRepository))
                AnalyticsScreen(viewModel = vm)
            }

            // Settings (accessed via gear icon on Home, not bottom nav)
            composable(Screen.Settings.route) {
                val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(app.userRepository))
                SettingsScreen(
                    viewModel = vm,
                    onNavigateToEquipment = { navController.navigate(Screen.Equipment.route) },
                    onNavigateToPreferences = { navController.navigate(Screen.Preferences.route) },
                    onBack = { navController.popBackStack() }
                )
            }
            composable(Screen.Equipment.route) {
                val vm: EquipmentViewModel = viewModel(factory = EquipmentViewModel.factory(app.equipmentRepository))
                EquipmentScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }
            composable(Screen.Preferences.route) {
                val vm: SettingsViewModel = viewModel(factory = SettingsViewModel.factory(app.userRepository))
                PreferencesScreen(viewModel = vm, onBack = { navController.popBackStack() })
            }

            // Progress
            composable(Screen.ProgressList.route) {
                val vm: ProgressViewModel = viewModel(factory = ProgressViewModel.factory(app.workoutRepository, app.exerciseRepository))
                ProgressScreen(viewModel = vm)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SessionExercisePickerScreen(
    sessionId: Long,
    workoutVm: WorkoutViewModel,
    sessionVm: SessionViewModel,
    onBack: () -> Unit
) {
    val searchQuery by workoutVm.searchQuery.collectAsState()
    val exercises by workoutVm.filteredExercises.collectAsState(initial = emptyList())
    var selectedExercise by remember { mutableStateOf<Exercise?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add Exercise to Workout") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = workoutVm::setSearchQuery,
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                placeholder = { Text("Search exercises...") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                trailingIcon = if (searchQuery.isNotEmpty()) ({
                    IconButton(onClick = { workoutVm.setSearchQuery("") }) { Icon(Icons.Default.Clear, null) }
                }) else null,
                singleLine = true
            )
            LazyColumn {
                items(exercises, key = { it.id }) { exercise ->
                    ListItem(
                        headlineContent = { Text(exercise.name) },
                        supportingContent = {
                            Text("${exercise.equipmentType} • ${exercise.muscleGroups}",
                                style = MaterialTheme.typography.bodySmall)
                        },
                        trailingContent = { Icon(Icons.Default.Add, "Add", tint = MaterialTheme.colorScheme.primary) },
                        modifier = Modifier.clickable { selectedExercise = exercise }
                    )
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.surfaceVariant)
                }
            }
        }
    }

    selectedExercise?.let { exercise ->
        var sets by remember { mutableStateOf("3") }
        AlertDialog(
            onDismissRequest = { selectedExercise = null },
            title = { Text(exercise.name) },
            text = {
                OutlinedTextField(
                    value = sets, onValueChange = { sets = it },
                    label = { Text("Number of Sets") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val numSets = sets.toIntOrNull() ?: 3
                    repeat(numSets) { i ->
                        sessionVm.addSetToSession(sessionId, exercise.id, exercise.name, i + 1)
                    }
                    selectedExercise = null
                    onBack()
                }) { Text("Add $sets Sets") }
            },
            dismissButton = { TextButton(onClick = { selectedExercise = null }) { Text("Cancel") } }
        )
    }
}
