// Local comic/BD/manga/webtoon translation: persistent non-destructive sidecar schema,
// verified optional ONNX model pack manager, 5-stage Desktop ONNX/Skia pipeline, local LLM
// client (Ollama / LM Studio), and KMP bridge for zero-ML viewing on mobile and web.
plugins {
    id("noteelus.kmp.compose")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.crypto)
            implementation(projects.core.platform)
            implementation(projects.data.notes)
            implementation(projects.data.localai)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.okio)
        }
        desktopMain.dependencies {
            implementation(libs.onnxruntime)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.java)
        }
        desktopTest.dependencies {
            implementation(projects.testing.fixtures)
            implementation(projects.testing.core)
            implementation(projects.testing.data)
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

tasks.withType<Test>().configureEach {
    System.getProperty("noteelus.renderComicPreview")?.let {
        systemProperty("noteelus.renderComicPreview", it)
    }
    System.getProperty("noteelus.renderComicPreviewPath")?.let {
        systemProperty("noteelus.renderComicPreviewPath", it)
    }
    System.getProperty("noteelus.comicTranslation.liveBenchmark")?.let {
        systemProperty("noteelus.comicTranslation.liveBenchmark", it)
    }
    System.getProperty("noteelus.comicTranslation.liveE2e")?.let {
        systemProperty("noteelus.comicTranslation.liveE2e", it)
    }
}
