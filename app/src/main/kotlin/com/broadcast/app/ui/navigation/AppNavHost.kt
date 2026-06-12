package com.broadcast.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.broadcast.app.permissions.RequiredPermissions
import com.broadcast.app.ui.channels.ChannelsScreen
import com.broadcast.app.ui.chat.ChatScreen
import com.broadcast.app.ui.onboarding.PermissionOnboardingScreen
import com.broadcast.app.ui.settings.SettingsScreen

object Routes {
    const val ONBOARDING = "onboarding"
    const val CHAT = "chat"
    const val CHANNELS = "channels"
    const val SETTINGS = "settings"
}

@Composable
fun AppNavHost(
    onPermissionsGranted: () -> Unit = {},
    navController: NavHostController = rememberNavController(),
) {
    val context = LocalContext.current
    val startDestination =
        if (RequiredPermissions.allGranted(context)) Routes.CHAT else Routes.ONBOARDING

    NavHost(navController = navController, startDestination = startDestination) {
        composable(Routes.ONBOARDING) {
            PermissionOnboardingScreen(
                onAllGranted = {
                    onPermissionsGranted()
                    navController.navigate(Routes.CHAT) {
                        popUpTo(Routes.ONBOARDING) { inclusive = true }
                    }
                },
            )
        }
        composable(Routes.CHAT) {
            ChatScreen(
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onOpenChannels = { navController.navigate(Routes.CHANNELS) },
            )
        }
        composable(Routes.CHANNELS) {
            ChannelsScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
