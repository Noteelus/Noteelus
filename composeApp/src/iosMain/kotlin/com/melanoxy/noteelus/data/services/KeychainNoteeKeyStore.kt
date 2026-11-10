package com.melanoxy.noteelus.data.services

import com.melanoxy.noteelus.notee.NoteeKey
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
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
import platform.Foundation.NSArray
import platform.Foundation.NSData
import platform.Foundation.NSDictionary
import platform.Foundation.dataWithBytes
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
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

// The keys of an iPhone or an iPad, in its Keychain: each a generic password of the service
// com.melanoxy.noteelus.keys, its account the name, its label the host, so that the list reads no
// secret, and its data the secret. A key can be read once the device has been unlocked after it
// started, and only on this device: it is never synced, nor restored to another one.
// A store that fails keeps nothing and says nothing: a key not saved is a key not listed
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class KeychainNoteeKeyStore : NoteeKeyStore {

    override fun keyOf(name: String): NoteeKey? = withQuery(
        kSecAttrAccount to name.lowercase(),
        kSecReturnAttributes to kCFBooleanTrue,
        kSecReturnData to kCFBooleanTrue,
        kSecMatchLimit to kSecMatchLimitOne,
    ) { query ->
        val item = copyMatching(query) as? NSDictionary ?: return@withQuery null
        val host = item.objectForKey(nsKey(kSecAttrLabel)) as? String ?: return@withQuery null
        val secret = item.objectForKey(nsKey(kSecValueData)) as? NSData ?: return@withQuery null
        NoteeKey(host, secret.toByteArray().decodeToString())
    }

    override fun keys(): List<NoteeKeyInfo> = withQuery(
        kSecReturnAttributes to kCFBooleanTrue,
        kSecMatchLimit to kSecMatchLimitAll,
    ) { query ->
        val items = copyMatching(query) as? NSArray ?: return@withQuery emptyList()
        val account = nsKey(kSecAttrAccount)
        val label = nsKey(kSecAttrLabel)
        (0 until items.count.toInt()).mapNotNull { index ->
            val item = items.objectAtIndex(index.convert()) as? NSDictionary ?: return@mapNotNull null
            NoteeKeyInfo(
                item.objectForKey(account) as? String ?: return@mapNotNull null,
                item.objectForKey(label) as? String ?: return@mapNotNull null,
            )
        }.sortedBy { it.name }
    }

    // The item of the name goes first, so that the new one takes its place
    override fun save(name: String, key: NoteeKey) {
        delete(name)
        val secret = key.secret.encodeToByteArray()
        withQuery(
            kSecAttrAccount to name.lowercase(),
            kSecAttrLabel to key.host,
            kSecValueData to secret.toNSData(),
            kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
        ) { attributes -> SecItemAdd(attributes, null) }
        secret.fill(0)
    }

    override fun delete(name: String) {
        withQuery(kSecAttrAccount to name.lowercase()) { query -> SecItemDelete(query) }
    }

    // Runs block with a query of the generic passwords of Noteelus and these pairs, then releases
    // it. A value is a constant of the Security framework, or a Kotlin value, a String or an
    // NSData, retained for the query and released with it
    private fun <T> withQuery(vararg pairs: Pair<CFStringRef?, Any?>, block: (CFDictionaryRef?) -> T): T {
        val query = CFDictionaryCreateMutable(null, 0.convert(), kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        val retained = mutableListOf<CFTypeRef?>()
        try {
            (listOf(kSecClass to kSecClassGenericPassword, kSecAttrService to SERVICE) + pairs).forEach { (key, value) ->
                val ref = value as? CPointer<*> ?: CFBridgingRetain(value).also { retained.add(it) }
                CFDictionaryAddValue(query, key, ref)
            }
            return block(query)
        } finally {
            retained.forEach { CFRelease(it) }
            CFRelease(query)
        }
    }

    // What the Keychain finds for the query, an NSDictionary for one item and an NSArray for all,
    // or null when it finds nothing
    private fun copyMatching(query: CFDictionaryRef?): Any? = memScoped {
        val result = alloc<CFTypeRefVar>()
        if (SecItemCopyMatching(query, result.ptr) == errSecSuccess) CFBridgingRelease(result.value) else null
    }

    // A constant of the Security framework as the key an NSDictionary is read with: retained here,
    // as CFBridgingRelease gives it back
    private fun nsKey(constant: CFStringRef?): Any = CFBridgingRelease(CFRetain(constant))!!

    // An empty NSData has no first byte for refTo(0) to point at, which throws
    private fun NSData.toByteArray(): ByteArray =
        if (length == 0UL) ByteArray(0) else ByteArray(length.toInt()).apply { memcpy(refTo(0), bytes, length) }

    private fun ByteArray.toNSData(): NSData = memScoped {
        if (isEmpty()) return@memScoped NSData()
        NSData.dataWithBytes(bytes = refTo(0).getPointer(this), length = size.toULong())
    }
}
