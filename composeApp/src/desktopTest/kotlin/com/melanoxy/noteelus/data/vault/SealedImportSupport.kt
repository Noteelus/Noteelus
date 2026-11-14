package com.melanoxy.noteelus.data.vault

import androidx.room3.useReaderConnection
import com.melanoxy.noteelus.data.drive.sha256Hex
import com.melanoxy.noteelus.data.local.domain.model.NotePlace
import com.melanoxy.noteelus.data.services.ZipArchive
import com.melanoxy.noteelus.data.services.storageFileName
import kotlin.test.assertTrue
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

// What a device holds, for « exactly as it was »: EVERY row of EVERY table of the database, whole
// (the check of K6: the first version counted ten tables), every file of the data folder by its sum
// and every folder (an empty sealed/<uuid>/ left shows), the database's own files left out (a read
// may touch them)
internal class DeviceSnapshot(val rows: Map<String, List<String>>, val files: Map<String, String>, val folders: Set<String>) {
    override fun equals(other: Any?) = other is DeviceSnapshot && rows == other.rows && files == other.files && folders == other.folders
    override fun hashCode() = files.hashCode()
    override fun toString() = "rows ${rows.mapValues { it.value.size }.filterValues { it > 0 }} files ${files.keys.sorted()} folders ${folders.sorted()}"
}

internal suspend fun VaultFixture.snapshot(): DeviceSnapshot {
    val rows = mutableMapOf<String, List<String>>()
    database.useReaderConnection { connection ->
        val tables = connection.usePrepared("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'") { statement ->
            buildList { while (statement.step()) add(statement.getText(0)) }
        }
        for (table in tables) {
            rows[table] = connection.usePrepared("SELECT * FROM \"$table\"") { statement ->
                val columns = statement.getColumnCount()
                buildList {
                    while (statement.step()) add((0 until columns).joinToString("|") { i ->
                        when {
                            statement.isNull(i) -> "null"
                            statement.getColumnType(i) == 4 -> statement.getBlob(i).joinToString("") { "%02x".format(it) }
                            else -> statement.getText(i)
                        }
                    })
                }.sorted()
            }
        }
    }
    val all = folder.walkTopDown().filter { it != folder }.filter { !it.relativeTo(folder).path.startsWith("database") }.toList()
    val files = all.filter { it.isFile }.map { it.relativeTo(folder).path }
        .associateWith { sha256Hex(File(folder, it).readBytes().toString(Charsets.ISO_8859_1)) }
    val folders = all.filter { it.isDirectory }.map { it.relativeTo(folder).path }.toSet()
    return DeviceSnapshot(rows, files, folders)
}

// The names under sealed/ and the plain files: what the data folder holds of containers
internal fun VaultFixture.dataFiles(): List<String> =
    folder.walkTopDown().filter { it.isFile }.map { it.relativeTo(folder).path }.filter { !it.startsWith("database") }.sorted().toList()

internal fun jsonArrayOf(values: List<String>) = JsonArray(values.map { JsonPrimitive(it) })

internal fun JsonObject.strings(key: String) = getValue(key).jsonArray.map { it.jsonPrimitive.content }

// An encrypted container exported and what it held, for the tests of the zip and of Importer
internal class Exported(
    val zip: ByteArray,
    val containerId: Long,
    val containerUuid: String,
    val recoveryKey: String,
    // stored name to bytes
    val files: Map<String, ByteArray>,
)

// On a device: « Travail » in clear, and the container encrypted with a folder, two notes in it (one
// a favourite, each naming a picture), one directly in it and one in the Corbeille. The zip is
// « Tout exporter »'s
internal suspend fun exportedFrom(device: VaultFixture, marker: String, name: String = "Coffre"): Exported {
    val plain = device.container("Travail")
    device.note(NotePlace.Container(plain), "Claire", "un texte clair")
    val containerId = device.container(name)
    val folderId = device.folder("Dossier $marker", containerId)
    val files = (1..2).associate { number ->
        val stored = storageFileName("photo$number.png")
        val bytes = "image $number $marker ".repeat(9_000 * number).encodeToByteArray()
        File(device.folder, stored).writeBytes(bytes)
        stored to bytes
    }
    val named = files.keys.toList()
    val first = device.note(NotePlace.Folder(folderId), "Titre $marker", "Le texte $marker\n![p](${named[0]})\n", isFavorite = true)
    device.note(NotePlace.Folder(folderId), "Second $marker", "deuxième $marker\n![q](${named[1]})\n")
    device.note(NotePlace.Container(containerId), "Directe $marker", "texte direct $marker")
    val trashed = device.note(NotePlace.Container(containerId), "Jetée $marker", "jeté $marker")
    device.repository.deleteNote(trashed)
    val recoveryKey = String(device.encrypt(containerId).recoveryKey.formatted())
    val uuid = checkNotNull(device.database.sealedDao().container(containerId)).uuid
    device.vault.filesDone(uuid)
    assertTrue(device.row(first)?.isFavorite == true, "the note is a favourite where it was made")
    return Exported(zipOf(device.repository.exportAllEntries("Sans titre")), containerId, uuid, recoveryKey, files)
}
