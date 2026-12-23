package com.melanoxy.noteelus.core.platform

import java.text.Normalizer

actual fun nfcOf(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
