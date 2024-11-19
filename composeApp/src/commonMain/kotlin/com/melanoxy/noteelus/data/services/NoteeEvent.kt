package com.melanoxy.noteelus.data.services

sealed class NoteeEvent {
    //object SendLogsForReport : CogTelEvent()
    data class DisplaySnackBar(
        val messageNativeText: String,
        val actionLabelNativeText: String? = null,
        val onActionClicked: (() -> Unit)? = null,
        val onActionDismissed: () -> Unit = {},
        val isWithInfiniteDuration: Boolean = false,
    ) : NoteeEvent()
    /*data class CogTelDialogBox(val cogTelDialogBoxStateItem: CogTelDialogBoxStateItem) : CogTelEvent()
    data class NavigateToAndroidSettings(val destinationSettings: String) : CogTelEvent()
    //data class LaunchExternalApp(val intent : Intent) : CogTelEvent()
    object OpenDownloadFolder : CogTelEvent()
    // data class RequestExternalAppVersion(val packageName: String, val callback: (Int?) -> Unit) : CogTelEvent()
    data class LaunchExternalAppWithVersion(val packageName: String, val intent: Intent) : CogTelEvent()*/
}