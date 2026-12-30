package com.melanoxy.noteelus.feature.shell.space

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.core.designsystem.components.SmallActionButton
import com.melanoxy.noteelus.core.designsystem.noteeDialogBox.NoteeDialogBox
import com.melanoxy.noteelus.core.designsystem.qr.QrCode
import com.melanoxy.noteelus.core.designsystem.qr.QrTile
import com.melanoxy.noteelus.core.designsystem.qr.QrTileSize
import com.melanoxy.noteelus.core.designsystem.settings.SettingsSwitch
import com.melanoxy.noteelus.core.designsystem.theme.CornerShapeInSize
import com.melanoxy.noteelus.core.designsystem.theme.DefaultPadding
import com.melanoxy.noteelus.core.designsystem.theme.EditorStyle
import com.melanoxy.noteelus.core.designsystem.theme.LocalAppLocale
import com.melanoxy.noteelus.core.designsystem.theme.Notee
import com.melanoxy.noteelus.core.designsystem.theme.NoteeStyle
import com.melanoxy.noteelus.core.designsystem.utils.KeepScreenOn
import com.melanoxy.noteelus.core.designsystem.utils.driveSizeText
import com.melanoxy.noteelus.core.platform.AppDiagnostics
import com.melanoxy.noteelus.core.resources.Res
import com.melanoxy.noteelus.core.resources.composition_menu_download
import com.melanoxy.noteelus.core.resources.desktop_install_copied
import com.melanoxy.noteelus.core.resources.desktop_install_copy
import com.melanoxy.noteelus.core.resources.lan_receive_more_files
import com.melanoxy.noteelus.core.resources.lan_web_share_code_blocked
import com.melanoxy.noteelus.core.resources.lan_web_share_code_hint
import com.melanoxy.noteelus.core.resources.lan_web_share_done
import com.melanoxy.noteelus.core.resources.lan_web_share_expired
import com.melanoxy.noteelus.core.resources.lan_web_share_from_encrypted
import com.melanoxy.noteelus.core.resources.lan_web_share_how
import com.melanoxy.noteelus.core.resources.lan_web_share_keep_open
import com.melanoxy.noteelus.core.resources.lan_web_share_new_code
import com.melanoxy.noteelus.core.resources.lan_web_share_new_link
import com.melanoxy.noteelus.core.resources.lan_web_share_no_network
import com.melanoxy.noteelus.core.resources.lan_web_share_page_code
import com.melanoxy.noteelus.core.resources.lan_web_share_page_code_blocked
import com.melanoxy.noteelus.core.resources.lan_web_share_page_code_enter
import com.melanoxy.noteelus.core.resources.lan_web_share_page_code_wrong
import com.melanoxy.noteelus.core.resources.lan_web_share_page_keep_open
import com.melanoxy.noteelus.core.resources.lan_web_share_protect
import com.melanoxy.noteelus.core.resources.lan_web_share_running
import com.melanoxy.noteelus.core.resources.lan_web_share_title
import com.melanoxy.noteelus.core.resources.lan_web_share_unreadable
import com.melanoxy.noteelus.core.resources.lan_web_share_waiting
import com.melanoxy.noteelus.core.resources.phone_install_preparing
import com.melanoxy.noteelus.core.resources.phone_install_qr_description
import com.melanoxy.noteelus.core.resources.settings_close
import com.melanoxy.noteelus.data.lan.LanSharePageTexts
import com.melanoxy.noteelus.data.lan.LanSharedFile
import com.melanoxy.noteelus.data.lan.LanWebShare
import com.melanoxy.noteelus.data.lan.LanWebShareOffer
import com.melanoxy.noteelus.data.lan.LanWebShareSession
import com.melanoxy.noteelus.data.lan.LanWebShareState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

// What a link gives. title: a note's, over its files; null for files alone. isFromEncrypted: it
// leaves an encrypted container, which the window says
class LanWebShareContent(
    val title: String?,
    val files: List<LanSharedFile>,
    val isFromEncrypted: Boolean,
)

