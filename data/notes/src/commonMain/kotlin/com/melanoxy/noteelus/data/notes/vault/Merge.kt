package com.melanoxy.noteelus.data.notes.vault

// Two devices encrypted the same container, each with its own key; Drive keeps the first's key file
// and the second keeps its own container out of Drive. The owner's answer of 14 November,
// « fusionner »: on the second device, with the first device's password (or its recovery key), its
// notes are sealed again under the first's key (ContainerVault.mergeInto)

// The first device's key file as Drive holds it, and its Drive file
class FirstKeyFile(val text: String, val fileId: String, val revision: String)

sealed interface MergeAnswer {
    data object Done : MergeAnswer

    // This device's password does not open its own key file (or none was given while it is locked)
    data class WrongHere(val retryAtMillis: Long) : MergeAnswer

    // The first device's password, or its recovery key, does not open Drive's key file
    data class WrongOther(val retryAtMillis: Long) : MergeAnswer

    // A wrong password before: the unlock's own wait
    data class Waiting(val retryAtMillis: Long) : MergeAnswer

    // Nothing changed: no cipher here, the container gone, a key file damaged or of a newer Noteelus,
    // a note or a file that does not open, nothing to merge
    data class Refused(val answer: VaultAnswer) : MergeAnswer
}
