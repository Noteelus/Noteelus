package com.melanoxy.noteelus.data.services

import java.text.Normalizer

actual fun nfcOf(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFC)
