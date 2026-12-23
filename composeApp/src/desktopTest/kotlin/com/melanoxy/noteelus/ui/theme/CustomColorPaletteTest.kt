@file:OptIn(androidx.compose.ui.InternalComposeUiApi::class)

package com.melanoxy.noteelus.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.data.repository.userPreferencesRepository.InMemoryDeviceSettings
import com.melanoxy.noteelus.data.whiteboard.BoardColor
import com.melanoxy.noteelus.notee.NoteeCellRect
import com.melanoxy.noteelus.notee.NoteeColor
import com.melanoxy.noteelus.notee.NoteeEdit
import com.melanoxy.noteelus.notee.NoteeSpan
import com.melanoxy.noteelus.notee.format.TextAndSelection
import com.melanoxy.noteelus.notee.format.TextColor
import com.melanoxy.noteelus.notee.format.toggleTextColor
import com.melanoxy.noteelus.notee.noteeCellsColoured
import com.melanoxy.noteelus.notee.noteeGraphColorWrite
import com.melanoxy.noteelus.notee.noteeMapColorWrite
import com.melanoxy.noteelus.notee.parseNoteeInline
import com.melanoxy.noteelus.notee.readNoteeGraphSettings
import com.melanoxy.noteelus.notee.readNoteeMapSettings
import com.melanoxy.noteelus.ui.components.items.colorPicker.NoteeCustomColorPickerCard
import com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeGraph.noteeGraphColorOf
import com.melanoxy.noteelus.ui.screens.settings.SettingsAccentDots
import kotlinx.serialization.json.Json
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomColorPaletteTest {

    private fun applyNoteeEdits(source: String, edits: List<NoteeEdit>): String =
        edits.sortedByDescending { it.start }.fold(source) { acc, edit ->
            acc.replaceRange(edit.start, edit.end, edit.text)
        }

    @Test
    fun storePersistsDedupesAndRemovesCustomColors() {
        val settings = InMemoryDeviceSettings()
        val store = CustomColorPaletteStore(settings)
        assertEquals(emptyList(), store.colors.value)

        assertEquals("#FF5733", store.addColor("#ff5733"))
        assertEquals("#FF5733", store.addColor("c-ff5733"))
        assertEquals("#2AC7B8", store.addColor("2ac7b8"))
        assertNull(store.addColor("not-a-color"))
        assertEquals(listOf("#FF5733", "#2AC7B8"), store.colors.value)

        // Reloading from the same DeviceSettings restores the exact palette
        val reloaded = CustomColorPaletteStore(settings)
        assertEquals(listOf("#FF5733", "#2AC7B8"), reloaded.colors.value)

        reloaded.removeColor("#ff5733")
        assertEquals(listOf("#2AC7B8"), reloaded.colors.value)
        assertEquals(listOf("#2AC7B8"), CustomColorPaletteStore(settings).colors.value)
    }

    @Test
    fun accentAndContainerColorsRoundTripNamedAndCustomHex() {
        assertEquals(AccentColor.Coral, AccentColor.fromWire("Coral"))
        assertEquals(AccentColor.Custom("#FF5733"), AccentColor.fromWire("#ff5733"))
        assertNull(AccentColor.fromWire("UnknownName"))

        assertEquals(ContainerColor.Green, ContainerColor.fromWire("Green"))
        assertEquals(ContainerColor.Custom("#12AB34"), ContainerColor.fromWire("#12ab34"))
        assertEquals(ContainerColor.Grey, ContainerColor.fromWire("UnknownName"))
    }

    @Test
    fun noteeInlineAndTableColorsSupportCustomHexCodes() {
        val inline = parseNoteeInline("hello :c-ff5733[world]!")
        val colored = inline.spans.filterIsInstance<NoteeSpan.Colored>().singleOrNull()
        assertNotNull(colored)
        assertEquals(NoteeColor.Custom("#FF5733"), colored.color)
        assertEquals("hello world!", inline.text)

        // Toggle on with custom color
        val applied = TextAndSelection("hello world", TextRange(6, 11))
            .toggleTextColor(TextColor.Custom("#FF5733"))
        assertEquals("hello :c-ff5733[world]", applied.text)

        // Replace built-in red with custom color
        val replaced = TextAndSelection("hello :red[world]", TextRange(11, 16))
            .toggleTextColor(TextColor.Custom("#12AB34"))
        assertEquals("hello :c-12ab34[world]", replaced.text)

        // Toggle same custom color off
        val removed = TextAndSelection(applied.text, TextRange(16, 21))
            .toggleTextColor(TextColor.Custom("#FF5733"))
        assertEquals("hello world", removed.text)

        // Table cell {bg=c-ff5733}
        val table = "| A | B |\n|---|---|\n| 1 | 2 |"
        val edits = noteeCellsColoured(table, NoteeCellRect(0, 0, 0, 0), NoteeColor.Custom("#FF5733"))
        assertNotNull(edits)
        val written = applyNoteeEdits(table, edits)
        assertTrue(written.contains("{bg=c-ff5733}"), "Expected {bg=c-ff5733} in:\n$written")
    }

    @Test
    fun graphAndMapColorsSupportCustomHexCodes() {
        val graphFence = "```graph-line Demo\nx: [1, 2]\ny: [3, 4]\n```"
        val graphEdits = noteeGraphColorWrite(graphFence, rank = 0, color = "#FF5733")
        assertNotNull(graphEdits)
        val updatedGraph = applyNoteeEdits(graphFence, graphEdits)
        val graphSettings = readNoteeGraphSettings(updatedGraph.lineSequence().first().removePrefix("```"))
        assertEquals("c-ff5733", graphSettings.colors.firstOrNull())
        assertEquals(Color(0xFFFF5733), noteeGraphColorOf("c-ff5733"))

        val mapFence = "```map-3d Trip\nParis: 48.85, 2.35\n```"
        val mapEdits = noteeMapColorWrite(mapFence, "#2AC7B8")
        assertNotNull(mapEdits)
        val updatedMap = applyNoteeEdits(mapFence, mapEdits)
        val mapSettings = readNoteeMapSettings(updatedMap.lineSequence().first().removePrefix("```"))
        assertEquals("c-2ac7b8", mapSettings.color)
    }

    @Test
    fun boardColorSerializesNamedAndCustomHex() {
        val json = Json
        assertEquals("\"CORAL\"", json.encodeToString(BoardColor.serializer(), BoardColor.CORAL))
        assertEquals(BoardColor.CORAL, json.decodeFromString(BoardColor.serializer(), "\"CORAL\""))
        assertEquals("\"#FF5733\"", json.encodeToString(BoardColor.serializer(), BoardColor.Custom("#ff5733")))
        assertEquals(BoardColor.Custom("#FF5733"), json.decodeFromString(BoardColor.serializer(), "\"#FF5733\""))
        assertEquals(BoardColor.DEFAULT, json.decodeFromString(BoardColor.serializer(), "\"BOGUS\""))
    }

    @Test
    fun rendersLightAndDarkCustomColorsPreview() {
        val outPath = System.getenv("NOTEELUS_CUSTOM_COLORS_PREVIEW_OUT") ?: return
        val saved = listOf("#FF5733", "#2AC7B8", "#FF2D6F")
        val controller = CustomColorPaletteController(
            colors = saved,
            addColor = { it },
            removeColor = {},
        )
        val scene = ImageComposeScene(width = 1360, height = 1280, density = Density(2f)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF888D96))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                listOf(true, false).forEach { isDark ->
                    NoteeTheme(
                        themeMode = if (isDark) ThemeMode.Dark else ThemeMode.Light,
                        darkBackground = DarkBackground.Ink,
                        accent = AccentColor.Custom("#2AC7B8"),
                    ) {
                        CompositionLocalProvider(LocalCustomColorPalette provides controller) {
                            val shape = RoundedCornerShape(12.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(shape)
                                    .background(Notee.colors.cardBg)
                                    .border(1.dp, Notee.colors.cardBorder, shape)
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = if (isDark) "MODE SOMBRE (Ink) — Couleurs personnalisées" else "MODE CLAIR — Couleurs personnalisées",
                                    style = NoteeStyle().copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Notee.colors.textMuted,
                                    ),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = "Couleur (avec palette enregistrée + bouton +)",
                                            style = NoteeStyle().copy(fontSize = 12.sp, color = Notee.colors.text),
                                        )
                                        SettingsAccentDots(
                                            swatches = listOf(
                                                CoralOrangeColor to "Corail",
                                                SteelBlueColor to "Bleu",
                                                ForestGreenColor to "Vert",
                                                Color(0xFFA594F0) to "Violet",
                                                AmberGoldColor to "Or",
                                                CloudyGrayColor to "Gris",
                                            ),
                                            selectedIndex = -1,
                                            onSelect = {},
                                            selectedCustomHex = "#2AC7B8",
                                            onSelectCustomHex = {},
                                        )
                                    }
                                    Box {
                                        NoteeCustomColorPickerCard(
                                            initialHex = "#2AC7B8",
                                            savedColors = saved,
                                            onSelectSaved = {},
                                            onRemoveSaved = {},
                                            onConfirm = {},
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        val bytes = scene.render().encodeToData(EncodedImageFormat.PNG)!!.bytes
        scene.close()
        val outFile = File(outPath)
        outFile.parentFile?.mkdirs()
        outFile.writeBytes(bytes)
    }
}
