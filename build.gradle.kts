plugins {
    // build-logic brings every Gradle plugin the modules use (Kotlin, Android, Compose, KSP, Room,
    // serialization) at the versions of gradle/libs.versions.toml. Asking for one of its convention
    // plugins here, without applying it, loads them all once for the whole build instead of once
    // in each module's classloader. A module then names a plugin by its id alone, without a version
    id("noteelus.kmp.library") apply false
}
