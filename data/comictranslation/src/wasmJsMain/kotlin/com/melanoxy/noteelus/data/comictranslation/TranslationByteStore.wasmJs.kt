package com.melanoxy.noteelus.data.comictranslation

internal actual fun createPlatformTranslationByteStore(baseDirPath: String): TranslationByteStore =
    InMemoryTranslationByteStore()
