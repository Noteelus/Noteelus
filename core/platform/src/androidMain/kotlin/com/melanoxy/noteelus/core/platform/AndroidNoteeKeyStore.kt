package com.melanoxy.noteelus.core.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import com.melanoxy.noteelus.core.notee.NoteeKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64

// The keys of an Android device, in the SharedPreferences noteelus_keys, encrypted with AES-256-GCM
// by the key noteelus-keys of the AndroidKeyStore, which never leaves it. Per name, two entries:
// its host in clear, so that the list decrypts nothing, and the iv and the ciphertext of the whole
// key, host and secret, in Base64. The name is bound to its ciphertext, so an entry moved under
// another name does not decrypt, and the host a key is sent to is the one decrypted, never the one
// in clear. An entry that does not decrypt, as on a device the preferences were restored to, gives
// no key and is deleted. A store that fails says nothing and throws nothing, and a save that fails
// keeps the key the name had: a key not saved is a key not listed
// The lock keeps its item apart, in preferences and under a key of its own (preferencesName, alias)
class AndroidNoteeKeyStore(
    context: Context,
    preferencesName: String = "noteelus_keys",
    private val alias: String = "noteelus-keys",
) : NoteeKeyStore {

    private val preferences = context.getSharedPreferences(preferencesName, Context.MODE_PRIVATE)

    override fun keyOf(name: String): NoteeKey? {
        val small = name.lowercase()
        val parts = preferences.getString(SEALED + small, null)?.split(':') ?: return null
        if (parts.size != 2) return null
        val secretKey = existingSecretKey() ?: return null
        return try {
            val iv = Base64.decode(parts[0])
            val payload = Base64.decode(parts[1])
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(small.encodeToByteArray())
            noteeKeyOfText(cipher.doFinal(payload).decodeToString())
        } catch (_: AEADBadTagException) {
            forget(name) // tampered ciphertext or entry from another keystore key
        } catch (_: KeyPermanentlyInvalidatedException) {
            forget(name) // lock screen reset invalidated the keystore key permanently
        } catch (_: InvalidKeyException) {
            forget(name)
        } catch (_: IllegalArgumentException) {
            forget(name) // corrupted Base64 / GCM parameters: never decrypts again
        } catch (_: GeneralSecurityException) {
            null // transient keystore/cipher error: keep the stored entry
        } catch (_: ProviderException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    // Only the names that have their sealed entry: a host alone is a key that cannot be read
    override fun keys(): List<NoteeKeyInfo> = preferences.all
        .mapNotNull { (entry, host) ->
            if (entry.startsWith(HOST) && host is String && preferences.contains(SEALED + entry.removePrefix(HOST))) {
                NoteeKeyInfo(entry.removePrefix(HOST), host)
            } else {
                null
            }
        }
        .sortedBy { it.name }

    // A save that fails changes nothing: the entries of the name stay as they were
    override fun save(name: String, key: NoteeKey): Boolean {
        val small = name.lowercase()
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            cipher.updateAAD(small.encodeToByteArray())
            val ciphertext = cipher.doFinal(noteeKeyText(key).encodeToByteArray())
            preferences.edit()
                .putString(HOST + small, key.host)
                .putString(SEALED + small, Base64.encode(cipher.iv) + ":" + Base64.encode(ciphertext))
                .commit()
        } catch (_: GeneralSecurityException) {
            false
        } catch (_: RuntimeException) {
            false // the AndroidKeyStore refused
        }
    }

    // The entries of a name that no longer decrypts go, and the name gives no key
    private fun forget(name: String): NoteeKey? {
        delete(name)
        return null
    }

    override fun delete(name: String) {
        val small = name.lowercase()
        preferences.edit().remove(HOST + small).remove(SEALED + small).apply()
    }

    // The key of the AndroidKeyStore, made on the first save; never made only to read
    @Synchronized
    private fun secretKey(): SecretKey = existingSecretKey() ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE).run {
        init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }

    private fun existingSecretKey(): SecretKey? = try {
        KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }.getKey(alias, null) as? SecretKey
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: ProviderException) {
        null
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val HOST = "host:"
        const val SEALED = "key:"
    }
}
