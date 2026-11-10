package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.notee.NoteeKey

private const val SERVICE = "com.melanoxy.noteelus.keys"

// The keys of a Linux desktop, in its Secret Service (GNOME Keyring, KWallet) through libsecret's
// secret-tool. Each key is one item with the attributes service, name and host. Its value is the
// key as noteeKeyText writes it, host and secret, given on standard input, never on the command
// line, which any process can read. The host a key is sent to is the one in that value; the host
// attribute is only for the list, which so reads no secret.
// A store that fails keeps nothing and says nothing: a key not saved is a key not listed
class SecretToolNoteeKeyStore(private val runner: CommandRunner = ProcessCommandRunner()) : NoteeKeyStore {

    override fun keyOf(name: String): NoteeKey? {
        val result = secretTool("lookup", "--", "service", SERVICE, "name", name.lowercase())
        return if (result.exitCode == 0) noteeKeyOfText(result.output.trim()) else null
    }

    // secret-tool writes the attributes of each item on its standard error, and its label and its
    // value on its standard output: the attributes are read wherever they are
    override fun keys(): List<NoteeKeyInfo> {
        val result = secretTool("search", "--all", "--", "service", SERVICE)
        return if (result.exitCode == 0) secretToolKeysOf(result.errors + "\n" + result.output) else emptyList()
    }

    // The item of the name goes first: its host may change, and an item of other attributes would
    // stay beside the new one
    override fun save(name: String, key: NoteeKey) {
        delete(name)
        val small = name.lowercase()
        runner.run(
            listOf("secret-tool", "store", "--label=Noteelus $small", "--", "service", SERVICE, "name", small, "host", key.host),
            noteeKeyText(key),
        )
    }

    override fun delete(name: String) {
        secretTool("clear", "--", "service", SERVICE, "name", name.lowercase())
    }

    // The arguments end with --, so that a name such as -h is never an option
    private fun secretTool(vararg arguments: String) = runner.run(listOf("secret-tool") + arguments, "")
}

// The keys in what secret-tool search wrote: each item writes its attribute lines one after the
// other, as attribute.name = github, so an item ends where one of its attributes comes again
internal fun secretToolKeysOf(text: String): List<NoteeKeyInfo> {
    val items = mutableListOf<MutableMap<String, String>>()
    text.lines().forEach { line ->
        if (!line.startsWith("attribute.")) return@forEach
        val parts = line.removePrefix("attribute.").split(" = ", limit = 2)
        if (parts.size != 2) return@forEach
        if (items.isEmpty() || parts[0] in items.last()) items.add(mutableMapOf())
        items.last()[parts[0]] = parts[1]
    }
    return items
        .mapNotNull { item -> NoteeKeyInfo(item["name"] ?: return@mapNotNull null, item["host"] ?: return@mapNotNull null) }
        .distinctBy { it.name }
        .sortedBy { it.name }
}
