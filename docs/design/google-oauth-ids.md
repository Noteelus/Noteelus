# Google OAuth: Noteelus project

None of these values are secret: they ship inside the installed app. The Desktop client secret is kept out of this file and out of the repo until the Drive sync work decides where it goes.

- Set up on 2026-11-04 in Claude's built-in browser; Mathieu signed in, solved the CAPTCHA and accepted the API policy.
- Project ID: `noteelus`, project number `242726323767` (the owner's personal Google account)
- Publishing status: **In production** (External). Verification centre: data access needs no verification (no sensitive or restricted scopes); branding not verified, so the consent screen shows the domain, not the name. Brand verification is optional.
- Drive API: enabled
- Support email: noteelus-support@googlegroups.com (Google Group, private, anyone can post)
- Consent screen: name Noteelus, audience External
- Branding: home https://mattazerty.github.io/noteelus-releases/, privacy …/privacy.html, terms …/terms.html, authorized domain mattazerty.github.io, no logo
- Data access: `https://www.googleapis.com/auth/drive.file` only (non-sensitive)

## Clients

| Client | Type | Identifiers | Client ID |
|---|---|---|---|
| Noteelus Android debug | Android | package `com.melanoxy.noteelus`, debug SHA-1 `60:BD:8A:35:9B:1A:22:8E:93:CF:D3:BE:0C:7C:A3:04:0D:87:5E:1E` | `242726323767-k1f3tmn7qtkkuaqmk6v2rpg0bfnh9685.apps.googleusercontent.com` |
| Noteelus iOS | iOS | bundle `com.melanoxy.noteelus.Noteelus`, no App Store ID, no team ID, no App Check | `242726323767-pnjjs7ei5td1j39hq6bpc2ovbjjme35q.apps.googleusercontent.com`; reversed (URL scheme): `com.googleusercontent.apps.242726323767-pnjjs7ei5td1j39hq6bpc2ovbjjme35q` |
| Noteelus Desktop | Desktop app (loopback + PKCE) | none | `242726323767-beg5e5bpjj5l7fm3rs3k45c7cp27ncgu.apps.googleusercontent.com`; its secret is never in the repo: see docs/design/drive-recherche.md and local.properties |
| Noteelus Anywhere | Web application (Google Identity Services) | JS origins: `https://noteelus.github.io`, `http://localhost:8080`, `http://127.0.0.1:8080` | `242726323767-cdrjsg8md307pu71f8elp643ai4egqgr.apps.googleusercontent.com` (stored in `local.properties` as `google.web.clientId`, alongside referrer- and Drive-API-restricted `google.web.apiKey`) |

## Caveats for the Drive spike

- The console says new client settings can take five minutes to several hours to apply. A sign-in error right after 2026-11-04 is not proof of a bad configuration.
- The iOS client is tied to `com.melanoxy.noteelus.Noteelus`, the `BUNDLE_ID` of `iosApp/Configuration/Config.xcconfig`. Since 24 Dec 2026 the bundle id no longer carries the team id: `TEAM_ID` (kept in the ignored `iosApp/Configuration/Local.xcconfig`) only signs. This client has to be edited only if `BUNDLE_ID` itself is changed, for instance with a personal suffix when Apple refuses the id (`docs/IOS_INSTALL.md`, section 6).
- The public pages no longer say "no e-mail address is published" (site commit eba30b0), since the consent screen shows the support group's address.

Not created yet: the Android release client (needs the release key, guide step 16).