// The window of « Partager par lien / QR code ». load makes the files ready while the window says
// so (a note's PDF takes a moment); null or no file when nothing can be read. The link lives as
// long as the window: closed with it, or by the lock, which takes the window off the screen
@Composable
fun LanWebShareDialog(webShare: LanWebShare, load: suspend () -> LanWebShareContent?, onClose: () -> Unit) {
    var content by remember { mutableStateOf<LanWebShareContent?>(null) }
    var isUnreadable by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val loaded = try {
            load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            AppDiagnostics.recordError(
                tag = "lan",
                event = "web_share_load_failed",
                throwable = failure,
                reportToTelemetry = true,
            )
            null
        }
        if (loaded == null || loaded.files.isEmpty()) isUnreadable = true else content = loaded
    }

    // A new link is a new session, with an address of its own
    var attempt by remember { mutableIntStateOf(0) }
    val opening = remember(attempt) { ShareSession() }
    DisposableEffect(opening) { onDispose { opening.forget() } }
    val shared = content
    val texts = shared?.let { pageTexts(it) }
    LaunchedEffect(opening, shared) {
        if (shared == null || texts == null) return@LaunchedEffect
        // Not cancelled when the window leaves meanwhile: the session it opened is closed then,
        // rather than lost while it listens
        withContext(NonCancellable) { opening.opened(webShare.open(shared.files, texts)) }
    }
    val session = opening.session
    val state by (session?.state ?: notOpenYet).collectAsState()
    val offer = session?.offer

    // A small phone has no room for the code and the footer's button: the cross at the top closes it
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    NoteeDialogBox(
        topCenterImageVector = null,
        dialogTitleResourceId = Res.string.lan_web_share_title,
        dialogTextResourceId = null,
        dialogTextArgument = null,
        dismissTextResourceId = null,
        onDismissRequest = onClose,
        confirmTextResourceId = Res.string.settings_close.takeIf { windowHeight >= RoomForTheFooter },
        onConfirmation = onClose,
        maxWidth = 440.dp,
        showCloseButton = true,
        additionalButtonTextResourceId = null,
        onAdditionalButtonClicked = {},
        additionalContent = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (shared != null) SharedFileNames(shared.files)
                when {
                    isUnreadable -> Quiet(stringResource(Res.string.lan_web_share_unreadable))
                    offer == null -> {
                        Box(
                            Modifier.size(QrTileSize)
                                .clip(RoundedCornerShape(CornerShapeInSize))
                                .background(Notee.colors.insetBg)
                                .border(0.5.dp, Notee.colors.border, RoundedCornerShape(CornerShapeInSize))
                        )
                        Quiet(stringResource(Res.string.phone_install_preparing))
                    }
                    offer is LanWebShareOffer.Serving && state.isOpen -> {
                        KeepScreenOn()
                        OpenLink(offer.url, state)
                        CodeProtection(state, onAsk = { session.askForCode(it) })
                        HorizontalDivider(thickness = 0.5.dp, color = Notee.colors.border, modifier = Modifier.padding(vertical = 2.dp))
                        if (shared?.isFromEncrypted == true) Quiet(stringResource(Res.string.lan_web_share_from_encrypted), Notee.colors.text)
                        Quiet(stringResource(Res.string.lan_web_share_keep_open))
                    }
                    else -> {
                        val isExpired = offer is LanWebShareOffer.Serving
                        Quiet(stringResource(if (isExpired) Res.string.lan_web_share_expired else Res.string.lan_web_share_no_network))
                        SmallActionButton(stringResource(Res.string.lan_web_share_new_link), emphasized = true) { attempt++ }
                    }
                }
            }
        },
    )
}

private val notOpenYet: StateFlow<LanWebShareState> = MutableStateFlow(LanWebShareState(isOpen = false))

// The session the window opened, kept by the main thread: one that comes after the window left is
// closed at once
private class ShareSession {
    var session by mutableStateOf<LanWebShareSession?>(null)
        private set
    private var isGone = false

    fun opened(opened: LanWebShareSession) {
        if (isGone) opened.close() else session = opened
    }

    fun forget() {
        isGone = true
        session?.close()
    }
}

@Composable
private fun pageTexts(content: LanWebShareContent): LanSharePageTexts {
    val sizes = content.files.map { it.sizeBytes }.distinct().associateWith { driveSizeText(it) }
    return LanSharePageTexts(
        languageTag = LocalAppLocale.current.replace('_', '-'),
        title = content.title,
        download = stringResource(Res.string.composition_menu_download),
        keepOpen = stringResource(Res.string.lan_web_share_page_keep_open),
        askCode = stringResource(Res.string.lan_web_share_page_code),
        enterCode = stringResource(Res.string.lan_web_share_page_code_enter),
        wrongCode = stringResource(Res.string.lan_web_share_page_code_wrong),
        blockedCode = stringResource(Res.string.lan_web_share_page_code_blocked),
        sizeOf = { bytes -> sizes[bytes].orEmpty() },
    )
}

