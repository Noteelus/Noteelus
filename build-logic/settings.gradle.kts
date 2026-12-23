// The convention plugins every Noteelus module applies. An included build: the modules read
// "noteelus.kmp.library" and the like as plugins, and nothing here is compiled into the app.
rootProject.name = "build-logic"

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
    // One list of versions for the app and for its build: gradle/libs.versions.toml
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}
