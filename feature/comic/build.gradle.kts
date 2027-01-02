// Comic book reader (YACReader-grade) and Comic Library (sub-mode of Media): layouts, smart
// double-page pairing, magnifying glass loupe, Go To Flow thumbnails, page grid, image
// adjustments, ComicInfo sheet, panel cropping, and series shelf.
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.crypto)
            implementation(projects.core.filekit)
            implementation(projects.core.notee)
            implementation(projects.core.platform)
            implementation(projects.data.notes)
            implementation(projects.data.drive)
            implementation(projects.data.lan)
            implementation(projects.data.search)
            implementation(projects.data.comictranslation)
            implementation(projects.data.update)
            implementation(projects.feature.shell)
            implementation(libs.coil.compose)
            implementation(libs.navigationevent.compose)
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            implementation(libs.androidx.navigationevent.compose)
        }
    }
}
