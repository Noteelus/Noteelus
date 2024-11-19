package com.melanoxy.noteelus.data.services

import androidx.compose.material3.SnackbarHostState
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.receiveAsFlow

interface NoteeManager {

    val eventFlow: Flow<NoteeEvent>
    fun setSnackbarHostState(snackBarHostState: SnackbarHostState)
    fun setIsPlatformInDarkMode(isOnDarkMode: Boolean)
    fun isPlatformInDarkMode(): Boolean

    fun triggerCogTelSnackBar(
        messageNativeText: String,
        /*actionLabelNativeText: NativeText? = null,
        onActionClicked: (() -> Unit)? = null,
        onActionDismissed: () -> Unit = {},
        isWithInfiniteDuration: Boolean = false*/
    )
}

class NoteeManagerImpl : NoteeManager {

    // ---- PRIVATE MEMBERS ----

    private var isPlatformInDarkMode = false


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

    override fun triggerCogTelSnackBar(messageNativeText: String) {
        eventChannel.trySend(NoteeEvent.DisplaySnackBar(messageNativeText))

    }


}