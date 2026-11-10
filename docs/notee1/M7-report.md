# Notee 1, M7 (and the seam of M8): report

Branch `claude/great-noether-ti0ih6`, after the M4–M6 work (see M4-M6-report.md):
- c91f5d4 merge of `m7-json`: 00bec00, the JSON reader of api answers, written by an agent;
- ff32d37 feat: api fences ask through a seam, and their answers are values;
- the commit that adds this report. It also fixes a helper of the harness, which counted the requests of earlier checks, and a pane test that pinned api as unknown.

**Read this first.** M7 is built as logic and pane, with **no network and no key store**:
- This version's engine answers "no network in this version", so no request leaves the device.
- The vault of keys is empty.
- Every M7 conformance case holds against a fake engine and a fake vault in the tests.
- What a real engine and M8's key store need is listed under « Not built ».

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
  - Before any answer, it shows « … », and so does what reads it, a graph line included (`NoteeData.Waiting`).
  - `meteo.rain["1h"]` and `repos.stargazers_count` read it (tests 153 and 154).
- **The pane.**
  - An api shows its name, its host and how its last answer went, with ↻.
  - ↻ asks through `NoteeApiFetcher`, off the main thread, 10 s at most.
  - An answer that gives no value keeps the values of the last one that did.

## Counts
- **desktopTest:** 886 tests, 0 failures, 1 skipped. The last full run had one failure, a pane test that pinned ```` ```api ```` as an unknown component until M7. It was updated, and that class was run again, green.
- **Conformance:** M1 116/116, M2 9/9, M3 4/4, M4 39/39, M5 3/3, M6 4/4, M7 15/15 (153, 154, 159 to 171). STILL_TO_BUILD is empty, and nothing is listed for later.
- **Unit tests:**
  - NoteeApiTest: 7 tests, covering cases 159 to 169 and the key secrecy.
  - NoteeJsonTest: 11 tests, covering 170, 153 and 154 through formulas.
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

## Decisions the spec did not make
1. `GET` is written in capitals. `get` is the card « GET https://<site>/… attendu ».
2. A `${…}` that gives a chip, a list or an object is the card « ${…} ne donne rien à envoyer ». Nothing is sent.
3. A number filled into a request is written with a point, as typed when typed: `latitude=${lat}` sends 45.78.
4. Answers are kept per note and api name while the app runs, never written into the note. Asking again replaces the answer, but keeps the last values when the new answer gives none.
5. A lone surrogate in a JSON string is kept as the character, and a number past a Double is « réponse illisible » (the agent's choices).

## Not built, and why
- **A network engine.** The project has no HTTP client, and adding one (Ktor) is a new dependency on three platforms, none of which but desktop can be built here. `NoteeApiFetcher` is the seam. Its contract says an engine must not follow a redirect to another host with the request's headers, which can hold a key.
- **M8, the keys of the device.** They need Android's Keystore and iOS's Keychain, and a screen to enter a key, neither buildable or testable here. `NoteeKeyVault` is the seam.

  No plaintext store was written.
- **A cache kept across restarts**, and refreshing on a schedule (`{every=1h}`, later in the spec).
- **`::note`** (M9): `$annuel` is still #NOM?.
