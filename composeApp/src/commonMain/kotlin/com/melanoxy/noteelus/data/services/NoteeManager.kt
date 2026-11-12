package com.melanoxy.noteelus.data.services

import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import androidx.compose.material3.SnackbarHostState
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.utils.NativeText
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

interface NoteeManager {

    val eventFlow: Flow<NoteeEvent>
    val userPreferencesStateFlow: StateFlow<UserPreferencesEntity>
    fun toggleIsOnMinimalistVersion()
    fun setIsOnMinimalistVersion(minimalist: Boolean)
    // The Mac's app menu asks for Réglages from outside the screens; the screen that shows them opens them
    val settingsRequestedSharedFlow: SharedFlow<Unit>
    fun requestSettings()
    // Réglages opened by the Drive warning scroll to the Drive section; the screen says when it has
    val driveSectionRequestedStateFlow: StateFlow<Boolean>
    fun requestSettingsAtDrive()
    fun driveSectionShown()
    fun toggleIsCompositionScreenMaximized()
    fun toggleIsSecondScreenToFold()
    val isOnMinimalistVersionStateFlow: StateFlow<Boolean>
    val isCompositionScreenMaximizedStateFlow: StateFlow<Boolean>
    val isSecondScreenToFoldStateFlow: StateFlow<Boolean>
    fun setSnackbarHostState(snackBarHostState: SnackbarHostState)
    fun setUserPreferences(userPreferencesEntity: UserPreferencesEntity)
    suspend fun updateDevicePreferences(userPreferencesEntity: UserPreferencesEntity)


    fun triggerNoteeSnackBar(
        messageNativeText: NativeText,
        /*actionLabelNativeText: NativeText? = null,
        onActionClicked: (() -> Unit)? = null,
        onActionDismissed: () -> Unit = {},
        isWithInfiniteDuration: Boolean = false*/
    )

    // A message that says something went well: without the error's sign
    fun triggerNoteeSuccessSnackBar(messageNativeText: NativeText) = triggerNoteeSnackBar(messageNativeText)

    fun triggerNoteeDialogBox(noteeDialogBoxStateItem: NoteeDialogBoxStateItem)
}

class NoteeManagerImpl : NoteeManager {

    private val settingsRequestedMutableSharedFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val settingsRequestedSharedFlow = settingsRequestedMutableSharedFlow.asSharedFlow()
    override fun requestSettings() {
        settingsRequestedMutableSharedFlow.tryEmit(Unit)
    }

    private val driveSectionRequestedMutableStateFlow = MutableStateFlow(false)
    override val driveSectionRequestedStateFlow = driveSectionRequestedMutableStateFlow.asStateFlow()
    override fun requestSettingsAtDrive() {
        driveSectionRequestedMutableStateFlow.value = true
        requestSettings()
    }
    override fun driveSectionShown() {
        driveSectionRequestedMutableStateFlow.value = false
    }

    // ---- PRIVATE MEMBERS ----

    private val isOnMinimalistVersionMutableStateFlow = MutableStateFlow(false)
    private val isCompositionScreenMaximizedMutableStateFlow = MutableStateFlow(false)
    private val isSecondScreenToFoldMutableStateFlow = MutableStateFlow(false)


    // ---- EVENT ----

    private val eventChannel = Channel<NoteeEvent>()
    override val eventFlow = eventChannel.receiveAsFlow()

    // ---- SNACKBAR ----

    private val snackBarHostStateMutableStateFlow: MutableStateFlow<SnackbarHostState> =
        MutableStateFlow(SnackbarHostState())

    override fun setSnackbarHostState(snackBarHostState: SnackbarHostState) {
        snackBarHostStateMutableStateFlow.value = snackBarHostState
    }

    override fun triggerNoteeSnackBar(messageNativeText: NativeText) {
        eventChannel.trySend(NoteeEvent.DisplaySnackBar(messageNativeText))

    }

    override fun triggerNoteeSuccessSnackBar(messageNativeText: NativeText) {
        eventChannel.trySend(NoteeEvent.DisplaySnackBar(messageNativeText, isSuccess = true))
    }

    override fun triggerNoteeDialogBox(noteeDialogBoxStateItem: NoteeDialogBoxStateItem) {
        eventChannel.trySend(NoteeEvent.DisplayNoteeDialogBox(noteeDialogBoxStateItem))
    }

    // ---- USER PREFERENCES ----

    private val userPreferencesMutableStateFlow = MutableStateFlow(UserPreferencesEntity())
    override val userPreferencesStateFlow = userPreferencesMutableStateFlow.asStateFlow()

    override fun setUserPreferences(userPreferencesEntity: UserPreferencesEntity) {
        this.userPreferencesMutableStateFlow.value = userPreferencesEntity
    }

    override suspend fun updateDevicePreferences(userPreferencesEntity: UserPreferencesEntity) {
        // updateDevicePreferencesUseCase.invoke(userPreferencesEntity) todo
    }

    // ---- TWO PANE LAYOUT ----

    override fun toggleIsOnMinimalistVersion() {
        isOnMinimalistVersionMutableStateFlow.value = !isOnMinimalistVersionStateFlow.value
    }
    override fun setIsOnMinimalistVersion(minimalist: Boolean) {
        isOnMinimalistVersionMutableStateFlow.value = minimalist
    }
    override fun toggleIsCompositionScreenMaximized() {
        isCompositionScreenMaximizedMutableStateFlow.value = !isCompositionScreenMaximizedStateFlow.value
    }

    override fun toggleIsSecondScreenToFold() {
        isSecondScreenToFoldMutableStateFlow.value = !isSecondScreenToFoldStateFlow.value
    }


    override val isOnMinimalistVersionStateFlow = isOnMinimalistVersionMutableStateFlow.asStateFlow()
    override val isCompositionScreenMaximizedStateFlow = isCompositionScreenMaximizedMutableStateFlow.asStateFlow()
    override val isSecondScreenToFoldStateFlow = isSecondScreenToFoldMutableStateFlow.asStateFlow()



}