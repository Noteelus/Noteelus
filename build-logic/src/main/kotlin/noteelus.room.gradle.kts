// The module that holds the Room database: Room's code generator (KSP) runs here and nowhere else,
// for each of the five targets, and the schemas of every version are kept in the module's schemas/
plugins {
    id("noteelus.kmp.library")
    id("com.google.devtools.ksp")
    id("androidx.room3")
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            // api: the database class is a RoomDatabase, and who uses it sees Room's types
            api(catalog.lib("room-runtime"))
        }
        // SQLite itself: bundled with the app where there is a file system, the browser's elsewhere
        getByName("nonWebMain").dependencies {
            implementation(catalog.lib("sqlite-bundled"))
        }
        getByName("wasmJsMain").dependencies {
            implementation(catalog.lib("sqlite-web"))
        }
    }
}

dependencies {
    listOf("kspAndroid", "kspDesktop", "kspIosArm64", "kspIosSimulatorArm64", "kspWasmJs").forEach {
        add(it, catalog.lib("room-compiler"))
    }
}
