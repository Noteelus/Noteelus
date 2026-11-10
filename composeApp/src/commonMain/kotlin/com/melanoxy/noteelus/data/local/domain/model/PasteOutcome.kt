package com.melanoxy.noteelus.data.local.domain.model

// What Coller did in the explorer, so that the explorer can say it in a sentence
enum class PasteOutcome {
    Pasted,
    AlreadyThere, // a cut item pasted where it already is: nothing changed
    SourceGone, // the item remembered was deleted since, or is in the Corbeille
    TargetGone, // the folder to paste into was deleted since
}
