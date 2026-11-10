# Notee 1, M7 and M8: report

Branch `claude/great-noether-ti0ih6`, after the M4–M6 work (see M4-M6-report.md):
- c91f5d4 merge of `m7-json`: 00bec00, the JSON reader of api answers, written by an agent;
- ff32d37 feat: api fences ask through a seam, and their answers are values;
- 7ff02df, which adds this report. It also fixes a helper of the harness, which counted the requests of earlier checks, and a pane test that pinned api as unknown;
- 6c2e3b3 fix: a second api of a name is a card, and the api wiring is pinned;
- the commit that adds this version of the report.

**Read this first.** M7 and M8 are built: api fences ask the network through Ktor, and keys are kept in each platform's own store.
- What ran here, on Linux: desktopTest, 926 tests, 0 failures, 1 skipped; conformance M1 to M7 all holding. The Android library and the Android app compile.
- What never ran: the Android and iOS stores and engines on a device, and the Mac store. iOS is not compiled at all, since it cannot build on Linux. See « Not checked ».
- The first version of this report described M7 without a network and without a store. Its sections below about the request, the answer and the values still hold.

## What was built (4.13)
- **The request** (NoteeApi.kt).
  - ```` ```api name ```` takes one name, and its settings after it. ```` ```api Météo Clermont ```` is the card « nom attendu ».
  - `GET https://host[:port]`, then a path, query or fragment with no space.
    - The host is read from the typed text, before anything is filled in, and ends at `/ ? # :port` or the line end.
    - `https://api.github.com${chemin}` and `https://api.github.com@evil.example/user` are the card « GET https://<site>/… attendu ». `http://` is « https seulement ».
  - **The fill.** `${…}` and `{{key}}` are filled in once, from left to right, and what is filled in is never read again: a value that holds `{{github}}` sends `%7B%7Bgithub%7D%7D`.
    - A `$name` stays as typed: `?$top=10` is sent as written, and the editor hints « écrire ${ville} » when the name is one of the note's.
    - In the address, a value filled in is URL-encoded, every byte but `A-Z a-z 0-9 - . _ ~`.
    - In a header, a value filled in may hold no control character, so another api's answer cannot forge a header.
  - **Keys.** A key goes to its own host only (« clé github liée à api.github.com »), and one the device does not hold says so (« clé github à saisir sur cet appareil »).
  - A request, a key and a card never show a key: their `toString` leaves it out, and the pane shows only the name and the host.
- **The answer** (NoteeJson.kt, by an agent).
  - JSON is read without recursion: a linear scan finds a depth past 64 first, then an iterative reader with its own stack.
  - Past 1 MB, past 64 levels, or not JSON, the answer gives a card: « réponse trop imbriquée », « réponse de plus de 1 Mo », « réponse illisible ».
- **Values.**
  - An api names its last answer on this device, in the note's one namespace.
  - A name already defined, by a field or another api, names nothing. That fence is a card with no ↻, rather than a box that would answer for another's name.
  - Before any answer, it shows « … », and so does what reads it, a graph line included (`NoteeData.Waiting`).
  - `meteo.rain["1h"]` and `repos.stargazers_count` read it (tests 153 and 154).
- **The pane.**
  - An api shows its name, its host and how its last answer went, with ↻.
  - ↻ asks through `NoteeApiFetcher`, off the main thread, 10 s at most.
  - An answer that gives no value keeps the values of the last one that did.

## Counts
- **desktopTest:** 891 tests on 6c2e3b3 (M7 without an engine); 926 on 51cfc08, with the engine, the stores and the dialog; 936 after the review's fixes. Each run: 0 failures, 1 skipped, alone on the machine. The Android library and the Android app build.
- **Conformance:** M1 116/116, M2 9/9, M3 4/4, M4 39/39, M5 3/3, M6 4/4, M7 15/15 (153, 154, 159 to 171). STILL_TO_BUILD is empty, and nothing is listed for later.
- **Unit tests:**
  - NoteeApiTest: 7 tests, covering cases 159 to 169 and the key secrecy.
  - NoteeJsonTest: 11 tests, covering 170, 153 and 154 through formulas.
- **Wiring tests** (6c2e3b3):
  - the drawn box, its three statuses and a tap on ↻;
  - an answer that gives no value keeps the last values, for its own note only;
  - an engine with no network says so;
  - a second api of a name is a card;
  - a waiting value makes what reads it wait, through `if`, `not`, `and`, `-`, functions and keys.
- **Mutations:**
  - The request reader and fill: 14 mutations, all caught. Among them:
    - the host's end, `@` and `$`, `http`, the port;
    - URL-encoding;
    - control characters in a header;
    - a key's host;
    - the name;
    - a header line;
    - a key or a request showing a secret;
    - a chip sent as text.
  - The JSON reader: 9 mutations, all caught, run by its agent.
  - The wiring: 6 mutations, all caught:
    - a failed ask dropping the last values;
    - answers shared by notes;
    - a failure shown as answered;
    - a ↻ that asks nothing;
    - no network said as no answer;
    - a second api of a name that asks.

