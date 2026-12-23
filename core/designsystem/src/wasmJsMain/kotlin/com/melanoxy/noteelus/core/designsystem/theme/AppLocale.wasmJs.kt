package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.staticCompositionLocalOf
import kotlin.js.ExperimentalWasmJsInterop
import kotlin.js.js

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsBrowserLanguage(): String = js("((typeof navigator !== 'undefined' && navigator.language) || 'en-US')")

@OptIn(ExperimentalWasmJsInterop::class)
private fun jsSetDocumentLang(lang: String): Unit = js(
    "(function() { try { document.documentElement.lang = lang; window.__customLocale = lang; } catch (e) {} })()"
)

actual object LocalAppLocale {
    private val default = jsBrowserLanguage()
    private val LocalWebAppLocale = staticCompositionLocalOf { default }

    actual val current: String
        @Composable get() = LocalWebAppLocale.current

    @Composable
    actual infix fun provides(value: String?): ProvidedValue<*> {
        val tag = value ?: default
        jsSetDocumentLang(tag)
        return LocalWebAppLocale.provides(tag)
    }
}
