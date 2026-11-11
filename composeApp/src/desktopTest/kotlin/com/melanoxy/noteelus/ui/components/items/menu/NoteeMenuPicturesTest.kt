@file:OptIn(ExperimentalComposeUiApi::class)

package com.melanoxy.noteelus.ui.components.items.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.KeyShortcut
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.notee.NoteeCalloutType
import com.melanoxy.noteelus.ui.components.fileTree.containerSwatches
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeCallout.nameResource
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.tableHeaderMenuEntries
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeTable.tableRowEntries
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBar
import com.melanoxy.noteelus.ui.components.items.searchBar.NoteeSearchBarUiState
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchOption
import com.melanoxy.noteelus.ui.components.items.searchBar.SearchOptionType
import com.melanoxy.noteelus.ui.components.items.toolbar.DropDownItem
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarDropDownMenu
import com.melanoxy.noteelus.ui.components.items.toolbar.ToolbarItem
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.ToolbarIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.ClipboardPaste
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Cut
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Files
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderPlus
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Palette
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Pencil
import com.melanoxy.noteelus.ui.icons.noteeiconpack.ManageSearch
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Trash
import com.melanoxy.noteelus.ui.icons.noteeiconpack.FilePlus2
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Blockquote
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Bold
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Checkbox
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Italic
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Strikethrough
import com.melanoxy.noteelus.ui.icons.toolbariconpack.TextSize
import com.melanoxy.noteelus.ui.icons.toolbariconpack.Underline
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.EditorStyle
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.composition_table_colour
import noteelus.composeapp.generated.resources.composition_table_column_align
import noteelus.composeapp.generated.resources.explorer_menu_color
import noteelus.composeapp.generated.resources.explorer_menu_new_note
import noteelus.composeapp.generated.resources.explorer_tool_copy
import noteelus.composeapp.generated.resources.explorer_tool_cut
import noteelus.composeapp.generated.resources.explorer_tool_delete
import noteelus.composeapp.generated.resources.explorer_tool_new_folder
import noteelus.composeapp.generated.resources.explorer_tool_paste
import noteelus.composeapp.generated.resources.explorer_tool_rename
import noteelus.composeapp.generated.resources.searchbar_option_contains
import noteelus.composeapp.generated.resources.searchbar_option_cycle_search
import noteelus.composeapp.generated.resources.searchbar_option_full_word
import noteelus.composeapp.generated.resources.searchbar_option_ignore_case
import noteelus.composeapp.generated.resources.searchbar_option_start_with
import noteelus.composeapp.generated.resources.toolbar_blockquote
import noteelus.composeapp.generated.resources.toolbar_bold
import noteelus.composeapp.generated.resources.toolbar_checkbox
import noteelus.composeapp.generated.resources.toolbar_heading_1
import noteelus.composeapp.generated.resources.toolbar_heading_2
import noteelus.composeapp.generated.resources.toolbar_heading_3
import noteelus.composeapp.generated.resources.toolbar_italic
import noteelus.composeapp.generated.resources.toolbar_strikethrough
import noteelus.composeapp.generated.resources.toolbar_text_size
import noteelus.composeapp.generated.resources.toolbar_underline
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test

// Every kind of menu of the app drawn off screen, in both themes, at a Retina density, for the
// menus' design (docs/design/menus.md): written to build/menu-pictures, to look at. Asserts nothing
class NoteeMenuPicturesTest {

    private val folder = File("build/menu-pictures").apply { mkdirs() }

    // Two pixels to a dp, as on the owner's Mac
    private val scale = 2f

    // A clipboard of this test alone that holds a text, so that Coller is offered every time
    private class TestClipboard : Clipboard {
        private val awtClipboard = java.awt.datatransfer.Clipboard("NoteeMenuPicturesTest").apply {
            setContents(StringSelection("un texte"), null)
        }
        override val nativeClipboard get() = awtClipboard
        override suspend fun getClipEntry(): ClipEntry? = awtClipboard.getContents(null)?.let { ClipEntry(it) }
        override suspend fun setClipEntry(clipEntry: ClipEntry?) {
            (clipEntry?.nativeClipEntry as? Transferable)?.let { awtClipboard.setContents(it, null) }
        }
        @Suppress("unused")
        val text get() = awtClipboard.getContents(null)?.getTransferData(DataFlavor.stringFlavor) as? String
    }

