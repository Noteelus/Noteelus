package com.melanoxy.noteelus.core.database

import androidx.room3.RoomDatabase
import com.melanoxy.noteelus.core.database.configurePlatformDriver
import com.melanoxy.noteelus.core.database.MIGRATION_10_11
import com.melanoxy.noteelus.core.database.MIGRATION_11_12
import com.melanoxy.noteelus.core.database.MIGRATION_12_13
import com.melanoxy.noteelus.core.database.MIGRATION_13_14
import com.melanoxy.noteelus.core.database.MIGRATION_14_15
import com.melanoxy.noteelus.core.database.MIGRATION_15_16
import com.melanoxy.noteelus.core.database.MIGRATION_16_17
import com.melanoxy.noteelus.core.database.MIGRATION_17_18
import com.melanoxy.noteelus.core.database.MIGRATION_18_19
import com.melanoxy.noteelus.core.database.MIGRATION_19_20
import com.melanoxy.noteelus.core.database.MIGRATION_20_21
import com.melanoxy.noteelus.core.database.MIGRATION_21_22
import com.melanoxy.noteelus.core.database.MIGRATION_22_23
import com.melanoxy.noteelus.core.database.MIGRATION_23_24
import com.melanoxy.noteelus.core.database.MIGRATION_24_25
import com.melanoxy.noteelus.core.database.MIGRATION_25_26
import com.melanoxy.noteelus.core.database.MIGRATION_26_27
import com.melanoxy.noteelus.core.database.MIGRATION_27_28
import com.melanoxy.noteelus.core.database.MIGRATION_28_29
import com.melanoxy.noteelus.core.database.MIGRATION_29_30
import com.melanoxy.noteelus.core.database.MIGRATION_30_31
import com.melanoxy.noteelus.core.database.MIGRATION_31_32
import com.melanoxy.noteelus.core.database.MIGRATION_32_33
import com.melanoxy.noteelus.core.database.NoteeDatabase
import com.melanoxy.noteelus.core.database.SealedRowsGuard

// Also called by the tests, so they open the database exactly like the app does
fun RoomDatabase.Builder<NoteeDatabase>.buildNoteeDatabase(): NoteeDatabase {
    return configurePlatformDriver()
        // Every file of an older version held test data only (the owner, 11 and 12 November 2026):
        // it starts empty rather than being migrated, its settings and its Drive state with it.
        // From v10 onward (15 November 2026), preserve user notes by converting/migrating forward
        // (do NOT add 10+ here; backward compatibility is not required). One from a newer app is
        // refused, never wiped
        .fallbackToDestructiveMigrationFrom(dropAllTables = true, 1, 2, 3, 4, 5, 6, 7, 8, 9)
        .addMigrations(MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29, MIGRATION_29_30, MIGRATION_30_31, MIGRATION_31_32, MIGRATION_32_33)
        .addCallback(SealedRowsGuard)
        .build()
}
