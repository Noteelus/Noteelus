package com.melanoxy.noteelus.data.services

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SystemAccessibilityTest {

    private val tempDir = createTempDirectory().toFile()
    private val userHome = File(tempDir, "home").apply { mkdirs() }
    private val javaHome = File(tempDir, "java").apply { mkdirs() }

    @AfterTest
    fun cleanUp() {
        tempDir.deleteRecursively()
    }

    private fun propsMap(explicit: String? = null): MutableMap<String, String> =
        mutableMapOf("user.home" to userHome.absolutePath, "java.home" to javaHome.absolutePath).apply {
            if (explicit != null) put(ASSISTIVE_TECHNOLOGIES_PROPERTY, explicit)
        }

    @Test
    fun doesNothingWhenNoAccessibilityPropertiesExist() {
        val env = propsMap()
        val warnings = mutableListOf<String>()

        val result = SystemAccessibility.sanitize(
            getProperty = env::get,
            setProperty = { k, v -> env[k] = v },
            availableProviderNames = { emptySet() },
            isClassLoadable = { false },
            logWarning = warnings::add,
        )

        assertFalse(result.propertyWritten)
        assertFalse(env.containsKey(ASSISTIVE_TECHNOLOGIES_PROPERTY))
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun keepsUserAccessBridgeUntouchedWhenProviderIsAvailable() {
        File(userHome, ".accessibility.properties").writeText(
            "assistive_technologies=com.sun.java.accessibility.AccessBridge\n",
        )
        val env = propsMap()
        val warnings = mutableListOf<String>()

        val result = SystemAccessibility.sanitize(
            getProperty = env::get,
            setProperty = { k, v -> env[k] = v },
            availableProviderNames = { setOf("com.sun.java.accessibility.AccessBridge") },
            isClassLoadable = { false },
            logWarning = warnings::add,
        )

        assertFalse(result.propertyWritten)
        assertEquals(listOf("com.sun.java.accessibility.AccessBridge"), result.kept)
        assertTrue(result.skipped.isEmpty())
        assertFalse(env.containsKey(ASSISTIVE_TECHNOLOGIES_PROPERTY))
        assertTrue(warnings.isEmpty())
    }

    @Test
    fun clearsAssistiveTechnologiesWhenUserAccessBridgeIsUnavailable() {
        File(userHome, ".accessibility.properties").writeText(
            "assistive_technologies=com.sun.java.accessibility.AccessBridge\n",
        )
        val env = propsMap()
        val warnings = mutableListOf<String>()

        val result = SystemAccessibility.sanitize(
            getProperty = env::get,
            setProperty = { k, v -> env[k] = v },
            availableProviderNames = { emptySet() },
            isClassLoadable = { false },
            logWarning = warnings::add,
        )

        assertTrue(result.propertyWritten)
        assertEquals("", env[ASSISTIVE_TECHNOLOGIES_PROPERTY])
        assertTrue(result.kept.isEmpty())
        assertEquals(listOf("com.sun.java.accessibility.AccessBridge"), result.skipped)
        assertEquals(1, warnings.size)
    }

    @Test
    fun filtersMixedListToKeepOnlyAvailableProviders() {
        File(userHome, ".accessibility.properties").writeText(
            "assistive_technologies=com.sun.java.accessibility.AccessBridge, com.missing.FakeAT\n",
        )
        val env = propsMap()

        val result = SystemAccessibility.sanitize(
            getProperty = env::get,
            setProperty = { k, v -> env[k] = v },
            availableProviderNames = { setOf("com.sun.java.accessibility.AccessBridge") },
            isClassLoadable = { false },
            logWarning = {},
        )

        assertTrue(result.propertyWritten)
        assertEquals("com.sun.java.accessibility.AccessBridge", env[ASSISTIVE_TECHNOLOGIES_PROPERTY])
        assertEquals(listOf("com.sun.java.accessibility.AccessBridge"), result.kept)
        assertEquals(listOf("com.missing.FakeAT"), result.skipped)
    }

    @Test
    fun fallsBackToJavaHomeAccessibilityPropertiesWhenUserFileIsAbsent() {
        val confDir = File(javaHome, "conf").apply { mkdirs() }
        File(confDir, "accessibility.properties").writeText(
            "assistive_technologies=org.GNOME.Accessibility.AtkWrapper\n",
        )
        val env = propsMap()

        val result = SystemAccessibility.sanitize(
            getProperty = env::get,
            setProperty = { k, v -> env[k] = v },
            availableProviderNames = { emptySet() },
            isClassLoadable = { false },
            logWarning = {},
        )

        assertTrue(result.propertyWritten)
        assertEquals("", env[ASSISTIVE_TECHNOLOGIES_PROPERTY])
        assertEquals(listOf("org.GNOME.Accessibility.AtkWrapper"), result.skipped)
    }

    @Test
    fun leavesExplicitEmptySystemPropertyUntouched() {
        File(userHome, ".accessibility.properties").writeText(
            "assistive_technologies=com.missing.FakeAT\n",
        )
        val env = propsMap(explicit = "")

        val result = SystemAccessibility.sanitize(
            getProperty = env::get,
            setProperty = { k, v -> env[k] = v },
            availableProviderNames = { emptySet() },
            isClassLoadable = { false },
            logWarning = {},
        )

        assertFalse(result.propertyWritten)
        assertEquals("", env[ASSISTIVE_TECHNOLOGIES_PROPERTY])
    }
}