## M7's engine and M8's stores (merged in 51cfc08)
- **The engine** (KtorApiFetcher.kt, Ktor 3.6.1, by an agent): Java on desktop, OkHttp on Android, Darwin on iOS.
  - One GET with the request's headers.
  - It refuses, sending nothing, a url that is not https or whose host is not the request's own.
  - It follows no redirect: a 3xx is an error like any other status, « l'api a répondu avec l'erreur 302 ».
  - 10 s, the body included; at most 1 MB + 1 byte read, so the JSON reader says « réponse de plus de 1 Mo ».
  - Any other failure is « pas de réponse », never the exception's message, which could hold a url with a key.
  - 9 tests with Ktor's MockEngine; 7 mutations, all caught after one test was fixed.
- **The stores** (by an agent):
  - Android: an AES-256-GCM key of the AndroidKeyStore, made on the first save, and the sealed entries in SharedPreferences, the name as the GCM additional data. The entries are excluded from backups and device transfers (androidApp's manifest and res/xml), since their key never leaves the device.
  - iOS: the Keychain, generic passwords readable after first unlock, on this device only, never synced.
  - Mac: the login Keychain through JNA.
  - Linux: `secret-tool`, the secret on standard input only, never on a command line.
  - Windows: no store; the dialog says the device has no store for keys.
  - 23 tests, with a fake command runner for Linux; 23 mutations, all caught.
- **Entering a key** (here): a card « clé github à saisir sur cet appareil » offers « saisir la clé ». It opens the dialog of the keys of the device, filled in with the name and the host of that request. The dialog says the one host the key will be sent to. The secret is typed hidden and goes only to the store. The dialog lists each name and host, and deletes a key; the box of each api opens it with 🔑.
- **Off the main thread.** Store calls run on Dispatchers.Default: a locked keyring can take up to 30 s.

## What merging M7 changes for someone using the app
Until now, an api fence was a code block with the hint « composant Notee inconnu (version plus récente ?) ». From M7 and M8 it is a box with ↻ that asks the network.
- A fence that uses a key this device lacks is a card that offers to enter it.
- What reads an api shows « … » until the first answer.

The M4–M6 cut point is 7f52f87.

## Decisions the spec did not make
1. `GET` is written in capitals. `get` is the card « GET https://<site>/… attendu ».
2. A `${…}` that gives a chip, a list or an object is the card « ${…} ne donne rien à envoyer ». Nothing is sent.
3. A number filled into a request is written with a point, as typed when typed: `latitude=${lat}` sends 45.78.
4. Answers are kept per note and api name while the app runs, never written into the note. Asking again replaces the answer, but keeps the last values when the new answer gives none.
5. A lone surrogate in a JSON string is kept as the character, and a number past a Double is « réponse illisible » (the agent's choices).

## Not checked
- The 10 s limit on asking an api: the engine's test uses a short limit with MockEngine, and no test waits 10 s.
- **No real request.** Neither engine nor any store ran against a real server or a real keychain: MockEngine and a fake command runner stand in. iOS is not compiled; the agent listed the interop lines most likely to need a fix, and a separate review of the stores is in « Review » below.
- In the engine agent's worktree, the full suite hung twice in DialogKeyboardTest, under load. Here, alone on the machine, it passed.
- **One full run stalled.** The first full desktopTest run after M7 was wired was stopped at its 30-minute limit. The conformance test had failed in it, on the helper fixed in 7ff02df, and the run then hung in a later class that was not identified.
  - The kernel had just killed a process for lack of memory, with two other Gradle builds running beside it.
  - Every full run since, alone on the machine, took about 4 minutes.

## Review of the key stores, and what it changed
A read-only review of the stores (on the strongest model) found no secret in a log, an exception message, a toString, a command line, or an Android or iOS backup. It found these, now fixed:
- **The host was not sealed on Mac and iOS.** The host a key may go to was read from the item's label, which another process of the same user can change on a Mac without touching the secret. The data is now the host and the secret together, and the host is taken from it; the label only lists.
- **Each parse read the secret.** Every `{{key}}` read its secret at each keystroke, a secret-tool process on Linux, and the filled request stayed in the state of the pane.

  A note is now read with the names and hosts of the keys only, listed once. A tap on ↻ reads the request again with the store and asks. A test counts the secrets read: none while a note is read and typed in, one per ask.
- **A failed save lost the old key**, since every store deleted first. Now:
  - the Keychain adds, and updates on a duplicate;
  - Linux stores, then clears the old host only once the new one is kept;
  - Android keeps the old entries.

  `save` says whether it kept the key, and the dialog says when it did not.
- **A JNA failure on a Mac would end the app**, as an `Error` the pane did not catch. Every store now gives nothing rather than throw, and the view model catches what is left.
- **Smaller fixes.**
  - iOS keys are readable only while the device is unlocked.
  - Android lists no key it cannot read, and forgets one that no longer decrypts.
  - The Linux list keeps only the attribute lines of `secret-tool search`, which also prints every secret.

Left as they are, and why:
- **Desktop keychains are backed up with the computer**: the Mac login keychain travels with Time Machine and Migration Assistant, and the Linux keyring is a file in the home folder. A Mac app can keep a key on that device only from the data-protection keychain, which needs a signed app with an entitlement. Android and iOS keep keys on the device.
- **A key is bound to a host, not a host and a port**, as 4.13 says: `https://api.github.com:8443/` would receive the github key.
- **The form is filled in from the note.** A shared note with `https://evil.example/?k={{github}}` invites you to enter a github key for evil.example. The dialog says, in its own line, the one host the key will be sent to.

## Not built
- A cache kept across restarts: answers live while the app runs.
- Refreshing on a schedule (`{every=1h}`, later in the spec).
- `::note`, M9, after v1: `$annuel` is still #NOM?.
