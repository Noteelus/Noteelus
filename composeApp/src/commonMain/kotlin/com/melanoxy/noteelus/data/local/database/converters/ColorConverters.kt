package com.melanoxy.noteelus.data.local.database.converters

import androidx.room3.ColumnTypeConverter
import com.melanoxy.noteelus.data.local.domain.model.AccentColor
import com.melanoxy.noteelus.data.local.domain.model.ContainerColor

// Keeps SQLite TEXT columns unchanged at schema v29 while supporting AccentColor.Custom("#RRGGBB").
class AccentColorConverter {
    @ColumnTypeConverter
    fun fromAccentColor(color: AccentColor): String = color.name

    @ColumnTypeConverter
    fun toAccentColor(raw: String): AccentColor = AccentColor.fromWireOrDefault(raw)
}

// Keeps SQLite TEXT columns unchanged at schema v29 while supporting ContainerColor.Custom("#RRGGBB").
class ContainerColorConverter {
    @ColumnTypeConverter
    fun fromContainerColor(color: ContainerColor): String = color.name

    @ColumnTypeConverter
    fun toContainerColor(raw: String): ContainerColor = ContainerColor.fromWire(raw)
}
