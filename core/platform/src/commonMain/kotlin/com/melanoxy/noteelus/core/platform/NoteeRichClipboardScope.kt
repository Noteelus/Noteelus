package com.melanoxy.noteelus.core.platform

import androidx.compose.foundation.text.contextmenu.data.TextContextMenuData
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuKeys
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuDropdownProvider
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import com.melanoxy.noteelus.core.notee.NoteeClipboardMemory
import com.melanoxy.noteelus.core.notee.NoteeClipboardPayload
import com.melanoxy.noteelus.core.notee.ensureNoteeHtmlForClipboard
import com.melanoxy.noteelus.core.notee.resolveNoteeClipboardPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

// Coordinates synchronous pre-collapse Copy/Cut priming and unified rich Paste interception across
// keyboard shortcuts, Android/iOS floating toolbars, and desktop right-click context menus.
class NoteeRichClipboardController(
    var prepareCopyPayload: () -> NoteeClipboardPayload? = { null },
    var onPastePayload: (NoteeClipboardPayload) -> Boolean = { false },
    internal var syncPasteResolver: () -> NoteeClipboardPayload? = { null },
) {
    private var primedCopy: NoteeClipboardPayload? = null

    // Captures the active selection payload synchronously BEFORE Compose collapses/cuts it.
    fun primeCopy() {
        primedCopy = prepareCopyPayload()
    }

    fun consumePrimedCopy(expectedPlain: String?): NoteeClipboardPayload? {
        val pending = primedCopy ?: return null
        primedCopy = null
        return if (expectedPlain == null || pending.plain == expectedPlain) pending else null
    }

    fun liveCopyIfMatching(expectedPlain: String?): NoteeClipboardPayload? {
        if (expectedPlain == null) return null
        val live = prepareCopyPayload() ?: return null
        return if (live.plain == expectedPlain) live else null
    }

    fun pasteSync(): Boolean {
        val payload = syncPasteResolver() ?: return false
        return onPastePayload(payload)
    }
}

@Composable
fun rememberNoteeRichClipboardController(
    prepareCopyPayload: () -> NoteeClipboardPayload? = { null },
    onPastePayload: (NoteeClipboardPayload) -> Boolean,
): NoteeRichClipboardController {
    val controller = remember { NoteeRichClipboardController() }
    controller.prepareCopyPayload = prepareCopyPayload
    controller.onPastePayload = onPastePayload
    return controller
}

