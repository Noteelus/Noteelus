package com.melanoxy.noteelus.ui.screens.composition

import java.io.File
import kotlin.random.Random

internal data class BenchNoteInput(
    val name: String,
    val content: String,
    val isPriority: Boolean,
)

private fun resolveDemoDir(): File {
    val inModule = File("src/commonMain/composeResources/files/demo")
    if (inModule.isDirectory) return inModule
    val fromRoot = File("composeApp/src/commonMain/composeResources/files/demo")
    if (fromRoot.isDirectory) return fromRoot
    error("Cannot locate demo notes directory from ${File(".").canonicalPath}")
}

internal fun benchDocsDir(): File {
    val cwd = File(".").canonicalFile
    val root = if (File(cwd, "docs").isDirectory) cwd else cwd.parentFile
    return File(root, "docs/design/pane-keys")
}

private val PRIORITY_DEMO_PREFIXES = listOf("lisbonne-", "idees-en-vrac", "bienvenue")

internal fun loadBenchDemoNotes(): List<BenchNoteInput> {
    val dir = resolveDemoDir()
    val files = dir.listFiles { file -> file.isFile && file.extension == "md" }
        ?.sortedBy { it.name }
        ?: error("No demo markdown files in $dir")
    return files.map { file ->
        BenchNoteInput(
            name = "demo/${file.name}",
            content = file.readText(),
            isPriority = PRIORITY_DEMO_PREFIXES.any { file.name.startsWith(it) },
        )
    }
}

