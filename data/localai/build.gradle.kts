// Shared local AI bridge, domain models, prompt/response utilities, and `.notee`-preserving
// block translator. Pure KMP (zero ONNX/Ktor runtime dependency) so every feature module
// (editor, shell, capture, tiny, settings) can stream from Qwen3-1.7B / local LLM, OCR, and LaMa
// without coupling to desktop-only ML libraries.
plugins {
    id("noteelus.kmp.library")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.common)
            implementation(projects.core.notee)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        desktopTest.dependencies {
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
