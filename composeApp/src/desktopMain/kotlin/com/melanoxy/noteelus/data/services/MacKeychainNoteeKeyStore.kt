package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.notee.NoteeKey
import com.melanoxy.noteelus.data.drive.DRIVE_KEYCHAIN_SERVICE
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.platform.mac.CoreFoundation
import com.sun.jna.platform.mac.CoreFoundation.CFArrayRef
import com.sun.jna.platform.mac.CoreFoundation.CFDataRef
import com.sun.jna.platform.mac.CoreFoundation.CFDictionaryRef
import com.sun.jna.platform.mac.CoreFoundation.CFIndex
import com.sun.jna.platform.mac.CoreFoundation.CFStringRef
import com.sun.jna.platform.mac.CoreFoundation.CFTypeRef
import com.sun.jna.ptr.PointerByReference

// The keys of a Mac, in the login Keychain through the Security framework: each a generic password
// of the service it is given (com.melanoxy.noteelus.keys for the api keys), its account the name, its label « Noteelus » and what it is, its comment the host, only so that
// the list reads no secret, and its data the key as noteeKeyText writes it, host and secret. The
// host a key is sent to is the one in that data, never the comment, which another process of the
// user can change without touching the secret. The secret goes from this process to the Keychain
// and back, never through a command line, which any process can read.
// A store that fails keeps nothing, says nothing and throws nothing, even when the frameworks
// cannot be loaded: a key not saved is a key not listed
class MacKeychainNoteeKeyStore(internal val service: String = NOTEE_KEYS_SERVICE) : NoteeKeyStore {

    override fun keyOf(name: String): NoteeKey? = guarded(null) {
        Keychain.withQuery(
            service,
            Keychain.constant("kSecAttrAccount") to name.lowercase(),
            Keychain.constant("kSecReturnData") to Keychain.TRUE,
            Keychain.constant("kSecMatchLimit") to Keychain.constant("kSecMatchLimitOne"),
        ) { query ->
            val result = PointerByReference()
            if (Keychain.security.SecItemCopyMatching(query, result) != 0 || result.value == null) return@withQuery null
            val data = CFDataRef(result.value)
            try {
                val bytes = Keychain.bytesOfData(data) ?: return@withQuery null
                try {
                    noteeKeyOfText(bytes.decodeToString())
                } finally {
                    bytes.fill(0)
                }
            } finally {
                data.release()
            }
        }
    }

    override fun keys(): List<NoteeKeyInfo> = guarded(emptyList()) {
        Keychain.withQuery(
            service,
            Keychain.constant("kSecReturnAttributes") to Keychain.TRUE,
            Keychain.constant("kSecMatchLimit") to Keychain.constant("kSecMatchLimitAll"),
        ) { query ->
            val result = PointerByReference()
            if (Keychain.security.SecItemCopyMatching(query, result) != 0 || result.value == null) return@withQuery emptyList()
            val items = CFArrayRef(result.value)
            try {
                if (!items.isTypeID(CoreFoundation.ARRAY_TYPE_ID)) return@withQuery emptyList()
                (0 until items.count).mapNotNull { index ->
                    val item = CFDictionaryRef(items.getValueAtIndex(index) ?: return@mapNotNull null)
                    if (!item.isTypeID(CoreFoundation.DICTIONARY_TYPE_ID)) return@mapNotNull null
                    NoteeKeyInfo(
                        Keychain.textOf(item, "kSecAttrAccount") ?: return@mapNotNull null,
                        Keychain.textOf(item, "kSecAttrComment") ?: Keychain.textOf(item, "kSecAttrLabel") ?: return@mapNotNull null,
                    )
                }.sortedBy { it.name }
            } finally {
                items.release()
            }
        }
    }

    // The name macOS shows for the item, in Trousseaux d'accès and when it asks to let the app read
    // it: the app's name and what the item is, never the account's address or a host
    private fun labelOf(name: String) = when (service) {
        DRIVE_KEYCHAIN_SERVICE -> "Noteelus (Google Drive)"
        NOTEE_KEYS_SERVICE -> "Noteelus ($name)"
        else -> "Noteelus"
    }

    // The item is added; when the name has one, it is updated in place. Nothing is deleted first, so
    // a save that fails leaves the key the name had
    override fun save(name: String, key: NoteeKey): Boolean = guarded(false) {
        val small = name.lowercase()
        val data = noteeKeyText(key).encodeToByteArray()
        try {
            val added = Keychain.withQuery(
                service,
                Keychain.constant("kSecAttrAccount") to small,
                Keychain.constant("kSecAttrLabel") to labelOf(small),
                Keychain.constant("kSecAttrComment") to key.host,
                Keychain.constant("kSecValueData") to data,
            ) { attributes -> Keychain.security.SecItemAdd(attributes, null) }
            when (added) {
                0 -> true
                DUPLICATE_ITEM -> Keychain.withQuery(service, Keychain.constant("kSecAttrAccount") to small) { query ->
                    Keychain.withDictionary(
                        Keychain.constant("kSecAttrLabel") to labelOf(small),
                        Keychain.constant("kSecAttrComment") to key.host,
                        Keychain.constant("kSecValueData") to data,
                    ) { changes -> Keychain.security.SecItemUpdate(query, changes) == 0 }
                }
                else -> false
            }
        } finally {
            data.fill(0)
        }
    }

