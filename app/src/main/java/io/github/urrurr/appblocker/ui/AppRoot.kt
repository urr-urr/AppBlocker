package io.github.urrurr.appblocker.ui

import android.content.Context
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.urrurr.appblocker.enforce.Guard
import io.github.urrurr.appblocker.graph
import io.github.urrurr.appblocker.ui.components.LocalSnackbar
import io.github.urrurr.appblocker.ui.screens.AppDetailScreen
import io.github.urrurr.appblocker.ui.screens.BackupScreen
import io.github.urrurr.appblocker.ui.screens.BedtimeScreen
import io.github.urrurr.appblocker.ui.screens.ContentScreen
import io.github.urrurr.appblocker.ui.screens.ExcludedAppsScreen
import io.github.urrurr.appblocker.ui.screens.FocusScreen
import io.github.urrurr.appblocker.ui.screens.GroupEditScreen
import io.github.urrurr.appblocker.ui.screens.LimitsScreen
import io.github.urrurr.appblocker.ui.screens.MoreScreen
import io.github.urrurr.appblocker.ui.screens.OnboardingScreen
import io.github.urrurr.appblocker.ui.screens.PermissionsScreen
import io.github.urrurr.appblocker.ui.screens.ProtectionScreen
import io.github.urrurr.appblocker.ui.screens.StatsScreen
import io.github.urrurr.appblocker.ui.screens.TodayScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

object Routes {
    const val TODAY = "today"
    const val STATS = "stats"
    const val LIMITS = "limits"
    const val FOCUS = "focus"
    const val MORE = "more"
    const val BEDTIME = "bedtime"
    const val CONTENT = "content"
    const val EXCLUDED = "excluded"
    const val PROTECTION = "protection"
    const val PERMISSIONS = "permissions"
    const val BACKUP = "backup"
    fun app(pkg: String) = "app/$pkg"
    fun group(id: Long) = "group/$id"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab(Routes.TODAY, "Heute", Icons.Default.Today),
    Tab(Routes.STATS, "Statistik", Icons.Default.BarChart),
    Tab(Routes.LIMITS, "Limits", Icons.Default.HourglassBottom),
    Tab(Routes.FOCUS, "Fokus", Icons.Default.CenterFocusStrong),
    Tab(Routes.MORE, "Mehr", Icons.Default.MoreHoriz),
)

/** UI helper that refuses loosening actions while invincible mode is locked. */
class GuardUi(private val context: Context, private val snackbar: SnackbarHostState, private val scope: CoroutineScope) {
    fun run(loosening: Boolean, action: () -> Unit) {
        val s = context.graph.settings.value
        if (loosening && !Guard.canLoosen(s)) message(Guard.lockedMessage(s)) else action()
    }

    fun message(text: String) {
        scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(text) }
    }
}

@Composable
fun rememberGuard(): GuardUi {
    val context = LocalContext.current
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    return remember(snackbar) { GuardUi(context, snackbar, scope) }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val g = context.graph
    val settings by g.settings.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val nav = rememberNavController()

    CompositionLocalProvider(LocalSnackbar provides snackbar) {
        if (!settings.onboardingDone) {
            OnboardingScreen(onDone = { g.settings.update { it.copy(onboardingDone = true) } })
            return@CompositionLocalProvider
        }
        val backStack by nav.currentBackStackEntryAsState()
        val route = backStack?.destination?.route
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                if (TABS.any { it.route == route }) {
                    NavigationBar {
                        TABS.forEach { tab ->
                            NavigationBarItem(
                                selected = route == tab.route,
                                onClick = { nav.navigateTab(tab.route) },
                                icon = { Icon(tab.icon, null) },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            },
        ) { padding ->
            NavHost(
                navController = nav,
                startDestination = Routes.TODAY,
                modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            ) {
                composable(Routes.TODAY) { TodayScreen(nav) }
                composable(Routes.STATS) { StatsScreen(nav) }
                composable(Routes.LIMITS) { LimitsScreen(nav) }
                composable(Routes.FOCUS) { FocusScreen(nav) }
                composable(Routes.MORE) { MoreScreen(nav) }
                composable(Routes.BEDTIME) { BedtimeScreen(nav) }
                composable(Routes.CONTENT) { ContentScreen(nav) }
                composable(Routes.EXCLUDED) { ExcludedAppsScreen(nav) }
                composable(Routes.PROTECTION) { ProtectionScreen(nav) }
                composable(Routes.PERMISSIONS) { PermissionsScreen(onBack = { nav.popBackStack() }) }
                composable(Routes.BACKUP) { BackupScreen(nav) }
                composable("app/{pkg}", arguments = listOf(navArgument("pkg") { type = NavType.StringType })) {
                    AppDetailScreen(nav, it.arguments?.getString("pkg") ?: "")
                }
                composable("group/{id}", arguments = listOf(navArgument("id") { type = NavType.LongType })) {
                    GroupEditScreen(nav, it.arguments?.getLong("id") ?: 0L)
                }
            }
        }
    }
}

fun androidx.navigation.NavController.navigateTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
