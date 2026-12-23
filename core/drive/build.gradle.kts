import java.util.Properties

// Google Drive seen as a remote folder: its REST client, the contract of the Google account, the
// listing kept between two passes, a remote file read by ranges, the public downloader. Nothing
// here knows what a note is: the sync that does is :data:drive
plugins {
    id("noteelus.kmp.library")
}

// The web app's public Google OAuth client id (a browser app has no client secret) and the Drive
// API key, restricted by referrer, of the public "Shared with me" downloads. They reach the web
// build from local.properties (google.web.clientId=, google.web.apiKey=) or else the environment
// (NOTEELUS_GOOGLE_WEB_CLIENT_ID, NOTEELUS_GOOGLE_WEB_API_KEY). Without them the build still
// works and the constants are empty
abstract class WebConfigSource : DefaultTask() {
    @get:Input abstract val webClientId: Property<String>
    @get:Input abstract val webApiKey: Property<String>
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction
    fun write() {
        fun esc(s: String) = s.map { if (it == '\\' || it == '"' || it == '$') "\\$it" else "$it" }.joinToString("")
        val folder = outputDir.get().asFile.resolve("com/melanoxy/noteelus/core/drive")
        folder.mkdirs()
        folder.resolve("WebBuildConfig.kt").writeText(
            "package com.melanoxy.noteelus.core.drive\n\n" +
                "// Written by the build from local.properties or the environment\n" +
                "const val GOOGLE_WEB_CLIENT_ID = \"${esc(webClientId.get())}\"\n" +
                "const val GOOGLE_WEB_API_KEY = \"${esc(webApiKey.get())}\"\n"
        )
    }
}

val webConfigSource = tasks.register<WebConfigSource>("webConfigSource") {
    val localPropertiesFile = rootProject.file("local.properties").takeIf { it.isFile }
        ?: rootProject.projectDir.parentFile?.parentFile?.parentFile?.resolve("local.properties")?.takeIf { it.isFile }
        ?: rootProject.file("local.properties")
    fun prop(key: String) = providers.fileContents(rootProject.layout.projectDirectory.file(localPropertiesFile.absolutePath))
        .asText.map { text ->
            Properties().apply { load(text.reader()) }.getProperty(key).orEmpty().trim()
        }.filter { it.isNotEmpty() }
    webClientId.set(
        prop("google.web.clientId")
            .orElse(providers.environmentVariable("NOTEELUS_GOOGLE_WEB_CLIENT_ID").map { it.trim() })
            .orElse("")
    )
    webApiKey.set(
        prop("google.web.apiKey")
            .orElse(providers.environmentVariable("NOTEELUS_GOOGLE_WEB_API_KEY").map { it.trim() })
            .orElse("")
    )
    outputDir.set(layout.buildDirectory.dir("generated/webConfig/kotlin"))
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(projects.core.database)
            implementation(projects.core.crypto)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
        }
        desktopTest.dependencies {
            implementation(projects.testing.core)
        }
        getByName("wasmJsMain").kotlin.srcDir(webConfigSource.map { it.outputDir })
    }
}
