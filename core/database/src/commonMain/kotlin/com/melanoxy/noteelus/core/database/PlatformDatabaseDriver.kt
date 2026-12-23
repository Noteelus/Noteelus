package com.melanoxy.noteelus.core.database

import androidx.room3.RoomDatabase

expect fun RoomDatabase.Builder<NoteeDatabase>.configurePlatformDriver(): RoomDatabase.Builder<NoteeDatabase>
