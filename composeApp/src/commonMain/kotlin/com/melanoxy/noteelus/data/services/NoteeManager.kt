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
import com.melanoxy.noteelus.data.local.domain.model.DEFAULT_SPLIT_POSITION
import com.melanoxy.noteelus.data.local.domain.model.DesktopLayout
import com.melanoxy.noteelus.data.local.domain.model.LayoutMode
import com.melanoxy.noteelus.data.local.domain.model.WindowBounds

interface NoteeManager {

    val eventFlow: Flow<NoteeEvent>
    val userPreferencesStateFlow: StateFlow<UserPreferencesEntity>
    fun toggleIsOnMinimalistVersion()
    fun setIsOnMinimalistVersion(minimalist: Boolean)
    // The Mac's app menu asks for Réglages from outside the screens; the screen that shows them opens them
    val settingsRequestedSharedFlow: SharedFlow<Unit>
    fun requestSettings()
    // « Fichiers », asked from the action bar, the drawer or its keys: the editor shows the library
    val filesLibraryRequestedSharedFlow: SharedFlow<Unit>
    fun requestFilesLibrary()
    // Réglages opened by the Drive warning scroll to the Drive section; the screen says when it has
    val driveSectionRequestedStateFlow: StateFlow<Boolean>
    fun requestSettingsAtDrive()
    fun driveSectionShown()
    fun toggleIsCompositionScreenMaximized()
    fun toggleIsFirstScreenToFold()
    fun setFirstScreenToFold(folded: Boolean)
    fun toggleIsSecondScreenToFold()
    // The two flags below follow the mode: Minimal, and Rendu (the pane alone, « full screen »)
    val isOnMinimalistVersionStateFlow: StateFlow<Boolean>
    val isCompositionScreenMaximizedStateFlow: StateFlow<Boolean>
    val isFirstScreenToFoldStateFlow: StateFlow<Boolean>
    val isSecondScreenToFoldStateFlow: StateFlow<Boolean>

    // ---- THE DESKTOP LAYOUT, KEPT FROM ONE LAUNCH TO THE NEXT ----
    val layoutModeStateFlow: StateFlow<LayoutMode>
    fun setLayoutMode(mode: LayoutMode)
    // Avancé's explorer panel, open or not, and the editor's share of the split
    val isExplorerOpenStateFlow: StateFlow<Boolean>
    fun setExplorerOpen(open: Boolean)
    val splitPositionStateFlow: StateFlow<Float>
    fun setSplitPosition(position: Float)
    // The window as the user left it: one for the three layouts, null until it has been seen
    val windowBoundsStateFlow: StateFlow<WindowBounds?>
    fun keepWindowBounds(bounds: WindowBounds)
    // The layout the preferences kept, once: until then nothing is written, so that the defaults
    // never take the place of what was kept. A second call does nothing
    val isLayoutRestored: Boolean
    fun restoreLayout(mode: LayoutMode, layout: DesktopLayout)
    val desktopLayout: DesktopLayout
        get() = DesktopLayout(
            splitPosition = splitPositionStateFlow.value,
            isExplorerOpen = isExplorerOpenStateFlow.value,
            isPaneFolded = isSecondScreenToFoldStateFlow.value,
            window = windowBoundsStateFlow.value,
            isEditorFolded = isFirstScreenToFoldStateFlow.value,
        )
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

    private val filesLibraryRequestedMutableSharedFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val filesLibraryRequestedSharedFlow = filesLibraryRequestedMutableSharedFlow.asSharedFlow()
    override fun requestFilesLibrary() {
        filesLibraryRequestedMutableSharedFlow.tryEmit(Unit)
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
    private val isFirstScreenToFoldMutableStateFlow = MutableStateFlow(false)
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

    // Minimal and back; from Rendu the arrows of the tab bar are not there
    override fun toggleIsOnMinimalistVersion() {
        setLayoutMode(if (layoutModeStateFlow.value == LayoutMode.Minimal) LayoutMode.Advanced else LayoutMode.Minimal)
    }
    override fun setIsOnMinimalistVersion(minimalist: Boolean) {
        if (minimalist) setLayoutMode(LayoutMode.Minimal)
        else if (layoutModeStateFlow.value == LayoutMode.Minimal) setLayoutMode(LayoutMode.Advanced)
    }
    // The pane alone and back to Avancé, by its traffic light, Esc or Back
    override fun toggleIsCompositionScreenMaximized() {
        setLayoutMode(if (layoutModeStateFlow.value == LayoutMode.Rendered) LayoutMode.Advanced else LayoutMode.Rendered)
    }

    override fun toggleIsFirstScreenToFold() {
        setFirstScreenToFold(!isFirstScreenToFoldStateFlow.value)
    }

    override fun setFirstScreenToFold(folded: Boolean) {
        if (folded) isSecondScreenToFoldMutableStateFlow.value = false
        isFirstScreenToFoldMutableStateFlow.value = folded
    }

    override fun toggleIsSecondScreenToFold() {
        val next = !isSecondScreenToFoldStateFlow.value
        if (next) isFirstScreenToFoldMutableStateFlow.value = false
        isSecondScreenToFoldMutableStateFlow.value = next
    }

    override val isOnMinimalistVersionStateFlow = isOnMinimalistVersionMutableStateFlow.asStateFlow()
    override val isCompositionScreenMaximizedStateFlow = isCompositionScreenMaximizedMutableStateFlow.asStateFlow()
    override val isFirstScreenToFoldStateFlow = isFirstScreenToFoldMutableStateFlow.asStateFlow()
    override val isSecondScreenToFoldStateFlow = isSecondScreenToFoldMutableStateFlow.asStateFlow()

    // Avancé until the kept layout is restored, which only the desktop does: a phone shows one view
    // at a time and never takes the pane alone (App gives it the compact flag it always had)
    private val layoutModeMutableStateFlow = MutableStateFlow(LayoutMode.Advanced)
    override val layoutModeStateFlow = layoutModeMutableStateFlow.asStateFlow()

    override fun setLayoutMode(mode: LayoutMode) {
        layoutModeMutableStateFlow.value = mode
        isOnMinimalistVersionMutableStateFlow.value = mode == LayoutMode.Minimal
        isCompositionScreenMaximizedMutableStateFlow.value = mode == LayoutMode.Rendered
    }

    private val isExplorerOpenMutableStateFlow = MutableStateFlow(false)
    override val isExplorerOpenStateFlow = isExplorerOpenMutableStateFlow.asStateFlow()
    override fun setExplorerOpen(open: Boolean) {
        isExplorerOpenMutableStateFlow.value = open
    }

    private val splitPositionMutableStateFlow = MutableStateFlow(DEFAULT_SPLIT_POSITION)
    override val splitPositionStateFlow = splitPositionMutableStateFlow.asStateFlow()
    override fun setSplitPosition(position: Float) {
        if (!position.isNaN()) splitPositionMutableStateFlow.value = position.coerceIn(DesktopLayout.SPLIT_RANGE)
    }

    private val windowBoundsMutableStateFlow = MutableStateFlow<WindowBounds?>(null)
    override val windowBoundsStateFlow = windowBoundsMutableStateFlow.asStateFlow()
    override fun keepWindowBounds(bounds: WindowBounds) {
        windowBoundsMutableStateFlow.value = bounds
    }

    override var isLayoutRestored = false
        private set

    override fun restoreLayout(mode: LayoutMode, layout: DesktopLayout) {
        if (isLayoutRestored) return
        isLayoutRestored = true
        setLayoutMode(mode)
        isExplorerOpenMutableStateFlow.value = layout.isExplorerOpen
        isSecondScreenToFoldMutableStateFlow.value = layout.isPaneFolded
        isFirstScreenToFoldMutableStateFlow.value = layout.isEditorFolded && !layout.isPaneFolded
        setSplitPosition(layout.splitPosition)
        windowBoundsMutableStateFlow.value = layout.window
    }


}