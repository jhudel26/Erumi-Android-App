package com.erumi.nativeapp.shared.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.erumi.nativeapp.shared.ui.components.MediaBottomNavBar
import com.erumi.nativeapp.ui.theme.ErumiBackground

fun isRouteHidden(currentRoute: String?, hiddenRoutes: List<String>): Boolean {
    if (currentRoute == null) return false
    return hiddenRoutes.any { base ->
        currentRoute == base || currentRoute.startsWith("$base/") || currentRoute.startsWith("$base?")
    }
}

fun AnimatedContentTransitionScope<NavBackStackEntry>.erumiEnterTransition(
    bottomNavRoutes: Set<String>
): EnterTransition {
    val fromBottomNav = initialState.destination.route in bottomNavRoutes
    val toBottomNav = targetState.destination.route in bottomNavRoutes
    return if (fromBottomNav && toBottomNav) {
        fadeIn(animationSpec = tween(200))
    } else {
        slideInHorizontally(
            initialOffsetX = { fullWidth -> fullWidth },
            animationSpec = tween(280, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(280))
    }
}

fun AnimatedContentTransitionScope<NavBackStackEntry>.erumiExitTransition(
    bottomNavRoutes: Set<String>
): ExitTransition {
    val fromBottomNav = initialState.destination.route in bottomNavRoutes
    val toBottomNav = targetState.destination.route in bottomNavRoutes
    return if (fromBottomNav && toBottomNav) {
        fadeOut(animationSpec = tween(200))
    } else {
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> -fullWidth / 4 },
            animationSpec = tween(280, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(200))
    }
}

fun AnimatedContentTransitionScope<NavBackStackEntry>.erumiPopEnterTransition(
    bottomNavRoutes: Set<String>
): EnterTransition {
    val fromBottomNav = initialState.destination.route in bottomNavRoutes
    val toBottomNav = targetState.destination.route in bottomNavRoutes
    return if (fromBottomNav && toBottomNav) {
        fadeIn(animationSpec = tween(200))
    } else {
        slideInHorizontally(
            initialOffsetX = { fullWidth -> -fullWidth / 4 },
            animationSpec = tween(280, easing = FastOutSlowInEasing)
        ) + fadeIn(animationSpec = tween(200))
    }
}

fun AnimatedContentTransitionScope<NavBackStackEntry>.erumiPopExitTransition(
    bottomNavRoutes: Set<String>
): ExitTransition {
    val fromBottomNav = initialState.destination.route in bottomNavRoutes
    val toBottomNav = targetState.destination.route in bottomNavRoutes
    return if (fromBottomNav && toBottomNav) {
        fadeOut(animationSpec = tween(200))
    } else {
        slideOutHorizontally(
            targetOffsetX = { fullWidth -> fullWidth },
            animationSpec = tween(280, easing = FastOutSlowInEasing)
        ) + fadeOut(animationSpec = tween(280))
    }
}

@Composable
fun BaseNavGraph(
    bottomNavItems: List<BaseScreen>,
    navController: NavHostController = rememberNavController(),
    hideBottomBarRoutes: List<String> = emptyList(),
    downloadsBadgeCount: Int = 0,
    content: @Composable (PaddingValues, NavHostController, String?) -> Unit
) {
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = !isRouteHidden(currentRoute, hideBottomBarRoutes)

    Scaffold(
        containerColor = ErumiBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            MediaBottomNavBar(
                items = bottomNavItems,
                currentRoute = currentRoute,
                visible = showBottomBar,
                downloadsBadgeCount = downloadsBadgeCount,
                onNavigate = { screen ->
                    val startDestination = navController.graph.findStartDestination().id
                    navController.navigate(screen.route) {
                        popUpTo(startDestination) {
                            inclusive = false
                            saveState = false
                        }
                        launchSingleTop = true
                        restoreState = false
                    }
                }
            )
        }
    ) { innerPadding ->
        content(innerPadding, navController, currentRoute)
    }
}
