package com.melanoxy.noteelus.ui.keychain

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor
import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.icons.ActionbarIconPack
import com.melanoxy.noteelus.ui.icons.KeychainIcons
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Box as BoxIcon
import com.melanoxy.noteelus.ui.icons.actionbariconpack.Lock
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.keychain.KeychainEntryView
import com.melanoxy.noteelus.ui.screens.keychain.PasswordGeneratorSheet
import com.melanoxy.noteelus.ui.screens.keychain.QuickFillPaletteContent
import com.melanoxy.noteelus.ui.theme.CornerShapeInSize
import com.melanoxy.noteelus.ui.theme.Notee
import com.melanoxy.noteelus.ui.theme.NoteeStyle
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import com.melanoxy.noteelus.ui.theme.containerSwatchOf
import java.io.File
import java.util.Locale
import kotlin.test.Test

/**
 * Renders Light & Dark previews of Keychain screens into `docs/design/keychain/`.
 * Run with `NOTEELUS_CAPTURE_KEYCHAIN=1 ./gradlew :composeApp:desktopTest --tests "com.melanoxy.noteelus.ui.keychain.KeychainPreviewCaptureTest"`.
 */
class KeychainPreviewCaptureTest {

    private fun outDir(): File {
        val cwd = File(".").canonicalFile
        val root = if (cwd.name == "composeApp") cwd.parentFile else cwd
        return File(root, "docs/design/keychain").apply { mkdirs() }
    }

