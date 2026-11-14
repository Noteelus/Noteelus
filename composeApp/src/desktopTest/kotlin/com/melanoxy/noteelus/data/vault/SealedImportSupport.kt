package com.melanoxy.noteelus.data.vault

import androidx.room3.useReaderConnection
import com.melanoxy.noteelus.data.drive.sha256Hex
import com.melanoxy.noteelus.data.services.ZipArchive
import com.melanoxy.noteelus.data.services.ZipEntry
import com.melanoxy.noteelus.data.services.zipOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import kotlin.time.Instant

// What the tests of Importer for encrypted containers (lot K6) share: a zip taken apart and put
// together again with one piece changed, and what a device holds written down, so that a refusal
// can be shown to have left everything as it was

private val EPOCH = Instant.fromEpochSeconds(1_700_000_000)

internal val SEALED_FOLDER_SUFFIXES = listOf(" (chiffré)", " (encrypted)")

// The zip's own sealed folder: its name, and what it holds by file name
internal class SealedFolderOfZip(val dir: String, val files: MutableMap<String, ByteArray>) {
    val index: JsonObject get() = Json.parseToJsonElement(files.getValue("index.json").decodeToString()).jsonObject
    val uuid: String get() = index.getValue("uuid").jsonPrimitive.content
    val keyName get() = "$uuid.nkey"
    fun names(extension: String) = files.keys.filter { it.endsWith(extension) }.sorted()

    fun editIndex(change: (MutableMap<String, kotlinx.serialization.json.JsonElement>) -> Unit) {
        val map = index.toMutableMap()
        change(map)
        files["index.json"] = Json.encodeToString(JsonObject.serializer(), JsonObject(map)).encodeToByteArray()
    }
}

private fun uuidOfIndex(bytes: ByteArray) = Json.parseToJsonElement(bytes.decodeToString()).jsonObject.getValue("uuid").jsonPrimitive.content

// The zip with only one container's folder in it
internal fun zipOfContainer(zip: ByteArray, containerUuid: String): ByteArray {
    val all = ZipArchive.of(zip).entries.filter { !it.isDirectory }.associate { it.path to it.bytes() }
    val dir = all.keys.filter { it.endsWith("/index.json") }.first { uuidOfIndex(all.getValue(it)) == containerUuid }.substringBeforeLast('/')
    return zipOf(all.filterKeys { it.startsWith("$dir/") }.map { (path, bytes) -> ZipEntry(path, bytes, EPOCH) })
}

// Every entry of the zip, the files of its sealed folder (the first, or the container's whose uuid is
// given) given to edit
internal fun editedZip(zip: ByteArray, containerUuid: String? = null, edit: SealedFolderOfZip.() -> Unit): ByteArray {
    val all = ZipArchive.of(zip).entries.filter { !it.isDirectory }.associate { it.path to it.bytes() }
    val indexPath = all.keys.filter { it.endsWith("/index.json") }.first { containerUuid == null || uuidOfIndex(all.getValue(it)) == containerUuid }
    val dir = indexPath.substringBeforeLast('/')
    val inside = all.filterKeys { it.startsWith("$dir/") }.mapKeys { it.key.substringAfter("$dir/") }.toMutableMap()
    val folder = SealedFolderOfZip(dir, inside)
    folder.edit()
    val rest = all.filterKeys { !it.startsWith("$dir/") }
    return zipOf(rest.map { (path, bytes) -> ZipEntry(path, bytes, EPOCH) } + folder.files.map { (name, bytes) -> ZipEntry("${folder.dir}/$name", bytes, EPOCH) })
}

// A key file read as another version wrote it: its « v » changed and its sum made again, as only
// someone who knows the format can
internal fun keyFileOfVersion(keyFile: String, version: Int): String {
    val changed = keyFile.replace("\"v\":1", "\"v\":$version")
    val body = changed.substringBefore(",\"check\":\"")
    val check = Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(body.encodeToByteArray()))
    return "$body,\"check\":\"$check\"}"
}

// What a device holds, for « exactly as it was »: the rows of the tables a container touches, their
// uuids, and every file of the data folder but the database's own (which a read may touch)
internal class DeviceSnapshot(val counts: Map<String, Int>, val uuids: Map<String, Set<String>>, val files: Map<String, String>) {
    override fun equals(other: Any?) = other is DeviceSnapshot && counts == other.counts && uuids == other.uuids && files == other.files
    override fun hashCode() = counts.hashCode()
    override fun toString() = "counts $counts files ${files.keys.sorted()} uuids ${uuids.mapValues { it.value.size }}"
}

internal suspend fun VaultFixture.snapshot(): DeviceSnapshot {
    val tables = listOf("container", "folder", "note", "containerKey", "sealedSync", "sealedConflict", "driveDeleteForGood", "noteSync", "folderSync", "containerSync")
    val counts = mutableMapOf<String, Int>()
    val uuids = mutableMapOf<String, Set<String>>()
    database.useReaderConnection { connection ->
        for (table in tables) counts[table] = connection.usePrepared("SELECT COUNT(*) FROM $table") { it.step(); it.getLong(0).toInt() }
        for (table in listOf("container", "folder", "note")) {
            uuids[table] = connection.usePrepared("SELECT uuid FROM $table") { statement -> buildSet { while (statement.step()) add(statement.getText(0)) } }
        }
    }
    val files = folder.walkTopDown().filter { it.isFile }.map { it.relativeTo(folder).path }.filter { !it.startsWith("database") }
        .associateWith { sha256Hex(File(folder, it).readBytes().toString(Charsets.ISO_8859_1)) }
    return DeviceSnapshot(counts, uuids, files)
}

// The names under sealed/ and the plain files: what the data folder holds of containers
internal fun VaultFixture.dataFiles(): List<String> =
    folder.walkTopDown().filter { it.isFile }.map { it.relativeTo(folder).path }.filter { !it.startsWith("database") }.sorted().toList()

internal fun jsonArrayOf(values: List<String>) = JsonArray(values.map { JsonPrimitive(it) })

internal fun JsonObject.strings(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.content }
