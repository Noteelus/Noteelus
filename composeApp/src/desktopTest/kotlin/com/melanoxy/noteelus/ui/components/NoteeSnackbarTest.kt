package com.melanoxy.noteelus.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarVisuals
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import com.melanoxy.noteelus.ui.components.items.CustomSnackbar
import com.melanoxy.noteelus.ui.components.items.NoteeSnackbar
import com.melanoxy.noteelus.ui.components.items.NoteeSnackbarVisuals
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class NoteeSnackbarTest {

    private class FakeSnackbarData(
        override val visuals: SnackbarVisuals,
        private val onDismiss: () -> Unit = {},
        private val onAction: () -> Unit = {},
    ) : SnackbarData {
        override fun dismiss() = onDismiss()
        override fun performAction() = onAction()
    }

    private fun textBounds(screen: TestScene, text: String) =
        screen.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
        }

    private fun tagBounds(screen: TestScene, tag: String) =
        screen.boundsOf { node ->
            node.config.getOrNull(SemanticsProperties.TestTag) == tag
        }

    @Test
    fun mobileShortSnackbarIsCompactAndPositionedAtBottomAboveBottomBar() {
        val message = "Copié"
        TestScene(width = 360, height = 780, density = 1f) {
            NoteeTheme {
                NoteeSnackbar(
                    snackBarData = FakeSnackbarData(NoteeSnackbarVisuals(message, isSuccess = true)),
                    isDesktop = false,
                )
            }
        }.use { screen ->
            screen.clockMillis += 1_000
            screen.renderFrame()

            val bounds = textBounds(screen, message)
            assertNotNull(bounds, "Expected snackbar message to be rendered")
            assertTrue(bounds.top > 500f, "Expected snackbar near bottom on mobile, got $bounds")
            assertTrue(bounds.bottom <= 780f - 72f, "Expected snackbar above 72dp bottom clearance, got $bounds")
        }

        // Verify caller modifier padding is not duplicated inside CustomSnackbar and short card wraps tightly
        TestScene(width = 360, height = 780, density = 1f) {
            NoteeTheme {
                Box(Modifier.fillMaxSize()) {
                    CustomSnackbar(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp).testTag("card"),
                        message = message,
                        isSuccess = true,
                        isDesktop = false,
                    )
                }
            }
        }.use { screen ->
            screen.clockMillis += 1_000
            screen.renderFrame()

            val card = tagBounds(screen, "card")
            assertNotNull(card, "Expected tagged card")
            assertTrue(card.height <= 56f, "Expected compact mobile snackbar height <= 56dp, got ${card.height}")
            assertTrue(card.width < 200f, "Expected short mobile snackbar to wrap tightly, got ${card.width}")
        }
    }

    @Test
    fun mobileSnackbarIsSmallerThanDesktopSnackbar() {
        val message = "Note enregistrée"

        fun cardHeight(isDesktop: Boolean): Float {
            TestScene(width = 800, height = 300, density = 1f) {
                NoteeTheme {
                    Box(Modifier.fillMaxSize()) {
                        CustomSnackbar(
                            modifier = Modifier.testTag("card"),
                            message = message,
                            isSuccess = true,
                            isDesktop = isDesktop,
                        )
                    }
                }
            }.use { screen ->
                screen.clockMillis += 1_000
                screen.renderFrame()
                return assertNotNull(tagBounds(screen, "card")).height
            }
        }

        val mobileHeight = cardHeight(isDesktop = false)
        val desktopHeight = cardHeight(isDesktop = true)
        assertTrue(
            mobileHeight < desktopHeight,
            "Expected mobile snackbar ($mobileHeight) to be more compact than desktop ($desktopHeight)",
        )
    }

    @Test
    fun mobileLongMultiWordMessageWrapsAndCapsHeightInsideViewport() {
        val longMessage =
            "Notes importées : 2. Fichiers non importés : Rapport_annuel_2026_version_finale_corrigée.pdf, " +
                "Présentation_client_Q4_avec_commentaires.pptx, Archive_sauvegarde_complète_du_projet.zip, " +
                "Document_supplémentaire_très_long_qui_devrait_être_tronqué_au_bout_de_quatre_lignes.md"

        TestScene(width = 360, height = 780, density = 1f) {
            NoteeTheme {
                NoteeSnackbar(
                    snackBarData = FakeSnackbarData(NoteeSnackbarVisuals(longMessage, isSuccess = false)),
                    isDesktop = false,
                )
            }
        }.use { screen ->
            screen.clockMillis += 1_000
            screen.renderFrame()

            val bounds = textBounds(screen, longMessage)
            assertNotNull(bounds, "Expected long snackbar message")
            assertTrue(bounds.left >= 16f, "Expected left inset >= 16dp, got $bounds")
            assertTrue(bounds.right <= 360f - 16f, "Expected right inset <= 344dp, got $bounds")
            assertTrue(bounds.height <= 100f, "Expected bounded height for maxLines=4, got ${bounds.height}")
            assertTrue(bounds.bottom <= 780f - 72f, "Expected snackbar above bottom bar clearance, got $bounds")
        }
    }

    @Test
    fun mobileLongUnbrokenTokenWrapsInsideViewport() {
        val unbroken = "a".repeat(140)

        TestScene(width = 360, height = 780, density = 1f) {
            NoteeTheme {
                NoteeSnackbar(
                    snackBarData = FakeSnackbarData(NoteeSnackbarVisuals(unbroken, isSuccess = false)),
                    isDesktop = false,
                )
            }
        }.use { screen ->
            screen.clockMillis += 1_000
            screen.renderFrame()

            val bounds = textBounds(screen, unbroken)
            assertNotNull(bounds, "Expected unbroken token snackbar")
            assertTrue(bounds.left >= 16f, "Expected left >= 16dp, got $bounds")
            assertTrue(bounds.right <= 360f - 16f, "Expected right <= 344dp, got $bounds")
            assertTrue(bounds.height <= 100f, "Expected bounded height for unbroken token, got ${bounds.height}")
        }
    }

    @Test
    fun longMessageWithActionLabelKeepsActionVisibleInsideWidth() {
        val longMessage = "Un message particulièrement long qui doit revenir à la ligne sans pousser le bouton d'action hors de l'écran."
        var clicked = false

        TestScene(width = 360, height = 240, density = 1f) {
            NoteeTheme {
                Box(Modifier.width(328.dp)) {
                    CustomSnackbar(
                        message = longMessage,
                        actionLabel = "Annuler",
                        onActionClicked = { clicked = true },
                        isDesktop = false,
                    )
                }
            }
        }.use { screen ->
            screen.clockMillis += 1_000
            screen.renderFrame()

            val actionBounds = textBounds(screen, "Annuler")
            assertNotNull(actionBounds, "Expected action button text")
            assertTrue(actionBounds.width > 20f, "Expected visible action button width, got $actionBounds")
            assertTrue(actionBounds.right <= 328f, "Expected action button inside container width, got $actionBounds")

            screen.clickAt(actionBounds.center.x, actionBounds.center.y)
            screen.renderFrame()
            assertTrue(clicked, "Expected action button click to fire")
        }
    }

    @Test
    fun desktopLongMessageRespectsTopRightAlignmentAndMaxWidth() {
        val longMessage =
            "Ce message de notification desktop est suffisamment long pour tester la largeur maximale et le retour à la ligne."

        TestScene(width = 1200, height = 700, density = 1f) {
            NoteeTheme {
                NoteeSnackbar(
                    snackBarData = FakeSnackbarData(NoteeSnackbarVisuals(longMessage, isSuccess = true)),
                    isDesktop = true,
                )
            }
        }.use { screen ->
            screen.clockMillis += 1_000
            screen.renderFrame()

            val bounds = textBounds(screen, longMessage)
            assertNotNull(bounds, "Expected desktop long snackbar")
            assertTrue(bounds.top < 200f, "Expected desktop snackbar at top, got $bounds")
            assertTrue(bounds.right <= 1200f - 24f, "Expected desktop snackbar inside right padding, got $bounds")
            assertTrue(bounds.left >= 1200f - 24f - 525f, "Expected desktop snackbar max width <= 520dp, got $bounds")
        }
    }

    @Test
    fun durationAndTapToDismissWorkAsExpected() {
        assertEquals(SnackbarDuration.Short, NoteeSnackbarVisuals("Copié").duration)
        assertEquals(SnackbarDuration.Long, NoteeSnackbarVisuals("x".repeat(100)).duration)

        var dismissed = false
        val message = "Appuyer pour fermer"
        TestScene(width = 360, height = 780, density = 1f) {
            NoteeTheme {
                NoteeSnackbar(
                    snackBarData = FakeSnackbarData(
                        visuals = NoteeSnackbarVisuals(message, isSuccess = true),
                        onDismiss = { dismissed = true },
                    ),
                    isDesktop = false,
                )
            }
        }.use { screen ->
            screen.clockMillis += 1_000
            screen.renderFrame()

            val bounds = assertNotNull(textBounds(screen, message))
            screen.clickAt(bounds.center.x, bounds.center.y)
            screen.renderFrame()
            assertTrue(dismissed, "Expected tapping the snackbar to dismiss it")
        }
    }
}
