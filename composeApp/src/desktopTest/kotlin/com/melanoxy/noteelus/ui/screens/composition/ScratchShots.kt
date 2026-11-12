package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.local.domain.model.DarkBackground
import com.melanoxy.noteelus.data.local.domain.model.ThemeMode
import com.melanoxy.noteelus.ui.components.items.menu.ProvideNoteeContextMenus
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.test.Test

// Scratch, not committed: draws the notes in /private/tmp/shots to look at
class ScratchShots {

    private fun shoot(name: String, width: Int, height: Int, text: String, wait: String, act: TestScene.() -> Unit = {}) = runBlocking {
        for (mode in listOf(ThemeMode.Light, ThemeMode.Dark)) {
            val app = EditorTestApp()
            app.userPreferencesRepository.setThemeMode(mode)
            app.userPreferencesRepository.setDarkBackground(DarkBackground.Graphite)
            val scene = TestScene(width * 2, height * 2, 2f) {
                ProvideNoteeContextMenus {
                    NoteeTheme(themeMode = mode, darkBackground = DarkBackground.Graphite) {
                        CompositionScreen(compositionUiState = app.compositionViewModel.compositionUiState)
                    }
                }
            }
            try {
                val (folder, notes) = app.folder("Folder", "Note" to text)
                app.ui { app.clickNote(folder, notes[0]) }
                app.waitForEditorText(text)
                app.waitUntil("drawn") { scene.texts.any { it.first.contains(wait) } }
                Thread.sleep(500)
                scene.clockMillis += 5_000
                scene.renderFrame()
                scene.act()
                scene.clockMillis += 5_000
                scene.renderFrame()
                Thread.sleep(300)
                File("/private/tmp/shots").mkdirs()
                File("/private/tmp/shots/$name-$mode.png").writeBytes(scene.png())
            } finally {
                scene.close()
                app.close()
            }
        }
    }

    private val fields = """
::var[Où en est le projet]{statut="En cours" options="À lancer","En cours","En recette",Livré}
::var[Avancement réel (%)]{avancement=47}
::var[Budget validé par le client ?]{budget=true}
::var[Billets réservés ?]{billets=false}
::var-ro[Cheffe de projet]{cheffe="Inès Moreau"}
"""

    @Test
    fun fields360() = shoot("fields360", 360, 520, fields, "CHEFFE")

    @Test
    fun fields400() = shoot("fields400", 400, 520, fields, "CHEFFE")

    @Test
    fun fields800() = shoot("fields800", 800, 400, fields, "CHEFFE")

    private val lots = """
Table: Lots
| Lot | Responsable | Prévus (j) | Passés (j) | Reste (j) | État |
|:----|:------------|-----------:|-----------:|----------:|:----:|
| Maquettes | Inès | 12 | 12 | =prévus - passés | Fini {bg=green} |
| API de réservation | Karim | 25 | 19 | =prévus - passés | En cours {bg=blue} |
| Paiement | Léa | 15 | 6 | =prévus - passés | En retard {bg=red} |
| Tests | Karim | 10 | 0 | =prévus - passés | À faire |

```graph-bar Jours par lot {colors=blue,orange}
x: lots.lot
y: lots.prévus
y: lots.passés
```

Table: Budget
| Poste | Prévu | Dépensé |
|:--|--:|--:|
| Loyer | 900 | 900 |
| Courses | 400 | 380 |
| Transport | 120 | 95 |
| Loisirs | 150 | 210 |
| Santé | 80 | 40 |

```graph-bar Prévu et dépensé {colors=blue,orange}
x: budget.poste
y: budget.prévu
y: budget.dépensé
```
"""

    @Test
    fun lots360() = shoot("lots360", 360, 1050, lots, "Maquettes")

    @Test
    fun lots400() = shoot("lots400", 400, 700, lots, "Maquettes")

    @Test
    fun lots800() = shoot("lots800", 800, 700, lots, "Maquettes")
}
