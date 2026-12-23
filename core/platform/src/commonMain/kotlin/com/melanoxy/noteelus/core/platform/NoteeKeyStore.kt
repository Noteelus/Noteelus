package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.NoteeKey
import com.melanoxy.noteelus.core.notee.NoteeKeyVault

// The keys of this device (M8): each a name, the one host it is sent to, and its secret, kept in the
// store of the platform and never in a note. A secret is read only to fill in a request, and is never
// listed, shown or logged. Names compare in any case, as every name of Notee does
interface NoteeKeyStore : NoteeKeyVault {

    // The name and the host of each key of this device, in the order of their names
    fun keys(): List<NoteeKeyInfo>

    // Keeps the key under this name, in place of the one it may have, and says whether it did. A save
    // that fails leaves the key the name had before as it was
    fun save(name: String, key: NoteeKey): Boolean

    fun delete(name: String)
}

// A key as it is listed: never its secret
data class NoteeKeyInfo(val name: String, val host: String)

// The store of a platform that has none: it keeps no key, and a note that wants one says so
object NoNoteeKeyStore : NoteeKeyStore {
    override fun keyOf(name: String): NoteeKey? = null
    override fun keys(): List<NoteeKeyInfo> = emptyList()
    override fun save(name: String, key: NoteeKey) = false
    override fun delete(name: String) {}
}

// Whether a store can keep keys on this device
val NoteeKeyStore.canKeepKeys get() = this !is NoNoteeKeyStore
