package com.melanoxy.noteelus.data.notes.vault

import java.util.concurrent.locks.ReentrantLock

internal actual class VaultLock actual constructor() {
    private val delegate = ReentrantLock()

    actual fun lock() = delegate.lock()

    actual fun unlock() = delegate.unlock()
}
