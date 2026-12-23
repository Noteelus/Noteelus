package com.melanoxy.noteelus.data.local.database

import androidx.room3.RoomDatabase

internal expect fun RoomDatabase.Builder<NoteeDatabase>.configurePlatformDriver(): RoomDatabase.Builder<NoteeDatabase>