internal fun buildBenchGeneratedNotes(): List<BenchNoteInput> {
    val notes = mutableListOf<BenchNoteInput>()

    notes += BenchNoteInput(
        name = "gen/inline-and-values.md",
        isPriority = true,
        content = """
            ::var[Prix unitaire]{prix=12}
            ::var[Quantité]{qte=3}
            ::var[Ville]{ville="Lisbonne"}

            Texte simple sans marque.

            Ligne **gras**, *italique*, ***les deux***, ~~barré~~ et `code *brut*`.

            Styles : :red[rouge], :green[vert], :blue[bleu], :hl[clair], :u[souligné] et :red[**gras rouge**].

            Liens : [guide Notee](https://example.org/guide) et https://example.org/bare puis Paris -> Lisbonne.

            Échappements : \${'$'}prix, \*pas italique\*, \[crochet\] et barre \.

            Valeurs : ${'$'}prix € pour ${'$'}ville, total ${'$'}{prix * qte} €, inconnue ${'$'}inconnu et erreur ${'$'}{1 / 0}.

            Adjacence : a${'$'}prix${'$'}qte*fin* 👍.

            Première ligne du paragraphe
            Deuxième ligne avec **gras**.

            ---

            a

            ::var[Seuil]{seuil=50}
            Juste après une variable.
        """.trimIndent(),
    )

    notes += BenchNoteInput(
        name = "gen/titles-quotes-callouts.md",
        isPriority = true,
        content = """
            ::var[Budget]{budget=250}

            # 

            # Niveau 1 **gras**

            ## Niveau 2 *italique* et ${'$'}budget

            ### Niveau 3 ~~barré~~

            #### Niveau 4 `code`

            ##### Niveau 5 :hl[sur]

            ###### Niveau 6 [lien](https://example.org)

            > 

            > Simple citation sur une ligne.

            > Première ligne citée
            > Deuxième ligne avec **gras** et ${'$'}budget.

            > [!note]
            > Corps de note sans titre.

            > [!tip] Astuce du jour
            > Une ligne d'astuce avec *italique* et ${'$'}budget.
            > Deuxième ligne du corps.

            > [!important] Urgent
            > 

            > [!warning] Attention *marquée*
            > Vérifier :red[le point] avant départ.

            > [!caution] Danger
            > Action irréversible avec `rm`.
        """.trimIndent(),
    )

    notes += BenchNoteInput(
        name = "gen/lists-details-code.md",
        isPriority = true,
        content = """
            ::var[Pas]{pas=4}

            - 
            - Puce simple **forte**
              - Puce niveau 1 *italique*
                - Puce niveau 2 avec ${'$'}pas
            - Item sur deux lignes
              suite sur la deuxième ligne.

            1. Premier **un**
            2) Deuxième *parenthèse*
              1. Sous-élément `code`
            3. Troisième ${'$'}pas

            - [ ] Case vide :u[important]
            - [x] Case cochée ~~finie~~
              - [ ] Sous-case imbriquée

            :::details
            Paragraphe dans section sans titre.
            :::

            :::details[Section **pliée**]

            Texte dedans avec ${'$'}pas.

            - Puce dans section

            :::

            :::details[Ouverte d'emblée]{open}
            > Citation dans section.
            ::::details[Sous-section]
            Profondeur deux.
            ::::
            :::

            ```kotlin
            fun somme(a: Int, b: Int): Int {
                return a + b
            }
            ```

            ```
            **brut** ${'$'}pas | col
            ```

            ```python
            ```
        """.trimIndent(),
    )

    notes += BenchNoteInput(
        name = "gen/tables.md",
        isPriority = true,
        content = """
            ::var[Tva]{tva=2}

            | Brut | Valeur |
            |:-----|-------:|
            | cell | 10 |
            | `code` | *italique* |
            |  | vide |

            Table: Ventes {colors=blue}
            | Produit | Qté | P \| U | Total | Note |
            |:--------|----:|:------:|------:|:-----|
            | Pain | 2 | 3 \| 5 | =qté * tva | :green[ok] {bg=green} |
            | Café | 5 | \=prix | **gras** | `brut` |
            | **Total** | =sum(ventes.qté) | | =sum(ventes.total) | Fin |
        """.trimIndent(),
    )

    val rng = Random(20261114L)
    val words = listOf("maison", "billet", "port", "matin", "clef", "été", "coût", "train", "mer", "note")
    val marks = listOf(
        { w: String -> "**$w**" },
        { w: String -> "*$w*" },
        { w: String -> "~~$w~~" },
        { w: String -> "`$w`" },
        { w: String -> ":red[$w]" },
        { w: String -> ":hl[$w]" },
        { w: String -> "[$w](https://example.org/$w)" },
        { _: String -> "\$valA" },
        { _: String -> "\${valA + valB}" },
        { w: String -> w },
    )
    for (seedIndex in 1..2) {
        val sb = StringBuilder()
        sb.appendLine("::var[Val A]{valA=${10 + seedIndex}}")
        sb.appendLine("::var[Val B]{valB=${3 + seedIndex}}")
        sb.appendLine()
        for (p in 0 until 6) {
            when (rng.nextInt(5)) {
                0 -> {
                    val level = rng.nextInt(1, 7)
                    sb.append("#".repeat(level)).append(' ')
                    repeat(3) {
                        val w = words[rng.nextInt(words.size)]
                        sb.append(marks[rng.nextInt(marks.size)](w)).append(' ')
                    }
                    sb.appendLine()
                }
                1 -> {
                    repeat(5) { idx ->
                        val w = words[rng.nextInt(words.size)]
                        if (idx > 0) sb.append(' ')
                        sb.append(marks[rng.nextInt(marks.size)](w))
                    }
                    sb.appendLine()
                }
                2 -> {
                    sb.appendLine("> Citation ${marks[rng.nextInt(marks.size)](words[rng.nextInt(words.size)])}")
                }
                3 -> {
                    sb.appendLine("- Élément ${marks[rng.nextInt(marks.size)](words[rng.nextInt(words.size)])}")
                    sb.appendLine("  - Sous ${marks[rng.nextInt(marks.size)](words[rng.nextInt(words.size)])}")
                }
                else -> {
                    sb.appendLine("| Col1 | Col2 |")
                    sb.appendLine("|:-----|-----:|")
                    sb.appendLine("| ${words[rng.nextInt(words.size)]} | ${rng.nextInt(100)} |")
                }
            }
            sb.appendLine()
        }
        notes += BenchNoteInput(
            name = "gen/seeded-$seedIndex.md",
            content = sb.toString().trimEnd(),
            isPriority = true,
        )
    }

    return notes
}

internal fun allBenchNotes(): List<BenchNoteInput> = loadBenchDemoNotes() + buildBenchGeneratedNotes()
