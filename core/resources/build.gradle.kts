// Everything the app shows that is not code: its words in seven languages, its fonts, its pictures
// and the demo notes. The generated Res class is public and in this module's package, so that
// every module reads the same resources
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    android {
        // The resources travel in the Android library as assets
        androidResources {
            enable = true
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.melanoxy.noteelus.core.resources"
    generateResClass = always
}
