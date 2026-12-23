package com.melanoxy.noteelus.core.platform

import com.melanoxy.noteelus.core.notee.NoteeKey
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFRetain
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.dataWithBytes
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecItemUpdate
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleWhenUnlockedThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrLabel
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitAll
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnAttributes
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

private const val SERVICE = "com.melanoxy.noteelus.keys"

// errSecDuplicateItem: an item of this class, service and account is already there
private const val DUPLICATE_ITEM = -25299

// The keys of an iPhone or an iPad, in its Keychain: each a generic password of the service
// com.melanoxy.noteelus.keys, its account the name, its label the host, only so that the list reads
// no secret, and its data the key as noteeKeyText writes it, host and secret. The host a key is sent
// to is the one in that data, never the label, which another process of the user can change without
// touching the secret. A key can be read while the device is unlocked, and only on this device: it
// is never synced, nor restored to another one.
// A store that fails keeps nothing and says nothing: a key not saved is a key not listed
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class KeychainNoteeKeyStore(private val service: String = SERVICE) : NoteeKeyStore {

    override fun keyOf(name: String): NoteeKey? = withQuery(
        kSecAttrAccount to name.lowercase(),
        kSecReturnAttributes to kCFBooleanTrue,
        kSecReturnData to kCFBooleanTrue,
        kSecMatchLimit to kSecMatchLimitOne,
    ) { query ->
        val item = copyMatching(query) as? Map<*, *> ?: return@withQuery null
        val data = item.valueOf(kSecValueData) as? NSData ?: return@withQuery null
        val bytes = data.toByteArray()
        try {
            noteeKeyOfText(bytes.decodeToString())
        } finally {
            bytes.fill(0)
        }
    }

    override fun keys(): List<NoteeKeyInfo> = withQuery(
        kSecReturnAttributes to kCFBooleanTrue,
        kSecMatchLimit to kSecMatchLimitAll,
    ) { query ->
        val items = copyMatching(query) as? List<*> ?: return@withQuery emptyList()
        items.mapNotNull { entry ->
            val item = entry as? Map<*, *> ?: return@mapNotNull null
            NoteeKeyInfo(
                item.valueOf(kSecAttrAccount) as? String ?: return@mapNotNull null,
                item.valueOf(kSecAttrLabel) as? String ?: return@mapNotNull null,
            )
        }.sortedBy { it.name }
    }

    // The item is added; when the name has one, it is updated in place. Nothing is deleted first, so
    // a save that fails leaves the key the name had
    override fun save(name: String, key: NoteeKey): Boolean {
        val small = name.lowercase()
        val data = noteeKeyText(key).encodeToByteArray()
        try {
            val added = withQuery(
                kSecAttrAccount to small,
                kSecAttrLabel to key.host,
                kSecValueData to data.toNSData(),
                kSecAttrAccessible to kSecAttrAccessibleWhenUnlockedThisDeviceOnly,
            ) { attributes -> SecItemAdd(attributes, null) }
            if (added == errSecSuccess) return true
            if (added != DUPLICATE_ITEM) return false
            return withQuery(kSecAttrAccount to small) { query ->
                withDictionary(
                    kSecAttrLabel to key.host,
                    kSecValueData to data.toNSData(),
                    kSecAttrAccessible to kSecAttrAccessibleWhenUnlockedThisDeviceOnly,
                ) { changes -> SecItemUpdate(query, changes) == errSecSuccess }
            }
        } finally {
            data.fill(0)
        }
    }

    override fun delete(name: String) {
        withQuery(kSecAttrAccount to name.lowercase()) { query -> SecItemDelete(query) }
    }

    // Runs block with a query of the generic passwords of Noteelus and these pairs, then releases
    // it. A value is a constant of the Security framework, or a Kotlin value, a String or an
    // NSData, retained for the query and released with it
    private fun <T> withQuery(vararg pairs: Pair<CFStringRef?, Any?>, block: (CFDictionaryRef?) -> T): T =
        withDictionary(
            kSecClass to kSecClassGenericPassword,
            kSecAttrService to service,
            *pairs,
            block = block,
        )

    // Runs block with a dictionary of these pairs, then releases it
    private fun <T> withDictionary(vararg pairs: Pair<CFStringRef?, Any?>, block: (CFDictionaryRef?) -> T): T {
        val dictionary = CFDictionaryCreateMutable(null, 0.convert(), kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        val retained = mutableListOf<CFTypeRef?>()
        try {
            pairs.forEach { (key, value) ->
                val ref = value as? CPointer<*> ?: CFBridgingRetain(value).also { retained.add(it) }
                CFDictionaryAddValue(dictionary, key, ref)
            }
            return block(dictionary)
        } finally {
            retained.forEach { if (it != null) CFRelease(it) }
            CFRelease(dictionary)
        }
    }

    // What the Keychain finds for the query, a Map for one item and a List for all, or null when it
    // finds nothing
    private fun copyMatching(query: CFDictionaryRef?): Any? = memScoped {
        val result = alloc<CFTypeRefVar>()
        if (SecItemCopyMatching(query, result.ptr) == errSecSuccess) CFBridgingRelease(result.value) else null
    }

    // The value of a constant of the Security framework in an item read from the Keychain. The keys
    // of the item are compared as texts, whatever class holds them
    private fun Map<*, *>.valueOf(constant: CFStringRef?): Any? {
        val wanted = CFBridgingRelease(CFRetain(constant)).toString()
        return entries.firstOrNull { it.key.toString() == wanted }?.value
    }

    // An empty NSData has no first byte to pin
    private fun NSData.toByteArray(): ByteArray {
        val size = length.toInt()
        if (size == 0) return ByteArray(0)
        val result = ByteArray(size)
        result.usePinned { memcpy(it.addressOf(0), bytes, length) }
        return result
    }

    private fun ByteArray.toNSData(): NSData {
        if (isEmpty()) return NSData()
        return usePinned { NSData.dataWithBytes(it.addressOf(0), size.toULong()) }
    }
}
