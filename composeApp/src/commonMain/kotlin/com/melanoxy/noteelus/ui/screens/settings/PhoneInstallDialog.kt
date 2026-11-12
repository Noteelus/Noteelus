package com.melanoxy.noteelus.ui.screens.settings

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import com.melanoxy.noteelus.data.install.PhoneInstallOffer
import com.melanoxy.noteelus.data.install.PhoneInstaller
import com.melanoxy.noteelus.data.install.QrCode
import com.melanoxy.noteelus.data.install.QrMatrix
import com.melanoxy.noteelus.ui.components.items.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.ui.theme.BigPadding
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.phone_install_android
import noteelus.composeapp.generated.resources.phone_install_expired
import noteelus.composeapp.generated.resources.phone_install_iphone
import noteelus.composeapp.generated.resources.phone_install_no_apk
import noteelus.composeapp.generated.resources.phone_install_no_network
import noteelus.composeapp.generated.resources.phone_install_qr_description
import noteelus.composeapp.generated.resources.phone_install_same_network
import noteelus.composeapp.generated.resources.phone_install_step_allow
import noteelus.composeapp.generated.resources.phone_install_step_open
import noteelus.composeapp.generated.resources.phone_install_step_scan
import noteelus.composeapp.generated.resources.phone_install_title
import noteelus.composeapp.generated.resources.settings_close
import org.jetbrains.compose.resources.stringResource
import kotlin.math.floor
import kotlin.math.round

// The guide of Réglages > Installer sur mon téléphone. The installer's session lives as long as the
// guide is on the screen: the Android app is offered on the local network meanwhile, and the
// server stops with the guide
@Composable
fun PhoneInstallDialog(installer: PhoneInstaller, onDismiss: () -> Unit) {
    val session = remember(installer) { installer.open() }
    DisposableEffect(session) { onDispose { session.close() } }
    val isOpen by session.isOpen.collectAsState()
    val offer = session.offer

    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.phone_install_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = null,
        onDismissRequest = onDismiss,
        confirmTextResourceId = Res.string.settings_close,
        onConfirmation = onDismiss,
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
                        Steps(
                            stringResource(Res.string.phone_install_step_scan),
                            stringResource(Res.string.phone_install_step_allow),
                            stringResource(Res.string.phone_install_step_open),
                        )
                        Note(stringResource(Res.string.phone_install_same_network))
                    }
                    offer is PhoneInstallOffer.Serving -> Note(stringResource(Res.string.phone_install_expired))
                    offer is PhoneInstallOffer.NoNetwork -> Note(stringResource(Res.string.phone_install_no_network))
                    else -> Note(stringResource(Res.string.phone_install_no_apk))
                }
                HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border, modifier = Modifier.padding(vertical = DefaultPadding))
                Note(stringResource(Res.string.phone_install_iphone))
            }
        },
    )
}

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
            .size(188.dp)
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
private fun Steps(vararg steps: String) {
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
private fun Note(text: String) {
    Text(
        text = text,
        textAlign = TextAlign.Center,
        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
    )
}