    @Test
    fun renderLightAndDarkKeychainPreviews() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_KEYCHAIN") == "1"
        val prevLocale = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        try {
            val login = KeychainScreenTest.sampleLoginRecord()
            val card = KeychainScreenTest.sampleCardRecord()
            val dir = if (writeToDisk) outDir() else null

            listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
                TestScene(width = 1120, height = 1100, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            KeychainEntryView(
                                record = login,
                                onEdit = {},
                                onDelete = {},
                                onCopyPublic = { _, _ -> },
                                onCopySecret = { _, _ -> },
                                onAutoTypeCredentials = { _, _ -> },
                                fixedEpochSeconds = 1_700_000_005L,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    dir?.let { File(it, "keychain-login-$suffix.png").writeBytes(bytes) }
                }

                TestScene(width = 1120, height = 980, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg)) {
                            KeychainEntryView(
                                record = card,
                                onEdit = {},
                                onDelete = {},
                                onCopyPublic = { _, _ -> },
                                onCopySecret = { _, _ -> },
                                fixedEpochSeconds = 1_700_000_005L,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    dir?.let { File(it, "keychain-card-$suffix.png").writeBytes(bytes) }
                }

                TestScene(width = 880, height = 760, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(16.dp)) {
                            PasswordGeneratorSheet(
                                initialPassword = "K9#mP2!vX8@qL4\u0024zR7",
                                onUsePassword = {},
                                onDismiss = {},
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    dir?.let { File(it, "keychain-generator-$suffix.png").writeBytes(bytes) }
                }

                TestScene(width = 960, height = 720, density = 2f) {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        Box(Modifier.fillMaxSize().background(Notee.colors.windowBg).padding(12.dp)) {
                            QuickFillPaletteContent(
                                searchQuery = "",
                                onSearchQueryChange = {},
                                records = listOf(login, card),
                                selectedIndex = 0,
                                onSelectedIndexChange = {},
                                lockedKeychains = emptyList(),
                                isAppLocked = false,
                                hasBiometricAppLock = false,
                                hasPasswordAppLock = false,
                                passwordInput = "",
                                onPasswordInputChange = {},
                                errorMessage = null,
                                onUnlockAppSystem = {},
                                onUnlockAppPassword = {},
                                onUnlockContainer = {},
                                showMacAccessibilityBanner = false,
                                onGrantMacAccessibility = {},
                                onAutoTypeRecord = {},
                                onCopyPassword = {},
                                onCopyUsername = {},
                                onCopyTotp = {},
                                onDismiss = {},
                                requestSearchFocus = false,
                                fixedEpochSeconds = 1_700_000_005L,
                            )
                        }
                    }
                }.use { scene ->
                    val bytes = scene.png()
                    dir?.let { File(it, "keychain-quickfill-$suffix.png").writeBytes(bytes) }
                }
            }
        } finally {
            Locale.setDefault(prevLocale)
        }
    }

    @Test
    fun renderTrousseauIconProposals() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_KEYCHAIN") == "1"
        val dir = if (writeToDisk) outDir() else null

        fun outlineCandidate(name: String, vararg paths: String): ImageVector =
            ImageVector.Builder(
                name = name,
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 24f,
                viewportHeight = 24f,
            ).apply {
                paths.forEach { path ->
                    addPath(
                        pathData = addPathNodes(path),
                        fill = SolidColor(Color.Transparent),
                        stroke = SolidColor(Color(0xFF000000)),
                        strokeLineWidth = 2f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                        strokeLineMiter = 4f,
                    )
                }
            }.build()

        data class IconProposal(
            val code: String,
            val title: String,
            val subtitle: String,
            val vector: ImageVector,
        )

        val proposals = listOf(
            IconProposal(
                code = "A",
                title = "Clé ronde",
                subtitle = "Icône classique & directe",
                vector = outlineCandidate(
                    "ProposalKeyRound",
                    "M7.5 16.5m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
                    "M10.33 13.67l9.17 -9.17",
                    "M15.5 8.5l2.5 2.5",
                    "M18.5 5.5l2 2",
                ),
            ),
            IconProposal(
                code = "B",
                title = "Trousseau",
                subtitle = "Anneau + 2 clés suspendues",
                vector = outlineCandidate(
                    "ProposalKeyring",
                    "M12 6.5m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
                    "M10.2 8.9l-4.4 9.9",
                    "M7 16.2l-2.4 -1.1",
                    "M5.8 18.8l-2 -0.9",
                    "M13.8 8.9l4.4 9.9",
                    "M17 16.2l2.4 -1.1",
                    "M18.2 18.8l2 -0.9",
                ),
            ),
            IconProposal(
                code = "C",
                title = "Coffre-fort",
                subtitle = "Molette & sécurité forte",
                vector = outlineCandidate(
                    "ProposalVaultSafe",
                    "M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-12a2 2 0 0 1 2 -2z",
                    "M12 12m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
                    "M9.2 9.2l1.7 1.7",
                    "M14.8 9.2l-1.7 1.7",
                    "M9.2 14.8l1.7 -1.7",
                    "M14.8 14.8l-1.7 -1.7",
                    "M12 12h.01",
                ),
            ),
            IconProposal(
                code = "D",
                title = "Mots de passe",
                subtitle = "Pastille *** dédiée",
                vector = outlineCandidate(
                    "ProposalPasswordField",
                    "M3 8a2 2 0 0 1 2 -2h14a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2z",
                    "M7.5 10.2v3.6",
                    "M6 11.1l3 1.8",
                    "M9 11.1l-3 1.8",
                    "M12 10.2v3.6",
                    "M10.5 11.1l3 1.8",
                    "M13.5 11.1l-3 1.8",
                    "M16.5 10.2v3.6",
                    "M15 11.1l3 1.8",
                    "M18 11.1l-3 1.8",
                ),
            ),
            IconProposal(
                code = "E",
                title = "Clé verticale",
                subtitle = "Équilibrée en explorateur",
                vector = outlineCandidate(
                    "ProposalKeyVertical",
                    "M9.5 3h5a2 2 0 0 1 2 2v3.5a2 2 0 0 1 -2 2h-5a2 2 0 0 1 -2 -2v-3.5a2 2 0 0 1 2 -2z",
                    "M12 6.75h.01",
                    "M12 10.5v10.5",
                    "M12 16h3",
                    "M12 19.5h3.5",
                ),
            ),
            IconProposal(
                code = "Actuelle",
                title = "Bouclier actuel",
                subtitle = "Référence actuelle",
                vector = KeychainIcons.ShieldKey,
            ),
        )

        listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
            TestScene(width = 1380, height = 920, density = 2f) {
                NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                    val accentSwatch = containerSwatchOf(ContainerColor.Coral)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Notee.colors.windowBg)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Propositions d'icône pour Trousseau",
                            style = NoteeStyle().copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
                        )
                        val rows = proposals.chunked(3)
                        for (rowItems in rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                for (item in rowItems) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(CornerShapeInSize))
                                            .background(Notee.colors.cardBg)
                                            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Notee.colors.accent.copy(alpha = 0.14f))
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = item.code,
                                                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Notee.colors.accent),
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = item.title,
                                                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                                                )
                                                Text(
                                                    text = item.subtitle,
                                                    style = NoteeStyle().copy(fontSize = 10.sp, color = Notee.colors.textMuted),
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Notee.colors.insetBg)
                                                .padding(vertical = 8.dp, horizontal = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                        ) {
                                            Icon(item.vector, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(36.dp))
                                            Icon(item.vector, contentDescription = null, tint = Notee.colors.text, modifier = Modifier.size(22.dp))
                                            Icon(item.vector, contentDescription = null, tint = accentSwatch, modifier = Modifier.size(16.dp))
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Notee.colors.windowBg)
                                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                                                .padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(ActionbarIconPack.BoxIcon, contentDescription = null, tint = containerSwatchOf(ContainerColor.Blue), modifier = Modifier.size(15.dp))
                                                Text("Notes Perso", style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted))
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(item.vector, contentDescription = null, tint = accentSwatch, modifier = Modifier.size(15.dp))
                                                Text("Trousseau", style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text))
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(ActionbarIconPack.Lock, contentDescription = null, tint = containerSwatchOf(ContainerColor.Green), modifier = Modifier.size(15.dp))
                                                Text("Coffre chiffré", style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }.use { scene ->
                val bytes = scene.png()
                dir?.let { File(it, "keychain-icon-proposals-$suffix.png").writeBytes(bytes) }
            }
        }
    }

    @Test
    fun renderPasswordIconRefinements() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_KEYCHAIN") == "1"
        val dir = if (writeToDisk) outDir() else null

        fun buildVector(
            name: String,
            build: ImageVector.Builder.() -> Unit,
        ): ImageVector = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(build).build()

        fun ImageVector.Builder.strokePath(path: String, strokeWidth: Float) {
            addPath(
                pathData = addPathNodes(path),
                fill = SolidColor(Color.Transparent),
                stroke = SolidColor(Color(0xFF000000)),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                strokeLineMiter = 4f,
            )
        }

        fun ImageVector.Builder.fillPath(path: String) {
            addPath(
                pathData = addPathNodes(path),
                fill = SolidColor(Color(0xFF000000)),
            )
        }

        fun ImageVector.Builder.asterisk(cx: Float, cy: Float, radius: Float, strokeWidth: Float) {
            val dx = radius * 0.866f
            val dy = radius * 0.5f
            strokePath("M$cx ${cy - radius}v${2 * radius}", strokeWidth)
            strokePath("M${cx - dx} ${cy - dy}l${2 * dx} ${2 * dy}", strokeWidth)
            strokePath("M${cx + dx} ${cy - dy}l${-2 * dx} ${2 * dy}", strokeWidth)
        }

        data class PasswordCandidate(
            val code: String,
            val title: String,
            val subtitle: String,
            val vector: ImageVector,
        )

        val candidates = listOf(
            PasswordCandidate(
                code = "D1",
                title = "Pilule + 3 étoiles espacées",
                subtitle = "Cadre large + étoiles fines aérées",
                vector = buildVector("PasswordD1") {
                    strokePath("M2 9a3 3 0 0 1 3 -3h14a3 3 0 0 1 3 3v6a3 3 0 0 1 -3 3h-14a3 3 0 0 1 -3 -3z", 1.9f)
                    asterisk(6.5f, 12f, 1.35f, 1.45f)
                    asterisk(12.0f, 12f, 1.35f, 1.45f)
                    asterisk(17.5f, 12f, 1.35f, 1.45f)
                },
            ),
            PasswordCandidate(
                code = "D2",
                title = "3 étoiles + ligne de champ",
                subtitle = "Étoiles plus grandes sur soulignement",
                vector = buildVector("PasswordD2") {
                    asterisk(5.0f, 10.5f, 2.1f, 1.85f)
                    asterisk(12.0f, 10.5f, 2.1f, 1.85f)
                    asterisk(19.0f, 10.5f, 2.1f, 1.85f)
                    strokePath("M3 17.5h18", 1.9f)
                },
            ),
            PasswordCandidate(
                code = "D3",
                title = "Pilule + 3 points nets",
                subtitle = "Ronds nets (• • •) ultra lisibles à 15 dp",
                vector = buildVector("PasswordD3") {
                    strokePath("M2 9a3 3 0 0 1 3 -3h14a3 3 0 0 1 3 3v6a3 3 0 0 1 -3 3h-14a3 3 0 0 1 -3 -3z", 1.95f)
                    fillPath("M7.0 12m-1.35 0a1.35 1.35 0 1 0 2.7 0a1.35 1.35 0 1 0 -2.7 0")
                    fillPath("M12.0 12m-1.35 0a1.35 1.35 0 1 0 2.7 0a1.35 1.35 0 1 0 -2.7 0")
                    fillPath("M17.0 12m-1.35 0a1.35 1.35 0 1 0 2.7 0a1.35 1.35 0 1 0 -2.7 0")
                },
            ),
            PasswordCandidate(
                code = "D4",
                title = "3 étoiles libres",
                subtitle = "Sans cadre, maximum de respiration",
                vector = buildVector("PasswordD4") {
                    asterisk(4.8f, 12f, 2.35f, 1.95f)
                    asterisk(12.0f, 12f, 2.35f, 1.95f)
                    asterisk(19.2f, 12f, 2.35f, 1.95f)
                },
            ),
        )

        listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
            TestScene(width = 1120, height = 920, density = 2f) {
                NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                    val accentSwatch = containerSwatchOf(ContainerColor.Coral)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Notee.colors.windowBg)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Variantes « Mots de passe *** »",
                            style = NoteeStyle().copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
                        )
                        val rows = candidates.chunked(2)
                        for (rowItems in rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                for (item in rowItems) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(CornerShapeInSize))
                                            .background(Notee.colors.cardBg)
                                            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Notee.colors.accent.copy(alpha = 0.14f))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    text = item.code,
                                                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Notee.colors.accent),
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = item.title,
                                                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                                                )
                                                Text(
                                                    text = item.subtitle,
                                                    style = NoteeStyle().copy(fontSize = 10.sp, color = Notee.colors.textMuted),
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Notee.colors.insetBg)
                                                .padding(vertical = 10.dp, horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                        ) {
                                            Icon(item.vector, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(36.dp))
                                            Icon(item.vector, contentDescription = null, tint = Notee.colors.text, modifier = Modifier.size(22.dp))
                                            Icon(item.vector, contentDescription = null, tint = accentSwatch, modifier = Modifier.size(16.dp))
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Notee.colors.windowBg)
                                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(ActionbarIconPack.BoxIcon, contentDescription = null, tint = containerSwatchOf(ContainerColor.Blue), modifier = Modifier.size(15.dp))
                                                Text("Notes Perso", style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted))
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(item.vector, contentDescription = null, tint = accentSwatch, modifier = Modifier.size(15.dp))
                                                Text("Trousseau", style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text))
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(ActionbarIconPack.Lock, contentDescription = null, tint = containerSwatchOf(ContainerColor.Green), modifier = Modifier.size(15.dp))
                                                Text("Coffre chiffré", style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }.use { scene ->
                val bytes = scene.png()
                dir?.let { File(it, "keychain-icon-d-proposals-$suffix.png").writeBytes(bytes) }
            }
        }
    }

    @Test
    fun renderKeyholeBadgeProposals() {
        val writeToDisk = System.getenv("NOTEELUS_CAPTURE_KEYCHAIN") == "1"
        val dir = if (writeToDisk) outDir() else null

        val trapezoidPath =
            "M5.6 3.2 H18.4 Q21.1 3.2 20.65 5.9 L19.05 18.1 Q18.7 20.8 16.0 20.8 H8.0 Q5.3 20.8 4.95 18.1 L3.35 5.9 Q2.9 3.2 5.6 3.2 Z"
        val squirclePath =
            "M3 8 a5 5 0 0 1 5 -5 h8 a5 5 0 0 1 5 5 v8 a5 5 0 0 1 -5 5 h-8 a5 5 0 0 1 -5 -5 Z"
        val largeKeyholeCutout =
            "M10.35 12.54 A3.2 3.2 0 1 1 13.65 12.54 L13.65 16.05 A1.65 1.65 0 0 1 10.35 16.05 Z"
        val innerKeyhole =
            "M10.75 12.11 A2.45 2.45 0 1 1 13.25 12.11 L13.25 15.65 A1.25 1.25 0 0 1 10.75 15.65 Z"

        fun buildVector(
            name: String,
            build: ImageVector.Builder.() -> Unit,
        ): ImageVector = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(build).build()

        data class KeyholeCandidate(
            val code: String,
            val title: String,
            val subtitle: String,
            val vector: ImageVector,
        )

        val candidates = listOf(
            KeyholeCandidate(
                code = "K1",
                title = "Trapèze plein + serrure",
                subtitle = "Le plus proche du style Enpass",
                vector = buildVector("KeyholeK1") {
                    addPath(
                        pathData = addPathNodes("$trapezoidPath $largeKeyholeCutout"),
                        pathFillType = PathFillType.EvenOdd,
                        fill = SolidColor(Color(0xFF000000)),
                    )
                },
            ),
            KeyholeCandidate(
                code = "K2",
                title = "Carré arrondi plein + serrure",
                subtitle = "Variante badge symétrique arrondi",
                vector = buildVector("KeyholeK2") {
                    addPath(
                        pathData = addPathNodes("$squirclePath $largeKeyholeCutout"),
                        pathFillType = PathFillType.EvenOdd,
                        fill = SolidColor(Color(0xFF000000)),
                    )
                },
            ),
            KeyholeCandidate(
                code = "K3",
                title = "Contour + serrure pleine",
                subtitle = "Hybride trait fin Noteelus",
                vector = buildVector("KeyholeK3") {
                    addPath(
                        pathData = addPathNodes(trapezoidPath),
                        fill = SolidColor(Color.Transparent),
                        stroke = SolidColor(Color(0xFF000000)),
                        strokeLineWidth = 2f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                    addPath(
                        pathData = addPathNodes(innerKeyhole),
                        fill = SolidColor(Color(0xFF000000)),
                    )
                },
            ),
            KeyholeCandidate(
                code = "K4",
                title = "Tout contour (Tabler)",
                subtitle = "100 % filaire comme Box et Lock",
                vector = buildVector("KeyholeK4") {
                    addPath(
                        pathData = addPathNodes(trapezoidPath),
                        fill = SolidColor(Color.Transparent),
                        stroke = SolidColor(Color(0xFF000000)),
                        strokeLineWidth = 2f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                    addPath(
                        pathData = addPathNodes(innerKeyhole),
                        fill = SolidColor(Color.Transparent),
                        stroke = SolidColor(Color(0xFF000000)),
                        strokeLineWidth = 1.85f,
                        strokeLineCap = StrokeCap.Round,
                        strokeLineJoin = StrokeJoin.Round,
                    )
                },
            ),
        )

        listOf("light" to ThemeMode.Light, "dark" to ThemeMode.Dark).forEach { (suffix, mode) ->
            TestScene(width = 1120, height = 920, density = 2f) {
                NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                    val accentSwatch = containerSwatchOf(ContainerColor.Coral)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Notee.colors.windowBg)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Propositions style badge serrure",
                            style = NoteeStyle().copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Notee.colors.text),
                        )
                        val rows = candidates.chunked(2)
                        for (rowItems in rows) {
                            Row(
                                modifier = Modifier.fillMaxWidth().weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                for (item in rowItems) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(CornerShapeInSize))
                                            .background(Notee.colors.cardBg)
                                            .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(CornerShapeInSize))
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Notee.colors.accent.copy(alpha = 0.14f))
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    text = item.code,
                                                    style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Notee.colors.accent),
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = item.title,
                                                    style = NoteeStyle().copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text),
                                                )
                                                Text(
                                                    text = item.subtitle,
                                                    style = NoteeStyle().copy(fontSize = 10.sp, color = Notee.colors.textMuted),
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Notee.colors.insetBg)
                                                .padding(vertical = 10.dp, horizontal = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceEvenly,
                                        ) {
                                            Icon(item.vector, contentDescription = null, tint = Notee.colors.accent, modifier = Modifier.size(36.dp))
                                            Icon(item.vector, contentDescription = null, tint = Notee.colors.text, modifier = Modifier.size(22.dp))
                                            Icon(item.vector, contentDescription = null, tint = accentSwatch, modifier = Modifier.size(16.dp))
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Notee.colors.windowBg)
                                                .border(1.dp, Notee.colors.borderSoft, RoundedCornerShape(8.dp))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalArrangement = Arrangement.spacedBy(5.dp),
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(ActionbarIconPack.BoxIcon, contentDescription = null, tint = containerSwatchOf(ContainerColor.Blue), modifier = Modifier.size(15.dp))
                                                Text("Notes Perso", style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted))
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(item.vector, contentDescription = null, tint = accentSwatch, modifier = Modifier.size(15.dp))
                                                Text("Trousseau", style = NoteeStyle().copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Notee.colors.text))
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                                Icon(ActionbarIconPack.Lock, contentDescription = null, tint = containerSwatchOf(ContainerColor.Green), modifier = Modifier.size(15.dp))
                                                Text("Coffre chiffré", style = NoteeStyle().copy(fontSize = 11.sp, color = Notee.colors.textMuted))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }.use { scene ->
                val bytes = scene.png()
                dir?.let { File(it, "keychain-icon-keyhole-proposals-$suffix.png").writeBytes(bytes) }
            }
        }
    }
}
