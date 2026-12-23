package com.melanoxy.noteelus.data.notes.vault

// The owner's decision of 14 November (docs/design/encrypted-containers.md, « Decided while building
// the password at the exit and the merge »): « quand on sort une note chiffrée vers clair un mot de
// passe doit être demandé de toute façon ». A note, a folder or rows leave an encrypted container
// (moved or copied, to a plain place or into another encrypted container) only with that container's
// password typed for that very action, open or not; a move out made on another device is followed
// here only with it too.
//
// The proof that it was typed: a pass the vault gives once the password opened the container's key
// file (never compared with anything kept), counted with the unlock's wrong tries and their wait.
// Only the vault makes one; the border, or Drive's pass, spends it once; it is good for a short while
// and goes with its container's lock. It holds no key and no password
class ExitPass internal constructor(val containerUuid: String, internal val issuedAtMillis: Long, internal val scope: ExitScope? = null) {
    override fun toString() = "ExitPass($containerUuid)"
}

// What a pass was asked for at the border (the review of the password at the exit): the rows of that
// very paste, and how many notes the question said leave its container. The border moves no other
// row out of it with that pass, nor more notes (a folder that gained some meanwhile asks again).
// null: Drive's « Sortir aussi ici… », whose yes is bound to what it showed (DriveCrossings.approve)
class ExitScope(val rows: Set<com.melanoxy.noteelus.core.database.model.PastedRow>, val notes: Int)

// What a password typed at the exit gave: the vault's answer (Done, Wrong with its wait, …), and the
// pass when it is Done
class ExitAnswer(val answer: VaultAnswer, val pass: ExitPass?)

// How long a pass stays good: the question answered, the action follows at once
internal const val EXIT_PASS_MILLIS = 2 * 60_000L
