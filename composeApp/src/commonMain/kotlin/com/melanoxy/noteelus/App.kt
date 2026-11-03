package com.melanoxy.noteelus

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.Scaffold
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.GetUserPreferencesUseCase
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UpsertUserPreferencesUseCase
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.repository.noteRepository.NoteRepository
import com.melanoxy.noteelus.data.services.NoteeEvent
import com.melanoxy.noteelus.data.services.NoteeManager
import com.melanoxy.noteelus.data.services.ObserveAsEvents
import com.melanoxy.noteelus.ui.components.items.NoteeSnackbar
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBoxStateItem
import com.melanoxy.noteelus.ui.navigation.AppNavigation
import com.melanoxy.noteelus.ui.navigation.Navigator
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.currentKoinScope

private lateinit var snackbarHostState: SnackbarHostState
private lateinit var noteeDialogBoxState: MutableState<NoteeDialogBoxStateItem?>

@Composable
fun App(
    appConfiguration: AppConfiguration
) {

    CompositionLocalProvider(
        LocalAppConfiguration provides appConfiguration
    ) {

        // ---- DI -----
        val navigator = currentKoinScope().get<Navigator>()
        val noteeManager = currentKoinScope().get<NoteeManager>()
        val getUserPreferencesUseCase = currentKoinScope().get<GetUserPreferencesUseCase>()
        val upsertUserPreferencesUseCase =
            currentKoinScope().get<UpsertUserPreferencesUseCase>()
        val noteRepository = currentKoinScope().get<NoteRepository>()


        LaunchedEffect(Unit) {
            initUserPreferences(
                getUserPreferencesUseCase,
                noteeManager,
                upsertUserPreferencesUseCase,
                noteRepository
            )
        }

        snackbarHostState = remember { SnackbarHostState() }
        noteeDialogBoxState = remember { mutableStateOf(null) }

        // ---- GLOBAL EVENTS ----

        val coroutineScope = rememberCoroutineScope()

        // Android can end the process right after ON_PAUSE, before ON_STOP comes. ON_STOP still
        // saves what changed after the pause, and a save with nothing new is skipped.
        // Started undispatched: on the way out a dispatched launch may never get to run
        fun flushOpenNote() {
            coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
                noteRepository.noteEditorSession.flush()
            }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { flushOpenNote() }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) { flushOpenNote() }

        ObserveAsEvents(
            flow = noteeManager.eventFlow, snackbarHostState
        ) { noteeEvent ->

            observeEvent(noteeEvent, coroutineScope)
        }

        // ---- SYSTEM DARK MODE OR LIGHT MODE ? ----
        val isSystemOnDarkMode = isSystemInDarkTheme()
        noteeManager.setIsPlatformInDarkMode(isSystemOnDarkMode)

        NoteeTheme(
            darkTheme = isSystemOnDarkMode
        ) {

            noteeManager.setSnackbarHostState(snackbarHostState)

            Scaffold(
                modifier = Modifier,
                backgroundColor = MaterialTheme.colorScheme.surfaceVariant,
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.fillMaxSize()
                            .safeDrawingPadding(), //status bar and camera cutout avoidance
                        snackbar = { snackBarData ->
                            NoteeSnackbar(snackBarData)
                        })
                },

                ) { contentPadding ->

                AppNavigation(
                    modifier = Modifier.padding(contentPadding)
                        .safeDrawingPadding(), //status/nav bar/software keyboard avoidance
                    navigator = navigator
                )

                noteeDialogBoxState.value?.let {
                    NoteeDialogBox(
                        topCenterImageVector = it.topCenterImageVector,
                        dialogTitleResourceId = it.dialogTitleResourceId,
                        dialogTextResourceId = it.dialogTextResourceId,
                        dialogTextArgument = it.dialogTextArgument,
                        dismissTextResourceId = it.dismissTextResourceId,
                        onDismissRequest = {
                            coroutineScope.launch {
                                it.onDismissRequest()
                            }
                            noteeDialogBoxState.value = null

                        },
                        confirmTextResourceId = it.confirmTextResourceId,
                        onConfirmation = {
                            coroutineScope.launch {
                                it.onConfirmation()
                            }
                            noteeDialogBoxState.value = null

                        },
                        additionalButtonTextResourceId = it.additionalButtonTextResourceId,
                        onAdditionalButtonClicked = {
                            coroutineScope.launch {
                                it.onAdditionalButtonClicked()
                            }
                            noteeDialogBoxState.value = null

                        },
                        additionalContent = it.additionalContent
                    )
                }

            }

        }


    }

}

private suspend fun initUserPreferences(
    getUserPreferencesUseCase: GetUserPreferencesUseCase,
    noteeManager: NoteeManager,
    upsertUserPreferencesUseCase: UpsertUserPreferencesUseCase,
    noteRepository: NoteRepository
) {
    val userPreferencesEntity = getUserPreferencesUseCase.invoke().first()

    if (userPreferencesEntity != null) {

        noteeManager.setUserPreferences(userPreferencesEntity)
        // todo handle change (version of the app or platform)

    } else {
        upsertUserPreferencesUseCase.invoke(
            UserPreferencesEntity().copy(
                platform = getPlatform()
            )
        )
    }
}


private fun observeEvent(
    noteeEvent: NoteeEvent, scope: CoroutineScope
) {
    when (noteeEvent) {

        // ---- SNACKBAR ----
        is NoteeEvent.DisplaySnackBar -> {

            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()

                val actionToPerformed = snackbarHostState.showSnackbar(
                    message = noteeEvent.messageNativeText.toTextString(),
                    duration = SnackbarDuration.Short/*actionLabel = if (cogTelEvent.actionLabelNativeText == null) null else cogTelEvent.actionLabelNativeText.toCharSequence(
                                this@RootActivity
                            )
                                .toString(),
                            duration = if (cogTelEvent.isWithInfiniteDuration) SnackbarDuration.Indefinite else SnackbarDuration.Short*/
                )

                /*cogTelEvent.onActionClicked?.let {
                            if (actionToPerformed == SnackbarResult.ActionPerformed) {
                                cogTelEvent.onActionClicked.invoke()
                            } else {
                                cogTelEvent.onActionDismissed.invoke()
                            }
                        }*/

            }
        }

        is NoteeEvent.DisplayNoteeDialogBox -> {
            noteeDialogBoxState.value = noteeEvent.noteeDialogBoxStateItem
        }


    }
}


val LocalAppConfiguration = compositionLocalOf<AppConfiguration> {
    error("No Configuration provided")
}