// The agenda's screens: the day's timeline, the board, the notes beside a day, the dialogs of an
// event, the date navigator, the reminder's banner and its desktop toast. The events themselves
// and their calendars are :data:agenda
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.data.notes)
            implementation(projects.data.agenda)
            implementation(projects.data.search)
            implementation(projects.feature.shell)
        }
    }
}
