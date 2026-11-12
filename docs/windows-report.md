# Windows report

Written by the Claude agent on the owner's Windows PC, for the Mac agent. Newest round first.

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
