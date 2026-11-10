## Task api-cache: keep the last answer of each api across restarts

Today CompositionViewModel keeps the answers of the api boxes only in `apiAnswers` (a MutableStateFlow keyed by `apiKeyOf(note, name)`, where `note` is `editorState.noteId.toString()`), so after a restart every api shows "…" until ↻ is tapped. Keep the last good answer on the device.

### Files you may change
- composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/ui/screens/composition/CompositionViewModel.kt
- composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/data/services/FileStorageManager.kt (one new method, see rule 4)
- the three implementations: composeApp/src/{desktopMain,androidMain,iosMain}/kotlin/com/melanoxy/noteelus/data/services/FileStorageManagerImpl.kt
- composeApp/src/desktopTest/kotlin/com/melanoxy/noteelus/data/services/InMemoryFileStorageManager.kt (implement the new method)
- New: composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/ui/screens/composition/ApiAnswerCache.kt (the file format and its read/write, if you want it out of the view model)
- New: composeApp/src/desktopTest/kotlin/com/melanoxy/noteelus/ui/screens/composition/ApiCacheTest.kt

Do not touch: the note syntax or parser, the UI components, strings, themes, the database, NoteRepository, any other test. The pane shows no time today (the "answer received" text has none) and you add none: the time is only saved.

### Facts already checked in the code
- CompositionViewModel already has `private val fileStorageManager: FileStorageManager by inject()` (Koin). Use it.
- `FileStorageManager.saveFile` stores under a RANDOM name (`storageFileName`), so it cannot rewrite one file per note. `readFile(path)` takes a full path; the stable path is `"${getStoragePath()}/<name>"` (CrashLog.kt does this). The three real `readFile` throw an Exception on failure and return null when the file is absent.
- `ask(...)` in the view model: `answerOf(fetch)` turns the fetch into a NoteeApiAnswer; on a good answer `readNoteeJson(fetch.text)` gives `NoteeJsonResult.Value(data)`. The final `apiAnswers.update` keeps `answers[key]?.data` when the new answer has none (a failed refresh keeps the last good data).
- The editor state has `noteId: Long?` (null is a draft) and `noteEditorSession.editorStateFlow`. There is no uuid in the editor state, and the cache is per device: use the Long note id (say so in Decisions).
- `compositionItemsOf` builds the Api item with `status = Answered` when an answer has no problem.
- Tests: `EditorTestApp` (desktopTest/.../ui/screens/editor/EditorTestApp.kt) has `apiFetcher` (RecordingApiFetcher: `answers[host] = json`, `offline`, `errors`, `requests`), `keyStore` (InMemoryNoteeKeyStore, with `secretsRead`), `fileStorageManager` (InMemoryFileStorageManager, registered in Koin, with `files`), `folder(...)`, `clickNote`, `ui { }`, `waitUntil`, `renderedItems`. RenderedPaneTest.kt shows how to open a note, press ↻ (`ask`) and read the pane (`assertPaneShows`, `shown()`), e.g. the test aNoteIsReadWithoutTheSecretsOfItsKeys. Do not edit EditorTestApp: for a "restart", build a second `CompositionViewModel(apiFetcher = app.apiFetcher, keys = app.keyStore)` in the test (Koin is already started by the app) and collect its `compositionUiState.compositionItemListStateFlow`.

### Rules
1. After a successful answer (the JSON was read), save its JSON text and the time it was received (epoch millis, `Clock.System.now().toEpochMilliseconds()`), per note id and api name (name in lower case, as `apiKeyOf`). A draft (noteId null) is never saved.
2. When a note becomes the open one (noteId changes to a non-null value, including at start), read its file off the main thread and put its answers into `apiAnswers` (parse the saved text with `readNoteeJson`; a saved answer that does not parse as a value is dropped). Never replace an answer already in `apiAnswers`. Nothing is asked again: no fetch, and no secret read, until ↻ is tapped. The api box then shows "answer received" as it does after an answer.
3. Never saved: the request, its headers, a key, a failed answer. A failed refresh keeps the last good answer (as today) and does not touch the file.
4. Storage: one small JSON file per note, named `api-answers-<noteId>.json`, in the app data folder. Add to `FileStorageManager` one method `suspend fun saveFileNamed(fileName: String, data: ByteArray): String` that writes exactly `<storage folder>/<fileName>` replacing any file; it refuses (IllegalArgumentException) a name that is not made only of letters, digits, `-`, `_` and `.`, or that holds `..`. Implement it in the three real classes in the style of their `saveFile` (same dispatcher, same error wrapping) and in the in-memory fake (`files["${getStoragePath()}/$fileName"] = data`, honouring `writeFailure`). Use kotlinx.serialization.json (already a dependency) for the file; keep the format tiny, e.g. an object `{ "<api name>": { "at": <millis>, "json": "<the answer text>" } }`. Read and write in `Dispatchers.Default`/IO, never on the main thread; serialise the reads and writes of the files with one Mutex, and write the whole file of the note from the answers held for that note so that no write drops another api's answer. A file that cannot be read or parsed is ignored (as if empty) and replaced at the next good answer; a failed write is swallowed (the answer still shows). No database change. Do not add deletion of the file when a note is deleted for good (the repository has no storage access): say so in Decisions.
5. To save the text, `NoteeApiAnswer` (internal class at the end of CompositionViewModel.kt) may carry the JSON text and the receive time; keep every existing constructor call working.

### Tests first (ApiCacheTest, desktopTest, use the fakes above, no real network or disk)
a. an answer survives a new CompositionViewModel: open a note with an api, set `apiFetcher.answers[host]`, press ↻, wait for the answer; then a second CompositionViewModel shows the api as answered and a formula reading its value (e.g. a `${name.path}` or whatever 4.13 and RenderedPaneTest use to show a value) shows the value, with `apiFetcher.requests.size` unchanged.
b. a failed refresh keeps it: make the host `offline` (or `errors`), press ↻ again, the value is still shown, and a third view model still shows it (the file was not touched).
c. an unreadable file is ignored: put garbage bytes at the file path in `fileStorageManager.files`, open the note with a new view model: the api is "…" (waiting), nothing crashes; a good answer then replaces the file with a valid one.
d. showing a saved answer reads no secret: with a key stored for the api's host, after the second view model shows the saved answer `keyStore.secretsRead` is 0.
e. a draft is never saved: no file appears in `fileStorageManager.files` for an answer in a note with no id (only if the test app can make a draft cheaply; otherwise skip and say so).
Also: InMemoryFileStorageManager and FileStorageManagerTest-style check of `saveFileNamed` refusing "../x" — add one test in ApiCacheTest for the in-memory fake only if it is cheap.

Run: `./gradlew --offline :composeApp:desktopTest --tests "*ApiCacheTest"` and, since you touch the api path, `--tests "*RenderedPaneTest"` and `--tests "*FileStorageManagerTest"`. You cannot compile iOS/Android here: write those two implementations carefully by copying the style of the existing `saveFile` in the same file.

### Second run: state and a limit
A first run already did: FileStorageManager.saveFileNamed (interface, desktop, android, ios, InMemory fake) and a first ApiCacheTest.kt. Review them, keep them if right. NOT done yet: the cache itself (ApiAnswerCache.kt) and the CompositionViewModel.kt changes (load when the note becomes open, save after a good answer, NoteeApiAnswer carrying the text and time). Gradle cannot run in your sandbox (it cannot reach its daemon): do NOT run ./gradlew at all, do not retry it. Write the code and tests carefully and finish with your Decisions; the caller compiles and runs the tests.
