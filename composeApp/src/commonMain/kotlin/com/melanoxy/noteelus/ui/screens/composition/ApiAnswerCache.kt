package com.melanoxy.noteelus.ui.screens.composition

import com.melanoxy.noteelus.data.services.FileStorageManager
import com.melanoxy.noteelus.core.notee.NoteeJsonResult
import com.melanoxy.noteelus.core.notee.readNoteeJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

// One entry in api-answers-<noteId>.json: the answer text and when it arrived, never the request
@Serializable
private data class SavedApiAnswer(
    val at: Long,
    val json: String,
)

private val cacheJson = Json { ignoreUnknownKeys = true }

internal fun apiAnswersFileName(noteId: Long): String = "api-answers-$noteId.json"

// Keeps the last good answer of each api of a saved note on the device so that opening the note
// again shows its values without asking the network or the key store
// keepsOnDisk is false for a note of an encrypted container: its answers are never written in
// clear, and stay in memory until its lock (docs/design/encrypted-containers.md, §3)
internal class ApiAnswerCache(
    private val storage: FileStorageManager,
    private val keepsOnDisk: suspend (Long) -> Boolean = { true },
) {
    // One lock for all file reads and writes so that concurrent answers in a note never drop one
    private val mutex = Mutex()
    private val loadedNotes = mutableSetOf<Long>()

    private fun filePath(noteId: Long): String = "${storage.getStoragePath()}/${apiAnswersFileName(noteId)}"

    // Reads the file of noteId and puts its good answers into apiAnswers, without replacing any
    // answer already received in this run
    suspend fun loadInto(noteId: Long, apiAnswers: MutableStateFlow<Map<String, NoteeApiAnswer>>) {
        withContext(Dispatchers.Default) {
            mutex.withLock {
                val loaded = readUnlocked(noteId)
                loadedNotes += noteId
                if (loaded.isNotEmpty()) {
                    apiAnswers.update { answers -> loaded + answers }
                }
            }
        }
    }

    // Updates apiAnswers with read, keeping the last good data and JSON when a refresh fails, and
    // writes the whole file of the note after a good answer before the pane sees the new state
    suspend fun recordAnswer(
        note: String,
        name: String,
        read: NoteeApiAnswer,
        apiAnswers: MutableStateFlow<Map<String, NoteeApiAnswer>>,
    ) {
        val key = apiKeyOf(note, name)
        val noteId = note.toLongOrNull()
        if (noteId == null || read.json == null) {
            apiAnswers.update { answers -> answers + (key to read.keepingLastData(answers[key])) }
            return
        }
        withContext(Dispatchers.Default) {
            mutex.withLock {
                if (noteId !in loadedNotes) {
                    val loaded = readUnlocked(noteId)
                    loadedNotes += noteId
                    if (loaded.isNotEmpty()) {
                        apiAnswers.update { answers -> loaded + answers }
                    }
                }
                val nextAnswers = apiAnswers.value + (key to read)
                writeUnlocked(noteId, nextAnswers)
                apiAnswers.update { answers -> answers + (key to read.keepingLastData(answers[key])) }
            }
        }
    }

    // An unreadable or missing file is treated as empty and replaced at the next good answer
    private suspend fun readUnlocked(noteId: Long): Map<String, NoteeApiAnswer> {
        if (!keepsOnDisk(noteId)) return emptyMap()
        val text = try {
            storage.readFile(filePath(noteId))?.decodeToString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return emptyMap()

        val decoded = try {
            cacheJson.decodeFromString<Map<String, SavedApiAnswer>>(text)
        } catch (e: Exception) {
            return emptyMap()
        }

        val note = noteId.toString()
        return buildMap {
            for ((name, saved) in decoded) {
                val parsed = readNoteeJson(saved.json)
                if (parsed is NoteeJsonResult.Value) {
                    put(
                        apiKeyOf(note, name),
                        NoteeApiAnswer(
                            data = parsed.data,
                            problem = null,
                            json = saved.json,
                            receivedAt = saved.at,
                        )
                    )
                }
            }
        }
    }

    // Writes all good answers held for noteId into its file; a failed write is swallowed so the
    // answer still shows in the pane
    private suspend fun writeUnlocked(noteId: Long, answers: Map<String, NoteeApiAnswer>) {
        if (!keepsOnDisk(noteId)) return
        val prefix = "$noteId:"
        val entries = buildMap {
            for ((key, answer) in answers) {
                if (key.startsWith(prefix)) {
                    val name = key.removePrefix(prefix)
                    val json = answer.json
                    val receivedAt = answer.receivedAt
                    if (name.isNotEmpty() && json != null && receivedAt != null) {
                        put(name, SavedApiAnswer(at = receivedAt, json = json))
                    }
                }
            }
        }
        try {
            val bytes = cacheJson.encodeToString(entries).encodeToByteArray()
            storage.saveFileNamed(apiAnswersFileName(noteId), bytes)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A failed write leaves the answer shown in the pane for this run
        }
    }
}

// A failed refresh keeps the data and saved text of the last good answer
private fun NoteeApiAnswer.keepingLastData(previous: NoteeApiAnswer?): NoteeApiAnswer =
    if (data != null || previous == null) this
    else NoteeApiAnswer(previous.data, problem, problemArgs, previous.json, previous.receivedAt)
