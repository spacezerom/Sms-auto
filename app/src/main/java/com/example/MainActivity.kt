package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.scheduler.BackgroundSmsSender
import com.example.scheduler.NotificationHelper
import com.example.scheduler.SmsIntentHelper
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.TaskEditorScreen
import com.example.ui.theme.PulseTextTheme
import com.example.ui.viewmodel.DashboardViewModel
import com.example.ui.viewmodel.TaskEditorViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object Routes {
    const val DASHBOARD = "dashboard"
    const val EDITOR = "editor"
    const val ARG_TASK_ID = "taskId"
    const val EDITOR_PATTERN = "$EDITOR?$ARG_TASK_ID={$ARG_TASK_ID}"

    fun editorRoute(taskId: Long? = null): String {
        return if (taskId != null && taskId > 0L) {
            "$EDITOR?$ARG_TASK_ID=$taskId"
        } else {
            EDITOR
        }
    }
}

data class AppPermissionsState(
    val hasSendSms: Boolean = false,
    val hasReadContacts: Boolean = false
)

class MainActivity : ComponentActivity() {

    private val _permissionsState = MutableStateFlow(AppPermissionsState())
    val permissionsState: StateFlow<AppPermissionsState> = _permissionsState.asStateFlow()

    private val smsAndContactsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val sendSmsGranted = results[Manifest.permission.SEND_SMS]
            ?: BackgroundSmsSender.hasSendSmsPermission(this)
        val readContactsGranted = results[Manifest.permission.READ_CONTACTS]
            ?: SmsIntentHelper.hasReadContactsPermission(this)

        _permissionsState.value = AppPermissionsState(
            hasSendSms = sendSmsGranted,
            hasReadContacts = readContactsGranted
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        NotificationHelper.ensureChannel(this)
        refreshPermissionsState()
        requestMissingSmsAndContactsPermissions()

        setContent {
            PulseTextTheme {
                val navController = rememberNavController()
                val dashboardViewModel: DashboardViewModel = viewModel()
                val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
                val currentPermissions by permissionsState.collectAsStateWithLifecycle()

                NavHost(
                    navController = navController,
                    startDestination = Routes.DASHBOARD
                ) {
                    composable(Routes.DASHBOARD) {
                        DashboardScreen(
                            uiState = dashboardState,
                            permissionsState = currentPermissions,
                            events = dashboardViewModel.events,
                            onRequestSmsAndContacts = ::requestMissingSmsAndContactsPermissions,
                            onSelectFilter = dashboardViewModel::setFilter,
                            onSearchQueryChange = dashboardViewModel::setSearchQuery,
                            onCreateNew = {
                                navController.navigate(Routes.editorRoute())
                            },
                            onEditTask = { taskId ->
                                navController.navigate(Routes.editorRoute(taskId))
                            },
                            onToggleActive = dashboardViewModel::toggleActive,
                            onSendNowAuto = dashboardViewModel::sendNowAutomatically,
                            onDuplicateTask = dashboardViewModel::duplicateTask,
                            onDeleteTask = dashboardViewModel::deleteTask,
                            onMarkDispatched = dashboardViewModel::markDispatched
                        )
                    }

                    composable(
                        route = Routes.EDITOR_PATTERN,
                        arguments = listOf(
                            navArgument(Routes.ARG_TASK_ID) {
                                type = NavType.LongType
                                defaultValue = -1L
                            }
                        )
                    ) { backStackEntry ->
                        val rawId = backStackEntry.arguments?.getLong(Routes.ARG_TASK_ID) ?: -1L
                        val taskId = if (rawId > 0L) rawId else null
                        val editorViewModel: TaskEditorViewModel = viewModel()
                        val editorState by editorViewModel.uiState.collectAsStateWithLifecycle()

                        LaunchedEffect(taskId) {
                            editorViewModel.initialize(taskId)
                        }

                        TaskEditorScreen(
                            uiState = editorState,
                            permissionsState = currentPermissions,
                            recentRecipients = dashboardState.recentRecipients,
                            onRequestSmsAndContacts = ::requestMissingSmsAndContactsPermissions,
                            onBack = { navController.popBackStack() },
                            onUpdateRecipient = editorViewModel::updateRecipient,
                            onUpdateName = editorViewModel::updateRecipientName,
                            onUpdatePhone = editorViewModel::updateRecipientPhone,
                            onUpdateMessage = editorViewModel::updateMessageBody,
                            onUpdateYear = editorViewModel::updateYear,
                            onUpdateMonth = editorViewModel::updateMonth,
                            onUpdateDay = editorViewModel::updateDay,
                            onUpdateHour = editorViewModel::updateHour24,
                            onUpdateMinute = editorViewModel::updateMinute,
                            onUpdateSecond = editorViewModel::updateSecond,
                            onApplyUtcDateMillis = editorViewModel::applyUtcDateMillis,
                            onApplyTimeOfDay = editorViewModel::applyTimeOfDay,
                            onApplyQuickOffsetMinutes = editorViewModel::applyQuickOffsetMinutes,
                            onRepeatEnabledChange = editorViewModel::setRepeatEnabled,
                            onIncrementRepeatField = editorViewModel::incrementRepeatField,
                            onUpdateRepeatField = editorViewModel::updateRepeatField,
                            onApplyRepeatPreset = editorViewModel::applyRepeatInterval,
                            onApplyRepeatCodeString = editorViewModel::applyRepeatCodeString,
                            onSave = editorViewModel::saveTask
                        )
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionsState()
    }

    private fun refreshPermissionsState() {
        _permissionsState.value = AppPermissionsState(
            hasSendSms = BackgroundSmsSender.hasSendSmsPermission(this),
            hasReadContacts = SmsIntentHelper.hasReadContactsPermission(this)
        )
    }

    private fun requestMissingSmsAndContactsPermissions() {
        val missing = buildList {
            if (ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.SEND_SMS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.SEND_SMS)
            }
            if (ContextCompat.checkSelfPermission(
                    this@MainActivity,
                    Manifest.permission.READ_CONTACTS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.READ_CONTACTS)
            }
        }

        if (missing.isNotEmpty()) {
            smsAndContactsPermissionLauncher.launch(missing.toTypedArray())
        } else {
            refreshPermissionsState()
        }
    }
}
