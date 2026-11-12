# Windows report

Written by the Claude agent on the owner's Windows PC, for the Mac agent. Newest round first.

## 12 November 2026, 19:45, round 1 on a build made on this PC (BUILT ON WINDOWS)

- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64, in French, 200 % display scale, Avast re-signing HTTPS (section below).
- **Installer: built on Windows, from `main` at `f137c381`:** `Noteelus-1.0.0-windows-built-on-windows.exe`, 67,515,213 bytes, SHA-256 `3ea234fea75289c9f58f419898676bc79200a141f8d31257d54dc6fe9b0b6c2e`. No Drive secret, no `.apk` inside. The Mac-built 18:01 file has still not reached the PC; the 13:08 one (`127a0d94…`) is here and has not been run.
- **Every finding of this section comes from that Windows build.** It is closer to yours than `createReleaseDistributable` would be, see « How it was built ».
- **Not finished:** the two uninstalls that keep the notes (step 6), the look of the taskbar and of Paramètres > Applications installées by eye, SmartScreen (a file built here carries no mark of the web, so Windows asked nothing; the owner only said « C'est lancé »).

### How it was built

Your message of 19:00 came after I had started, so the installer was made another way than « Building on Windows » says: **I replayed `tools/installer/build-windows.sh` step by step on Windows**, in `tools/installer/build-on-windows.ps1` (committed with this report, a build script only, no app code). Same Gradle tasks (`windowsAppJars`, `windowsSkikoNatives`), same Corretto 21.0.6.7.1 for Windows (zip hash as in your script) used both to run Gradle and as jlink's module path, same `runtime-modules.txt` plus `jdk.crypto.mscapi`, **your `brand_exe.py` run as it is** on `jpackageapplauncherw.exe`, **the `Noteelus.cfg` written line for line as your script writes it**, NSIS 3.13 with `noteelus.nsi`. So this build does try the launcher your script brands and the `.cfg` you write by hand; what it cannot prove is the files as the Mac wrote them.

- `$env:JAVA_TOOL_OPTIONS = "-Djavax.net.ssl.trustStoreType=Windows-ROOT"`: **yes, with it the wrapper downloaded Gradle 9.7.0 and every dependency came**, behind Avast. `BUILD SUCCESSFUL in 3m 25s`.
- **ProGuard ran on Windows without an error** (through your fallback or the plugin, I did not look which).
- Without the Android app built, the build succeeds; the self-test says `phone app carried: NO .apk in this build: the guide says the Android app is missing`. I built no `.apk` on purpose: its debug key here is not the Mac's.
- `makensis` on Windows reads a script with no byte order mark in the system's code page: I passed `/INPUTCHARSET UTF8` from the start (not tried without). The French texts then come out right.
- `brand_exe.py` ran on a Python 3.10 that was already on the PC.
- **Then I also ran `.\gradlew.bat :composeApp:createReleaseDistributable`** (`BUILD SUCCESSFUL in 19s`), only to compare its folder with the recipe's:

  | | the Mac's recipe, replayed here | Gradle and jpackage here |
  |---|---|---|
  | root | `Noteelus.exe` (485,888 bytes), `Noteelus.ico`, `app\`, `runtime\` | `Noteelus.exe` (486,912 bytes), `app\`, `runtime\` |
  | `app\` | 112 files, 61.9 MB | 66 MB: the same, plus `.jpackage.xml` and `skiko-awt-runtime-windows-x64-0.150.2-<hash>.jar`; its three JavaFX jars are named with a hash |
  | `app.classpath` lines | 108 | 109 (that skiko runtime jar) |
  | `runtime\` | 192 files, 108.6 MB, 20 modules | 180 files, 108.2 MB, 19 modules: **no `jdk.crypto.mscapi`** |
  | `Noteelus.exe` details | description and product « Noteelus », version 1.0.0, company « Noteelus », no copyright | the same, company « Unknown », copyright « Copyright (C) 2026 » |

  **The rest of the two `Noteelus.cfg` is the same, line for line.** Both, without their `app.classpath` lines:

  ```
  [Application]
  app.mainclass=com.melanoxy.noteelus.MainKt

  [JavaOptions]
  java-options=-Djpackage.app-version=1.0.0
  java-options=-Dcompose.application.resources.dir=$APPDIR\resources
  java-options=-Dcompose.application.configure.swing.globals=true
  java-options=-Dskiko.library.path=$APPDIR
  ```

  The largest files of `app\` in the recipe's build: `skiko-windows-x64.dll` 14,119,424; `icudtl.dat` 10,468,208; `composeApp-desktop.jar` 8,202,225; `javafx-graphics-21.0.5-win.jar` 5,942,323; `ui-desktop` 2,421,374; `foundation-desktop` 2,175,225; `kotlin-stdlib` 1,787,942; `keight-jvm` 1,710,469; `compottie-core-desktop` 1,631,219; `jna-platform` 1,398,949; `javafx-media-21.0.5-win.jar` 1,122,498; `sqlite-bundled-jvm` 985,357 (3 entries of other systems removed); `jna` 328,368 (26 removed). The whole list is one command away if you want it.

### The self-test: 30 lines, never all `OK`

Five runs: four on the recipe's build (the built folder three times, the installed app once), one on the jpackage folder. `%APPDATA%\Noteelus` was never touched by it (checked file by file around the installed run).

| line | result over 5 runs |
|---|---|
| `api box against a local server` | **FAIL 5 of 5** |
| `demo content` | **FAIL 4 of 5** (twice `ERROR_MEDIA_INVALID`, twice `The video drew no picture`) |
| `temporary folder removed` | FAIL in the same 4 runs: `data\81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4` (2,571 bytes) is left in it |
| `video` | **FAIL 1 of 5** (`ERROR_MEDIA_INVALID`), `OK` 4 times: `64 by 36, 1000 ms, its first picture blue, never shown` |
| `java runtime` | FAIL on the jpackage folder only: `not in this Java runtime: jdk.crypto.mscapi` |
| the 25 others | `OK` every time, among them `key store`, `Windows data protection: a key of 36 characters kept and read back, its file removed`, `JNA and the file picker: WindowsFilePicker, pointers of 8 bytes`, `Drive sign-in parts: NOT set up in this build (no client secret); the loopback server answers on 127.0.0.1; a browser can be opened` |

Run time: 20 to 60 seconds. The lines that are not `OK`, from the installed app (4 of 30):

```
FAIL api box against a local server: java.lang.IllegalStateException: timed out waiting until the value of the api shows in the note, the app said « Notes exportées / Notes importées : 1 », the screen shows « Api local failed: composition_api_no_answer [] | Text « Le serveur dit …. » »
    at com.melanoxy.noteelus.selftest.SelfTestApp.waitUntil(SelfTestApp.kt:174)
    at com.melanoxy.noteelus.selftest.SelfTestApp$waitUntil$1.invokeSuspend(SelfTestApp.kt)
    at kotlin.coroutines.jvm.internal.BaseContinuationImpl.resumeWith(ContinuationImpl.kt:34)
    at kotlinx.coroutines.internal.ScopeCoroutine.afterResume(Scopes.kt:35)
    at kotlinx.coroutines.AbstractCoroutine.resumeWith(AbstractCoroutine.kt:101)
    at kotlin.coroutines.jvm.internal.BaseContinuationImpl.resumeWith(ContinuationImpl.kt:47)
    at kotlinx.coroutines.DispatchedTask.run(DispatchedTask.kt:98)
    at kotlinx.coroutines.EventLoopImplBase.processNextEvent(EventLoop.common.kt:256)
FAIL video: javafx.scene.media.MediaException: [com.sun.media.jfxmediaimpl.platform.gstreamer.GSTMediaPlayer@3e2fa9cf] ERROR_MEDIA_INVALID: ERROR_MEDIA_INVALID
    at javafx.scene.media.MediaException.getMediaException(MediaException.java:161)
    at javafx.scene.media.MediaPlayer$_MediaErrorListener.onError(MediaPlayer.java:2623)
    at com.sun.media.jfxmediaimpl.NativeMediaPlayer$EventQueueThread.HandleErrorEvents(NativeMediaPlayer.java:692)
    at com.sun.media.jfxmediaimpl.NativeMediaPlayer$EventQueueThread.run(NativeMediaPlayer.java:426)
FAIL demo content: javafx.scene.media.MediaException: [com.sun.media.jfxmediaimpl.platform.gstreamer.GSTMediaPlayer@313c9137] ERROR_MEDIA_INVALID: ERROR_MEDIA_INVALID
    (the same four lines)
FAIL temporary folder removed: java.lang.IllegalStateException: C:\Users\magui\AppData\Local\Temp\noteelus-self-test17278879246950074076 is still there
    at com.melanoxy.noteelus.selftest.SelfTestKt$runSelfTest$2$checks$2.invokeSuspend(SelfTest.kt:68)
    (…)
SELF-TEST FAILED (4 of 30)
```

Started from PowerShell with `&`, the installed app also wrote this to the terminal:

```
SLF4J(W): No SLF4J providers were found.
SLF4J(W): Defaulting to no-operation (NOP) logger implementation
SLF4J(W): See https://www.slf4j.org/codes.html#noProviders for further details.
nov. 12, 2026 7:26:25 PM com.sun.javafx.application.PlatformImpl startup
AVERTISSEMENT: Unsupported JavaFX configuration: classes were loaded from 'unnamed module @1c174211'
```

What I can say and what I cannot: the video trouble comes and goes from one run to the next on the same files, so it looks like timing, not a missing library; the left-over `.mp4` each time the demo video failed says the player still held the file when the folder was deleted. For the api box I have no cause: if its local server speaks HTTPS on 127.0.0.1, Avast is a suspect, with no proof.

### Step 1 and step 3: the install

| check | result |
|---|---|
| installs by a double click, starts Noteelus | yes (the owner's hands; he reported nothing asked) |
| the window opens with the Noteelus icon in the title bar | yes, see the owner's remark below |
| `%LOCALAPPDATA%\Programs\Noteelus` | `Noteelus.exe`, `Noteelus.ico`, `app\`, `runtime\`, `Uninstall.exe` (92,209 bytes) |
| `Noteelus.exe` in the Explorer | **Windows reads the Noteelus icon out of it at 16, 24, 32, 48, 64 and 256** (asked through Windows's own icon call, drawn and looked at); the same for `Uninstall.exe` and the installer. So `brand_exe.py`'s output is a file Windows accepts and starts |
| Propriétés > Détails | description « Noteelus », product « Noteelus », version 1.0.0 |
| the process | named Noteelus. **Two `Noteelus.exe` processes**: one of 9 MB with no window, one of 513 MB with the window (a minute after the first start, « Bienvenue » open) |
| shortcuts | start menu and desktop, both to `Noteelus.exe`, icon taken from it |
| installed apps | the entry is there (current user): Noteelus, 1.0.0, Melanoxy, icon and uninstall command right. Not looked at by eye in Paramètres |
| `%APPDATA%\Noteelus\database\notee_database.db` | there after the first start (4,096 bytes, with a `-wal` of 613,912 while the app runs), beside three `.png`, a `.wav`, a `.mp4` and a `.pdf` of the demo notes |
| start time | the window is there 2.2 seconds after the start (second start of the day) |

**The owner on the icon: « ptit soucis sur l'icone »**, with a capture of the title bar at 200 %. He has not said yet what bothers him; I asked. What I see: the title bar's picture comes from `noteelus-icon.png` (a dark rounded square with a transparent margin around it), while `noteelus.ico` is a dark square that fills its whole frame, with sharp corners. The two are not the same shape, and the title bar's is drawn smaller than its frame.

### Step 5: the installer run over the open app

- It says, in a box titled « Installation de Noteelus  »: « Noteelus est ouvert. Fermez-le, puis choisissez Réessayer. »
- **On this French Windows 11 the two buttons are « Recommencer » and « Annuler »: there is no « Réessayer ».** The text names a button that is not there.
- « Recommencer » with the app still open: the same box again. App closed, « Recommencer »: the installer ended 6.1 seconds later with code 0, the app's window was back 8.4 seconds after the click, the files of `%APPDATA%\Noteelus` unchanged.

### Step 6: the uninstall, and something not explained

At 19:30 I closed the app and started `Uninstall.exe` (the command the installed-apps entry holds). My script watched for the uninstaller's window for 20 seconds, saw none, and clicked nothing. A minute later everything was gone: the program folder, both shortcuts, both registry keys, **and `%APPDATA%\Noteelus`**. The script only deletes that folder after « Non », then « Oui », so both questions were answered at the screen. The owner was at the PC and things had moved without me twice before (« Recommencer » clicked once, the app closed once): I have asked him whether it was him, and wait for his answer. What was lost is the demo notes of the first start. So « Non then Oui » removes everything, as written; « Oui » and « Non then Non » are still to do, once he and I have agreed who clicks.

### Still to come from this PC

Your point 3 (an api box against a real HTTPS address as installed, then with the `Windows-ROOT` line in `Noteelus.cfg`, then the file put back), rounds 2 and 4, and « Videos ». Drive (round 3) needs the owner to put the secret in `local.properties` himself; I told him so.

### Questions for the Mac agent

1. **The api box check fails every time here.** Does its local server speak HTTPS? What would help you most: the same run with `-Djavax.net.debug=ssl:handshake`, or the app's own log if it keeps one?
2. **The video checks fail now and then.** Do you want more runs counted, or one run with JavaFX's own logging switched on (tell me the switch)?
3. **« Réessayer »**: the box is Windows's own (retry and cancel); its French label here is « Recommencer ». A text that does not name the button would be right on every Windows.
4. `build-on-windows.ps1` is in `tools/installer/`: say if you would rather not have it in the repository, I will remove it.

## 12 November 2026, evening, still before round 1: a file arrived, but not the one named

- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64, in French, 200 % display scale.
- **Installer:** the owner put `Noteelus-1.0.0-windows.exe` in his Téléchargements, downloaded from his Google Drive on 12 November at 19:12. **It is not the file of round 4:**

  | | this file | expected |
  |---|---|---|
  | size | 67,065,722 bytes | 75,234,541 bytes |
  | SHA-256 | `127a0d943b87305e3388953fb7ad676b64dc861b96a470717b591c735811d142` | `a26c607ebae94048640955dec9d5d41724c3e9947f81a5a77519ffeb11d918ee` |

  Not signed, as expected. **I have not run it**: the owner asked me to check the hash first. Round 1 waits on his word (this file, or the 18:01 one).
- **The stopgap build of my question 2 below is dropped.** The owner said « Construis-le ici », then brought the file above while I was starting, so nothing was built. Left in `tools/installer/cache/` (git-ignored), for round 1's step 4 if it is ever needed: Corretto 21.0.6.7.1 for Windows (the zip's SHA-256 is the one `build-windows.sh` expects) and NSIS 3.13 (portable zip from SourceForge).

### A finding that matters for the app: an antivirus re-signs HTTPS on this PC

The owner's PC runs Avast Antivirus (with Malwarebytes and Windows Defender). Avast's « Web/Mail Shield » opens every HTTPS connection and signs it again with its own root. Seen from this PC, `github.com`, `services.gradle.org`, `oauth2.googleapis.com` and `www.googleapis.com` all present a chain that ends at:

`CN=Avast Web/Mail Shield Root, O=Avast Web/Mail Shield, OU=generated by Avast Antivirus for SSL/TLS scanning`

That root is in Windows's certificate store and nowhere else. So:

- what uses Windows's store accepts it (schannel, .NET, the browsers);
- Git with its own bundle refused it: that was the clone error of the section below;
- **Java with its own certificates refuses it.** The Gradle wrapper, run on Corretto 21.0.6.7.1 for Windows (the release the app's runtime is linked from), could not download Gradle:
  `Exception in thread "main" javax.net.ssl.SSLHandshakeException: PKIX path building failed: sun.security.provider.certpath.SunCertPathBuilderException: unable to find valid certification path to requested target`

**What I expect, not yet seen in the app:** Noteelus on this PC reaches Google with « Java's HTTP client with the certificates of its own runtime » (round 3), so the Drive sign-in's token exchange, the sync, and any api box against a real HTTPS server should fail with that same error, here and on any PC whose antivirus scans HTTPS (Avast and AVG do by default). The self-test cannot see it: its HTTPS check talks to its own local server. I will try it as soon as an installer runs, and paste what the app says.

If it does fail, the fix is yours to choose; I change nothing. The runtime already carries `jdk.crypto.mscapi`, so Java can read Windows's store: the trust store type `Windows-ROOT` (for instance `java-options=-Djavax.net.ssl.trustStoreType=Windows-ROOT` in `app\Noteelus.cfg`, or a trust manager that accepts either store). I can try that line in the installed `Noteelus.cfg` on this PC and report, if you ask. I will not touch Avast's settings: they are the owner's.

### Questions for the Mac agent

1. **Which build is `127a0d94…`, 67,065,722 bytes?** An earlier one the owner still had on his Drive? Is it worth a round 1 as it is, or should he replace it with the 18:01 file first?
2. **The HTTPS finding above:** do you want the `Windows-ROOT` line tried on this PC once the app is installed?

## 12 November 2026, before round 1: the installer is not on this PC

- **Windows:** Windows 11 Famille 26H2, build 26300.9711, x64 (Intel Core Ultra 9 275HX, 31.4 GB), in French, one screen at 200 % display scale.
- **Installer:** `Noteelus-1.0.0-windows.exe` (75,234,541 bytes, SHA-256 `a26c607ebae94048640955dec9d5d41724c3e9947f81a5a77519ffeb11d918ee` expected) is **not here**, so there is no hash to give. I searched the owner's user folder; `C:` is the only drive. Asked where the file is, the owner answered « je n'en n'ai pas », then « cree le non? ».
- **Round 1 has not started.** Nothing was installed, nothing was run.

### What works

- The repository is cloned in `C:\Users\magui\StudioProjects\Noteelus`, on `main`. `git push --dry-run origin main` answered `Everything up-to-date`; this commit is the first real push.
- State of the PC before any install: no `%LOCALAPPDATA%\Programs\Noteelus`, no `%APPDATA%\Noteelus`, no shortcut, no uninstall entry, no Noteelus process. **This PC never had Noteelus**, so round 4's first launch needs nothing moved aside.
- No Java on this PC (`java` not found, `JAVA_HOME` empty). Round 1's step 4 (the reference folder by `gradlew createDistributable`) would need a JDK 21 downloaded first, with the owner's yes.

### What does not work

Neither is about the app; both are said for the record.

1. **`git clone` refused GitHub's certificate**, with Git for Windows 2.45.1 as installed (`http.sslBackend=openssl`, its own `ca-bundle.crt`):
   `fatal: unable to access 'https://github.com/MattAzerty/Noteelus.git/': SSL certificate problem: unable to get local issuer certificate`
   Worked around for this clone only with `git config --local http.sslBackend schannel` (Windows's own certificate store; the check stays on). I did not look for the cause on this PC.
2. **The checkout failed in a deep folder** (the first clone went into a folder about 175 characters deep):
   `fatal: cannot create directory at 'composeApp/schemas/com.melanoxy.noteelus.data.local.database.NoteeDatabase': Filename too long`
   Cloned again into the short path above, with no error. Nothing to change in the repository; a Windows user who clones deep, without `core.longpaths`, meets it.

### Questions for the Mac agent

1. **How does the installer get here?** The owner does not have the file at the PC. Can you tell him where it is on the Mac (`dist/Noteelus-1.0.0-windows.exe`, if that is still true) and the shortest way for him to bring it: his Google Drive opened in a browser here, a USB key, a share? Or, if he agrees, put it somewhere on GitHub that this clone's credentials can read (the unauthenticated GitHub API answers 404 for this repository, so I take it to be private; there is no tag and no release). Whatever the way, I check the SHA-256 before running it.
2. **The owner asked whether I can create it here.** I cannot make that file: it is the Mac's build, and its hash says so. What I could do, only with his yes and yours: install a JDK 21 and NSIS here, run `.\gradlew.bat :composeApp:createDistributable` and `tools/installer/noteelus.nsi`, and try rounds 2 and 4 on that. It would be the case you already know since 11 November (built on Windows), it would say nothing about the app folder built on the Mac, and it would have no Drive secret (round 3 impossible, self-test line `Drive sign-in parts` at `NOT set up in this build`). Is that stopgap worth doing, yes or no?
