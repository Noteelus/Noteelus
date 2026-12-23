// A feature: screens and the view models behind them. A module that draws, plus what every
// feature uses: the core modules any screen is made with, Material 2 and its icons, the view
// models, Koin. What one feature alone needs (a data module, another feature, a library) is named
// in its own build file.
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(project(":core:common"))
            implementation(project(":core:resources"))
            implementation(project(":core:database"))
            implementation(project(":core:filekit"))
            implementation(project(":core:designsystem"))
            implementation(catalog.lib("compose-material"))
            implementation(catalog.lib("compose-material-icons-core"))
            implementation(catalog.lib("androidx-lifecycle-viewmodel"))
            implementation(catalog.lib("androidx-lifecycle-runtime-compose"))
            implementation(catalog.lib("kotlinx-coroutines-core"))
            implementation(catalog.lib("koin-core"))
            implementation(catalog.lib("koin-compose"))
            implementation(catalog.lib("koin-composeVM"))
        }
        // The tests of a feature build notes, containers and a Drive in memory
        getByName("desktopTest").dependencies {
            implementation(project(":testing:fixtures"))
            implementation(project(":testing:core"))
            implementation(project(":testing:data"))
            implementation(catalog.lib("sqlite-bundled"))
        }
    }
}
