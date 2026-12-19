package com.moysad.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.moysad.app.domain.model.FieldSection
import com.moysad.app.ui.screens.field.FieldDetailScreen
import com.moysad.app.ui.screens.field.SectionPlaceholderScreen
import com.moysad.app.ui.screens.home.HomeScreen
import com.moysad.app.ui.viewmodel.GardenViewModel

private object Routes {
    const val HOME = "home"
    const val FIELD = "field/{fieldId}"
    const val SECTION = "field/{fieldId}/section/{sectionKey}"

    fun field(fieldId: String) = "field/$fieldId"
    fun section(fieldId: String, sectionKey: String) = "field/$fieldId/section/$sectionKey"
}

@Composable
fun MoySadNavGraph(
    viewModel: GardenViewModel = viewModel()
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsState()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME
    ) {
        composable(Routes.HOME) {
            HomeScreen(
                uiState = uiState,
                onCreateField = { name, area, trees ->
                    viewModel.createField(name, area, trees)
                },
                onOpenField = { fieldId ->
                    viewModel.selectField(fieldId)
                    navController.navigate(Routes.field(fieldId))
                },
                onClearError = { viewModel.clearError() }
            )
        }

        composable(
            route = Routes.FIELD,
            arguments = listOf(navArgument("fieldId") { type = NavType.StringType })
        ) { backStackEntry ->
            val fieldId = backStackEntry.arguments?.getString("fieldId") ?: return@composable
            val field = uiState.fields.firstOrNull { it.id == fieldId } ?: return@composable

            FieldDetailScreen(
                currentField = field,
                allFields = uiState.fields,
                onBack = { navController.popBackStack() },
                onSwitchField = { nextFieldId ->
                    viewModel.selectField(nextFieldId)
                    navController.navigate(Routes.field(nextFieldId)) {
                        popUpTo(Routes.HOME)
                    }
                },
                onOpenSection = { section ->
                    navController.navigate(Routes.section(field.id, section.routeKey))
                }
            )
        }

        composable(
            route = Routes.SECTION,
            arguments = listOf(
                navArgument("fieldId") { type = NavType.StringType },
                navArgument("sectionKey") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val fieldId = backStackEntry.arguments?.getString("fieldId") ?: return@composable
            val sectionKey = backStackEntry.arguments?.getString("sectionKey") ?: return@composable
            val field = uiState.fields.firstOrNull { it.id == fieldId } ?: return@composable
            val section = FieldSection.entries.firstOrNull { it.routeKey == sectionKey } ?: return@composable

            SectionPlaceholderScreen(
                fieldName = field.name,
                section = section,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
