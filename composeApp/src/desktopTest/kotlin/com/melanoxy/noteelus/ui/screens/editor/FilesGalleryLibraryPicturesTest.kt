package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.App
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.services.GalleryFile
import com.melanoxy.noteelus.data.services.GalleryNote
import com.melanoxy.noteelus.data.services.GallerySide
import com.melanoxy.noteelus.ui.components.actionStateItems
import com.melanoxy.noteelus.ui.components.items.NoteeIconButton
import com.melanoxy.noteelus.ui.components.items.actionBar.ActionPanel
import com.melanoxy.noteelus.ui.components.items.actionBar.FilesEntryIcon
import com.melanoxy.noteelus.ui.components.items.actionBar.MobileDrawerHeaderButtonSize
import com.melanoxy.noteelus.ui.components.items.actionBar.MobileDrawerHeaderIconSize
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.GalleryLibrary
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.GalleryTag
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesGalleryDialog
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesGalleryState
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.NoteeIconPack
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FileDescription
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Folder
import com.melanoxy.noteelus.ui.icons.actionbariconpack.FolderOpen
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Settings
import com.melanoxy.noteelus.ui.icons.noteeiconpack.X
import com.melanoxy.noteelus.ui.theme.DefaultPadding
import com.melanoxy.noteelus.ui.theme.MediumPadding
import com.melanoxy.noteelus.ui.theme.MediumTextSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

// « Fichiers » drawn by the app (docs/design/files-gallery.md, « The library »), in both themes, at
// a desktop window's width and a phone's, at a Retina density, in French: the entry in its place
// (the foot of the real App's left bar on a computer; the drawer's header, from the drawer's own pieces, at a phone's width), the
// library at rest, its row of tags with two chosen, a file chosen with its notes, with and without
// a note open, the empty library, and tags no file has together. Written to
// docs/design/files-gallery/library; asserts only that the pictures are drawn.
// LIBRARY_PICTURES=entry redraws only the pictures whose name holds it
class FilesGalleryLibraryPicturesTest {

