package com.melanoxy.noteelus.core.platform

import java.io.File
import java.util.Properties
import java.util.ServiceLoader
import javax.accessibility.AccessibilityProvider

internal const val ASSISTIVE_TECHNOLOGIES_PROPERTY = "javax.accessibility.assistive_technologies"

/**
 * Prevents `java.awt.Toolkit.loadAssistiveTechnologies()` from throwing a fatal `AWTError` when
 * the user's or JDK's `accessibility.properties` (or `-Djavax.accessibility.assistive_technologies`)
 * names a provider or class absent from the bundled runtime.
 *
 * IMPORTANT: Never reference `java.awt.Toolkit`, `javax.swing.UIManager`, or
 * `java.awt.GraphicsEnvironment` here so `Toolkit` static initialization cannot run prematurely.
 */
object SystemAccessibility {

    data class SanitizeResult(
        val rawValue: String?,
        val kept: List<String>,
        val skipped: List<String>,
        val propertyWritten: Boolean,
    )

    fun sanitizeAtStart(): SanitizeResult = runCatching {
        sanitize()
    }.getOrElse {
        SanitizeResult(rawValue = null, kept = emptyList(), skipped = emptyList(), propertyWritten = false)
    }

    internal fun sanitize(
        getProperty: (String) -> String? = System::getProperty,
        setProperty: (String, String) -> Unit = { key, value -> System.setProperty(key, value) },
        availableProviderNames: () -> Set<String> = ::loadAvailableProviderNames,
        isClassLoadable: (String) -> Boolean = ::isAssistiveClassLoadable,
        logWarning: (String) -> Unit = { System.err.println(it) },
    ): SanitizeResult {
        val raw = resolveAssistiveTechnologiesValue(getProperty)
        if (raw.isNullOrBlank()) {
            return SanitizeResult(rawValue = raw, kept = emptyList(), skipped = emptyList(), propertyWritten = false)
        }

        val names = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) {
            return SanitizeResult(rawValue = raw, kept = emptyList(), skipped = emptyList(), propertyWritten = false)
        }

        val providers = runCatching { availableProviderNames() }.getOrDefault(emptySet())
        val kept = ArrayList<String>(names.size)
        val skipped = ArrayList<String>()
        for (name in names) {
            if (name in providers || runCatching { isClassLoadable(name) }.getOrDefault(false)) {
                kept += name
            } else {
                skipped += name
            }
        }

        if (skipped.isEmpty()) {
            return SanitizeResult(rawValue = raw, kept = kept, skipped = emptyList(), propertyWritten = false)
        }

        val replacement = kept.joinToString(",")
        setProperty(ASSISTIVE_TECHNOLOGIES_PROPERTY, replacement)
        logWarning(
            "Noteelus: skipped unavailable assistive technologies (${skipped.joinToString(", ")}); " +
                "$ASSISTIVE_TECHNOLOGIES_PROPERTY set to \"$replacement\"",
        )
        return SanitizeResult(rawValue = raw, kept = kept, skipped = skipped, propertyWritten = true)
    }

    private fun resolveAssistiveTechnologiesValue(getProperty: (String) -> String?): String? {
        getProperty(ASSISTIVE_TECHNOLOGIES_PROPERTY)?.let { return it }

        val props = Properties()
        val sep = File.separator
        val userHome = getProperty("user.home")
        if (!userHome.isNullOrBlank()) {
            val userProps = File(userHome + sep + ".accessibility.properties")
            runCatching {
                if (userProps.isFile) {
                    userProps.inputStream().use { props.load(it) }
                }
            }
        }
        if (props.isEmpty) {
            val javaHome = getProperty("java.home")
            if (!javaHome.isNullOrBlank()) {
                val confProps = File(javaHome + sep + "conf" + sep + "accessibility.properties")
                runCatching {
                    if (confProps.isFile) {
                        confProps.inputStream().use { props.load(it) }
                    }
                }
            }
        }
        return props.getProperty("assistive_technologies")
    }

    private fun loadAvailableProviderNames(): Set<String> {
        val loader = ServiceLoader.load(AccessibilityProvider::class.java, ClassLoader.getSystemClassLoader())
        val iterator = loader.iterator()
        val names = LinkedHashSet<String>()
        while (true) {
            val hasNext = try {
                iterator.hasNext()
            } catch (_: Throwable) {
                false
            }
            if (!hasNext) break
            val providerName = try {
                iterator.next().name
            } catch (_: Throwable) {
                null
            }
            if (!providerName.isNullOrBlank()) {
                names += providerName
            }
        }
        return names
    }

    private fun isAssistiveClassLoadable(name: String): Boolean = try {
        Class.forName(name, false, ClassLoader.getSystemClassLoader())
        true
    } catch (_: Throwable) {
        false
    }
}
