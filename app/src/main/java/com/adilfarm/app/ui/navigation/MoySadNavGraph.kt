package com.adilfarm.app.ui.navigation

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import com.adilfarm.app.ui.components.AnnualPurchaseDialog
import com.adilfarm.app.ui.components.SevenDayExpiryReminderDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.adilfarm.app.ui.i18n.S
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.adilfarm.app.domain.model.FieldSection
import com.adilfarm.app.ui.screens.field.FieldDetailScreen
import com.adilfarm.app.ui.screens.field.FeedScreen
import com.adilfarm.app.ui.screens.field.HarvestScreen
import com.adilfarm.app.ui.screens.field.ProductsScreen
import com.adilfarm.app.ui.screens.field.VetScreen
import com.adilfarm.app.ui.screens.field.IrrigationScreen
import com.adilfarm.app.ui.screens.field.OtherExpensesScreen
import com.adilfarm.app.ui.screens.field.PlannerScreen
import com.adilfarm.app.ui.screens.field.ReportScreen
import com.adilfarm.app.ui.screens.field.TreatmentFertilizerScreen
import com.adilfarm.app.ui.screens.field.DiaryScreen
import com.adilfarm.app.ui.screens.field.WorkScreen
import com.adilfarm.app.ui.screens.auth.LoginScreen
import com.adilfarm.app.ui.screens.home.HomeScreen
import com.adilfarm.app.ui.viewmodel.GardenViewModel

