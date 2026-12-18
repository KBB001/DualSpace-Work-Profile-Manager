package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.work.InstalledApp
import com.example.work.PrivacySettings
import com.example.work.ProfileRole
import com.example.work.SpaceTab
import com.example.work.WorkProfileManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MainUiState(
    val isLoading: Boolean = true,
    val isProvisioning: Boolean = false,
    val profileRole: ProfileRole = ProfileRole.PERSONAL_NO_WORK_PROFILE,
    val isProvisioningSupported: Boolean = true,
    val selectedTab: SpaceTab = SpaceTab.MAIN_SPACE,
    val searchQuery: String = "",
    val mainSpaceApps: List<InstalledApp> = emptyList(),
    val secondSpaceApps: List<InstalledApp> = emptyList(),
    val privacySettings: PrivacySettings = PrivacySettings(),
    val canControlPolicies: Boolean = false,
    val canControlQuietMode: Boolean = false,
    val showDestroyDialog: Boolean = false,
) {
    val activeApps: List<InstalledApp>
        get() {
            val baseList = when (selectedTab) {
                SpaceTab.MAIN_SPACE -> mainSpaceApps
                SpaceTab.SECOND_SPACE -> secondSpaceApps
            }
            val query = searchQuery.trim()
            if (query.isEmpty()) return baseList
            return baseList.filter { app ->
                app.label.contains(query, ignoreCase = true) ||
                    app.packageName.contains(query, ignoreCase = true)
            }
        }
}

sealed interface MainUiEffect {
    data class ShowMessage(val message: String) : MainUiEffect
}

class MainViewModel(
    application: Application,
) : AndroidViewModel(application) {

    private val workProfileManager = WorkProfileManager(application)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<MainUiEffect>()
    val effects: SharedFlow<MainUiEffect> = _effects.asSharedFlow()

    init {
        refreshProfileState()
    }

    fun refreshProfileState() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val snapshot = withContext(Dispatchers.IO) {
                workProfileManager.loadSnapshot()
            }
            _uiState.update { current ->
                val defaultTab = when (snapshot.role) {
                    ProfileRole.WORK_PROFILE_OWNER -> SpaceTab.SECOND_SPACE
                    else -> current.selectedTab
                }
                current.copy(
                    isLoading = false,
                    isProvisioning = false,
                    profileRole = snapshot.role,
                    isProvisioningSupported = snapshot.isProvisioningSupported,
                    selectedTab = defaultTab,
                    mainSpaceApps = snapshot.mainSpaceApps,
                    secondSpaceApps = snapshot.secondSpaceApps,
                    privacySettings = snapshot.privacySettings,
                    canControlPolicies = snapshot.canControlPolicies,
                    canControlQuietMode = snapshot.canControlQuietMode,
                )
            }
        }
    }

    fun buildProvisionIntent(): Intent {
        _uiState.update { it.copy(isProvisioning = true) }
        return workProfileManager.buildProvisionManagedProfileIntent()
    }

    fun onProvisioningResult(succeeded: Boolean, notSupportedMessage: String, cancelledMessage: String) {
        if (!succeeded) {
            _uiState.update { it.copy(isProvisioning = false) }
            val message = if (_uiState.value.isProvisioningSupported) {
                cancelledMessage
            } else {
                notSupportedMessage
            }
            emitMessage(message)
        }
        refreshProfileState()
    }

    fun onSelectTab(tab: SpaceTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun onOpenSecondSpaceApp() {
        workProfileManager.openSecondSpaceSelf()
            .onFailure { error ->
                emitMessage(error.message ?: str(R.string.msg_error_launch_second_space))
            }
    }

    fun onCloneApp(packageName: String) {
        workProfileManager.cloneAppIntoSecondSpace(packageName)
            .onSuccess { message ->
                emitMessage(message)
                refreshProfileState()
            }
            .onFailure { error ->
                emitMessage(error.message ?: str(R.string.msg_error_clone_app, packageName))
            }
    }

    fun onOpenApp(packageName: String) {
        val inSecondSpace = _uiState.value.selectedTab == SpaceTab.SECOND_SPACE
        workProfileManager.openApp(packageName, inSecondSpace)
            .onFailure { error ->
                emitMessage(error.message ?: str(R.string.msg_error_open_app, packageName))
            }
    }

    fun onToggleFreezeApp(app: InstalledApp) {
        val targetFrozen = !app.isFrozen
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                workProfileManager.setAppFrozen(app.packageName, targetFrozen)
            }
            result
                .onSuccess {
                    emitMessage(
                        if (targetFrozen) {
                            str(R.string.msg_app_frozen, app.label)
                        } else {
                            str(R.string.msg_app_unfrozen, app.label)
                        }
                    )
                    refreshProfileState()
                }
                .onFailure { error ->
                    emitMessage(error.message ?: str(R.string.msg_error_update_freeze))
                }
        }
    }

    fun onUninstallApp(packageName: String) {
        workProfileManager.uninstallApp(packageName)
            .onFailure { error ->
                emitMessage(error.message ?: str(R.string.msg_error_uninstall))
            }
    }

    fun onToggleCopyPasteRestriction(disallow: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                workProfileManager.setDisallowCrossProfileCopyPaste(disallow)
            }
            result
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            privacySettings = it.privacySettings.copy(
                                disallowCrossProfileCopyPaste = disallow
                            )
                        )
                    }
                }
                .onFailure { error ->
                    emitMessage(error.message ?: str(R.string.msg_error_clipboard_policy))
                }
        }
    }

    fun onToggleCallerIdRestriction(disallow: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                workProfileManager.setCrossProfileCallerIdDisabled(disallow)
            }
            result
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            privacySettings = it.privacySettings.copy(
                                disallowCrossProfileCallerId = disallow
                            )
                        )
                    }
                }
                .onFailure { error ->
                    emitMessage(error.message ?: str(R.string.msg_error_caller_id_policy))
                }
        }
    }

    fun onToggleQuietMode(enabled: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                workProfileManager.setQuietModeEnabled(enabled)
            }
            result
                .onSuccess {
                    _uiState.update {
                        it.copy(
                            privacySettings = it.privacySettings.copy(
                                quietModeEnabled = enabled
                            )
                        )
                    }
                }
                .onFailure { error ->
                    emitMessage(error.message ?: str(R.string.msg_error_quiet_mode))
                }
        }
    }

    fun onRequestDestroySpace() {
        _uiState.update { it.copy(showDestroyDialog = true) }
    }

    fun onDismissDestroyDialog() {
        _uiState.update { it.copy(showDestroyDialog = false) }
    }

    fun onConfirmDestroySpace() {
        _uiState.update { it.copy(showDestroyDialog = false) }
        workProfileManager.destroySecondSpace()
            .onFailure { error ->
                emitMessage(error.message ?: str(R.string.msg_error_wipe_space))
            }
    }

    private fun str(resId: Int, vararg args: Any): String {
        return getApplication<Application>().getString(resId, *args)
    }

    private fun emitMessage(message: String) {
        viewModelScope.launch {
            _effects.emit(MainUiEffect.ShowMessage(message))
        }
    }
}
