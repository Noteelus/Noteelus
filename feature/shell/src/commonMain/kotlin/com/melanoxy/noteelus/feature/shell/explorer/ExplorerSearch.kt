package com.melanoxy.noteelus.feature.shell.explorer

import com.melanoxy.noteelus.data.search.foldForDeepSearch

// Lowercase with Latin accents stripped, so "ete" and "Été" match each other
internal fun String.unaccentedLowercase(): String = foldForDeepSearch(this)

fun matchesExplorerQuery(text: String, query: String): Boolean {
    return text.unaccentedLowercase().contains(query.unaccentedLowercase())
}
