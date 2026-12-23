import org.gradle.plugin.use.PluginDependency

plugins {
    `kotlin-dsl`
}

// The Gradle plugins the conventions apply, at the versions of gradle/libs.versions.toml. A plugin
// is published under the marker "<id>:<id>.gradle.plugin:<version>", so its alias is enough
fun marker(plugin: Provider<PluginDependency>) =
    plugin.map { "${it.pluginId}:${it.pluginId}.gradle.plugin:${it.version}" }

dependencies {
    implementation(marker(libs.plugins.kotlinMultiplatform))
    implementation(marker(libs.plugins.androidMultiplatformLibrary))
    implementation(marker(libs.plugins.composeMultiplatform))
    implementation(marker(libs.plugins.composeCompiler))
    implementation(marker(libs.plugins.ksp))
    implementation(marker(libs.plugins.room))
    // Applied by the modules themselves, and here so that their versions too come from the catalog
    implementation(marker(libs.plugins.androidApplication))
    implementation(marker(libs.plugins.kotlin.serialization))
}
