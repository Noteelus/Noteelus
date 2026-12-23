package com.melanoxy.noteelus.core.designsystem.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ProvidedValue
import androidx.compose.runtime.key
import com.melanoxy.noteelus.core.database.model.AppLanguage

// The language of Réglages, as JetBrains documents a runtime locale for Compose resources: the
// platform's locale changes and the app is composed again. null follows the device
fun languageTagOf(language: AppLanguage): String? = when (language) {
    AppLanguage.System -> null
    AppLanguage.French -> "fr-FR"
    AppLanguage.English -> "en-US"
    AppLanguage.Spanish -> "es-ES"
    AppLanguage.Portuguese -> "pt-BR"
    AppLanguage.Russian -> "ru-RU"
    AppLanguage.Turkish -> "tr-TR"
    AppLanguage.Chinese -> "zh-CN"
}

expect object LocalAppLocale {
    val current: String @Composable get
    @Composable infix fun provides(value: String?): ProvidedValue<*>
}

@Composable
fun AppLanguageEnvironment(language: AppLanguage, content: @Composable () -> Unit) {
    val tag = languageTagOf(language)
    CompositionLocalProvider(LocalAppLocale provides tag) {
        key(tag) { content() }
    }
}
