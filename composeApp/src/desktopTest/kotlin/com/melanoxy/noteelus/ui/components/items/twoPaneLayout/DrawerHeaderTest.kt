package com.melanoxy.noteelus.ui.components.items.twoPaneLayout

import kotlinx.coroutines.runBlocking
import noteelus.composeapp.generated.resources.Res
import noteelus.composeapp.generated.resources.drawer_button_close
import noteelus.composeapp.generated.resources.drawer_button_settings
import org.jetbrains.compose.resources.getString
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

// What TalkBack and VoiceOver say of the two buttons of the phone drawer's header. The header is
// in TwoPaneLayout.android.kt and TwoPaneLayout.ios.kt, which a desktop test cannot compose: this
// test reads the texts they show
class DrawerHeaderTest {

    private val realLocale = Locale.getDefault()

    @AfterTest
    fun restoreLocale() = Locale.setDefault(realLocale)

    @Test
    fun theCloseAndSettingsButtonsAreNamedInFrenchAndEnglish() = runBlocking {
        Locale.setDefault(Locale.FRANCE)
        assertEquals("Fermer", getString(Res.string.drawer_button_close))
        assertEquals("Réglages", getString(Res.string.drawer_button_settings))

        Locale.setDefault(Locale.US)
        assertEquals("Close", getString(Res.string.drawer_button_close))
        assertEquals("Settings", getString(Res.string.drawer_button_settings))
    }
}