    private fun at(x: Int, y: Int) = Offset(x * scale, y * scale)

    private fun isText(label: String) = { node: SemanticsNode ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true
    }

    private fun waitFor(condition: () -> Boolean) {
        repeat(100) {
            if (condition()) return
            Thread.sleep(30)
        }
    }

    // What the menus open over: a note in the rendered pane, so that the menu's edge shows against
    // the card it sits on, as in the app
    @Composable
    private fun Backdrop(content: @Composable BoxScope.() -> Unit) {
        Box(Modifier.fillMaxSize().background(Notee.colors.cardBg)) {
            Column(Modifier.fillMaxWidth().padding(28.dp)) {
                Text("Courses et idées", style = NoteeStyle().copy(fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text))
                repeat(14) { line ->
                    Text(
                        "Une ligne de la note, pour voir le menu sur le texte qu'il recouvre, numéro ${line + 1}.",
                        style = NoteeStyle().copy(fontSize = 14.sp, fontWeight = FontWeight.Normal, color = Notee.colors.textFaded),
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
            content()
        }
    }

    // A menu that stays open: Esc and a click outside are what a picture never does
    @Composable
    private fun OpenMenu(entries: List<NoteeMenuEntry>, at: Offset?) {
        var isOpen by remember { mutableStateOf(true) }
        NoteeMenu(expanded = isOpen, onDismissRequest = { isOpen = false }, entries = entries, at = at)
    }

    private class Shot(val scene: TestScene, val scale: Float)

    // Draws one picture: the content opens its menu, act does what the picture shows (a hover, a
    // sub-menu), then the frame is written, cut to the menus with a margin unless whole
    private fun shoot(
        name: String,
        widthDp: Int = 800,
        heightDp: Int = 600,
        whole: Boolean = false,
        isTouch: Boolean = false,
        act: Shot.() -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        for ((theme, mode) in listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)) {
            val scene = TestScene((widthDp * scale).toInt(), (heightDp * scale).toInt(), scale) {
                CompositionLocalProvider(LocalClipboard provides remember { TestClipboard() }) {
                    ProvideNoteeContextMenus {
                        NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                            // A phone's menu has a finger's measures
                            CompositionLocalProvider(LocalNoteeMenuSizes provides if (isTouch) TouchMenuSizes else PointerMenuSizes) {
                                Backdrop { content() }
                            }
                        }
                    }
                }
            }
            try {
                scene.renderFrame()
                Thread.sleep(200)
                scene.clockMillis += 5_000
                scene.renderFrame()
                Shot(scene, scale).act()
                Thread.sleep(200)
                scene.clockMillis += 5_000
                scene.renderFrame()
                Thread.sleep(100)
                scene.renderFrame()
                write(scene, "$name-$theme", whole)
            } finally {
                scene.close()
            }
        }
    }

    private fun write(scene: TestScene, name: String, whole: Boolean) {
        val image = ImageIO.read(ByteArrayInputStream(scene.png()))
        // The popups' nodes smaller than the window: the containers, their entries and dots
        val nodes = scene.popupNodeBounds.filter { it.width > 0f && it.width < image.width * 0.9f && it.height < image.height * 0.9f }
        val out = if (whole || nodes.isEmpty()) image else {
            val union = nodes.reduce { a, b -> Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom)) }
            val margin = 28 * scale
            val left = max(0, (union.left - margin).toInt())
            val top = max(0, (union.top - margin).toInt())
            val right = min(image.width, (union.right + margin).toInt())
            val bottom = min(image.height, (union.bottom + margin).toInt())
            image.getSubimage(left, top, right - left, bottom - top)
        }
        // Without alpha, and a whole window at one pixel to a dp, so that the pictures stay small
        val (width, height) = if (whole) (out.width / scale).toInt() to (out.height / scale).toInt() else out.width to out.height
        val rgb = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        rgb.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(out, 0, 0, width, height, null)
            dispose()
        }
        ImageIO.write(rgb, "png", File(folder, "$name.png"))
    }

    private fun Shot.hoverOn(label: String) {
        waitFor { scene.boundsOf(isText(label)) != null }
        val bounds = scene.boundsOf(isText(label)) ?: return
        scene.hoverAt(bounds.center.x, bounds.center.y)
        scene.renderFrame()
    }

    private fun Shot.clickOn(label: String) {
        waitFor { scene.boundsOf(isText(label)) != null }
        if (scene.boundsOf(isText(label)) == null) return
        scene.clickOn(isText(label))
        scene.renderFrame()
        Thread.sleep(150)
        scene.clockMillis += 5_000
        scene.renderFrame()
    }

    // A plain menu: words only, the type in use disabled, as a callout's « Type »
    @Test
    fun plain() = shoot("01-plain") {
        val entries = NoteeCalloutType.entries.map { type ->
            NoteeMenuEntry.Action(stringResource(type.nameResource()), isEnabled = type != NoteeCalloutType.entries[1]) {}
        }
        OpenMenu(entries, at(120, 90))
    }

    // Icons, dividers, a disabled entry, the destructive one last, and the pointer on an entry: a
    // note's menu in the explorer
    @Test
    fun withIcons() = shoot("02-icons-hover", act = { hoverOn(runBlockingString(Res.string.explorer_tool_copy)) }) {
        OpenMenu(noteEntries(hasSomethingToPaste = false), at(120, 90))
    }

    // A container's menu: the colour dots on the line of their label
    @Test
    fun container() = shoot("03-container-swatches") {
        val entries = listOf(
            NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_rename), ActionbarIconPack.Pencil) {},
            NoteeMenuEntry.Swatches(
                label = stringResource(Res.string.explorer_menu_color),
                icon = ActionbarIconPack.Palette,
                swatches = containerSwatches(),
                selectedIndex = 1,
                onSelect = {},
            ),
            NoteeMenuEntry.Divider,
            NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_new_folder), ActionbarIconPack.FolderPlus) {},
            NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_new_note), NoteeIconPack.FilePlus2) {},
        ) + NoteeMenuEntry.Divider + noteEntries(hasSomethingToPaste = true).drop(2)
        OpenMenu(entries, at(120, 90))
    }

    // A table row's menu with its « Couleur » open: a sub-menu of dots and a disabled entry
    @Test
    fun subMenuWithSwatches() = shoot("04-submenu-swatches", act = { clickOn(runBlockingString(Res.string.composition_table_colour)) }) {
        OpenMenu(tableRowEntries(1, 3, listOf(null, null), {}), at(120, 70))
    }

    // A column's menu with « Aligner » open: a sub-menu with icons
    @Test
    fun subMenuWithIcons() = shoot("05-submenu-icons", act = { clickOn(runBlockingString(Res.string.composition_table_column_align)) }) {
        OpenMenu(tableHeaderMenuEntries(1, 3, listOf(null, null), {}), at(120, 70))
    }

    // The editor's text menu, on a word it selected, with the keys of each entry
    @Test
    fun textMenu() = shoot("06-text-menu", act = {
        waitFor { scene.textFields.isNotEmpty() }
        val field = scene.textFields.first().second
        scene.doubleClickAt(field.x - 100 * scale, field.y)
        scene.renderFrame()
        scene.rightClickAt(field.x - 100 * scale, field.y)
        scene.renderFrame()
    }) {
        var value by remember { mutableStateOf(TextFieldValue("Une phrase de la note à copier")) }
        BasicTextField(
            value = value,
            onValueChange = { value = it },
            textStyle = EditorStyle().copy(color = Notee.colors.text),
            modifier = Modifier.offset(120.dp, 90.dp).width(360.dp).background(Notee.colors.cardBg),
        )
    }

    // The toolbar's « ⋮ » menu, its entries with the keys that do the same and Taille du texte's arrow
    @Test
    fun toolbar() = shoot("07-toolbar") {
        Box(Modifier.offset(120.dp, 70.dp).size(28.dp)) {
            ToolbarDropDownMenu(
                isExpanded = true,
                onExpandChange = {},
                toolbarItems = listOf(
                    ToolbarItem(icon = ToolbarIconPack.Bold, labelResourceId = Res.string.toolbar_bold, action = {}, shortcut = KeyShortcut.BOLD),
                    ToolbarItem(icon = ToolbarIconPack.Italic, labelResourceId = Res.string.toolbar_italic, action = {}, shortcut = KeyShortcut.ITALIC),
                    ToolbarItem(icon = ToolbarIconPack.Underline, labelResourceId = Res.string.toolbar_underline, action = {}, shortcut = KeyShortcut.UNDERLINE),
                    ToolbarItem(icon = ToolbarIconPack.Strikethrough, labelResourceId = Res.string.toolbar_strikethrough, action = {}),
                    ToolbarItem(
                        icon = ToolbarIconPack.TextSize, labelResourceId = Res.string.toolbar_text_size,
                        dropdownItems = listOf(Res.string.toolbar_heading_1, Res.string.toolbar_heading_2, Res.string.toolbar_heading_3)
                            .map { DropDownItem(labelResourceId = it, action = {}) },
                    ),
                    ToolbarItem(icon = ToolbarIconPack.Blockquote, labelResourceId = Res.string.toolbar_blockquote, action = {}),
                    ToolbarItem(icon = ToolbarIconPack.Checkbox, labelResourceId = Res.string.toolbar_checkbox, action = {}, isEnabled = false),
                ),
            )
        }
    }

    // The search bar's options
    @Test
    fun searchOptions() = shoot("08-search-options", act = {
        waitFor { scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Search") == true } != null }
        scene.boundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription)?.contains("Search") == true }?.let {
            scene.clickAt(it.center.x, it.center.y)
        }
        scene.renderFrame()
    }) {
        val options = remember {
            MutableStateFlow(
                listOf(
                    SearchOptionType.IGNORE_CASE to Res.string.searchbar_option_ignore_case,
                    SearchOptionType.CYCLE_SEARCH to Res.string.searchbar_option_cycle_search,
                    SearchOptionType.CONTAINS to Res.string.searchbar_option_contains,
                    SearchOptionType.START_WITH to Res.string.searchbar_option_start_with,
                    SearchOptionType.FULL_WORD to Res.string.searchbar_option_full_word,
                ).mapIndexed { index, (type, words) -> SearchOption(type, words, isChecked = index < 3, onCheckedChange = {}) }
            )
        }
        Box(Modifier.offset(120.dp, 60.dp).width(320.dp)) {
            NoteeSearchBar(
                noteeSearchBarUiState = remember {
                    NoteeSearchBarUiState(
                        leadingIcon = NoteeIconPack.ManageSearch,
                        leadingIconSearchOptionListStateFlow = options,
                        searchFieldValueStateFlow = MutableStateFlow("menu"),
                        onSearchBarTextFieldValueChange = {},
                    )
                },
            )
        }
    }

    // A long menu opened near the bottom right corner of the window: the whole window
    @Test
    fun longMenuNearTheEdge() = shoot("09-long-near-edge", whole = true) {
        OpenMenu(tableRowEntries(1, 3, listOf(null, null), {}) + NoteeMenuEntry.Divider + tableHeaderMenuEntries(1, 3, listOf(null, null), {}), at(700, 470))
    }

    // A container's menu under its row, at a phone's width: the whole screen
    @Test
    fun phone() = shoot("10-phone", widthDp = 400, heightDp = 760, whole = true, isTouch = true) {
        Box(Modifier.offset(16.dp, 220.dp).width(368.dp).size(368.dp, 40.dp)) {
            OpenMenu(
                listOf(
                    NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_rename), ActionbarIconPack.Pencil) {},
                    NoteeMenuEntry.Swatches(
                        label = stringResource(Res.string.explorer_menu_color),
                        icon = ActionbarIconPack.Palette,
                        swatches = containerSwatches(),
                        selectedIndex = 0,
                        onSelect = {},
                    ),
                    NoteeMenuEntry.Divider,
                    NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_new_folder), ActionbarIconPack.FolderPlus) {},
                    NoteeMenuEntry.Action(stringResource(Res.string.explorer_menu_new_note), NoteeIconPack.FilePlus2) {},
                ) + NoteeMenuEntry.Divider + noteEntries(hasSomethingToPaste = true).drop(2),
                at = null,
            )
        }
    }

    @Composable
    private fun noteEntries(hasSomethingToPaste: Boolean) = listOf(
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_rename), ActionbarIconPack.Pencil) {},
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_copy), ActionbarIconPack.Files) {},
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_cut), ActionbarIconPack.Cut) {},
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_paste), ActionbarIconPack.ClipboardPaste, isEnabled = hasSomethingToPaste) {},
        NoteeMenuEntry.Divider,
        NoteeMenuEntry.Action(stringResource(Res.string.explorer_tool_delete), ActionbarIconPack.Trash, isDestructive = true) {},
    )

    private fun runBlockingString(resource: org.jetbrains.compose.resources.StringResource) =
        kotlinx.coroutines.runBlocking { getString(resource) }
}
