package com.example.framescope.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.framescope.FrameScopeApplication
import com.example.framescope.ui.crop.CropToolScreen
import kotlinx.serialization.Serializable

@Serializable
data object CropToolRoute

@Composable
fun FrameScopeNavHost(@Suppress("UNUSED_PARAMETER") application: FrameScopeApplication) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = CropToolRoute
    ) {
        composable<CropToolRoute> {
            CropToolScreen(
                onBack = null
            )
        }
    }
}
