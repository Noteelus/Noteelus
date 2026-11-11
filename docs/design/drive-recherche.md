# Google Drive sync: research (4 Nov 2026)

Each claim links the official page. **Unconfirmed** means no official page says it outright.

## 0. What changes the plan

1. **Can drive.file see the same app's files on another device? Unconfirmed, likely yes.** No page says outright that drive.file grants belong to the Cloud project and not to one OAuth client. Two things point that way:
   - The `isAppAuthorized` field is described as "created or opened by the requesting app" ([files resource](https://developers.google.com/workspace/drive/api/reference/rest/v3/files)).
   - The web Picker's `setAppId` takes "The Cloud project number" and "is required for the drive.file scope" ([setAppId](https://developers.google.com/workspace/drive/picker/reference/picker.pickerbuilder.setappid)).

   Against it, the desktop/mobile Picker page says "A client ID is used to identify a single app to Google's OAuth servers" ([Picker desktop/mobile](https://developers.google.com/workspace/drive/picker/guides/overview-desktop)).

   The same doubt covers `appProperties` ("private to the requesting app", [properties](https://developers.google.com/workspace/drive/api/guides/properties)) and `appDataFolder` ("created per third-party app", [appdata](https://developers.google.com/workspace/drive/api/guides/appdata)).

   **First coding step, before anything else:** the desktop client creates a file, the Android client (another client ID, same project) lists it with `q='<folderId>' in parents`.
   - If it fails, the fallback is the desktop/mobile Picker. It opens in the browser, can select folders (`allow_folder_selection=true`) and works with drive.file only (same page). The second device would pick the Noteelus folder once.
   - Whether picking a folder grants access to its contents is **unconfirmed**.
2. **Drive v3 has no etag and no documented If-Match.** The v2-to-v3 table marks `etag` "n/a" for Files and changes.list ([v2 to v3](https://developers.google.com/workspace/drive/api/guides/v2-to-v3-reference)). Conflict check = `files.get` the `version`/`headRevisionId`, compare with the stored value, then upload. A small race window remains between the read and the write.
3. **"Testing" mode is not usable for real users.** Tokens expire 7 days after consent, and only name/email/profile scopes are exempt ([OAuth2 overview](https://developers.google.com/identity/protocols/oauth2), [publishing status](https://support.google.com/cloud/answer/15549945)). The project must be published "In production".
   - That requires homepage, privacy policy and terms links ([branding](https://support.google.com/cloud/answer/10311615)), so the owner needs a domain he controls.

## 1. Scopes and going to production

- **Scope classes:** `drive.file` is non-sensitive, recommended. `drive.appdata` is non-sensitive. `drive` and `drive.readonly` are restricted ([Drive scopes](https://developers.google.com/workspace/drive/api/guides/api-specific-auth)).
- **No app verification:** non-sensitive scopes only means "it is not mandatory for your app to complete the app verification process" ([verification](https://support.google.com/cloud/answer/9110914)).
  - The "unverified app" screen is for sensitive/restricted scopes ([publishing status](https://support.google.com/cloud/answer/15549945)).
  - The 100-user cap of an unverified app applies to sensitive/restricted scopes only.
- **Testing:** at most 100 test users, consent and refresh token expire after 7 days ([publishing status](https://support.google.com/cloud/answer/15549945)).
- **In production:** press **Publish app**; then "available to any user with a Google Account" (same page).
- **Branding page** ([branding](https://support.google.com/cloud/answer/10311615)):
  - Homepage, privacy policy and terms of service links "are required for all external production apps".
  - Their domains must be listed as Authorized domains.
  - The support email must be his Google account or a Google Group.
  - Logo: JPG/PNG/BMP, at most 1 MB, square 120x120 px.
- **Brand verification** (light review) is needed only to show the app **name and logo**. "Without verification, only your application domain is shown" (same page).
  - It checks domain ownership in Search Console, a homepage describing the app, and a privacy policy on the same domain linked from the homepage and the consent screen ([verification requirements](https://support.google.com/cloud/answer/13464321)).
- **What a solo developer without a company needs:** a Google account, a domain or site he controls with a short homepage and a privacy policy, and a support email.
  - No company is mentioned anywhere I read, but this is **unconfirmed**.
- **Unconfirmed:**
  - whether `*.github.io` is accepted as an Authorized domain or for brand verification;
  - whether uploading a logo forces a brand review (advice: no logo at first);
  - how long brand review takes.
- **Cost:** standard Drive API use is free ([limits](https://developers.google.com/workspace/drive/api/guides/limits)).
  - Charges are planned later in 2026, only above 400,000,000 quota units a day per project, with 90 days' notice.

## 2. Getting a token, per platform (no server)

### Android: AuthorizationClient (Google Identity Services)

([authorization](https://developer.android.com/identity/authorization))

- **Library:** `com.google.android.gms:play-services-auth:22.0.0`, latest on [Google Maven](https://dl.google.com/android/maven2/com/google/android/gms/play-services-auth/maven-metadata.xml). The added size is **unconfirmed**.
- **Flow:**
  - `Identity.getAuthorizationClient(activity).authorize(AuthorizationRequest.builder().setRequestedScopes(listOf(Scope(".../drive.file"))).build())`.
  - If `hasResolution()`, launch the PendingIntent (account picker plus consent), then `getAuthorizationResultFromIntent`.
  - `authorizationResult.accessToken` is the access token (1 hour).
- **No refresh token on the device:**
  - Call `authorize()` again in later sessions; it returns a token "without any user interaction" while the grant stands.
  - Google says not to store refresh tokens on the device.
  - `requestOfflineAccess` and the Web client are for a backend, so not needed.
- **Credential Manager is not needed.** It only gives sign-in identity; authorization shows its own account picker.
- **Other calls:** `revokeAccess()` disconnects (all scopes). `clearToken()` drops a cached token that was rejected.
- **Cloud console:** an Android OAuth client with package name and SHA-1. Use the Play Console SHA-1 if Play App Signing is used (same page).
  - One SHA-1 per client, so debug and release need two Android clients ([client auth](https://developers.google.com/android/guides/client-auth)).
  - Debug SHA-1: `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android`.

### iOS: GoogleSignIn-iOS through Swift Package Manager (no CocoaPods)

([start](https://developers.google.com/identity/sign-in/ios/start-integrating), [API access](https://developers.google.com/identity/sign-in/ios/api-access))

- **Library:** SPM package `https://github.com/google/GoogleSignIn-iOS` 9.0.0, product `GoogleSignIn`.
  - It needs iOS 15 ([Package.swift](https://github.com/google/GoogleSignIn-iOS/blob/main/Package.swift), not an official doc page). The app targets 15.3, so it fits.
  - It pulls AppAuth, GTMAppAuth, GTMSessionFetcher and AppCheck.
- **Info.plist:** `GIDClientID` = iOS client id. Add a URL type whose `CFBundleURLSchemes` holds the **reversed client id** `com.googleusercontent.apps.<id>`.
  - Custom schemes are still how iOS works; the "no longer supported" notice on the native-app page is about Android and Chrome.
- **Flow:** sign in with the drive.file scope (or `addScopes` after), then wrap each call in `refreshTokensIfNeeded` and read `user.accessToken.tokenString`.
- **Unconfirmed on the pages I read:** Keychain storage and `restorePreviousSignIn`. The library holds the refresh token itself.
- **KMP fit:**
  - Kotlin declares `interface DriveAuth { suspend fun accessToken(): String?; ... }` in iosMain (or commonMain).
  - Swift implements it with GoogleSignIn and passes it to `MainViewController(...)` from `ContentView.swift`. Also call `GIDSignIn.sharedInstance.handle(url)` in `.onOpenURL`.
  - No cinterop and no CocoaPods.
- **Cloud console:** an iOS OAuth client with the bundle id. The repo has `PRODUCT_BUNDLE_IDENTIFIER = "${BUNDLE_ID}${TEAM_ID}"`, with `BUNDLE_ID=com.melanoxy.noteelus.Noteelus` and `TEAM_ID` empty in `iosApp/Configuration/Config.xcconfig`. If TEAM_ID gets filled, the bundle id changes.

### macOS desktop (JVM): installed-app OAuth, loopback and PKCE

([native app](https://developers.google.com/identity/protocols/oauth2/native-app))

- **Client type:** "Desktop app".
- **Redirect:** `http://127.0.0.1:<random port>`, served by the JDK's `com.sun.net.httpserver.HttpServer`. Open the browser with `java.awt.Desktop.browse`.
- **PKCE:** "Always use PKCE" (S256).
- **Client secret:** Google issues one and says "Desktop apps are public clients and cannot keep secrets confidential". The page lists `client_secret` as optional.
  - **Unconfirmed in practice:** ship it in the app anyway and send it; it is not a real secret.
- **Refresh token:** returned to the app; store it in the app's data folder (Keychain would be better but needs JNA work).
  - It dies on revocation or after **6 months unused**. Max **100 per account per client**: the oldest is silently invalidated. 7 days while Testing ([OAuth2 overview](https://developers.google.com/identity/protocols/oauth2)).
  - The code must handle `invalid_grant` by asking to reconnect.
- **No new dependency.**

## 3. Drive API v3 calls a sync needs

- **Folder:**
  - Create: `POST files` with `{name:"Noteelus", mimeType:"application/vnd.google-apps.folder", appProperties:{noteelus:"root"}}`.
  - Find again: `files.list q="appProperties has {key='noteelus' and value='root'} and trashed=false"`.
  - Visible folder vs hidden `appDataFolder` (drive.appdata, removed when the user removes the app, [appdata](https://developers.google.com/workspace/drive/api/guides/appdata)) is a product choice.
- **Changes:** `changes.getStartPageToken` once, then `changes.list?pageToken=...`. Follow `nextPageToken`, then store `newStartPageToken` ([changes](https://developers.google.com/workspace/drive/api/guides/manage-changes)).
  - Whether drive.file filters this list to the app's files is **unconfirmed**; it should, by the scope's rules.
  - Simpler alternative: `files.list q="'<folder>' in parents and modifiedTime > '<t>'"`, with fields `id,name,version,headRevisionId,md5Checksum,modifiedTime,trashed,appProperties`.
- **Upload a small text file:**
  - New: `POST upload/drive/v3/files?uploadType=multipart`.
  - Update: `PATCH upload/drive/v3/files/{id}?uploadType=media`.
  - Conflict: no etag in v3 (see 0.2); compare `version` / `headRevisionId` (head revision exists for non-Google-Docs files) or `md5Checksum` first.
- **Download:** `GET files/{id}?alt=media` ([downloads](https://developers.google.com/workspace/drive/api/guides/manage-downloads)).
- **Delete:** `PATCH files/{id}` `{trashed:true}`, which can be undone, or `DELETE files/{id}`, which is permanent.
- **App metadata:** `appProperties`, at most 30 per app per file, 124 bytes key plus value in UTF-8 ([properties](https://developers.google.com/workspace/drive/api/guides/properties)).
- **Quotas** ([limits](https://developers.google.com/workspace/drive/api/guides/limits)):
  - 1,000,000 units a minute per project and 325,000 per user; each write costs 50 units.
  - 750 GB uploaded a day per user.
  - Errors 403 `userRateLimitExceeded` and 429 call for exponential backoff (2^n s plus jitter, max 32-64 s).
  - A personal note app is far below all of this.

## 4. HTTP client

- The version catalog has **no HTTP client** (no Ktor or OkHttp); Coil is there without a network module.
- **Smallest addition:** Ktor 3.6.1 ([engines](https://ktor.io/docs/client-engines.html)).
  - `ktor-client-core` and `ktor-client-content-negotiation` plus `ktor-serialization-kotlinx-json` (kotlinx-serialization is already in).
  - Engines: `ktor-client-okhttp` or `-android` (Android), `-darwin` (iOS), `-java` or `-cio` (desktop). Or `ktor-client-engine-defaults` for all three.
  - Compatibility with Kotlin 2.4.21 is **unconfirmed** (check the Ktor release notes).
- **Zero-dependency alternative:** `expect/actual` over HttpURLConnection (Android and JVM) and NSURLSession (iOS). More code to write, nothing to add.
