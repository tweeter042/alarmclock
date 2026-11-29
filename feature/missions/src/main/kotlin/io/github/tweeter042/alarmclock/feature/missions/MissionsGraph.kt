package io.github.tweeter042.alarmclock.feature.missions

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.HandwritingModelsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MissionAssetsRoute
import io.github.tweeter042.alarmclock.core.ui.navigation.MissionPreviewRoute
import io.github.tweeter042.alarmclock.feature.missions.ui.assets.MissionAssetsScreen
import io.github.tweeter042.alarmclock.feature.missions.ui.handwriting.HandwritingModelsScreen
import io.github.tweeter042.alarmclock.feature.missions.ui.preview.MissionPreviewScreen

/** Registers every destination owned by :feature:missions. Called from the app's NavHost. */
fun NavGraphBuilder.missionsGraph(navController: NavHostController) {
    composable<MissionAssetsRoute> {
        MissionAssetsScreen(onBack = { navController.popBackStack() })
    }
    composable<MissionPreviewRoute> { entry ->
        val route = entry.toRoute<MissionPreviewRoute>()
        MissionPreviewScreen(missionJson = route.missionJson, onBack = { navController.popBackStack() })
    }
    composable<HandwritingModelsRoute> {
        HandwritingModelsScreen(onBack = { navController.popBackStack() })
    }
}
