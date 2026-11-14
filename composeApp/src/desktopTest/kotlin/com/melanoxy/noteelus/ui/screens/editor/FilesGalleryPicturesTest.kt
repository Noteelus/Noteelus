package com.melanoxy.noteelus.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.LocalAppConfiguration
import com.melanoxy.noteelus.data.local.domain.entities.container.ContainerEntity
import com.melanoxy.noteelus.data.local.domain.model.AppConfiguration
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.services.GalleryFile
import com.melanoxy.noteelus.data.services.GalleryKind
import com.melanoxy.noteelus.data.services.GallerySide
import com.melanoxy.noteelus.data.services.VideoPoster
import com.melanoxy.noteelus.data.services.galleryKindOf
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.GalleryLook
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesGalleryDialog
import com.melanoxy.noteelus.ui.components.items.noteFilesGallery.NoteFilesGalleryState
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.flow.MutableStateFlow
import java.awt.Color
import java.awt.GradientPaint
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue

// The gallery of « Utiliser d'anciens fichiers » drawn by the app for the owner to choose from
// (docs/design/files-gallery.md): its two looks of 14 November, a the mosaic (the pictures at their
// own proportions, the words under the pointer) and b the grid (thumbnails of one size, the words
// under each), in both themes, at a desktop window's width and a phone's, at a Retina density, in
// French. A realistic mix: the demo notes' pictures and gif, a dozen drawn ones of every
// proportion, two videos, a sound, a PDF, an archive, with the legends their notes give them.
// Written to docs/design/files-gallery/redesign; asserts only that the pictures are drawn
class FilesGalleryPicturesTest {

