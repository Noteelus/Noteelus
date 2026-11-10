package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.notee.NoteeKey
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
// of the service com.melanoxy.noteelus.keys, its account the name, its label the host, so that the
// list reads no secret, and its data the secret. The secret goes from this process to the Keychain
// and back, never through a command line, which any process can read.
// A store that fails keeps nothing and says nothing: a key not saved is a key not listed
class MacKeychainNoteeKeyStore : NoteeKeyStore {

    override fun keyOf(name: String): NoteeKey? = Keychain.withQuery(
        Keychain.constant("kSecAttrAccount") to name.lowercase(),
        Keychain.constant("kSecReturnAttributes") to Keychain.TRUE,
        Keychain.constant("kSecReturnData") to Keychain.TRUE,
        Keychain.constant("kSecMatchLimit") to Keychain.constant("kSecMatchLimitOne"),
    ) { query ->
        val result = PointerByReference()
        if (Keychain.security.SecItemCopyMatching(query, result) != 0 || result.value == null) return@withQuery null
        val item = CFDictionaryRef(result.value)
        try {
            if (!item.isTypeID(CoreFoundation.DICTIONARY_TYPE_ID)) return@withQuery null
            val host = Keychain.textOf(item, "kSecAttrLabel") ?: return@withQuery null
            val secret = Keychain.bytesOf(item, "kSecValueData") ?: return@withQuery null
            NoteeKey(host, secret.decodeToString())
        } finally {
            item.release()
        }
    }

    override fun keys(): List<NoteeKeyInfo> = Keychain.withQuery(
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
                    Keychain.textOf(item, "kSecAttrLabel") ?: return@mapNotNull null,
                )
            }.sortedBy { it.name }
        } finally {
            items.release()
        }
    }

    // The item of the name goes first, so that the new one takes its place
    override fun save(name: String, key: NoteeKey) {
        delete(name)
        val secret = key.secret.encodeToByteArray()
        Keychain.withQuery(
            Keychain.constant("kSecAttrAccount") to name.lowercase(),
            Keychain.constant("kSecAttrLabel") to key.host,
            Keychain.constant("kSecValueData") to secret,
        ) { attributes -> Keychain.security.SecItemAdd(attributes, null) }
        secret.fill(0)
    }

    override fun delete(name: String) {
        Keychain.withQuery(Keychain.constant("kSecAttrAccount") to name.lowercase()) { query ->
            Keychain.security.SecItemDelete(query)
        }
    }
}

// The three calls of the Security framework the store makes
@Suppress("FunctionName")
private interface Security : Library {
    fun SecItemAdd(attributes: CFDictionaryRef, result: Pointer?): Int
    fun SecItemCopyMatching(query: CFDictionaryRef, result: PointerByReference): Int
    fun SecItemDelete(query: CFDictionaryRef): Int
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

    // Runs block with a query of the generic passwords of Noteelus and these pairs, then releases
    // it. A value is a String, the bytes of a CFData, or a constant. What is made for the query is
    // released with it, as the query holds it; the bytes copied for a CFData are cleared
    fun <T> withQuery(vararg pairs: Pair<CFStringRef, Any>, block: (CFDictionaryRef) -> T): T {
        val query = CoreFoundation.INSTANCE.CFDictionaryCreateMutable(null, CFIndex(0), keyCallBacks, valueCallBacks)
        try {
            (listOf(constant("kSecClass") to constant("kSecClassGenericPassword"), constant("kSecAttrService") to SERVICE) + pairs)
                .forEach { (key, value) ->
                    when (value) {
                        is CFTypeRef -> query.setValue(key, value)
                        is String -> CFStringRef.createCFString(value).also { query.setValue(key, it) }.release()
                        is ByteArray -> dataOf(value).also { query.setValue(key, it) }.release()
                    }
                }
            return block(query)
        } finally {
            query.release()
        }
    }

    // The text of an attribute of an item, null when it holds no text
    fun textOf(item: CFDictionaryRef, attribute: String): String? {
        val value = item.getValue(constant(attribute)) ?: return null
        val text = CFStringRef(value)
        return if (text.isTypeID(CoreFoundation.STRING_TYPE_ID)) text.stringValue() else null
    }

    // The bytes of an attribute of an item, null when it holds no data
    fun bytesOf(item: CFDictionaryRef, attribute: String): ByteArray? {
        val value = item.getValue(constant(attribute)) ?: return null
        val data = CFDataRef(value)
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

    private const val SERVICE = "com.melanoxy.noteelus.keys"
}
