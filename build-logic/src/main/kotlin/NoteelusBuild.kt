import org.gradle.api.Project
import org.gradle.api.artifacts.MinimalExternalModuleDependency
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.provider.Provider
import org.gradle.kotlin.dsl.getByType

/** gradle/libs.versions.toml. A convention plugin cannot name it `libs` as a module's build file does */
val Project.catalog: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

fun VersionCatalog.lib(alias: String): Provider<MinimalExternalModuleDependency> =
    findLibrary(alias).orElseThrow { IllegalArgumentException("No library '$alias' in gradle/libs.versions.toml") }

fun VersionCatalog.ver(alias: String): String =
    findVersion(alias).orElseThrow { IllegalArgumentException("No version '$alias' in gradle/libs.versions.toml") }.requiredVersion

/** ":data:agenda" gives "data-agenda": the name of the module's jars, which no other module has */
val Project.moduleArchiveName: String
    get() = path.removePrefix(":").replace(':', '-')

/** ":data:agenda" gives "com.melanoxy.noteelus.data.agenda": the module's Android namespace */
val Project.moduleNamespace: String
    get() = "com.melanoxy.noteelus." + path.removePrefix(":").replace(':', '.').lowercase()

/** The JavaFX modules the videos need */
val javaFxModules = listOf("base", "graphics", "media")

/** The build of JavaFX for the machine that builds the app: each of its jars holds the natives of one platform */
val javaFxPlatform: String = run {
    val os = System.getProperty("os.name").lowercase()
    val isArm = System.getProperty("os.arch").let { it == "aarch64" || it == "arm64" }
    when {
        "mac" in os -> if (isArm) "mac-aarch64" else "mac"
        "win" in os -> "win"
        else -> if (isArm) "linux-aarch64" else "linux"
    }
}
