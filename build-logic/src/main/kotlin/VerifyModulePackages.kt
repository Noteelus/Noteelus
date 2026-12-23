import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction

/**
 * The one rule of the modules' packages: a Kotlin file's package is the folder it is in, and it
 * starts with its module's own package. Reading a package then tells which module a file is in,
 * and no two modules can declare the same package.
 */
@CacheableTask
abstract class VerifyModulePackages : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    /** The package every file of the module starts with: "com.melanoxy.noteelus.core.common" */
    @get:Input
    abstract val modulePackage: Property<String>

    /** Packages kept under an older name because something outside the app knows them by it */
    @get:Input
    abstract val keptPackages: ListProperty<String>

    @get:Internal
    abstract val sourceFolder: DirectoryProperty

    @get:OutputFile
    abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val src = sourceFolder.get().asFile
        val own = modulePackage.get()
        val kept = keptPackages.get()
        val wrong = sources.files.sorted().mapNotNull { file ->
            // src/<source set>/kotlin/a/b/File.kt stands for the package a.b
            val path = file.relativeTo(src).invariantSeparatorsPath
            val folder = path.split('/').drop(2).dropLast(1).joinToString(".")
            val declared = file.useLines { lines ->
                lines.firstOrNull { it.startsWith("package ") }?.removePrefix("package ")?.trim().orEmpty()
            }
            when {
                declared != folder -> "$path: package $declared, in the folder of $folder"
                declared == own || declared.startsWith("$own.") || declared in kept -> null
                else -> "$path: package $declared is outside the module's package $own"
            }
        }
        if (wrong.isNotEmpty()) {
            throw GradleException("${wrong.size} files are not in their module's package:\n" + wrong.joinToString("\n"))
        }
        report.get().asFile.writeText("${sources.files.size} files, all in $own\n")
    }
}
