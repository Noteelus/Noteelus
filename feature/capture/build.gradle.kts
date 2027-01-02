// Capturing from the desktop: screenshots and their annotation editor, scrolling captures stitched
// together, web clips, the clipboard's history, the tray and its popover, the global shortcuts, and
// the settings of all this. Nearly all of it is desktop code: data holds what captures and writes
// the note, ui what is shown
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(projects.data.keychain)
            implementation(projects.data.mcp)
            implementation(projects.data.localai)
            implementation(projects.feature.shell)
            implementation(projects.feature.pane)
            implementation(projects.feature.editor)
            implementation(libs.kotlinx.serialization.json)
        }
        desktopMain.dependencies {
            // The native capture libraries and the system's hotkeys
            implementation(libs.jna)
            implementation(libs.jna.platform)
            // A web clip's page is fetched
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.java)
        }
    }
}
