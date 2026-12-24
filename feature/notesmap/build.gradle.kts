// The map of the notes: the canvas, its topographic look and the shaders that draw it on each
// platform, the filters. What is near what comes from :data:search
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.data.notes)
            implementation(projects.data.search)
        }
    }
}
