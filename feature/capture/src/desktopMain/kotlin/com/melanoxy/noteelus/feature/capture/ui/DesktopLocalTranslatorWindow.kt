package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.local_ai_translator_title
import com.melanoxy.noteelus.feature.shell.localai.LocalTranslatorPanel
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun DesktopLocalTranslatorWindow(
    visible: Boolean,
    initialText: String,
    autoTranslateOnOpen: Boolean,
    appearance: UserPreferencesEntity,
    onSaveAsNote: (title: String, body: String) -> Unit,
    onDismiss: () -> Unit,
    onConfigureWindow: () -> Unit = {},
) {
    if (!visible) return

    val windowState = rememberWindowState(
        position = WindowPosition(Alignment.Center),
        size = DpSize(740.dp, 500.dp),
    )

    CaptureThemedWindow(
        title = stringResource(Res.string.local_ai_translator_title),
        state = windowState,
        appearance = appearance,
        onCloseRequest = onDismiss,
        resizable = true,
        onConfigureWindow = onConfigureWindow,
        onEscape = onDismiss,
    ) {
        LocalTranslatorPanel(
            initialSourceText = initialText,
            autoTranslateOnOpen = autoTranslateOnOpen,
            onSaveAsNote = onSaveAsNote,
            onClose = onDismiss,
            modifier = Modifier
                .fillMaxSize()
                .padding(6.dp)
                .captureCardSurface(
                    backgroundColor = Notee.colors.cardBg,
                    borderColor = Notee.colors.borderSoft,
                ),
        )
    }
}