    override fun delete(name: String) {
        guarded(Unit) {
            Keychain.withQuery(service, Keychain.constant("kSecAttrAccount") to name.lowercase()) { query ->
                Keychain.security.SecItemDelete(query)
            }
            Unit
        }
    }

    // Whatever the frameworks do, including when they cannot be loaded (UnsatisfiedLinkError, the
    // failure of the Keychain object to start, an invalid memory access), nothing escapes
    private inline fun <T> guarded(failed: T, block: () -> T): T = try {
        block()
    } catch (_: Exception) {
        failed
    } catch (_: Error) {
        failed
    }

    private companion object {
        const val DUPLICATE_ITEM = -25299 // errSecDuplicateItem
    }
}

// The calls of the Security framework the store makes
@Suppress("FunctionName")
private interface Security : Library {
    fun SecItemAdd(attributes: CFDictionaryRef, result: Pointer?): Int
    fun SecItemCopyMatching(query: CFDictionaryRef, result: PointerByReference): Int
    fun SecItemDelete(query: CFDictionaryRef): Int
    fun SecItemUpdate(query: CFDictionaryRef, changes: CFDictionaryRef): Int
}

// The frameworks, loaded the first time a key is read or kept, never on another system
private object Keychain {
    private val coreFoundation = NativeLibrary.getInstance("CoreFoundation")
    private val securityLibrary = NativeLibrary.getInstance("Security")
    val security: Security = Native.load("Security", Security::class.java)
    val TRUE = CFTypeRef(coreFoundation.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0))
    private val keyCallBacks = coreFoundation.getGlobalVariableAddress("kCFTypeDictionaryKeyCallBacks")
    private val valueCallBacks = coreFoundation.getGlobalVariableAddress("kCFTypeDictionaryValueCallBacks")

    // A constant of the Security framework, as kSecAttrAccount: a CFString it owns
    fun constant(name: String) = CFStringRef(securityLibrary.getGlobalVariableAddress(name).getPointer(0))

    // Runs block with a query of the generic passwords of Noteelus and these pairs, then releases it
    fun <T> withQuery(service: String, vararg pairs: Pair<CFStringRef, Any>, block: (CFDictionaryRef) -> T): T =
        withDictionary(
            constant("kSecClass") to constant("kSecClassGenericPassword"),
            constant("kSecAttrService") to service,
            *pairs,
            block = block,
        )

    // Runs block with a dictionary of these pairs, then releases it. A value is a String, the bytes
    // of a CFData, or a constant. What is made for the dictionary is released with it, as it holds
    // it; the bytes copied for a CFData are cleared
    fun <T> withDictionary(vararg pairs: Pair<CFStringRef, Any>, block: (CFDictionaryRef) -> T): T {
        val dictionary = CoreFoundation.INSTANCE.CFDictionaryCreateMutable(null, CFIndex(0), keyCallBacks, valueCallBacks)
        try {
            pairs.forEach { (key, value) ->
                when (value) {
                    is CFTypeRef -> dictionary.setValue(key, value)
                    is String -> CFStringRef.createCFString(value).also { dictionary.setValue(key, it) }.release()
                    is ByteArray -> dataOf(value).also { dictionary.setValue(key, it) }.release()
                }
            }
            return block(dictionary)
        } finally {
            dictionary.release()
        }
    }

    // The text of an attribute of an item, null when it holds no text
    fun textOf(item: CFDictionaryRef, attribute: String): String? {
        val value = item.getValue(constant(attribute)) ?: return null
        val text = CFStringRef(value)
        return if (text.isTypeID(CoreFoundation.STRING_TYPE_ID)) text.stringValue() else null
    }

    // The bytes a CFData holds, null when it is no CFData
    fun bytesOfData(data: CFDataRef): ByteArray? {
        if (!data.isTypeID(CoreFoundation.DATA_TYPE_ID)) return null
        val length = data.length
        return if (length == 0) ByteArray(0) else data.bytePtr.getByteArray(0, length)
    }

    private fun dataOf(bytes: ByteArray): CFDataRef {
        if (bytes.isEmpty()) return CoreFoundation.INSTANCE.CFDataCreate(null, null, CFIndex(0))
        val memory = Memory(bytes.size.toLong())
        memory.write(0, bytes, 0, bytes.size)
        val data = CoreFoundation.INSTANCE.CFDataCreate(null, memory, CFIndex(bytes.size.toLong()))
        memory.clear()
        return data
    }
}
