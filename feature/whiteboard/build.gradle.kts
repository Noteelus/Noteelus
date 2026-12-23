// The whiteboard: its canvas, its editor (shapes, links, note cards, images), its palette and its
// inspector. The board itself, as a note stores it, is in :core:notee
plugins {
    id("noteelus.kmp.feature")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.notee)
            // A note is found by its title to become a card
            implementation(projects.data.search)
            // A note dragged from the explorer becomes a card
            implementation(projects.feature.shell)
        }
    }
}
