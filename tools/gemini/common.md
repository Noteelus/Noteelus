# Rules for every task

You work alone and cannot ask a question. Read these rules, then the task below.

- Work only inside the current folder. Never read or write a file outside it (no Gradle cache, no library source): one refused read ends your run.
- Run one shell command at a time. Never chain commands with `&&`, `;` or `|`. Never use git.
- To check your work, run `./gradlew --offline :<module>:desktopTest --tests "<TestClass>"` on the test classes of the task, never the whole suite. The module is the folder the test is in: `feature/pane/src/desktopTest/...` is `:feature:pane`, `composeApp/src/desktopTest/...` is `:composeApp`.
- The code is in Gradle modules by layer (`core/`, `data/`, `feature/`, the app in `composeApp/`): a module only uses modules below it, and a file's package is its folder (`docs/ARCHITECTURE.md`). Never add a dependency to a `build.gradle.kts` unless the task says so.
- CONFLICT: if the task contradicts the code, or two of its sentences contradict each other, stop. Change nothing more, and end your answer with a line starting with `CONFLICT:` that says what contradicts what. Never work around it.
- Change only the files the task names, plus new files it allows. If the task cannot be done within them, that is a CONFLICT.
- commonMain is common Kotlin: no `.java`, no reflection, no JVM-only API. Never add a hook to main code that only a test uses.
- Texts shown to the user are string resources, in `core/resources/src/commonMain/composeResources/values/strings.xml` (English) and `values-fr-rFR/strings.xml` (French). Colours come from `Notee.colors` or `MaterialTheme.colorScheme`, never a hard-coded colour.
- New UI must look like it was always part of the app, and as finished: before drawing anything, read how the nearest existing element is built (its composable, `core/designsystem/src/commonMain/.../theme/Style.kt`, `Dimension.kt`, `Type.kt`) and reuse its shapes, spacings, text styles, icons and animations. No default Material look next to a styled neighbour, no size or radius typed as a new number when `Dimension.kt` has one, a hover, pressed and focused state where the neighbours have them, and it must fit a phone's width.
- Comments are short full sentences that say why, as the code around them does.
- Write the tests the task asks for first, see them fail, then make them pass.

End your answer with three sections: `Decisions` (every choice the task did not dictate), `Files changed`, and `Tests run` with their results.

# Task

