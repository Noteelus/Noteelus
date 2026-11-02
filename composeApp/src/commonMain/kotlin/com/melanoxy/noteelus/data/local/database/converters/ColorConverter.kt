package com.melanoxy.noteelus.data.local.database.converters

import androidx.compose.ui.graphics.Color
import androidx.room3.ColumnTypeConverter

class ColorConverter {
    @ColumnTypeConverter
    fun fromColor(color: Color): Long {
        return color.value.toLong()
    }

    @ColumnTypeConverter
    fun toColor(value: Long): Color {
        return Color(value.toULong())
    }
}