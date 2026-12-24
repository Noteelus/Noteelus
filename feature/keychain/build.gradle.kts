// The keychain's screens: the list of entries, an entry read and edited, the password generator,
// the audit, the import from another manager, its part of the settings, and the quick fill palette
// with its desktop window. The vault itself is :data:keychain
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.data.notes)
            implementation(projects.data.keychain)
            implementation(projects.feature.shell)
        }
    }
}
