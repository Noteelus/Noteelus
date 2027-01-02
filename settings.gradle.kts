rootProject.name = "Noteelus"
enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

pluginManagement {
    // The convention plugins the modules share ("noteelus.kmp.library" and the like)
    includeBuild("build-logic")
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
}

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
    }
}

// The apps
include(":composeApp")
include(":androidApp")

// What they are made of, from the lowest up: a module may use only the ones above it in this list
include(":core:common")
include(":core:resources")
include(":core:database")
include(":core:crypto")
include(":core:filekit")
include(":core:designsystem")
include(":core:notee")
include(":core:platform")
include(":core:drive")
include(":data:update")
include(":data:importing")
include(":data:notes")
include(":data:drive")
include(":data:lan")
include(":data:agenda")
include(":data:search")
include(":data:localai")
include(":data:comictranslation")
include(":data:keychain")
include(":data:mcp")
include(":feature:shell")
include(":feature:whiteboard")
include(":feature:comic")
include(":feature:pane")
include(":feature:editor")
include(":feature:keychain")
include(":feature:agenda")
include(":feature:notesmap")
include(":feature:capture")
include(":feature:explorer")
include(":feature:settings")
include(":feature:tiny")

// What the tests of several modules share: no module's main code uses these
include(":testing:fixtures")
include(":testing:core")
include(":testing:data")
