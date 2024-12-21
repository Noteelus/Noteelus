package com.melanoxy.noteelus.data.services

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
    fun toggleIsCompositionScreenMaximized()
    fun toggleIsSecondScreenToFold()
    val isOnMinimalistVersionStateFlow: StateFlow<Boolean>
    val isCompositionScreenMaximizedStateFlow: StateFlow<Boolean>
    val isSecondScreenToFoldStateFlow: StateFlow<Boolean>
    fun setSnackbarHostState(snackBarHostState: SnackbarHostState)
    fun setIsPlatformInDarkMode(isOnDarkMode: Boolean)
    fun isPlatformInDarkMode(): Boolean
    fun setUserPreferences(userPreferencesEntity: UserPreferencesEntity)
    suspend fun updateDevicePreferences(userPreferencesEntity: UserPreferencesEntity)


    fun triggerNoteeSnackBar(
        messageNativeText: NativeText,
        /*actionLabelNativeText: NativeText? = null,
        onActionClicked: (() -> Unit)? = null,
        onActionDismissed: () -> Unit = {},
        isWithInfiniteDuration: Boolean = false*/
    )

    fun triggerNoteeDialogBox(noteeDialogBoxStateItem: NoteeDialogBoxStateItem)
}

class NoteeManagerImpl : NoteeManager {

    // ---- PRIVATE MEMBERS ----

    private var isPlatformInDarkMode = false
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

    override fun setIsPlatformInDarkMode(isOnDarkMode: Boolean) {
        isPlatformInDarkMode = isOnDarkMode
    }

    override fun isPlatformInDarkMode(): Boolean {
        return isPlatformInDarkMode
    }

    override fun triggerNoteeSnackBar(messageNativeText: NativeText) {
        eventChannel.trySend(NoteeEvent.DisplaySnackBar(messageNativeText))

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