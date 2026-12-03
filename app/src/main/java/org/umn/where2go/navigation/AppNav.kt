package org.umn.where2go.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import org.umn.where2go.ui.screen.AuthScreen
import org.umn.where2go.ui.screen.BottomNavBar
import org.umn.where2go.ui.screen.CheckInScreen
import org.umn.where2go.ui.screen.ExploreScreen
import org.umn.where2go.ui.screen.LeaderboardScreen
import org.umn.where2go.ui.screen.MapScreen
import org.umn.where2go.ui.screen.PermissionScreen
import org.umn.where2go.ui.screen.PlaceDetailScreen
import org.umn.where2go.ui.screen.PlaceholderScreen
import org.umn.where2go.ui.screen.ProfileScreen
import org.umn.where2go.ui.screen.SplashScreen
import org.umn.where2go.viewmodel.ExploreViewModel
import org.umn.where2go.data.Where2GoBackend
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object Routes {
    const val SPLASH = "splash"
    const val AUTH = "auth"
    const val PERMISSION = "permission"
    const val MAP = "map"
    const val EXPLORE = "explore"
    const val LEADERBOARD = "leaderboard"
    const val PROFILE = "profile"
    const val ARG_PLACE_ID = "placeId"
    const val DETAIL = "detail/{$ARG_PLACE_ID}"
    const val CHECKIN = "checkin/{$ARG_PLACE_ID}"

    fun detail(id: Int) = "detail/$id"
    fun checkIn(id: Int) = "checkin/$id"
}

private fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(Routes.EXPLORE) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun AppNav(
    darkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exploreVm: ExploreViewModel = viewModel()
    var directionsTarget by remember { mutableStateOf<Int?>(null) }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    // Reload approved places whenever the user returns to the public place lists.
    LaunchedEffect(currentRoute) {
        if (currentRoute == Routes.EXPLORE || currentRoute == Routes.MAP || currentRoute == Routes.DETAIL) {
            exploreVm.refreshPlaces()
        }
    }

    val placeArg = listOf(
        navArgument(Routes.ARG_PLACE_ID) {
            type = NavType.IntType
        }
    )

    val bottomBar: @Composable () -> Unit = {
        BottomNavBar(
            currentRoute = currentRoute,
            onNavigate = { route ->
                navController.navigateToTab(route)
            },
            onCheckInClick = {
                exploreVm.places.firstOrNull()?.id?.let { id ->
                    navController.navigate(Routes.checkIn(id))
                }
            }
        )
    }

    NavHost(
        navController = navController,
        startDestination = Routes.SPLASH
    ) {
        composable(Routes.SPLASH) {
            SplashScreen(
                onFinished = {
                    scope.launch {
                        val hasSession = withContext(Dispatchers.IO) {
                            Where2GoBackend.currentSession(context)?.isAnonymous == false
                        }
                        navController.navigate(if (hasSession) Routes.EXPLORE else Routes.AUTH) {
                            popUpTo(Routes.SPLASH) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(Routes.AUTH) {
            AuthScreen(
                onAuthenticated = {
                    navController.navigate(Routes.PERMISSION) {
                        popUpTo(Routes.AUTH) {
                            inclusive = true
                        }
                    }
                }
            )
        }

        composable(Routes.PERMISSION) {
            PermissionScreen(
                onLocationFound = exploreVm::updateUserLocation,
                onContinue = {
                    navController.navigate(Routes.EXPLORE) {
                        popUpTo(Routes.PERMISSION) {
                            inclusive = true
                        }
                    }
                }
            )
        }

        composable(Routes.MAP) {
            MapScreen(
                bottomBar = bottomBar,
                places = exploreVm.places,
                onPlaceClick = { id -> navController.navigate(Routes.detail(id)) },
                onLocationFound = exploreVm::updateUserLocation,
                directionsPlaceId = directionsTarget,
                onDirectionsHandled = { directionsTarget = null },
                onCheckIn = { id -> navController.navigate(Routes.checkIn(id)) }
            )
        }

        composable(Routes.EXPLORE) {
            ExploreScreen(
                vm = exploreVm,
                onPlaceClick = { id ->
                    navController.navigate(Routes.detail(id))
                },
                bottomBar = bottomBar,
                darkTheme = darkTheme,
                onThemeChange = onThemeChange
            )
        }

        composable(Routes.LEADERBOARD) {
            LeaderboardScreen(bottomBar)
        }

        composable(Routes.PROFILE) {
            ProfileScreen(
                bottomBar = bottomBar,
                onSignedOut = {
                    navController.navigate(Routes.AUTH) {
                        popUpTo(Routes.PROFILE) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable(
            route = Routes.DETAIL,
            arguments = placeArg
        ) { entry ->
            val id = entry.arguments?.getInt(Routes.ARG_PLACE_ID) ?: -1

            PlaceDetailScreen(
                placeId = id,
                vm = exploreVm,
                onBack = {
                    navController.popBackStack()
                },
                onCheckIn = {
                    navController.navigate(Routes.checkIn(id))
                },
                onDirections = {
                    // Buka tab Map lalu langsung hitung rute ke tempat ini.
                    directionsTarget = id
                    navController.navigateToTab(Routes.MAP)
                }
            )
        }

        composable(
            route = Routes.CHECKIN,
            arguments = placeArg
        ) { entry ->
            val id = entry.arguments?.getInt(Routes.ARG_PLACE_ID) ?: -1

            CheckInScreen(
                placeId = id,
                places = exploreVm.places,
                onBack = {
                    navController.popBackStack()
                },
                onDone = {
                    navController.popBackStack()
                }
            )
        }
    }
}