// Resolves the current clipboard entry into a NoteeClipboardPayload using:
// 1. Embedded lossless Noteelus metadata in HTML
// 2. External HTML converted to Notee syntax
// 3. In-memory LRU fallback (only when no HTML is present)
// 4. Plain text
fun resolvePastePayload(
    entry: ClipEntry?,
    systemClipboard: SystemClipboard?,
    clipboardManager: ClipboardManager?,
): NoteeClipboardPayload? {
    val entryPlain = plainTextOfClipEntry(entry)?.takeIf { it.isNotEmpty() }
    var sysPlainLoaded = false
    var sysPlainCache: String? = null
    fun loadSysPlain(): String? {
        if (!sysPlainLoaded) {
            sysPlainLoaded = true
            sysPlainCache = runCatching { systemClipboard?.text() }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
        return sysPlainCache
    }
    val plain = entryPlain
        ?: runCatching { clipboardManager?.getText()?.text }.getOrNull()?.takeIf { it.isNotEmpty() }
        ?: loadSysPlain()
        ?: return null
    val entryHtml = htmlOfClipEntry(entry)?.takeIf { it.isNotEmpty() }
    val html = entryHtml ?: run {
        val sysPlain = loadSysPlain()
        if (sysPlain == null || sysPlain == plain) {
            runCatching { systemClipboard?.html() }.getOrNull()?.takeIf { it.isNotEmpty() }
                ?: runCatching { readNativeClipboardHtml() }.getOrNull()?.takeIf { it.isNotEmpty() }
        } else {
            null
        }
    }
    return resolveNoteeClipboardPayload(plain, html)
}

// Detects Gboard clipboard suggestion-chip pastes that bypass PasteKey and arrive directly via IME.
// Returns (replaceStart, replaceEnd, payload) relative to baseCommitted, or null for normal typing.
fun detectGboardChipPaste(
    baseCommitted: String,
    renderedText: String,
    changed: TextFieldValue,
    isDesktop: Boolean,
    currentClipboardPlain: String? = null,
): Triple<Int, Int, NoteeClipboardPayload>? {
    if (isDesktop || changed.composition != null || changed.text == baseCommitted || changed.text == renderedText) return null
    val baseForDiff = if (renderedText != baseCommitted) renderedText else baseCommitted
    val (editStart, editEnd, typed) = diffEditRange(baseForDiff, changed.text, changed.selection.min)
    if (typed.isEmpty()) return null
    if (currentClipboardPlain != null) {
        if (typed != currentClipboardPlain) return null
    } else if (typed.length < 2) {
        return null
    }
    val payload = NoteeClipboardMemory.findByPlain(typed) ?: return null
    if (!payload.hasFormatting) return null
    return Triple(editStart, editEnd, payload)
}

private fun diffEditRange(old: String, new: String, caret: Int): Triple<Int, Int, String> {
    val after = new.length - caret
    if (caret in 0..new.length && after <= old.length && old.endsWith(new.substring(caret))) {
        val to = old.length - after
        var from = 0
        while (from < to && from < caret && old[from] == new[from]) from++
        return Triple(from, to, new.substring(from, caret))
    }
    var from = 0
    while (from < old.length && from < new.length && old[from] == new[from]) from++
    var end = 0
    while (end < old.length - from && end < new.length - from && old[old.length - 1 - end] == new[new.length - 1 - end]) end++
    return Triple(from, old.length - end, new.substring(from, new.length - end))
}

@Composable
fun ProvideNoteeRichTextClipboard(
    controller: NoteeRichClipboardController,
    systemClipboard: SystemClipboard?,
    content: @Composable () -> Unit,
) {
    val delegateClipboard = LocalClipboard.current
    val delegateClipboardManager = LocalClipboardManager.current
    val delegateToolbar = LocalTextToolbar.current
    val delegateToolbarProvider = LocalTextContextMenuToolbarProvider.current
    val delegateDropdownProvider = LocalTextContextMenuDropdownProvider.current
    val scope = rememberCoroutineScope()

    controller.syncPasteResolver = {
        resolvePastePayload(entry = null, systemClipboard = systemClipboard, clipboardManager = delegateClipboardManager)
    }

    fun writePayload(payload: NoteeClipboardPayload): Boolean {
        NoteeClipboardMemory.record(payload)
        val richHtml = ensureNoteeHtmlForClipboard(payload.plain, payload.html, payload)
            ?: return false
        val wroteNative = if (systemClipboard != null) {
            runCatching { systemClipboard.copyRich(payload.plain, richHtml) }.getOrDefault(false)
        } else {
            runCatching { writeNativeRichClipboard(payload.plain, richHtml) }.getOrDefault(false)
        }
        return wroteNative
    }

    val wrappedClipboard = remember(delegateClipboard, systemClipboard, controller) {
        wrapPlatformClipboard(
            delegate = delegateClipboard,
            onSetClipEntry = { clipEntry ->
                val entryPlain = plainTextOfClipEntry(clipEntry)
                val payload = controller.consumePrimedCopy(entryPlain)
                    ?: controller.liveCopyIfMatching(entryPlain)
                    ?: return@wrapPlatformClipboard false
                if (writePayload(payload)) return@wrapPlatformClipboard true
                val richHtml = ensureNoteeHtmlForClipboard(payload.plain, payload.html, payload) ?: return@wrapPlatformClipboard false
                val richEntry = runCatching { richClipEntryOf(payload.plain, richHtml) }.getOrNull() ?: return@wrapPlatformClipboard false
                delegateClipboard.setClipEntry(richEntry)
                true
            },
            onGetClipEntry = { entry ->
                val payload = resolvePastePayload(entry, systemClipboard, delegateClipboardManager)
                payload != null && controller.onPastePayload(payload)
            },
        )
    }

    val wrappedClipboardManager = remember(delegateClipboardManager, systemClipboard, controller) {
        object : ClipboardManager {
            override fun getText(): AnnotatedString? = delegateClipboardManager.getText()
            override fun hasText(): Boolean = delegateClipboardManager.hasText()
            override fun setText(annotatedString: AnnotatedString) {
                val payload = controller.consumePrimedCopy(annotatedString.text)
                    ?: controller.liveCopyIfMatching(annotatedString.text)
                if (payload != null && writePayload(payload)) return
                delegateClipboardManager.setText(annotatedString)
            }
        }
    }

    val wrappedToolbar = remember(delegateToolbar, delegateClipboard, delegateClipboardManager, systemClipboard, controller, scope) {
        object : TextToolbar {
            override val status: TextToolbarStatus get() = delegateToolbar.status
            override fun hide() = delegateToolbar.hide()

            private fun wrapCopy(original: (() -> Unit)?): (() -> Unit)? = original?.let {
                {
                    controller.primeCopy()
                    it()
                }
            }

            private fun wrapPaste(original: (() -> Unit)?): (() -> Unit)? = original?.let {
                {
                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                        val entry = runCatching { delegateClipboard.getClipEntry() }.getOrNull()
                        val payload = resolvePastePayload(entry, systemClipboard, delegateClipboardManager)
                        if (payload == null || !controller.onPastePayload(payload)) {
                            it()
                        }
                    }
                }
            }

            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?,
            ) = delegateToolbar.showMenu(
                rect = rect,
                onCopyRequested = wrapCopy(onCopyRequested),
                onPasteRequested = wrapPaste(onPasteRequested),
                onCutRequested = wrapCopy(onCutRequested),
                onSelectAllRequested = onSelectAllRequested,
            )

            override fun showMenu(
                rect: Rect,
                onCopyRequested: (() -> Unit)?,
                onPasteRequested: (() -> Unit)?,
                onCutRequested: (() -> Unit)?,
                onSelectAllRequested: (() -> Unit)?,
                onAutofillRequested: (() -> Unit)?,
            ) = delegateToolbar.showMenu(
                rect = rect,
                onCopyRequested = wrapCopy(onCopyRequested),
                onPasteRequested = wrapPaste(onPasteRequested),
                onCutRequested = wrapCopy(onCutRequested),
                onSelectAllRequested = onSelectAllRequested,
                onAutofillRequested = onAutofillRequested,
            )
        }
    }

    val wrappedToolbarProvider = remember(delegateToolbarProvider, delegateClipboard, delegateClipboardManager, systemClipboard, controller, scope) {
        delegateToolbarProvider?.let {
            RichTextContextMenuProvider(it, controller, delegateClipboard, delegateClipboardManager, systemClipboard, scope)
        }
    }
    val wrappedDropdownProvider = remember(delegateDropdownProvider, delegateClipboard, delegateClipboardManager, systemClipboard, controller, scope) {
        delegateDropdownProvider?.let {
            RichTextContextMenuProvider(it, controller, delegateClipboard, delegateClipboardManager, systemClipboard, scope)
        }
    }

    CompositionLocalProvider(
        LocalClipboard provides wrappedClipboard,
        LocalClipboardManager provides wrappedClipboardManager,
        LocalTextToolbar provides wrappedToolbar,
        LocalTextContextMenuToolbarProvider provides wrappedToolbarProvider,
        LocalTextContextMenuDropdownProvider provides wrappedDropdownProvider,
        content = content,
    )
}

