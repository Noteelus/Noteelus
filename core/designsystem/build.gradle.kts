// How the app looks: its colours, its type, its dimensions, the three icon packs, and the small
// Compose utilities any screen uses (drag keys, soft keyboard, system gestures).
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
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.navigationevent.compose)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.navigationevent.compose)
        }
    }
}
