package com.melanoxy.noteelus.data.notes.vault

import platform.Foundation.NSRecursiveLock

internal actual class VaultLock actual constructor() {
    private val delegate = NSRecursiveLock()

    actual fun lock() = delegate.lock()

    actual fun unlock() = delegate.unlock()
}
