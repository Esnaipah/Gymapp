package com.esnaipah.gymapp.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.esnaipah.gymapp.GymApp
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.ui.components.AppIcons
import com.esnaipah.gymapp.ui.history.HistoryScreen
import com.esnaipah.gymapp.ui.history.WorkoutDetailScreen
import com.esnaipah.gymapp.ui.importer.AiPromptScreen
import com.esnaipah.gymapp.ui.importer.ImportScreen
import com.esnaipah.gymapp.ui.progress.ExerciseProgressScreen
import com.esnaipah.gymapp.ui.progress.ProgressScreen
import com.esnaipah.gymapp.ui.routines.RoutineEditorScreen
import com.esnaipah.gymapp.ui.routines.RoutinesScreen
import com.esnaipah.gymapp.ui.settings.SettingsScreen
import com.esnaipah.gymapp.ui.today.TodayScreen
import com.esnaipah.gymapp.ui.workout.SummaryScreen
import com.esnaipah.gymapp.ui.workout.WorkoutScreen

/** Accés global a l'app i als avisos amb "Desfer". */
val LocalApp = staticCompositionLocalOf<GymApp> { error("no app") }
val LocalSnackbar = staticCompositionLocalOf<SnackbarHostState> { error("no snackbar") }

/** Mostra un avís amb "Desfer"; retorna true si l'usuari l'ha tocat. */
suspend fun SnackbarHostState.undo(message: String, action: String): Boolean {
    currentSnackbarData?.dismiss()
    return showSnackbar(message, action, withDismissAction = true, duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed
}

object Routes {
    const val TODAY = "today"
    const val ROUTINES = "routines"
    const val HISTORY = "history"
    const val PROGRESS = "progress"
    const val SETTINGS = "settings"
    const val AI = "ai"
    fun workout(id: Long) = "workout/$id"
    fun summary(id: Long) = "summary/$id"
    fun routine(id: Long) = "routine/$id"
    fun exercise(id: Long) = "exercise/$id"
    fun workoutDetail(id: Long) = "workoutDetail/$id"
    fun import(paste: Boolean = false) = "import?paste=$paste"
}

private data class Tab(val route: String, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.TODAY, R.string.tab_today, Icons.Filled.Home),
    Tab(Routes.ROUTINES, R.string.tab_routines, Icons.AutoMirrored.Filled.List),
    Tab(Routes.HISTORY, R.string.tab_history, Icons.Filled.DateRange),
    Tab(Routes.PROGRESS, R.string.tab_progress, AppIcons.TrendingUp),
)

@Composable
fun AppRoot(app: GymApp) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val showBar = tabs.any { it.route == route }
    val pendingImport by app.pendingImport.collectAsStateWithLifecycle()

    // Si l'app es va tancar enmig d'un entrenament, hi tornem directament
    LaunchedEffect(Unit) {
        app.repo.activeWorkoutNow()?.let { nav.navigate(Routes.workout(it.id)) }
    }
    LaunchedEffect(pendingImport) {
        if (pendingImport != null) nav.navigate(Routes.import())
    }

    CompositionLocalProvider(LocalApp provides app, LocalSnackbar provides snackbar) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (showBar) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    tabs.forEach { t ->
                        NavigationBarItem(
                            selected = route == t.route,
                            onClick = { nav.goTab(t.route) },
                            icon = { Icon(t.icon, null) },
                            label = { Text(stringResource(t.label)) },
                            colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.secondaryContainer),
                        )
                    }
                }
            },
        ) { pad ->
            NavHost(nav, startDestination = Routes.TODAY, modifier = Modifier.padding(bottom = if (showBar) pad.calculateBottomPadding() else 0.dp)) {
                composable(Routes.TODAY) { TodayScreen(nav) }
                composable(Routes.ROUTINES) { RoutinesScreen(nav) }
                composable(Routes.HISTORY) { HistoryScreen(nav) }
                composable(Routes.PROGRESS) { ProgressScreen(nav) }
                composable(Routes.SETTINGS) { SettingsScreen(nav) }
                composable(Routes.AI) { AiPromptScreen(nav) }
                composable("workout/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                    WorkoutScreen(nav, it.arguments!!.getLong("id"))
                }
                composable("summary/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                    SummaryScreen(nav, it.arguments!!.getLong("id"))
                }
                composable("routine/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                    RoutineEditorScreen(nav, it.arguments!!.getLong("id"))
                }
                composable("exercise/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                    ExerciseProgressScreen(nav, it.arguments!!.getLong("id"))
                }
                composable("workoutDetail/{id}", listOf(navArgument("id") { type = NavType.LongType })) {
                    WorkoutDetailScreen(nav, it.arguments!!.getLong("id"))
                }
                composable(
                    "import?paste={paste}",
                    listOf(navArgument("paste") { type = NavType.BoolType; defaultValue = false }),
                ) { ImportScreen(nav, it.arguments?.getBoolean("paste") ?: false) }
            }
        }
    }
}

/** Navega a una pestanya principal sense apilar pantalles. */
fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