private class RichTextContextMenuProvider(
    private val delegate: TextContextMenuProvider,
    private val controller: NoteeRichClipboardController,
    private val delegateClipboard: Clipboard,
    private val delegateClipboardManager: ClipboardManager,
    private val systemClipboard: SystemClipboard?,
    private val scope: CoroutineScope,
) : TextContextMenuProvider {
    override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
        val wrappedDataProvider = object : TextContextMenuDataProvider {
            override fun position(destinationCoordinates: LayoutCoordinates) =
                dataProvider.position(destinationCoordinates)

            override fun contentBounds(destinationCoordinates: LayoutCoordinates) =
                dataProvider.contentBounds(destinationCoordinates)

            override fun data(): TextContextMenuData {
                val originalData = dataProvider.data()
                val wrappedComponents = originalData.components.map { component ->
                    when (component.key) {
                        TextContextMenuKeys.CopyKey, TextContextMenuKeys.CutKey ->
                            wrapTextContextMenuComponent(component) { original ->
                                {
                                    controller.primeCopy()
                                    original()
                                }
                            }
                        TextContextMenuKeys.PasteKey ->
                            wrapTextContextMenuComponent(component) { original ->
                                {
                                    val session = this
                                    scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                        val entry = runCatching { delegateClipboard.getClipEntry() }.getOrNull()
                                        val payload = resolvePastePayload(entry, systemClipboard, delegateClipboardManager)
                                        if (payload != null && controller.onPastePayload(payload)) {
                                            session.close()
                                        } else {
                                            original(session)
                                        }
                                    }
                                }
                            }
                        else -> component
                    }
                }
                return TextContextMenuData(wrappedComponents)
            }
        }
        delegate.showTextContextMenu(wrappedDataProvider)
    }
}
