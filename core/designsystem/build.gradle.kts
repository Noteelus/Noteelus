// How the app looks: its colours, its type, its dimensions, the three icon packs, the small
// Compose utilities any screen uses (drag keys, soft keyboard, system gestures), and the widgets
// no feature owns: menu, dialog box, scroll bars, tree, text fields, tooltip, settings rows.
// It reads the appearance settings as the database stores them: a debt noted in docs/ARCHITECTURE.md
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.resources)
            implementation(projects.core.database)
            // The dialog box's state names a picked file
            implementation(projects.core.filekit)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.navigationevent.compose)
            // The theme gives Material 2 its content colour too, for the widgets still made with it
            implementation(libs.compose.material)
            // The store of the owner's custom colours is asked to Koin
            implementation(libs.koin.core)
            // The arrows of the menu, the tree and the check box
            implementation(libs.compose.material.icons.core)
            // The animated icon plays a Lottie file
            implementation(libs.compottie)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.navigationevent.compose)
        }
        desktopTest.dependencies {
            // The scene a tree is composed in without a window
            implementation(projects.testing.core)
        }
    }
}
