package com.melanoxy.noteelus.data.services

import java.util.concurrent.CopyOnWriteArrayList

// Never the system's app, which would open on the screen: it keeps the paths it was asked to open
class RecordingFileOpener : FileOpener {

    val opened = CopyOnWriteArrayList<String>()

    @Volatile
    var fails = false // as when no app opens the kind

    override suspend fun open(path: String) {
        opened += path
        check(!fails) { "No app for this file" }
    }
}

// Sounds that play silently, with the time a test gives them
class FakeSoundPlayer : SoundPlayer {

    class FakeSound(val path: String) : Sound {
        @Volatile var isReleased = false
        @Volatile override var isPlaying = false
        @Volatile override var positionMillis = 0L
        override val durationMillis = 90_000L
        override fun play() { isPlaying = true }
        override fun pause() { isPlaying = false }
        override fun release() { isPlaying = false; isReleased = true }
    }

    val loaded = CopyOnWriteArrayList<FakeSound>()

    // The extensions this device cannot decode, as .m4a on the desktop
    val opensOutside = mutableSetOf<String>()

    override fun playsItself(name: String) = name.substringAfterLast('.').lowercase() !in opensOutside

    override fun load(path: String): Sound = FakeSound(path).also { loaded += it }

    // The sounds that play now
    val playing get() = loaded.filter { it.isPlaying }.map { it.path }
}
