package com.melanoxy.noteelus.app.perf

import java.util.Locale

// A long note of one wide table with a picture in each row, for the tests of long tables
internal object SyntheticArranNote {
    const val ROW_COUNT = 133

    fun defaultImageNames(count: Int = ROW_COUNT): List<String> =
        List(count) { i -> "00000000-0000-4000-8000-%012d.jpg".format(Locale.US, i) }

    fun generate(imageNames: List<String>): String = buildString(36_000) {
        appendLine("# Catalogue Synthétique — Ordre de Lecture")
        appendLine()
        appendLine(
            "Suivi : :green[**\${sum(t.lu)} / \${count(t.lu)}**] lus " +
                "(:blue[\${round(sum(t.lu) * 100 / count(t.lu))} %]) — :red[Priorité] sur [Index](https://example.com/index)."
        )
        appendLine()
        appendLine("Table: t")
        appendLine("| Couverture | Cycle | Titre | Tome | Année | Auteur | Lien | Lu |")
        appendLine("|---|---|---|---|---:|:---|:---|:---:|")
        val bgs = arrayOf("blue", "green", "red")
        for (i in imageNames.indices) {
            val bg1 = bgs[i % 3]
            val bg2 = bgs[(i + 1) % 3]
            val bg3 = bgs[(i + 2) % 3]
            append("| ![Cover ")
            append(i)
            append("](")
            append(imageNames[i])
            append(") | Cycle ")
            append((i % 6) + 1)
            append(" {bg=")
            append(bg1)
            append("} | **Chronique synthétique du volume ")
            append(i)
            append(" - Chapitre ")
            append((i % 9) + 1)
            append(" et annotations de lecture** {bg=")
            append(bg2)
            append("} | Tome ")
            append((i % 12) + 1)
            append(" {bg=")
            append(bg3)
            append("} | ")
            append(2000 + (i % 26))
            append(" {bg=")
            append(bg1)
            append("} | Auteur ")
            append((i % 15) + 1)
            append(" {bg=")
            append(bg2)
            append("} | [Fiche #")
            append(i)
            append("](https://example.com/item/")
            append(i)
            append(") | [ ] {bg=")
            append(bg3)
            append("} |\n")
        }
        append("| **Total** | | | | | | | =sum(t.lu) |")
    }
}
