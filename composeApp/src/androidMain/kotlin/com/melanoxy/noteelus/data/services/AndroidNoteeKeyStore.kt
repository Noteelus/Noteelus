package com.melanoxy.noteelus.data.services

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.melanoxy.noteelus.notee.NoteeKey
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.ProviderException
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
// no key. A store that fails keeps nothing and says nothing: a key not saved is a key not listed
class AndroidNoteeKeyStore(context: Context) : NoteeKeyStore {

    private val preferences = context.getSharedPreferences("noteelus_keys", Context.MODE_PRIVATE)

    override fun keyOf(name: String): NoteeKey? {
        val small = name.lowercase()
        val parts = preferences.getString(SEALED + small, null)?.split(':') ?: return null
        if (parts.size != 2) return null
        val secretKey = existingSecretKey() ?: return null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(TAG_BITS, Base64.decode(parts[0])))
            cipher.updateAAD(small.encodeToByteArray())
            noteeKeyOfText(cipher.doFinal(Base64.decode(parts[1])).decodeToString())
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: ProviderException) {
            null // the AndroidKeyStore refused
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    override fun keys(): List<NoteeKeyInfo> = preferences.all
        .mapNotNull { (entry, host) -> if (entry.startsWith(HOST) && host is String) NoteeKeyInfo(entry.removePrefix(HOST), host) else null }
        .sortedBy { it.name }

    override fun save(name: String, key: NoteeKey) {
        val small = name.lowercase()
        try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey())
            cipher.updateAAD(small.encodeToByteArray())
            val ciphertext = cipher.doFinal(noteeKeyText(key).encodeToByteArray())
            preferences.edit()
                .putString(HOST + small, key.host)
                .putString(SEALED + small, Base64.encode(cipher.iv) + ":" + Base64.encode(ciphertext))
                .apply()
        } catch (_: GeneralSecurityException) {
            delete(name)
        } catch (_: ProviderException) {
            delete(name) // the AndroidKeyStore refused
        }
    }

    override fun delete(name: String) {
        val small = name.lowercase()
        preferences.edit().remove(HOST + small).remove(SEALED + small).apply()
    }

    // The key of the AndroidKeyStore, made on the first save; never made only to read
    @Synchronized
    private fun secretKey(): SecretKey = existingSecretKey() ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE).run {
        init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        generateKey()
    }

    private fun existingSecretKey(): SecretKey? = try {
        KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }.getKey(ALIAS, null) as? SecretKey
    } catch (_: GeneralSecurityException) {
        null
    } catch (_: ProviderException) {
        null
    } catch (_: IOException) {
        null
    }

    private companion object {
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val ALIAS = "noteelus-keys"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val TAG_BITS = 128
        const val HOST = "host:"
        const val SEALED = "key:"
    }
}
