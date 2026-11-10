package com.melanoxy.noteelus.data.services

// Opens a file of a note in the app the system gives its kind: the default app on a computer, the
// one Android picks, Quick Look on iOS, a fake in the tests. Each platform binds its own in
// platformModule
interface FileOpener {
    // Throws when nothing can open the file, so that the pane can say so
    suspend fun open(path: String)
}

// Loads the sounds of a note. The pane plays one at a time and releases it before it loads another
interface SoundPlayer {
    // Whether the app plays a file of this name itself. When it cannot, the play button opens the
    // file in the system's player instead
    fun playsItself(name: String): Boolean

    // Throws when the file cannot be read as a sound
    fun load(path: String): Sound
}

// A sound loaded by a SoundPlayer, until it is released. Called on the main thread only
interface Sound {
    val durationMillis: Long
    val positionMillis: Long

    // False once it is paused or has played to its end
    val isPlaying: Boolean

    // Plays from where it is, or from the start once it has played to its end
    fun play()
    fun pause()
    fun release()
}
