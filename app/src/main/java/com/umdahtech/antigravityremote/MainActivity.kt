package com.umdahtech.antigravityremote

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.umdahtech.antigravityremote.data.SecureProfileStore
import com.umdahtech.antigravityremote.data.ThemePreferenceStore
import com.umdahtech.antigravityremote.network.RemoteApiClient
import com.umdahtech.antigravityremote.ssh.SshManager
import com.umdahtech.antigravityremote.ui.dashboard.DashboardScreen
import com.umdahtech.antigravityremote.ui.dashboard.DashboardViewModel
import com.umdahtech.antigravityremote.ui.home.ContactScreen
import com.umdahtech.antigravityremote.ui.home.HomeScreen
import com.umdahtech.antigravityremote.ui.home.HomeViewModel
import com.umdahtech.antigravityremote.ui.home.SetupGuideScreen
import com.umdahtech.antigravityremote.ui.notifications.TaskAlertNotifier
import com.umdahtech.antigravityremote.ui.scanner.QrScannerScreen
import com.umdahtech.antigravityremote.ui.theme.AntigravityRemoteTheme

private object Routes {
    const val HOME = "home"
    const val SCANNER = "scanner"
    const val SETUP_GUIDE = "setup_guide"
    const val CONTACT = "contact"
    const val DASHBOARD = "dashboard/{profileId}"

    fun dashboard(profileId: String): String = "dashboard/$profileId"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val themeStore = remember { ThemePreferenceStore(applicationContext) }
            val themeMode by themeStore.themeMode.collectAsState()

            AntigravityRemoteTheme(themeMode = themeMode) {
                val navController = rememberNavController()
                val profileStore = remember { SecureProfileStore(applicationContext) }
                val apiClient = remember { RemoteApiClient() }
                val sshManager = remember { SshManager() }

                NavHost(
                    navController = navController,
                    startDestination = Routes.HOME
                ) {
                    composable(Routes.HOME) {
                        val homeViewModel: HomeViewModel = viewModel(
                            factory = HomeViewModel.Factory(profileStore, apiClient, sshManager)
                        )
                        HomeScreen(
                            viewModel = homeViewModel,
                            themeMode = themeMode,
                            onCycleTheme = { themeStore.cycleThemeMode() },
                            onScanQrClick = { navController.navigate(Routes.SCANNER) },
                            onSetupGuideClick = { navController.navigate(Routes.SETUP_GUIDE) },
                            onContactClick = { navController.navigate(Routes.CONTACT) },
                            onOpenDashboard = { profileId ->
                                navController.navigate(Routes.dashboard(profileId))
                            }
                        )
                    }

                    composable(Routes.SETUP_GUIDE) {
                        SetupGuideScreen(onBack = { navController.popBackStack() })
                    }

                    composable(Routes.CONTACT) {
                        ContactScreen(onBack = { navController.popBackStack() })
                    }

                    composable(Routes.SCANNER) {
                        QrScannerScreen(
                            profileStore = profileStore,
                            onBack = { navController.popBackStack() },
                            onPaired = { profileId ->
                                navController.navigate(Routes.dashboard(profileId)) {
                                    popUpTo(Routes.HOME)
                                }
                            }
                        )
                    }

                    composable(
                        route = Routes.DASHBOARD,
                        arguments = listOf(navArgument("profileId") { type = NavType.StringType })
                    ) { backStackEntry ->
                        val profileId = backStackEntry.arguments?.getString("profileId").orEmpty()
                        val taskAlertNotifier = remember { TaskAlertNotifier(applicationContext) }
                        val dashboardViewModel: DashboardViewModel = viewModel(
                            key = "dashboard_$profileId",
                            factory = DashboardViewModel.Factory(
                                profileId = profileId,
                                profileStore = profileStore,
                                apiClient = apiClient,
                                sshManager = sshManager,
                                taskAlertNotifier = taskAlertNotifier,
                                prefsStore = themeStore
                            )
                        )
                        DashboardScreen(
                            viewModel = dashboardViewModel,
                            themeMode = themeMode,
                            onCycleTheme = { themeStore.cycleThemeMode() },
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
