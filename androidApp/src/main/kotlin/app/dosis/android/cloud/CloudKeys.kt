package app.dosis.android.cloud

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import app.dosis.android.BuildConfig
import app.dosis.core.cloud.CloudVault
import app.dosis.core.cloud.CryptoProvider
import app.dosis.core.cloud.KeyFile
import com.google.android.gms.auth.blockstore.Blockstore
import com.google.android.gms.auth.blockstore.RetrieveBytesRequest
import com.google.android.gms.auth.blockstore.StoreBytesData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.resume

/** javax.crypto for [CloudVault]: PBKDF2-HMAC-SHA256 and AES-256-GCM. */
object AndroidCrypto : CryptoProvider {
    private val rng = SecureRandom()
    override fun random(size: Int) = ByteArray(size).also { rng.nextBytes(it) }

    override suspend fun deriveKey(secret: String, salt: ByteArray, iterations: Int): ByteArray = withContext(Dispatchers.Default) {
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(secret.toCharArray(), salt, iterations, 256)).encoded
    }

    override suspend fun seal(key: ByteArray, plain: ByteArray): ByteArray {
        val nonce = random(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce))
        return nonce + c.doFinal(plain)
    }

    override suspend fun open(key: ByteArray, sealed: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, sealed, 0, 12))
        return c.doFinal(sealed, 12, sealed.size - 12)
    }
}

/**
 * Where this phone keeps the cloud keys:
 * - the KeyFile (only wrapped keys) in shared preferences, until the cloud holds it too;
 * - the data key wrapped by an Android Keystore key that never leaves the phone;
 * - a copy of the data key in Block Store, so a new phone signed in to the same Google
 *   account gets it back without typing anything (end-to-end encrypted by Google when the
 *   phone has a screen lock).
 */
object CloudKeys {
    private const val PREFS = "cloud"
    private const val ALIAS = "dosis-cloud"
    private const val BLOCK_KEY = "dosis.dataKey"

    val vault = CloudVault(AndroidCrypto)

    /** True when the Supabase project is set in local.properties. */
    val cloudConfigured: Boolean get() = BuildConfig.SUPABASE_URL.isNotBlank() && BuildConfig.SUPABASE_ANON_KEY.isNotBlank()

    fun keyFile(context: Context): KeyFile? =
        prefs(context).getString("keyFile", null)?.let { runCatching { CloudVault.decodeKeyFile(it) }.getOrNull() }

    fun hasDataKey(context: Context) = prefs(context).contains("dataKey")

    /** Keeps a new or re-wrapped vault on this phone and in Block Store. */
    suspend fun save(context: Context, keyFile: KeyFile, dataKey: ByteArray) {
        prefs(context).edit()
            .putString("keyFile", CloudVault.encodeKeyFile(keyFile))
            .putString("dataKey", b64(localWrap(dataKey)))
            .apply()
        runCatching { blockStoreSave(context, dataKey) }
    }

    fun dataKey(context: Context): ByteArray? =
        prefs(context).getString("dataKey", null)?.let { runCatching { localUnwrap(unb64(it)) }.getOrNull() }

    /** New phone: the data key from Block Store, if the old phone saved one. */
    suspend fun restoreFromBlockStore(context: Context): ByteArray? = runCatching {
        suspendCancellableCoroutine { cont ->
            Blockstore.getClient(context)
                .retrieveBytes(RetrieveBytesRequest.Builder().setKeys(listOf(BLOCK_KEY)).build())
                .addOnSuccessListener { cont.resume(it.blockstoreDataMap[BLOCK_KEY]?.bytes) }
                .addOnFailureListener { cont.resume(null) }
        }
    }.getOrNull()

    private suspend fun blockStoreSave(context: Context, dataKey: ByteArray) = suspendCancellableCoroutine { cont ->
        Blockstore.getClient(context)
            .storeBytes(StoreBytesData.Builder().setKey(BLOCK_KEY).setBytes(dataKey).setShouldBackupToCloud(true).build())
            .addOnCompleteListener { cont.resume(Unit) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun keystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun localWrap(data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, keystoreKey())
        return c.iv + c.doFinal(data)
    }

    private fun localUnwrap(data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, keystoreKey(), GCMParameterSpec(128, data, 0, 12))
        return c.doFinal(data, 12, data.size - 12)
    }

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun unb64(s: String) = Base64.decode(s, Base64.NO_WRAP)
}
