package com.melanoxy.noteelus.data.local.database.converters

import androidx.room3.ColumnTypeConverter
import com.melanoxy.noteelus.data.local.domain.model.EditorFont

// Maps legacy "Inter" and any unknown stored value safely to EditorFont.Mono without a DB migration
class EditorFontConverter {
    @ColumnTypeConverter
    fun fromEditorFont(font: EditorFont): String = font.wireValue

    @ColumnTypeConverter
    fun toEditorFont(raw: String?): EditorFont = EditorFont.fromWire(raw)
}
