package com.tvclean.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tvclean.app.ui.TvCleanViewModel
import com.tvclean.app.ui.components.ConfirmAdbActionDialog
import com.tvclean.app.ui.screens.BloatwareScreen
import com.tvclean.app.ui.screens.CleanStorageScreen
import com.tvclean.app.ui.screens.ConnectScreen
import com.tvclean.app.ui.screens.CustomisationScreen
import com.tvclean.app.ui.screens.DashboardScreen
import com.tvclean.app.ui.screens.LogsScreen
import com.tvclean.app.ui.screens.PerformanceScreen
import com.tvclean.app.ui.screens.PrivacyScreen
import com.tvclean.app.ui.screens.RemoveAdsScreen
import com.tvclean.app.ui.theme.TvCleanColors
import com.tvclean.app.ui.theme.TvCleanTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TvCleanTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = TvCleanColors.CharcoalBackground
                ) {
                    val viewModel: TvCleanViewModel = viewModel()
                    val navController = rememberNavController()
                    val pending by viewModel.pendingConfirmation.collectAsState()

                    pending?.let { confirmation ->
                        ConfirmAdbActionDialog(
                            title = confirmation.title,
                            command = confirmation.command,
                            isDestructive = confirmation.isDestructive,
                            onConfirm = { viewModel.executePendingConfirmation() },
                            onDismiss = { viewModel.dismissConfirmation() }
                        )
                    }

                    NavHost(navController = navController, startDestination = "connect") {
                        composable("connect") {
                            ConnectScreen(
                                viewModel = viewModel,
                                onConnected = {
                                    navController.navigate("dashboard") {
                                        popUpTo("connect") { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable("dashboard") {
                            DashboardScreen(
                                viewModel = viewModel,
                                onNavigate = { route ->
                                    viewModel.clearFeedback()
                                    navController.navigate(route)
                                },
                                onDisconnected = {
                                    navController.navigate("connect") {
                                        popUpTo("dashboard") { inclusive = true }
                                    }
                                }
                            )
                        }
                        composable("remove_ads") {
                            RemoveAdsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("clean_storage") {
                            CleanStorageScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("bloatware") {
                            BloatwareScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("performance") {
                            PerformanceScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("customisation") {
                            CustomisationScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("privacy") {
                            PrivacyScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("logs") {
                            LogsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
