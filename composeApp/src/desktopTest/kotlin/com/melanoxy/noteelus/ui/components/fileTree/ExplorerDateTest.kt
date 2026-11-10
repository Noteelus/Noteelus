package com.melanoxy.noteelus.ui.components.fileTree

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.melanoxy.noteelus.data.local.domain.model.SortMode
import com.melanoxy.noteelus.ui.screens.editor.EditorTestApp
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.screens.noteeMainScreen.ExplorerContent
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import java.util.Locale
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

// Sorted by Date, each row of the explorer says when it was made
class ExplorerDateTest {

    private val realLocale = Locale.getDefault()
    private val realZone = TimeZone.getDefault()

    @BeforeTest
    fun frenchInUtc() {
        Locale.setDefault(Locale.FRANCE)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @AfterTest
    fun restore() {
        Locale.setDefault(realLocale)
        TimeZone.setDefault(realZone)
    }

    @Test
    fun thisYearGivesDayMonthAndTime() {
        val now = Instant.parse("2026-11-05T12:00:00Z")
        assertEquals("5 nov. 08:36", explorerDateLabel(Instant.parse("2026-11-05T08:36:00Z"), now))
        assertEquals("1 janv. 00:05", explorerDateLabel(Instant.parse("2026-01-01T00:05:00Z"), now))
    }

    @Test
    fun anotherYearAddsTheYear() {
        val now = Instant.parse("2026-11-05T12:00:00Z")
        assertEquals("31 déc. 2025 23:59", explorerDateLabel(Instant.parse("2025-12-31T23:59:00Z"), now))
    }

    @Test
    fun theRowsShowTheirDateOnlyWhenSortedByDate() = runBlocking {
        val app = EditorTestApp()
        try {
            app.folder("Dossier", "Note" to "1")
            app.userPreferencesRepository.setSortMode(SortMode.Name)
            app.settle()
            TestScene {
                NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
            }.use { screen ->
                val time = Regex("""\d{2}:\d{2}$""")
                fun aDateIsShown() = screen.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { time.containsMatchIn(it.text) } == true
                } != null
                fun shown(text: String) = screen.boundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true
                } != null

                app.waitUntil("the folder is listed") { shown("Dossier") }
                kotlin.test.assertFalse(aDateIsShown(), "sorted by name, no date")

                app.userPreferencesRepository.setSortMode(SortMode.Date)
                app.waitUntil("sorted by date, the folder shows its date") { aDateIsShown() }

                app.userPreferencesRepository.setSortMode(SortMode.Name)
                app.waitUntil("back to name, the date goes") { !aDateIsShown() }
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun theDatesLineUpWhateverTheNameLength() = runBlocking {
        val app = EditorTestApp()
        try {
            app.folder("Un dossier au nom assez long", "N" to "1", "Une note au titre bien plus long" to "2")
            app.folder("B", "Courte" to "3")
            app.userPreferencesRepository.setSortMode(SortMode.Date)
            app.settle()
            TestScene {
                NoteeTheme { Column(Modifier.fillMaxSize()) { ExplorerContent(app.sharedComponentViewModel.actionBarUiState) } }
            }.use { screen ->
                val time = Regex("""\d{2}:\d{2}$""")
                fun dates() = screen.allBoundsOf { node ->
                    node.config.getOrNull(SemanticsProperties.Text)?.any { time.containsMatchIn(it.text) } == true
                }
                app.waitUntil("both folders show a date") { dates().size == 2 }
                app.waitUntil("the dates are in one column") {
                    val all = dates()
                    all.size == 2 && all.map { it.left }.distinct().size == 1 && all.map { it.right }.distinct().size == 1
                }
            }
        } finally {
            app.close()
        }
    }
}
