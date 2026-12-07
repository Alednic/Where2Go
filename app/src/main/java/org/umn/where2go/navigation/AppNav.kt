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
import org.umn.where2go.ui.screen.*
import org.umn.where2go.viewmodel.AuthViewModel
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.runtime.saveable.rememberSaveable
import org.umn.where2go.ui.screen.BottomNavBar
import org.umn.where2go.ui.screen.CheckInScreen
import org.umn.where2go.ui.screen.ExploreScreen
import org.umn.where2go.ui.screen.LeaderboardScreen
import org.umn.where2go.ui.screen.MapScreen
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
    const val ONBOARDING = "onboarding"
    const val AUTH = "auth"
    const val SIGN_UP = "sign_up"
    const val FORGOT = "forgot_password"
    const val RESET = "reset_password"
    const val SETUP_PROFILE = "setup_profile"
    const val PERMISSION = "permission"
    const val LOCATION_SEARCH = "location_search"
    const val PREFERENCE = "preference"
    const val TUTORIAL = "tutorial"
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
    onThemeChange: (Boolean) -> Unit,
    recovery: PasswordRecovery? = null,
    onRecoveryHandled: () -> Unit = {}
) {
    val navController = rememberNavController()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val exploreVm: ExploreViewModel = viewModel()
    val authVm: AuthViewModel = viewModel()
    val settings = remember { context.getSharedPreferences("where2go_settings", Context.MODE_PRIVATE) }
    // Halaman tujuan setelah izin/lokasi manual: Explore (login biasa) atau Preferensi (akun baru).
    var afterLocation by rememberSaveable { mutableStateOf(Routes.EXPLORE) }
    var activeRecovery by remember { mutableStateOf<PasswordRecovery?>(null) }

    fun goAfterLocation() {
        val target = afterLocation
        navController.navigate(target) {
            if (target == Routes.EXPLORE) popUpTo(0) { inclusive = true }
            else popUpTo(Routes.PERMISSION) { inclusive = true }
        }
    }

    // Setelah Sign In / Sign Up: akun baru (belum punya username) masuk ke Setup Profil dulu.
    val afterAuth: () -> Unit = {
        scope.launch {
            val profile = withContext(Dispatchers.IO) { runCatching { Where2GoBackend.profile(context) }.getOrNull() }
            val locationGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            when {
                profile != null && profile.username.isBlank() ->
                    navController.navigate(Routes.SETUP_PROFILE) { popUpTo(0) { inclusive = true } }
                locationGranted -> navController.navigate(Routes.EXPLORE) { popUpTo(0) { inclusive = true } }
                else -> {
                    afterLocation = Routes.EXPLORE
                    navController.navigate(Routes.PERMISSION) { popUpTo(0) { inclusive = true } }
                }
            }
        }
    }

    // Dibuka dari link reset password di email.
    LaunchedEffect(recovery) {
        if (recovery != null) {
            activeRecovery = recovery
            onRecoveryHandled()
            navController.navigate(Routes.RESET) { launchSingleTop = true }
        }
    }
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
                // Check-in langsung ke tempat terdekat. Kalau lokasi belum ada, cari dulu lalu lanjut.
                exploreVm.ensureUserLocation(context) {
                    val target = exploreVm.nearestPlace() ?: exploreVm.places.firstOrNull()
                    if (exploreVm.nearestPlace() == null) {
                        android.widget.Toast.makeText(context,
                            "Lokasi belum ditemukan, jadi tempat terdekat belum bisa dipilih.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    target?.id?.let { id -> navController.navigate(Routes.checkIn(id)) }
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
                        val next = when {
                            hasSession -> Routes.EXPLORE
                            settings.getBoolean("onboarding_done", false) -> Routes.AUTH
                            else -> Routes.ONBOARDING
                        }
                        navController.navigate(next) { popUpTo(Routes.SPLASH) { inclusive = true } }
                    }
                }
            )
        }

        composable(Routes.ONBOARDING) {
            OnboardingScreen(onDone = {
                settings.edit().putBoolean("onboarding_done", true).apply()
                navController.navigate(Routes.AUTH) { popUpTo(Routes.ONBOARDING) { inclusive = true } }
            })
        }

        composable(Routes.AUTH) {
            SignInScreen(authVm, onAuthenticated = afterAuth,
                onSignUp = { navController.navigate(Routes.SIGN_UP) },
                onForgot = { navController.navigate(Routes.FORGOT) })
        }

        composable(Routes.SIGN_UP) {
            SignUpScreen(authVm, onAuthenticated = afterAuth, onBack = { navController.popBackStack() })
        }

        composable(Routes.FORGOT) {
            ForgotPasswordScreen(initialEmail = authVm.email, onBack = { navController.popBackStack() })
        }

        composable(Routes.RESET) {
            ResetPasswordScreen(recoveryToken = activeRecovery?.accessToken, linkError = activeRecovery?.error,
                onDone = {
                    activeRecovery = null
                    navController.navigate(Routes.AUTH) { popUpTo(0) { inclusive = true } }
                })
        }

        composable(Routes.SETUP_PROFILE) {
            SetupProfileScreen(onDone = {
                afterLocation = Routes.PREFERENCE
                navController.navigate(Routes.PERMISSION) { popUpTo(Routes.SETUP_PROFILE) { inclusive = true } }
            })
        }

        composable(Routes.PERMISSION) {
            AllowLocationScreen(
                onLocationFound = exploreVm::updateUserLocation,
                onContinue = { goAfterLocation() },
                onManual = { navController.navigate(Routes.LOCATION_SEARCH) }
            )
        }

        composable(Routes.LOCATION_SEARCH) {
            LocationSearchScreen(
                onBack = { navController.popBackStack() },
                onLocationChosen = { lat, lon ->
                    exploreVm.saveManualLocation(context, lat, lon)
                    goAfterLocation()
                }
            )
        }

        composable(Routes.PREFERENCE) {
            PreferenceSetupScreen(
                onBack = { navController.popBackStack() },
                onDone = { navController.navigate(Routes.TUTORIAL) }
            )
        }

        composable(Routes.TUTORIAL) {
            CheckInTutorialScreen(onStart = {
                navController.navigate(Routes.EXPLORE) { popUpTo(0) { inclusive = true } }
            })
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






/** Token dari link reset password (atau pesan error kalau linknya tidak valid). */
data class PasswordRecovery(val accessToken: String?, val error: String?)