    private val out = File("../docs/design/files-gallery/library").apply { mkdirs() }
    private val drawn = FilesGalleryPicturesTest()
    private val locale = Locale.getDefault()
    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)
    private val desktop = 1040 to 720
    private val phone = 360 to 780
    private val density = 2f

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() {
        Locale.setDefault(locale)
        drawn.asItWas()
    }

    private fun wanted(name: String) = System.getenv("LIBRARY_PICTURES")?.let { only -> only.split(',').any { it in name } } ?: true

    private fun TestScene.settled() = repeat(16) { clockMillis += 150; renderFrame(); Thread.sleep(90) }

    private fun TestScene.save(name: String) {
        settled()
        val image = ImageIO.read(ByteArrayInputStream(pngAtTheClock()))
        val rgb = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        rgb.createGraphics().apply { drawImage(image, 0, 0, null); dispose() }
        ImageIO.write(rgb, "png", File(out, "$name.png"))
    }

    @Composable
    private fun Themed(mode: ThemeMode, size: Pair<Int, Int>, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppConfiguration provides AppConfiguration(size.first.dp, size.second.dp)) {
            NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) { content() }
            }
        }
    }

    // ---- THE FILES, WITH THEIR NOTES ----

    private val titles = listOf("Lisbonne, le programme", "Budget du voyage", "Tarte aux pommes", "Atlas, réunion du 3", "Idées en vrac", "Notes de frais")

    // The gallery's realistic mix, each file with the notes that name it, and two files of an open
    // encrypted container among them
    private fun files(): List<GalleryFile> {
        val plain = drawn.mix()
        val sealed = drawn.sealedMix().let { listOf(it[0], it[3]) }.map { it.copy(containerUuid = "coffre", addedAtMillis = plain[5].addedAtMillis - 1) }
        return (plain.take(6) + sealed + plain.drop(6)).mapIndexed { index, file ->
            file.copy(notes = List(file.noteCount) { GalleryNote((index * 7 + it * 3) % titles.size + 1L, titles[(index * 7 + it * 3) % titles.size]) }.distinct())
        }
    }

    private fun shoot(
        name: String,
        mode: ThemeMode,
        size: Pair<Int, Int>,
        files: List<GalleryFile>,
        isPhone: Boolean = false,
        hasAnOpenNote: Boolean = true,
        prepare: NoteFilesGalleryState.() -> Unit = {},
        act: TestScene.() -> Unit = {},
    ) {
        if (!wanted(name)) return
        val state = NoteFilesGalleryState(
            load = { GallerySide.Library(files) },
            legend = MutableStateFlow(""),
            poster = { path, _ -> drawn.poster(if (files.indexOfFirst { it.path == path } < 8) 0 else 1) },
        )
        val library = GalleryLibrary(onGoToNote = {}, openNote = if (hasAnOpenNote) GalleryLibrary.OpenNote(null) else null)
        TestScene((size.first * density).toInt(), (size.second * density).toInt(), density) {
            Themed(mode, size) {
                NoteFilesGalleryDialog(
                    state = remember { state },
                    onBack = {}, onClose = {}, onAdd = {}, onNewFiles = {},
                    hasAPointer = !isPhone,
                    takesKeysAtOnce = !isPhone,
                    library = library,
                )
            }
        }.use { scene ->
            scene.settled()
            state.prepare()
            scene.settled()
            scene.act()
            scene.save(name)
            assertTrue(scene.allBoundsOf { it.config.getOrNull(SemanticsProperties.ContentDescription) != null }.isNotEmpty())
        }
    }

    private fun NoteFilesGalleryState.pick(vararg names: String) {
        names.forEach { name -> files.firstOrNull { it.name == name }?.let { toggle(it) } }
    }

    private fun TestScene.hover(matches: (SemanticsNode) -> Boolean) {
        val at = checkNotNull(boundsOf(matches)) { "nothing to hover" }
        hoverAt(at.center.x, at.center.y)
    }

    private fun described(start: String): (SemanticsNode) -> Boolean =
        { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { text -> text.startsWith(start) } == true }

    @Test
    fun theLibraryInBothThemes() {
        val files = files()
        for ((theme, mode) in themes) {
            // At rest, a note open: the pictures alone, the tags, the line that says what a click does
            shoot("library-desktop-$theme", mode, desktop, files)
            shoot("library-phone-$theme", mode, phone, files, isPhone = true)
            // Two tags chosen: both hold. The pointer over a third
            shoot("tags-desktop-$theme", mode, desktop, files, prepare = { tags = setOf(GalleryTag.Pictures, GalleryTag.NoLegend) }, act = { hover(described("PDF, ")) })
            shoot("tags-phone-$theme", mode, phone, files, isPhone = true, prepare = { tags = setOf(GalleryTag.Pictures, GalleryTag.NoLegend) })
            // One file chosen: what it is, its notes, the button; the pointer over a note
            shoot("chosen-desktop-$theme", mode, desktop, files, prepare = { pick("reservation-hotel.pdf") }, act = { hover(described("Aller à la note ")) })
            shoot("chosen-phone-$theme", mode, phone, files, isPhone = true, prepare = { pick("lisbonne.png") })
            // Three chosen and no note open: their notes, no button
            shoot("chosen-no-note-desktop-$theme", mode, desktop, files, hasAnOpenNote = false, prepare = { pick("lisbonne.png", "tarte.png", "etretat-panorama.jpg") })
            // No note names a file yet, a note open and none
            shoot("empty-desktop-$theme", mode, desktop, emptyList())
            shoot("empty-phone-$theme", mode, phone, emptyList(), isPhone = true, hasAnOpenNote = false)
            // Tags no file has together
            shoot("no-match-desktop-$theme", mode, desktop, files, prepare = { tags = setOf(GalleryTag.Sounds, GalleryTag.Sealed) })
        }
        assertTrue(!wanted("library-desktop-light") || File(out, "library-desktop-light.png").length() > 0)
    }

    // ---- THE ENTRY ----

    private val note = listOf(
        "# Lisbonne, le programme",
        "",
        "Trois jours en **novembre**, le tram 28 et la mer.",
        "",
        "- [x] Réserver l'hôtel",
        "- [ ] Acheter les billets du tram",
        "- [ ] Changer la valise",
        "",
        "> Le soir, monter au miradouro pour le coucher du soleil.",
    ).joinToString("\n")

    // The real App, a note open, the left bar closed as it launches: the entry in its card. The
    // pointer over it, for its name
    @Test
    fun theEntryInTheDesktopsLeftBar() = runBlocking {
        val app = EditorTestApp(autosaveDebounceMillis = 60_000)
        try {
            val (_, notes) = app.folder("Voyages", "Lisbonne, le programme" to note, "Budget du voyage" to "# Budget")
            app.noteRepository.noteEditorSession.openNote(notes.first().id)
            app.settle()
            for ((theme, mode) in themes) {
                val name = "entry-desktop-$theme"
                if (!wanted(name)) continue
                app.userPreferencesRepository.setThemeMode(mode)
                app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
                app.settle()
                TestScene((880 * density).toInt(), (600 * density).toInt(), density) { App(AppConfiguration(880.dp, 600.dp)) }.use { screen ->
                    repeat(2) {
                        app.settle()
                        screen.clockMillis += 5_000
                        app.settle()
                    }
                    screen.hover(described("Fichiers"))
                    repeat(12) { screen.clockMillis += 150; screen.renderFrame(); Thread.sleep(60) }
                    screen.save(name)
                }
            }
        } finally {
            app.close()
        }
    }

    // The phone's drawer at 360 dp, from its own pieces: its header as Android's is (the cross, the
    // app's name, « Fichiers », the padlock, the gear), the real panel of the actions with the real list, and the top of the explorer
    @Test
    fun theEntryInThePhonesDrawer() {
        for ((theme, mode) in themes) {
            val name = "entry-phone-$theme"
            if (!wanted(name)) continue
            TestScene((phone.first * density).toInt(), (520 * density).toInt(), density) {
                Themed(mode, phone.first to 520) {
                    Row(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.32f))) {
                        Column(Modifier.width(320.dp).fillMaxHeight().background(Notee.colors.drawerBg)) {
                            val items = remember { actionStateItems { } }
                            Row(
                                Modifier.fillMaxWidth().padding(start = DefaultPadding, end = DefaultPadding, top = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    NoteeIconButton(
                                        icon = NoteeIconPack.X,
                                        onClick = {},
                                        size = MobileDrawerHeaderButtonSize,
                                        iconSize = MobileDrawerHeaderIconSize,
                                        tint = Notee.colors.icon,
                                    )
                                    Box(
                                        Modifier
                                            .width(MobileDrawerHeaderIconSize)
                                            .height(2.dp)
                                            .background(Notee.colors.accent, RoundedCornerShape(1.dp))
                                    )
                                }
                                Text("Noteelus", style = NoteeStyle().copy(fontSize = MediumTextSize), fontWeight = FontWeight.SemiBold)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    FilesEntryIcon(items)
                                    NoteeIconButton(
                                        icon = ActionbarIconPack.Lock,
                                        onClick = {},
                                        size = MobileDrawerHeaderButtonSize,
                                        iconSize = MobileDrawerHeaderIconSize,
                                        tint = Notee.colors.icon.copy(alpha = 0.78f),
                                    )
                                    NoteeIconButton(
                                        icon = ActionbarIconPack.Settings,
                                        onClick = {},
                                        size = MobileDrawerHeaderButtonSize,
                                        iconSize = MobileDrawerHeaderIconSize,
                                        tint = Notee.colors.icon.copy(alpha = 0.78f),
                                    )
                                }
                            }
                            Spacer(Modifier.height(MediumPadding))
                            ActionPanel(actionStateItems = items)
                            Spacer(Modifier.height(MediumPadding))
                            // The top of the explorer, as rows of its kind
                            Column(Modifier.padding(horizontal = DefaultPadding * 2, vertical = DefaultPadding)) {
                                listOf(
                                    Triple(ActionbarIconPack.FolderOpen, "Voyages", 0),
                                    Triple(ActionbarIconPack.FileDescription, "Lisbonne, le programme", 1),
                                    Triple(ActionbarIconPack.FileDescription, "Budget du voyage", 1),
                                    Triple(ActionbarIconPack.Folder, "Cuisine", 0),
                                    Triple(ActionbarIconPack.Folder, "Atlas", 0),
                                ).forEach { (icon, title, depth) ->
                                    Row(Modifier.fillMaxWidth().height(36.dp).padding(start = (depth * 18).dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(icon, null, tint = Notee.colors.icon, modifier = Modifier.size(18.dp))
                                        Text(title, modifier = Modifier.padding(start = 10.dp), style = NoteeStyle().copy(fontSize = 14.sp))
                                    }
                                }
                            }
                        }
                    }
                }
            }.use { scene -> scene.save(name) }
        }
        assertTrue(!wanted("entry-phone-light") || File(out, "entry-phone-light.png").length() > 0)
    }
}