private object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val GLOBAL_REPORT = "report/all"
    const val GLOBAL_PLANNER = "planner/all"
    const val DIARY = "diary"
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
    val activity = LocalContext.current as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResumed()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    NavHost(
        navController = navController,
        startDestination = if (uiState.isSignedIn || (uiState.isGuestMode && !uiState.trialExpired)) Routes.HOME else Routes.LOGIN
    ) {
        composable(Routes.LOGIN) {
            LoginScreen(
                isLoading = uiState.isAuthLoading,
                errorMessage = uiState.authError,
                trialDaysLeft = uiState.trialDaysLeft,
                trialExpired = uiState.trialExpired,
                onGoogleIdToken = { token ->
                    viewModel.signInWithGoogleIdToken(token) {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                },
                onContinueAsGuest = {
                    viewModel.startGuestMode {
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.LOGIN) { inclusive = true }
                        }
                    }
                },
                onError = { msg -> viewModel.setAuthError(msg) }
            )
        }

        composable(Routes.HOME) {
            HomeScreen(
                uiState = uiState,
                onCreateField = { name, area, trees, farmType ->
                    viewModel.createField(name, area, trees, farmType)
                },
                onUpdateField = { fieldId, name, area, trees ->
                    viewModel.updateField(fieldId, name, area, trees)
                },
                onDeleteField = { fieldId ->
                    viewModel.deleteField(fieldId)
                },
                onOpenField = { fieldId ->
                    viewModel.selectField(fieldId)
                    navController.navigate(Routes.field(fieldId))
                },
                onOpenGlobalReport = {
                    navController.navigate(Routes.GLOBAL_REPORT)
                },
                onOpenGlobalPlanner = {
                    navController.navigate(Routes.GLOBAL_PLANNER)
                },
                onOpenDiary = {
                    navController.navigate(Routes.DIARY)
                },
                onOpenLogin = {
                    navController.navigate(Routes.LOGIN)
                },
                onSyncNow = {
                    viewModel.syncFromCloud()
                },
                onOpenSubscription = {
                    viewModel.openPurchaseDialog()
                },
                onSignOut = {
                    viewModel.signOut {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onDeleteAccount = {
                    viewModel.deleteAccount {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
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

            when (section) {
                FieldSection.IRRIGATION -> IrrigationScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    records = uiState.irrigationForField(field.id),
                    errorMessage = uiState.errorMessage,
                    onClearError = { viewModel.clearError() },
                    onSave = { viewModel.saveIrrigation(it) },
                    onDelete = { viewModel.deleteIrrigation(it) },
                    onBack = { navController.popBackStack() }
                )

                FieldSection.WORK -> WorkScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    records = uiState.worksForField(field.id),
                    errorMessage = uiState.errorMessage,
                    onClearError = { viewModel.clearError() },
                    onSave = { viewModel.saveWork(it) },
                    onDelete = { viewModel.deleteWork(it) },
                    onBack = { navController.popBackStack() }
                )

                FieldSection.TREATMENT_FERTILIZER -> TreatmentFertilizerScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    records = uiState.treatmentsForField(field.id),
                    errorMessage = uiState.errorMessage,
                    onClearError = { viewModel.clearError() },
                    onSave = { viewModel.saveTreatment(it) },
                    onDelete = { viewModel.deleteTreatment(it) },
                    onBack = { navController.popBackStack() }
                )

                FieldSection.OTHER_EXPENSES -> OtherExpensesScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    records = uiState.otherExpensesForField(field.id),
                    errorMessage = uiState.errorMessage,
                    onClearError = { viewModel.clearError() },
                    onSave = { viewModel.saveOtherExpense(it) },
                    onDelete = { viewModel.deleteOtherExpense(it) },
                    onBack = { navController.popBackStack() }
                )

                FieldSection.HARVEST -> HarvestScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    records = uiState.harvestForField(field.id),
                    onSave = { viewModel.saveHarvest(it) },
                    onDelete = { viewModel.deleteHarvest(it) },
                    onBack = { navController.popBackStack() }
                )

                FieldSection.FEED -> FeedScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    records = uiState.feedForField(field.id),
                    onSave = { viewModel.saveFeed(it) },
                    onDelete = { viewModel.deleteFeed(it) },
                    onBack = { navController.popBackStack() }
                )

                FieldSection.VET -> VetScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    records = uiState.vetForField(field.id),
                    onSave = { viewModel.saveVet(it) },
                    onDelete = { viewModel.deleteVet(it) },
                    onBack = { navController.popBackStack() }
                )

                FieldSection.PRODUCTS -> ProductsScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    records = uiState.productsForField(field.id),
                    onSave = { viewModel.saveProduct(it) },
                    onDelete = { viewModel.deleteProduct(it) },
                    onBack = { navController.popBackStack() }
                )

                FieldSection.REPORT -> ReportScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    isGlobalReport = false,
                    uiState = uiState,
                    onBack = { navController.popBackStack() }
                )

                FieldSection.PLANNER -> PlannerScreen(
                    fieldId = field.id,
                    fieldName = field.name,
                    tasks = uiState.tasksForField(field.id),
                    onSave = { viewModel.saveTask(it) },
                    onToggleComplete = { viewModel.toggleTaskCompleted(it) },
                    onDelete = { viewModel.deleteTask(it) },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        composable(Routes.GLOBAL_PLANNER) {
            PlannerScreen(
                fieldId = "",
                fieldName = S.all,
                tasks = uiState.plannerTasks,
                fields = uiState.fields,
                isGlobal = true,
                onSave = { task -> viewModel.saveTask(task) },
                onToggleComplete = { id -> viewModel.toggleTaskCompleted(id) },
                onDelete = { id -> viewModel.deleteTask(id) },
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.DIARY) {
            DiaryScreen(
                notes = uiState.diaryNotes,
                onBack = { navController.popBackStack() },
                onSaveNote = { dateEpochDay, title, text, existingId ->
                    viewModel.saveDiaryNote(dateEpochDay, title, text, existingId)
                },
                onDeleteNote = { noteId ->
                    viewModel.deleteDiaryNote(noteId)
                }
            )
        }

        composable(Routes.GLOBAL_REPORT) {
            ReportScreen(
                fieldId = null,
                fieldName = null,
                isGlobalReport = true,
                uiState = uiState,
                onBack = { navController.popBackStack() }
            )
        }
    }

    if (uiState.showSevenDayReminderDialog && uiState.accessState.accessEndsAtMs != null) {
        val dateText = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault())
            .format(Date(uiState.accessState.accessEndsAtMs!!))
        SevenDayExpiryReminderDialog(
            expiryDateFormatted = dateText,
            onDismiss = { viewModel.dismissSevenDayReminder() },
            onRenewClick = {
                viewModel.dismissSevenDayReminder()
                viewModel.openPurchaseDialog()
            }
        )
    }

    if (uiState.showPurchaseDialog) {
        AnnualPurchaseDialog(
            localizedPrice = uiState.localizedAnnualPrice,
            canExtendNow = uiState.accessState.canPurchaseOrExtend(),
            extendAvailableDateText = uiState.accessState.allowExtendAfterTimeIso,
            onConfirmPurchase = {
                if (activity != null) {
                    viewModel.startAnnualPurchase(activity)
                }
            },
            onRestoreClick = { viewModel.restorePurchases() },
            onDismiss = { viewModel.dismissPurchaseDialog() }
        )
    }
}
