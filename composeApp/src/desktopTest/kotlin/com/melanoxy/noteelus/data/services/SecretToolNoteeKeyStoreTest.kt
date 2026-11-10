package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.notee.NoteeKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SecretToolNoteeKeyStoreTest {

    // A secret-tool that answers each command with the next result, and keeps what it was given
    private class FakeSecretTool(vararg val results: CommandResult) : CommandRunner {
        val commands = mutableListOf<List<String>>()
        val inputs = mutableListOf<String>()
        override fun run(command: List<String>, input: String): CommandResult {
            commands.add(command)
            inputs.add(input)
            return results.getOrElse(commands.size - 1) { CommandResult(0, "", "") }
        }
    }

    private val service = "com.melanoxy.noteelus.keys"
    private val github = NoteeKey("api.github.com", "ghp_secret\nwith a line break")

    @Test
    fun aKeyIsSavedInPlaceOfTheOneOfItsNameAndItsSecretGoesOnlyToStandardInput() {
        val tool = FakeSecretTool()
        SecretToolNoteeKeyStore(tool).save("GitHub", github)

        assertEquals(
            listOf(
                listOf("secret-tool", "clear", "--", "service", service, "name", "github"),
                listOf("secret-tool", "store", "--label=Noteelus github", "--", "service", service, "name", "github", "host", "api.github.com"),
            ),
            tool.commands,
        )
        assertEquals(listOf("", noteeKeyText(github)), tool.inputs)
        tool.commands.flatten().forEach { argument -> assertFalse("ghp_secret" in argument, argument) }
    }

    @Test
    fun aKeyIsReadByItsNameInSmallLetters() {
        val tool = FakeSecretTool(CommandResult(0, noteeKeyText(github), ""))
        val key = SecretToolNoteeKeyStore(tool).keyOf("GITHUB")

        assertEquals(listOf(listOf("secret-tool", "lookup", "--", "service", service, "name", "github")), tool.commands)
        assertEquals("api.github.com", key?.host)
        assertEquals(github.secret, key?.secret)
    }

    // secret-tool ends what it writes with a line break when it writes to a terminal
    @Test
    fun aLineBreakAfterTheTextIsNotPartOfTheKey() {
        val tool = FakeSecretTool(CommandResult(0, noteeKeyText(github) + "\n", ""))
        assertEquals(github.secret, SecretToolNoteeKeyStore(tool).keyOf("github")?.secret)
    }

    @Test
    fun aKeyThatIsNotThereOrCannotBeReadIsNull() {
        assertNull(SecretToolNoteeKeyStore(FakeSecretTool(CommandResult(1, "", ""))).keyOf("github"))
        assertNull(SecretToolNoteeKeyStore(FakeSecretTool(CommandResult(0, "", ""))).keyOf("github"))
        assertNull(SecretToolNoteeKeyStore(FakeSecretTool(CommandResult(0, "ghp_written_by_hand", ""))).keyOf("github"))
        assertNull(SecretToolNoteeKeyStore(FakeSecretTool(CommandResult(-1, noteeKeyText(github), ""))).keyOf("github"))
    }

    @Test
    fun aKeyIsDeletedByItsNameInSmallLetters() {
        val tool = FakeSecretTool()
        SecretToolNoteeKeyStore(tool).delete("GitHub")
        assertEquals(listOf(listOf("secret-tool", "clear", "--", "service", service, "name", "github")), tool.commands)
    }

    // A name is typed in a note: it stays one argument, after the --, so even -h is no option
    @Test
    fun aNameIsAlwaysOneArgumentAndNeverAnOption() {
        val tool = FakeSecretTool()
        val store = SecretToolNoteeKeyStore(tool)
        store.keyOf("-h")
        store.keyOf("a name \"with\" 'quotes'; rm -rf ~")
        assertEquals(listOf("secret-tool", "lookup", "--", "service", service, "name", "-h"), tool.commands[0])
        assertEquals("a name \"with\" 'quotes'; rm -rf ~", tool.commands[1].last())
    }

    // secret-tool 0.21.4 writes the attributes of the items it finds on its standard error, and
    // their label and their value on its standard output. This is modelled on what it wrote from a
    // real keyring, with the order of the attributes changed on purpose
    @Test
    fun theKeysAreListedFromTheAttributesInTheOrderOfTheirNames() {
        val output = """
            [/1]
            label = Noteelus github
            secret = ${noteeKeyText(github)}
            created = 2026-11-10 18:30:00
            modified = 2026-11-10 18:30:00
            [/2]
            label = Noteelus meteo
            secret = ${noteeKeyText(NoteeKey("api.open-meteo.com", "m"))}
            created = 2026-11-10 18:30:00
            modified = 2026-11-10 18:30:00
        """.trimIndent() + "\n"
        val errors = """
            attribute.service = com.melanoxy.noteelus.keys
            attribute.name = meteo
            attribute.host = api.open-meteo.com
            attribute.host = api.github.com
            attribute.service = com.melanoxy.noteelus.keys
            attribute.name = github
        """.trimIndent() + "\n"
        val tool = FakeSecretTool(CommandResult(0, output, errors))

        assertEquals(
            listOf(NoteeKeyInfo("github", "api.github.com"), NoteeKeyInfo("meteo", "api.open-meteo.com")),
            SecretToolNoteeKeyStore(tool).keys(),
        )
        assertEquals(listOf(listOf("secret-tool", "search", "--all", "--", "service", service)), tool.commands)
    }

    @Test
    fun noKeyIsListedWhenTheSearchFails() {
        val errors = "attribute.name = github\nattribute.host = api.github.com\n"
        assertEquals(emptyList(), SecretToolNoteeKeyStore(FakeSecretTool(CommandResult(1, "", errors))).keys())
        assertEquals(emptyList(), SecretToolNoteeKeyStore(FakeSecretTool(CommandResult(0, "", ""))).keys())
    }

    @Test
    fun anItemWithoutANameOrAHostIsNotListed() {
        val errors = "attribute.service = s\nattribute.name = github\nattribute.service = s\nattribute.host = h\n"
        assertEquals(emptyList(), SecretToolNoteeKeyStore(FakeSecretTool(CommandResult(0, "", errors))).keys())
    }

    // What a command gives can be a secret: it is never printed
    @Test
    fun aCommandResultNeverShowsWhatItHolds() {
        val text = CommandResult(0, "ghp_output_secret", "ghp_error_secret").toString()
        assertFalse("ghp_output_secret" in text, text)
        assertFalse("ghp_error_secret" in text, text)
        assertTrue("0" in text, text)
    }
}
