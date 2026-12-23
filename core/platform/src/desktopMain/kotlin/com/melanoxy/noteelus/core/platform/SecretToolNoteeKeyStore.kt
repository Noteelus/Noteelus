package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.core.notee.NoteeKey

// The service of the api keys. The Drive sign-in keeps its token under a service of its own, so that
// the list of keys never shows it and no note can ask for it
const val NOTEE_KEYS_SERVICE = "com.melanoxy.noteelus.keys"

// The keys of a Linux desktop, in its Secret Service (GNOME Keyring, KWallet) through libsecret's
// secret-tool. Each key is one item with the attributes service, name and host. Its value is the
// key as noteeKeyText writes it, host and secret, given on standard input, never on the command
// line, which any process can read. The host a key is sent to is the one in that value; the host
// attribute is only for the list. Listing runs secret-tool search, which writes every secret on its
// standard output: only the attribute lines are read from it, and the rest is dropped at once.
// A store that fails keeps nothing, says nothing and throws nothing: a key not saved is a key not listed
class SecretToolNoteeKeyStore(
    private val runner: CommandRunner = ProcessCommandRunner(),
    internal val service: String = NOTEE_KEYS_SERVICE,
    internal val fallback: NoteeKeyStore? = null,
) : NoteeKeyStore {

    override fun keyOf(name: String): NoteeKey? {
        val result = secretTool("lookup", "--", "service", service, "name", name.lowercase())
        if (result.exitCode == 0) {
            noteeKeyOfText(result.output.trim())?.let { return it }
        }
        return fallback?.keyOf(name)
    }

    override fun keys(): List<NoteeKeyInfo> {
        val primary = items()
        val secondary = fallback?.keys().orEmpty()
        return (primary + secondary).distinctBy { it.name }.sortedBy { it.name }
    }

    // The new item is stored first, and replaces the one of the same attributes. Only once it is
    // stored, the items that the name had for another host are cleared, so that a key that cannot be
    // stored never costs the one it had. If secret-tool fails (e.g. daemon absent), falls back to
    // the encrypted Linux file store when configured.
    override fun save(name: String, key: NoteeKey): Boolean {
        val small = name.lowercase()
        val oldHosts = items().filter { it.name == small && it.host != key.host }.map { it.host }.distinct()
        val stored = run(
            listOf("secret-tool", "store", "--label=Noteelus $small", "--", "service", service, "name", small, "host", key.host),
            noteeKeyText(key),
        )
        if (stored.exitCode != 0) {
            return fallback?.save(name, key) ?: false
        }
        oldHosts.forEach { host -> secretTool("clear", "--", "service", service, "name", small, "host", host) }
        runCatching { fallback?.delete(name) }
        return true
    }

    override fun delete(name: String) {
        secretTool("clear", "--", "service", service, "name", name.lowercase())
        runCatching { fallback?.delete(name) }
    }

    // secret-tool writes the attributes of each item on its standard error, and its label and its
    // value on its standard output: the attribute lines are read wherever they are, and nothing else
    private fun items(): List<NoteeKeyInfo> {
        val result = secretTool("search", "--all", "--", "service", service)
        return if (result.exitCode == 0) secretToolItemsOf(secretToolAttributeLines(result.errors, result.output)) else emptyList()
    }

    // The arguments end with --, so that a name such as -h is never an option
    private fun secretTool(vararg arguments: String) = run(listOf("secret-tool") + arguments, "")

    private fun run(command: List<String>, input: String) = try {
        runner.run(command, input)
    } catch (_: Exception) {
        CommandResult(-1, "", "")
    }
}

// Only the attribute lines of what secret-tool search wrote, as attribute.name = github
internal fun secretToolAttributeLines(vararg texts: String): String =
    texts.flatMap { it.lines() }.filter { it.startsWith("attribute.") }.joinToString("\n")

// The items in the attribute lines: each writes its attributes one after the other, so an item
// ends where one of its attributes comes again
internal fun secretToolItemsOf(text: String): List<NoteeKeyInfo> {
    val items = mutableListOf<MutableMap<String, String>>()
    text.lines().forEach { line ->
        if (!line.startsWith("attribute.")) return@forEach
        val parts = line.removePrefix("attribute.").split(" = ", limit = 2)
        if (parts.size != 2) return@forEach
        if (items.isEmpty() || parts[0] in items.last()) items.add(mutableMapOf())
        items.last()[parts[0]] = parts[1]
    }
    return items.mapNotNull { item -> NoteeKeyInfo(item["name"] ?: return@mapNotNull null, item["host"] ?: return@mapNotNull null) }
}
