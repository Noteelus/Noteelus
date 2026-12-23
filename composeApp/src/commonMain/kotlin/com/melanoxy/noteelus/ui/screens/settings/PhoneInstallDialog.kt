package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.update.install.PhoneInstallOffer
import com.melanoxy.noteelus.data.update.install.PhoneInstallSession
import com.melanoxy.noteelus.data.update.install.PhoneInstaller
import com.melanoxy.noteelus.data.update.install.QrCode
import com.melanoxy.noteelus.data.update.install.QrMatrix
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.theme.BigPadding
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.MediumPadding
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.phone_install_android
import com.melanoxy.noteelus.core.resources.phone_install_expired
import com.melanoxy.noteelus.core.resources.phone_install_iphone
import com.melanoxy.noteelus.core.resources.phone_install_no_apk
import com.melanoxy.noteelus.core.resources.phone_install_no_network
import com.melanoxy.noteelus.core.resources.phone_install_preparing
import com.melanoxy.noteelus.core.resources.phone_install_qr_description
import com.melanoxy.noteelus.core.resources.phone_install_same_network
import com.melanoxy.noteelus.core.resources.phone_install_step_allow
import com.melanoxy.noteelus.core.resources.phone_install_step_drive
import com.melanoxy.noteelus.core.resources.phone_install_step_open
import com.melanoxy.noteelus.core.resources.phone_install_step_scan
import com.melanoxy.noteelus.core.resources.phone_install_title
import com.melanoxy.noteelus.core.resources.settings_close
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.Dispatchers
import com.melanoxy.noteelus.core.common.IoDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlin.math.floor
import kotlin.math.round

// The guide of Réglages > Installer sur mon téléphone. The installer's session lives as long as the
// guide is on the screen: the Android app is offered on the local network meanwhile, and the
// server stops with the guide, or with the lock, which takes Réglages off the screen. While this
// computer is connected to Drive, a last step tells the phone to connect too, where the notes are
@Composable
fun PhoneInstallDialog(installer: PhoneInstaller, driveConnected: Boolean = false, onDismiss: () -> Unit) {
    val opening = remember(installer) { GuideSession() }
    DisposableEffect(opening) { onDispose { opening.forget() } }
    // Off the main thread: the .apk is read whole and a server starts. Not cancelled when the guide
    // leaves meanwhile, so that the session it opened is closed rather than lost while it listens
    LaunchedEffect(opening) {
        withContext(NonCancellable) {
            val session = withContext(IoDispatcher) { installer.open() }
            // Back on the main thread, where the guide leaves
            opening.opened(session)
        }
    }
    val session = opening.session
    val isOpen by (session?.isOpen ?: notOpenYet).collectAsState()
    val offer = session?.offer

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.phone_install_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = null,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.settings_close,
        onConfirmation = onDismiss,
        maxWidth = 440.dp,
        showCloseButton = true,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MediumPadding),
            ) {
                Text(
                    text = stringResource(Res.string.phone_install_android).uppercase(),
                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.6.sp, color = Notee.colors.textMuted),
                )
                when {
                    // A quiet wait while the link is made: the code's place, and a word under it
                    offer == null -> {
                        // With Réglages' hairline: the inset colour alone barely shows on the light card
                        Box(
                            Modifier.size(QrTileSize)
                                .clip(RoundedCornerShape(CornerShapeInSize))
                                .background(Notee.colors.insetBg)
                                .border(0.5.dp, Notee.colors.border, RoundedCornerShape(CornerShapeInSize))
                        )
                        InstallGuideNote(stringResource(Res.string.phone_install_preparing))
                    }
                    offer is PhoneInstallOffer.Serving && isOpen -> {
                        QrTile(QrCode.encode(offer.url))
                        // Selectable, for a phone whose camera does not read the code
                        SelectionContainer {
                            Text(
                                text = offer.url,
                                style = EditorStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                                textAlign = TextAlign.Center,
                            )
                        }
                        InstallGuideSteps(
                            listOfNotNull(
                                stringResource(Res.string.phone_install_step_scan),
                                stringResource(Res.string.phone_install_step_allow),
                                stringResource(Res.string.phone_install_step_open),
                                if (driveConnected) stringResource(Res.string.phone_install_step_drive) else null,
                            ),
                        )
                        InstallGuideNote(stringResource(Res.string.phone_install_same_network))
                    }
                    offer is PhoneInstallOffer.Serving -> InstallGuideNote(stringResource(Res.string.phone_install_expired))
                    offer is PhoneInstallOffer.NoNetwork -> InstallGuideNote(stringResource(Res.string.phone_install_no_network))
                    else -> InstallGuideNote(stringResource(Res.string.phone_install_no_apk))
                }
                HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border, modifier = Modifier.padding(vertical = DefaultPadding))
                InstallGuideNote(stringResource(Res.string.phone_install_iphone))
            }
        },
    )
}

private val notOpenYet: StateFlow<Boolean> = MutableStateFlow(false)

// The session the guide opened, kept by the main thread: one that comes after the guide left is
// closed at once
private class GuideSession {
    var session by mutableStateOf<PhoneInstallSession?>(null)
        private set
    private var isGone = false

    fun opened(opened: PhoneInstallSession) {
        if (isGone) opened.close() else session = opened
    }

    fun forget() {
        isGone = true
        session?.close()
    }
}

private val QrTileSize = 188.dp

// A scanner needs a dark code on a light ground with a margin of four modules, whatever the theme:
// these two colours are the code's own and do not follow it
private val QrLight = Color.White
private val QrDark = Color.Black
private const val QuietModules = 4

@Composable
private fun QrTile(matrix: QrMatrix) {
    val description = stringResource(Res.string.phone_install_qr_description)
    Canvas(
        modifier = Modifier
            .size(QrTileSize)
            .clip(RoundedCornerShape(CornerShapeInSize))
            .background(QrLight)
            .semantics { contentDescription = description },
    ) {
        // Whole pixels per module: a fractional one leaves light seams between dark modules
        val modules = matrix.size + 2 * QuietModules
        val module = floor(size.minDimension / modules).coerceAtLeast(1f)
        val origin = round((size.minDimension - module * matrix.size) / 2)
        for (y in 0 until matrix.size) for (x in 0 until matrix.size) {
            if (matrix[x, y]) {
                drawRect(QrDark, Offset(origin + x * module, origin + y * module), Size(module, module))
            }
        }
    }
}

@Composable
internal fun InstallGuideSteps(steps: List<String>) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MediumPadding)) {
        steps.forEachIndexed { index, step ->
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    text = "${index + 1}",
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Notee.colors.accent),
                    modifier = Modifier.width(BigPadding + DefaultPadding),
                )
                Text(text = step, style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text))
            }
        }
    }
}

@Composable
internal fun InstallGuideNote(text: String) {
    Text(
        text = text,
        textAlign = TextAlign.Center,
        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
    )
}
