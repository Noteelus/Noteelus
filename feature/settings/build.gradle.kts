// The settings: one section for each part of the app (appearance, Drive, the local network, the
// agenda's calendars, search, the keychain, capture, the MCP server, updates, the phone's install)
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.platform)
            implementation(projects.core.drive)
            implementation(projects.data.update)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(projects.data.lan)
            implementation(projects.data.agenda)
            implementation(projects.data.search)
            implementation(projects.data.comictranslation)
            implementation(projects.data.keychain)
            implementation(projects.data.mcp)
            implementation(projects.feature.shell)
            implementation(projects.feature.capture)
            implementation(projects.feature.keychain)
            implementation(projects.feature.explorer)
            implementation(libs.navigationevent.compose)
        }
        androidMain.dependencies {
            implementation(libs.androidx.navigationevent.compose)
        }
    }
}
