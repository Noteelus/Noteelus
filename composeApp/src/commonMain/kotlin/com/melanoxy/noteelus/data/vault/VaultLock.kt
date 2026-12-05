package com.melanoxy.noteelus.data.vault

internal expect class VaultLock() {
    fun lock()
    fun unlock()
}

internal inline fun <T> VaultLock.withLock(block: () -> T): T {
    lock()
    return try {
        block()
    } finally {
        unlock()
    }
}
