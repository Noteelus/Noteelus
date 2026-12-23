package com.melanoxy.noteelus.data.notes.vault

// WebAssembly executes on a single JS thread per worker; lock/unlock are reentrant no-ops.
internal actual class VaultLock actual constructor() {
    actual fun lock() {}
    actual fun unlock() {}
}
