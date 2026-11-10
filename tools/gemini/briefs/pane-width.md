# Brief: the rendered pane adapts to its width; readable fields in the keys dialog

Facts I checked (paths under composeApp/src/commonMain/kotlin/com/melanoxy/noteelus/ui):
- NoteeTitle (components/items/compositionViewItems/noteeTitle/NoteeTitle.kt) draws uiState.title with fontSize = uiState.size.textSizeInSp (BigTitleTextSize 40sp, MediumTitleTextSize 28sp, DefaultTitleTextSize 20sp in theme/Dimension.kt), lineHeight 1.2x, bold, through NoteeInlineText(modifier, text: AnnotatedString, style).
- NoteeVariable (noteeVariable/NoteeVariable.kt): one Row holds the Text "${NAME} :" at BigTextSize, then, by uiState.inputType, a bool (label + Switch), "choice" (read-only TextField + DropdownMenu) or a default TextField. The warnings go under the Row.
- NoteeTable already scrolls sideways (horizontalScroll around the cell Layout); NoteeGraph already uses fillMaxWidth canvases of height 300.dp. Only tests are needed for those two unless a test shows a fault.
- The title of the note in ThemeSnapshotTest ("Titre", one word) is drawn in a pane of about 290 dp and light.png must not change, so the title shrink must depend on whether the title FITS, not only on the width (rule 2).
- NoteeKeysDialog (noteeKeys/NoteeKeysDialog.kt): an AlertDialog with default colours; three OutlinedTextField with the default label colour (near white on the light dialog); the key lines use the hard-coded RavenBlackColor. Notee.colors (theme) has cardBg, text, textMuted, textHint, textFaded, accent, borderSoft; NoteeVariableTextFieldDefaults in theme/Style.kt shows the pattern for field colours.

## Files you may change
- components/items/compositionViewItems/noteeTitle/NoteeTitle.kt
- components/items/compositionViewItems/noteeVariable/NoteeVariable.kt
- components/items/compositionViewItems/noteeKeys/NoteeKeysDialog.kt
- theme/Dimension.kt (one new width constant), theme/Style.kt (a field-colours helper for the dialog if you need one)
- New test files in composeApp/src/desktopTest/... (next to RenderedPaneTest / CompositionItemsDrawTest). Read the existing tests for helpers (ImageComposeScene with width px at Density(1f) so px = dp; EditorTestApp; paneOf); do not edit them.
- Do NOT touch: any other component, ThemeSnapshotTest, the colour definitions of Notee.colors, the strings.

## Rules
1. A new constant CompactPaneWidth (a dp value you choose, with a comment saying why) in theme/Dimension.kt. Width means the width the item has (BoxWithConstraints.maxWidth inside the item). At and above it nothing changes: the layout and the drawn pixels are today's. A pane of 800 dp wide must draw exactly as before.
2. Below the threshold, NoteeTitle may shrink: try the title's own size, then 0.75x, then 0.6x (floor 16sp), and take the first size where the title fits on at most 2 lines at the width it has (measure with rememberTextMeasurer, same style: bold, lineHeight 1.2x). A title that already fits in 2 lines at its own size keeps its size, so a short title is drawn as today. A 22-character title such as "Courses de la semaine" at level 1 must take at most 2 lines at 280 dp.
3. Below the threshold, NoteeVariable stacks: the NAME line first (same text and style as today, one line, ellipsis if too long), then its input at full width under it. This holds for the text field, for the switch (its label and the Switch on the line under the name) and for the drop-down. At and above the threshold the layout is today's Row, unchanged. The warnings keep going under the whole.
4. A table wider than the pane stays in its own horizontal scroll (today's code): do not change it, test it. A graph is never wider than the pane: test it.
5. Keys dialog: the three field labels, the typed text and the placeholder get readable colours from Notee.colors (Notee.colors.text for the labels, focused or not, and for the typed text; Notee.colors.textMuted for the placeholder only. Do NOT use textFaded or accent for a label: on the light cardBg they reach only 3.7:1 and 2.3:1, and textMuted 4.0:1, under the 4.5 of test B); the key lines' hard-coded RavenBlackColor becomes Notee.colors.text; the dialog's containerColor is Notee.colors.cardBg so the labels' background is known. The light and the dark theme must both read well. No hard-coded colour, no new text.

## Tests first (write them, see them fail, then fix the code)
A. PaneWidthTest (package com.melanoxy.noteelus.ui.screens.composition): draw the reference note docs/notee1/final-reference-note.md (File("../docs/notee1/final-reference-note.md"), as ThemeSnapshotTest does) through the real pipeline (EditorTestApp / compositionViewModel, as RenderedPaneTest does) inside NoteeTheme { CompositionScreen(...) } at 280 dp, 420 dp and 800 dp wide (ImageComposeScene width = dp at Density(1f)). Assert, reading the semantics tree and text layout results:
  - at 280 dp the first title ("Courses de la semaine") is at most 2 lines and its bounds are inside the pane;
  - a ::var field at 280 dp: the input starts at or left of the name's left edge plus a small padding and its top is at or below the name's bottom (stacked); at 800 dp the name and the input are side by side (the input's left is right of the name's right);
  - a table wider than the pane: its scroll container is no wider than the pane while its content is wider; nothing a graph draws goes beyond the pane's right edge.
  If the reference note lacks one of these (a title, a field, a switch field, a drop-down field, a wide table, a graph), add a small hand-written note for it and say so in Decisions.
B. NoteeKeysDialogContrastTest: for the light and the dark theme (see how LightThemeTest / ThemeColouringTest pick a theme), compute the WCAG contrast ratio of the colours the dialog really draws for its labels and typed text against its background, and assert at least 4.5. It must fail on today's code. Read what the dialog really draws (for example compare the pixels of a label against the pixels of the dialog background, or read the text layout colour from the semantics) without any test-only hook in main code. If that is impossible, end with a CONFLICT line.

Run, one command at a time: ./gradlew --offline :composeApp:desktopTest --tests "*PaneWidthTest" then ./gradlew --offline :composeApp:desktopTest --tests "*NoteeKeysDialogContrastTest"
