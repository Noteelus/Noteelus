package com.melanoxy.noteelus.ui.mcp

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import com.melanoxy.noteelus.data.local.domain.entities.userPreferences.UserPreferencesEntity
import com.melanoxy.noteelus.data.mcp.McpToastNotification
import com.melanoxy.noteelus.ui.capture.captureWindowShadow
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.mcp_toast_badge
import noteelus.composeapp.generated.resources.mcp_toast_open
import org.jetbrains.compose.resources.stringResource
import java.awt.GraphicsEnvironment
import java.awt.MouseInfo

@Composable
internal fun McpToastCard(
    toast: McpToastNotification,
    onOpenNote: (Long) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(Notee.colors.menuBg)
            .border(0.5.dp, Notee.colors.menuBorder, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(Notee.colors.accent),
        )
        Text(
            text = stringResource(Res.string.mcp_toast_badge),
            style = NoteeStyle().copy(
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Notee.colors.accent,
            ),
        )
        Text(
            text = toast.summary,
            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        val noteId = toast.noteId
        if (noteId != null && noteId > 0L) {
            Text(
                text = stringResource(Res.string.mcp_toast_open),
                style = NoteeStyle().copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = Notee.colors.accent,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable {
                        onOpenNote(noteId)
                        onDismiss()
                    }
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
    }
}

@Composable
internal fun DesktopMcpToastWindow(
    toast: McpToastNotification?,
    appearance: UserPreferencesEntity,
    onOpenNote: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    if (toast == null) return
    val toastPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 20.dp)
    val toastW = 380.dp
    val toastH = 82.dp
    val pos = remember(toast.id) {
        val bounds = runCatching {
            val pointerLoc = MouseInfo.getPointerInfo()?.location
            val env = GraphicsEnvironment.getLocalGraphicsEnvironment()
            val screen = env.screenDevices.firstOrNull { dev ->
                pointerLoc != null && dev.defaultConfiguration.bounds.contains(pointerLoc)
            } ?: env.defaultScreenDevice
            screen.defaultConfiguration.bounds
        }.getOrNull() ?: java.awt.Rectangle(0, 0, 1440, 900)
        WindowPosition(
            (bounds.x + bounds.width - toastW.value.toInt() - 4).dp,
            (bounds.y + bounds.height - toastH.value.toInt() - 12).dp,
        )
    }
    val state = rememberWindowState(position = pos, size = DpSize(toastW, toastH))
    Window(
        onCloseRequest = onDismiss,
        visible = true,
        title = "Noteelus MCP Activity",
        undecorated = true,
        transparent = true,
        resizable = false,
        alwaysOnTop = true,
        focusable = false,
        state = state,
    ) {
        NoteeTheme(
            themeMode = appearance.themeMode,
            darkBackground = appearance.darkBackground,
            accent = appearance.accentColor,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(toastPadding),
            ) {
                McpToastCard(
                    toast = toast,
                    onOpenNote = onOpenNote,
                    onDismiss = onDismiss,
                    modifier = Modifier
                        .fillMaxSize()
                        .captureWindowShadow(
                            cornerRadius = 12.dp,
                            isDark = Notee.colors.isDark,
                            ambientSigma = 7.dp,
                            ambientOffsetY = 4.dp,
                            contactSigma = 2.5.dp,
                            contactOffsetY = 1.5.dp,
                        ),
                )
            }
        }
    }
}
