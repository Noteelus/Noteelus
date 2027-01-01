package com.melanoxy.noteelus.feature.comic

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import com.melanoxy.noteelus.core.designsystem.theme.NoteeTheme
import com.melanoxy.noteelus.core.platform.CONTENT_FINGERPRINT_KEY_PREFIX
import com.melanoxy.noteelus.core.platform.ComicFormat
import java.util.Locale
import javax.swing.SwingUtilities
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ComicDriveRequisitionDialogTest {

    private val defaultLocale = Locale.getDefault()

    @BeforeTest
    fun setFrenchLocale() {
        Locale.setDefault(Locale.FRANCE)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(defaultLocale)
    }

    private fun sampleItem(state: ComicDriveBackingState) = ComicLibraryItem(
        storedName = "${CONTENT_FINGERPRINT_KEY_PREFIX}0123456789abcdef",
        path = "/offline/Space Connexion - T02 - Alien Legacy.cbz",
        fileName = "Space Connexion - T02 - Alien Legacy.cbz",
        displayCaption = "Space Connexion - T02 - Alien Legacy",
        format = ComicFormat.CBZ,
        sizeBytes = 207L * 1024L * 1024L,
        isOnlineOnly = false,
        isSealed = false,
        sealedContainerUuid = null,
        originLabel = "Disque externe",
        noteTitleForGrouping = null,
        coverPosterPath = null,
        progress = ComicCardProgress(),
        isExternal = true,
        externalSourceId = "src-1",
        externalRelativePath = "Space Connexion/T02.cbz",
        isOfflineUnavailable = true,
        driveBackingState = state,
    )

    private fun collectTextNodes(node: SemanticsNode, out: MutableList<Pair<String, SemanticsNode>>) {
        val text = node.config.getOrNull(SemanticsProperties.Text)
            ?.joinToString("") { it.text }
        if (!text.isNullOrBlank()) {
            out += text to node
        }
        node.children.forEach { collectTextNodes(it, out) }
    }

    private fun verifyDialogFooterFits(
        widthPx: Int,
        fontScale: Float,
        state: ComicDriveBackingState,
        expectedPrimaryLabel: String,
    ) {
        lateinit var scene: ImageComposeScene
        SwingUtilities.invokeAndWait {
            scene = ImageComposeScene(
                width = widthPx,
                height = 720,
                density = Density(density = 1f, fontScale = fontScale),
            ) {
                NoteeTheme {
                    ComicDriveRequisitionDialog(
                        item = sampleItem(state),
                        isDriveSignedIn = true,
                        loadCover = { _, _ -> null },
                        onRequestDriveBacking = {},
                        onManageSources = {},
                        onDismiss = {},
                    )
                }
            }
        }
        try {
            var nowMs = 0L
            repeat(6) {
                Thread.sleep(16L)
                SwingUtilities.invokeAndWait { scene.render(nowMs * 1_000_000L) }
                nowMs += 16L
            }
            val textNodes = mutableListOf<Pair<String, SemanticsNode>>()
            SwingUtilities.invokeAndWait {
                scene.semanticsOwners.forEach { owner ->
                    collectTextNodes(owner.rootSemanticsNode, textNodes)
                }
            }
            val labels = listOf("Gérer les sources", "Annuler", expectedPrimaryLabel)
            val boundsByLabel = labels.associateWith { label ->
                val match = textNodes.firstOrNull { (text, _) -> text == label }
                assertNotNull(match, "Missing '$label' at width=${widthPx}dp fontScale=$fontScale state=$state")
                match.second.boundsInRoot
            }
            // Every footer label must stay strictly within viewport bounds (no horizontal clipping)
            val maxDialogRight = widthPx.toFloat() - 16f
            boundsByLabel.forEach { (label, rect) ->
                assertTrue(
                    rect.left >= 16f && rect.right <= maxDialogRight,
                    "Label '$label' clipped at width=${widthPx}dp fontScale=$fontScale: bounds=$rect",
                )
            }
        } finally {
            SwingUtilities.invokeAndWait { scene.close() }
        }
    }

    @Test
    fun footerActionsFitWithoutClippingAcrossWidthsAndFontScales() {
        val cases = listOf(
            Triple(360, 1.0f, ComicDriveBackingState.NONE to "Demander sur Drive"),
            Triple(460, 1.15f, ComicDriveBackingState.NONE to "Demander sur Drive"),
            Triple(640, 1.0f, ComicDriveBackingState.NONE to "Demander sur Drive"),
            Triple(360, 1.0f, ComicDriveBackingState.REQUESTED to "Annuler la demande"),
            Triple(460, 1.15f, ComicDriveBackingState.REQUESTED to "Annuler la demande"),
            Triple(640, 1.0f, ComicDriveBackingState.REQUESTED to "Annuler la demande"),
        )
        for ((width, fontScale, stateAndLabel) in cases) {
            verifyDialogFooterFits(
                widthPx = width,
                fontScale = fontScale,
                state = stateAndLabel.first,
                expectedPrimaryLabel = stateAndLabel.second,
            )
        }
    }
}
