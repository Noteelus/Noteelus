package com.melanoxy.noteelus.ui.components.items.compositionViewItems.noteeApi

import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import com.melanoxy.noteelus.data.local.domain.model.AppLanguage
import com.melanoxy.noteelus.ui.screens.editor.TestScene
import com.melanoxy.noteelus.ui.theme.AppLanguageEnvironment
import com.melanoxy.noteelus.ui.theme.NoteeTheme
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

// When an api's answer arrived, as its box says it, in the app's language
class NoteeAgoTest {

    private val realLocale = Locale.getDefault()
    private val realZone = TimeZone.getDefault()

    @BeforeTest
    fun frenchDeviceInUtc() {
        Locale.setDefault(Locale.FRANCE)
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    }

    @AfterTest
    fun restore() {
        Locale.setDefault(realLocale)
        TimeZone.setDefault(realZone)
    }

    private val now = Instant.parse("2026-11-12T12:00:00Z").toEpochMilliseconds()

    @Test
    fun theStepsGoFromJustNowToTheDate() {
        assertEquals(NoteeAgo.JustNow, noteeAgoOf(now - 59_000, now))
        assertEquals(NoteeAgo.JustNow, noteeAgoOf(now + 60_000, now), "a clock set back is no future")
        assertEquals(NoteeAgo.Minutes(3), noteeAgoOf(now - 3 * 60_000 - 5_000, now))
        assertEquals(NoteeAgo.Hours(23), noteeAgoOf(now - 23 * 3_600_000 - 59 * 60_000, now))
        val dayBefore = now - 24 * 3_600_000
        assertEquals(NoteeAgo.Date(Instant.fromEpochMilliseconds(dayBefore), Instant.fromEpochMilliseconds(now)), noteeAgoOf(dayBefore, now))
    }

    @Test
    fun theTextFollowsTheAppsLanguage() = runBlocking {
        val language = mutableStateOf(AppLanguage.English)
        val texts = listOf(
            noteeAgoOf(now - 10_000, now),
            noteeAgoOf(now - 3 * 60_000, now),
            noteeAgoOf(now - 2 * 3_600_000, now),
            noteeAgoOf(Instant.parse("2026-11-05T08:36:00Z").toEpochMilliseconds(), now),
        )
        TestScene {
            AppLanguageEnvironment(language.value) {
                NoteeTheme { texts.forEach { Text(noteeAgoText(it)) } }
            }
        }.use { scene ->
            suspend fun shown(expected: List<String>) {
                repeat(100) {
                    scene.renderFrame()
                    if (scene.texts.map { it.first } == expected) return
                    delay(20)
                }
                assertEquals(expected, scene.texts.map { it.first })
            }
            shown(listOf("just now", "3 min ago", "2 h ago", "5 Nov 08:36"))
            language.value = AppLanguage.French
            shown(listOf("à l'instant", "il y a 3 min", "il y a 2 h", "5 nov. 08:36"))
        }
    }
}