    private val out = File("../docs/design/files-gallery/redesign").apply { mkdirs() }
    private val demo = File("src/commonMain/composeResources/files/demo")
    private val folder = Files.createTempDirectory("files-gallery").toFile()
    private val locale = Locale.getDefault()
    private val themes = listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark)
    private val looks = listOf("a" to GalleryLook.Mosaic, "b" to GalleryLook.Grid)
    private val desktop = 960 to 680
    private val phone = 360 to 780
    private val density = 2f

    @BeforeTest
    fun french() = Locale.setDefault(Locale.FRANCE)

    @AfterTest
    fun asItWas() {
        Locale.setDefault(locale)
        folder.deleteRecursively()
    }

    // ---- THE FILES ----

    private var added = 1_763_000_000_000L

    private fun file(name: String?, stored: String, notes: Int, size: Long, legend: String? = null, sealed: Boolean = false): GalleryFile {
        added -= 3_600_000
        return GalleryFile(
            storedName = stored,
            path = File(folder, stored).path,
            kind = galleryKindOf(stored),
            name = name,
            description = null,
            legends = listOfNotNull(legend),
            size = size,
            noteCount = notes,
            addedAtMillis = added,
            isSealed = sealed,
        )
    }

    private fun picture(name: String?, image: BufferedImage, notes: Int, legend: String? = null, sealed: Boolean = false): GalleryFile {
        val stored = "${java.util.UUID.randomUUID()}.jpg"
        ImageIO.write(image, "jpg", File(folder, stored))
        return file(name, stored, notes, File(folder, stored).length(), legend, sealed)
    }

    // A file of the demo notes, as the demo stores it
    private fun ofTheDemo(name: String, notes: Int, legend: String): GalleryFile {
        val stored = "${java.util.UUID.randomUUID()}.${name.substringAfterLast('.')}"
        File(demo, name).copyTo(File(folder, stored))
        return file(name, stored, notes, File(folder, stored).length(), legend)
    }

    private fun mix(): List<GalleryFile> = listOf(
        ofTheDemo("lisbonne.png", 3, "Lisbonne au coucher du soleil"),
        picture("IMG_4821.jpg", portrait(900, 1400), 1, "La tour Saint-Jacques, un matin"),
        file("timelapse-port.mp4", "${java.util.UUID.randomUUID()}.mp4", 2, 48_200_000, "Le port de Marseille en accéléré"),
        picture("etretat-panorama.jpg", panorama(2400, 760), 2, "Les falaises d'Étretat"),
        ofTheDemo("tarte.png", 2, "La tarte aux pommes de mamie"),
        picture("recu-restaurant.jpg", receipt(900, 1200), 1, "Note de frais du 3 novembre"),
        ofTheDemo("reservation-hotel.pdf", 4, "Réservation de l'hôtel, Lisbonne"),
        ofTheDemo("tram.gif", 1, "Le tram 28 qui passe, Lisbonne"),
        picture("foret-automne.jpg", forest(1200, 900), 2, "foret-automne"),
        file("voix-reunion.m4a", "${java.util.UUID.randomUUID()}.m4a", 1, 2_430_000, "Réunion Atlas, mémo vocal"),
        picture(null, night(1200, 800), 1),
        picture("croquis-salon.jpg", sketch(1000, 1300), 2, "Plan du salon"),
        ofTheDemo("tram.png", 2, "Lisbonne, le tram 28"),
        file("photos-lisbonne.zip", "${java.util.UUID.randomUUID()}.zip", 1, 84_300_000, "Toutes les photos de Lisbonne"),
        file("anniversaire-lea.mp4", "${java.util.UUID.randomUUID()}.mp4", 1, 132_000_000, "Les 30 ans de Léa"),
        picture("marche-noel.jpg", night(1000, 1000, Color(0xD94F3D)), 1, "Marché de Noël de Strasbourg"),
        picture("jardin.jpg", forest(1600, 900, Color(0x9CCB6B)), 1, "Le jardin en mai"),
        picture("carte-montagne.jpg", panorama(1800, 1100, Color(0x8FB4D9)), 1, "Itinéraire du GR 20"),
        picture("lettre-scannee.jpg", receipt(1000, 1400), 1, "Lettre du notaire"),
        picture("plage-du-sud.jpg", landscape(1400, 1400, Color(0xE98A6B)), 1, "La plage du Sud, au soir"),
    )

    private fun sealedMix(): List<GalleryFile> = listOf(
        picture(null, portrait(900, 1300), 2, "Passeport, page 2", sealed = true),
        picture(null, receipt(900, 1200), 1, "Relevé de novembre", sealed = true),
        file(null, "${java.util.UUID.randomUUID()}.mp4", 1, 18_000_000, sealed = true),
        file(null, "${java.util.UUID.randomUUID()}.pdf", 3, 320_000, "Contrat de location", sealed = true),
        picture(null, landscape(1400, 900, Color(0x6B8FE9)), 1, sealed = true),
    )

    // ---- THE DRAWINGS OF THE FILES ----

    private fun canvas(width: Int, height: Int, draw: java.awt.Graphics2D.() -> Unit) = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
        createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
            draw()
            dispose()
        }
    }

    // An evening over the hills
    private fun landscape(width: Int, height: Int, sun: Color = Color(0xF29B38)) = canvas(width, height) {
        paint = GradientPaint(0f, 0f, Color(0x6FA8DC), 0f, height * 0.75f, Color(0xF7C59F))
        fillRect(0, 0, width, height)
        color = sun
        fill(Ellipse2D.Float(width * 0.66f, height * 0.33f, width * 0.13f, width * 0.13f))
        color = Color(0x3D5A4C)
        fill(Path2D.Float().apply {
            moveTo(0.0, height * 0.75); curveTo(width * 0.25, height * 0.55, width * 0.45, height * 0.86, width * 0.69, height * 0.69)
            curveTo(width * 0.83, height * 0.6, width * 0.92, height * 0.65, width.toDouble(), height * 0.62); lineTo(width.toDouble(), height.toDouble()); lineTo(0.0, height.toDouble()); closePath()
        })
        color = Color(0x2C4237)
        fill(Path2D.Float().apply {
            moveTo(0.0, height * 0.89); curveTo(width * 0.33, height * 0.79, width * 0.62, height * 0.94, width.toDouble(), height * 0.83); lineTo(width.toDouble(), height.toDouble()); lineTo(0.0, height.toDouble()); closePath()
        })
    }

    // A tower against a morning sky
    private fun portrait(width: Int, height: Int) = canvas(width, height) {
        paint = GradientPaint(0f, 0f, Color(0x2E4A7D), 0f, height.toFloat(), Color(0xE9B87A))
        fillRect(0, 0, width, height)
        color = Color(0xD9CBB0)
        fillRect((width * 0.38).toInt(), (height * 0.22).toInt(), (width * 0.24).toInt(), height)
        color = Color(0xB8A88C)
        fill(Path2D.Float().apply { moveTo(width * 0.34, height * 0.23); lineTo(width * 0.5, height * 0.08); lineTo(width * 0.66, height * 0.23); closePath() })
        color = Color(0x5B4A3A)
        for (row in 0 until 6) fillRect((width * 0.47).toInt(), (height * (0.3 + row * 0.1)).toInt(), (width * 0.06).toInt(), (height * 0.05).toInt())
    }

    // The sea along a coast, very wide
    private fun panorama(width: Int, height: Int, sky: Color = Color(0x9CC6E8)) = canvas(width, height) {
        paint = GradientPaint(0f, 0f, sky, 0f, height * 0.55f, Color(0xFBE3C2))
        fillRect(0, 0, width, height)
        color = Color(0x3C7FA6)
        fillRect(0, (height * 0.6).toInt(), width, height)
        color = Color(0x6B8F5E)
        fill(Path2D.Float().apply {
            moveTo(0.0, height * 0.6); curveTo(width * 0.2, height * 0.4, width * 0.35, height * 0.55, width * 0.5, height * 0.6)
            lineTo(0.0, height * 0.6); closePath()
        })
    }

    // A white receipt
    private fun receipt(width: Int, height: Int) = canvas(width, height) {
        color = Color(0xF4F1EA)
        fillRect(0, 0, width, height)
        color = Color(0xB9B5AC)
        for (row in 0 until 14) fillRect((width * 0.12).toInt(), (height * (0.12 + row * 0.055)).toInt(), (width * (if (row % 3 == 2) 0.4 else 0.7)).toInt(), (height * 0.012).toInt())
    }

    // Trees in autumn
    private fun forest(width: Int, height: Int, leaves: Color = Color(0xD9822B)) = canvas(width, height) {
        paint = GradientPaint(0f, 0f, Color(0xF3E2C3), 0f, height.toFloat(), Color(0xC9A27A))
        fillRect(0, 0, width, height)
        for (tree in 0 until 7) {
            val x = width * (0.05 + tree * 0.14)
            color = Color(0x5A4030)
            fillRect((x + width * 0.045).toInt(), (height * 0.55).toInt(), (width * 0.02).toInt(), (height * 0.45).toInt())
            color = if (tree % 2 == 0) leaves else leaves.darker()
            fill(Ellipse2D.Double(x, height * (0.2 + (tree % 3) * 0.06), width * 0.11, height * 0.42))
        }
    }

    // A street at night, its lights
    private fun night(width: Int, height: Int, light: Color = Color(0xF7D774)) = canvas(width, height) {
        paint = GradientPaint(0f, 0f, Color(0x141B33), 0f, height.toFloat(), Color(0x3B2F54))
        fillRect(0, 0, width, height)
        color = Color(0x232A44)
        for (house in 0 until 5) fillRect((width * house * 0.2).toInt(), (height * (0.35 + (house % 2) * 0.1)).toInt(), (width * 0.18).toInt(), height)
        color = light
        for (window in 0 until 12) fill(Ellipse2D.Double(width * (0.05 + window * 0.08), height * (0.5 + (window % 3) * 0.12), width * 0.03, width * 0.03))
    }

    // A pencil plan of a room
    private fun sketch(width: Int, height: Int) = canvas(width, height) {
        color = Color(0xFAF8F2)
        fillRect(0, 0, width, height)
        color = Color(0x4A6FA5)
        stroke = java.awt.BasicStroke(width * 0.012f)
        drawRect((width * 0.12).toInt(), (height * 0.15).toInt(), (width * 0.76).toInt(), (height * 0.7).toInt())
        drawLine((width * 0.12).toInt(), (height * 0.5).toInt(), (width * 0.55).toInt(), (height * 0.5).toInt())
        drawOval((width * 0.6).toInt(), (height * 0.55).toInt(), (width * 0.2).toInt(), (width * 0.2).toInt())
    }

    // ---- THE SCENES ----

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

    private fun poster(seed: Int) = VideoPoster(
        (if (seed == 0) landscape(1280, 720, Color(0xE9D16B)) else night(1280, 720, Color(0xF29B38))).toComposeImageBitmap(),
        1280, 720, if (seed == 0) 42_000 else 135_000,
    )

    private fun shoot(
        name: String,
        mode: ThemeMode,
        size: Pair<Int, Int>,
        side: GallerySide,
        look: GalleryLook,
        isPhone: Boolean = false,
        prepare: NoteFilesGalleryState.() -> Unit = {},
        act: TestScene.() -> Unit = {},
    ) {
        // GALLERY_PICTURES=a-grid redraws only the pictures whose name holds it
        System.getenv("GALLERY_PICTURES")?.let { only -> if (only.split(',').none { it in name }) return }
        val state = NoteFilesGalleryState(
            load = { side },
            legend = MutableStateFlow(""),
            poster = { path, _ -> poster(if (side.files.indexOfFirst { it.path == path } < 8) 0 else 1) },
        )
        TestScene((size.first * density).toInt(), (size.second * density).toInt(), density) {
            Themed(mode, size) {
                NoteFilesGalleryDialog(
                    state = remember { state },
                    onBack = {}, onClose = {}, onAdd = {}, onNewFiles = {},
                    look = look,
                    takesKeysAtOnce = !isPhone,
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

    // The pointer comes over the file of that name
    private fun TestScene.hover(name: String) {
        val at = checkNotNull(boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.ToggleableState) != null &&
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith("$name,") } == true
        }) { "no tile for $name" }
        hoverAt(at.center.x, at.top + at.height * 0.4f)
    }

    @Test
    fun theTwoLooksOfTheGallery() {
        val files = mix()
        val sealed = sealedMix()
        val coffre = ContainerEntity(name = "Coffre", color = ContainerColor.Violet, isEncrypted = true)
        for ((theme, mode) in themes) {
            for ((letter, look) in looks) {
                // Three chosen, a description typed, the keys two files further
                shoot("$letter-grid-desktop-$theme", mode, desktop, GallerySide.Plain(files), look, prepare = {
                    pick("lisbonne.png", "reservation-hotel.pdf", "foret-automne.jpg")
                    legend.value = "Vacances 2026"
                }, act = {
                    pressKey(Key.DirectionRight)
                    pressKey(Key.DirectionRight)
                })
                shoot("$letter-grid-phone-$theme", mode, phone, GallerySide.Plain(files), look, isPhone = true, prepare = {
                    pick("lisbonne.png", "timelapse-port.mp4")
                })
                // Nothing chosen, the pointer over a picture
                shoot("$letter-hover-desktop-$theme", mode, desktop, GallerySide.Plain(files), look, act = { hover("tarte.png") })
                // A search that finds four
                shoot("$letter-search-desktop-$theme", mode, desktop, GallerySide.Plain(files), look, prepare = { query = "lisbonne" })
                shoot("$letter-search-phone-$theme", mode, phone, GallerySide.Plain(files), look, isPhone = true, prepare = { query = "lisbonne" })
                // A note of an encrypted container: its own files, named by their legends or their kind
                shoot("$letter-encrypted-desktop-$theme", mode, desktop, GallerySide.Sealed(coffre, sealed), look, prepare = { toggle(sealed[0]) })
            }
            // What both looks share: no note names a file yet, and a search that finds nothing
            shoot("empty-desktop-$theme", mode, desktop, GallerySide.Plain(emptyList()), GalleryLook.Mosaic)
            shoot("empty-phone-$theme", mode, phone, GallerySide.Plain(emptyList()), GalleryLook.Mosaic, isPhone = true)
            shoot("search-none-desktop-$theme", mode, desktop, GallerySide.Plain(files), GalleryLook.Mosaic, prepare = { query = "anniversaire de mamie" })
        }
        assertTrue(File(out, "a-grid-desktop-light.png").length() > 0)
        assertTrue(files.count { it.kind == GalleryKind.Picture } == 14)
    }
}
