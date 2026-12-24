package com.melanoxy.noteelus.feature.capture.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.feature.capture.data.VideoRecordingState
import com.melanoxy.noteelus.core.database.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme

@Composable
internal fun DesktopVideoRecorderBar(
    state: VideoRecordingState,
    appearance: UserPreferencesEntity,
    onTogglePause: () -> Unit,
    onToggleMicMute: () -> Unit,
    onToggleCamera: () -> Unit = {},
    onStop: () -> Unit,
    onCancel: () -> Unit,
    onConfigureWindow: () -> Unit = {},
) {
    if (!state.isRecording) return

    val width = 360 + (if (state.hasMic) 70 else 0) + (if (state.hasCamera) 90 else 0)
    val pos = remember(width) {
        val bounds = activeScreenConfiguration()?.bounds ?: java.awt.Rectangle(0, 0, 1440, 900)
        val x = bounds.x + (bounds.width - width) / 2
        val y = bounds.y + 48
        WindowPosition(x.dp, y.dp)
    }
    val winState = rememberWindowState(position = pos, size = DpSize(width.dp, 56.dp))

    Window(
        onCloseRequest = onCancel,
        visible = true,
        title = "Enregistrement Noteelus",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        focusable = false,
        state = winState,
    ) {
        LaunchedEffect(window) {
            onConfigureWindow()
            kotlinx.coroutines.delay(50L)
            onConfigureWindow()
        }
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            val shape = RoundedCornerShape(14.dp)
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .shadow(12.dp, shape)
                    .clip(shape)
                    .background(Notee.colors.cardBg)
                    .border(1.dp, Notee.colors.borderSoft, shape)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(if (state.isPaused) Color(0xFFFFB300) else Color(0xFFEB3B34))
                    )
                    Text(
                        text = (if (state.isGif) "GIF " else "REC ") +
                            "%02d:%02d".format(state.elapsedSeconds / 60, state.elapsedSeconds % 60),
                        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallActionChip(
                        label = if (state.isPaused) "Reprendre" else "Pause",
                        isActive = state.isPaused,
                        onClick = onTogglePause,
                    )
                    if (state.hasMic) {
                        SmallActionChip(
                            label = if (state.isMicMuted) "Micro coupé" else "Micro",
                            isActive = state.isMicMuted,
                            onClick = onToggleMicMute,
                        )
                    }
                    if (state.hasCamera) {
                        SmallActionChip(
                            label = if (state.isCameraHidden) "Caméra coupée" else "Caméra",
                            isActive = state.isCameraHidden,
                            onClick = onToggleCamera,
                        )
                    }
                    SmallActionChip(label = "Annuler", isActive = false, onClick = onCancel)
                    SmallActionChip(label = "Arrêter", isActive = true, onClick = onStop)
                }
            }
        }
    }
}