private const val NAMES_SHOWN = 3
private val RoomForTheFooter = 720.dp

@Composable
private fun SharedFileNames(files: List<LanSharedFile>) {
    val shape = RoundedCornerShape(CornerShapeInSize)
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(shape)
            .background(Notee.colors.insetBg)
            .border(0.5.dp, Notee.colors.border, shape)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        files.take(NAMES_SHOWN).forEach { file ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = file.displayName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = driveSizeText(file.sizeBytes),
                    maxLines = 1,
                    softWrap = false,
                    style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
                )
            }
        }
        if (files.size > NAMES_SHOWN) Quiet(stringResource(Res.string.lan_receive_more_files, files.size - NAMES_SHOWN))
    }
}

@Composable
private fun OpenLink(url: String, state: LanWebShareState) {
    val clipboardManager = LocalClipboardManager.current
    var copied by remember(url) { mutableStateOf(false) }
    QrTile(remember(url) { QrCode.encode(url) }, description = stringResource(Res.string.phone_install_qr_description))
    SelectionContainer {
        Text(
            text = url,
            style = EditorStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textMuted),
            textAlign = TextAlign.Center,
        )
    }
    SmallActionButton(stringResource(if (copied) Res.string.desktop_install_copied else Res.string.desktop_install_copy), emphasized = true) {
        clipboardManager.setText(AnnotatedString(url))
        copied = true
    }
    Text(
        text = stringResource(Res.string.lan_web_share_how),
        textAlign = TextAlign.Center,
        style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Normal, color = Notee.colors.text),
    )
    val isRunning = state.runningDownloads > 0
    val isDone = !isRunning && state.finishedDownloads > 0
    Row(
        modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DefaultPadding),
    ) {
        Box(Modifier.size(7.dp).background(if (isRunning || isDone) Notee.colors.accent else Notee.colors.textMuted, CircleShape))
        Text(
            text = when {
                isRunning -> stringResource(Res.string.lan_web_share_running)
                isDone -> pluralStringResource(Res.plurals.lan_web_share_done, state.finishedDownloads, state.finishedDownloads)
                else -> stringResource(Res.string.lan_web_share_waiting)
            },
            style = NoteeStyle().copy(
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = if (isRunning || isDone) Notee.colors.text else Notee.colors.textMuted,
            ),
        )
    }
}

// The code the page asks for, on the same line as its switch: read aloud to the other person
@Composable
private fun CodeProtection(state: LanWebShareState, onAsk: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(CornerShapeInSize)
    val code = state.code
    // The first line takes the click, and the whole card shows the pointer over it
    val interactions = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(shape)
            .background(Notee.colors.insetBg)
            .border(0.5.dp, Notee.colors.border, shape)
            .indication(interactions, LocalIndication.current),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .toggleable(value = code != null, interactionSource = interactions, indication = null, role = Role.Switch, onValueChange = onAsk)
                .pointerHoverIcon(PointerIcon.Hand)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(Res.string.lan_web_share_protect),
                style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Notee.colors.text),
                modifier = Modifier.weight(1f),
            )
            if (code != null && !state.isCodeBlocked) {
                // Figure by figure for who listens to the screen, not a number of thousands
                val spoken = code.toList().joinToString(" ")
                Text(
                    text = code,
                    maxLines = 1,
                    softWrap = false,
                    style = EditorStyle().copy(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp, color = Notee.colors.accent),
                    modifier = Modifier.semantics { contentDescription = spoken },
                )
            }
            SettingsSwitch(checked = code != null)
        }
        if (code != null) Column(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(if (state.isCodeBlocked) Res.string.lan_web_share_code_blocked else Res.string.lan_web_share_code_hint),
                style = NoteeStyle().copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal,
                    color = if (state.isCodeBlocked) Notee.colors.error else Notee.colors.textMuted,
                ),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            if (state.isCodeBlocked) SmallActionButton(stringResource(Res.string.lan_web_share_new_code), emphasized = true) { onAsk(true) }
        }
    }
}

@Composable
private fun Quiet(text: String, color: Color = Notee.colors.textMuted) {
    Text(
        text = text,
        textAlign = TextAlign.Center,
        style = NoteeStyle().copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = color),
    )
}
