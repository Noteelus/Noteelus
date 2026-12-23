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
