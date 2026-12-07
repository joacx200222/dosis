package app.dosis.core.cloud

import app.dosis.core.journal.JournalCodec
import app.dosis.core.journal.JournalState
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/**
 * The crypto each platform brings: Android uses javax.crypto, the web uses SubtleCrypto.
 * Keys are 32 bytes (AES-256); [seal] returns nonce + ciphertext + tag (AES-GCM).
 */
interface CryptoProvider {
    fun random(size: Int): ByteArray

    /** PBKDF2-HMAC-SHA256, 32 bytes. */
    suspend fun deriveKey(secret: String, salt: ByteArray, iterations: Int): ByteArray

    suspend fun seal(key: ByteArray, plain: ByteArray): ByteArray

    /** Throws when the key is wrong or the data was changed. */
    suspend fun open(key: ByteArray, sealed: ByteArray): ByteArray
}

/**
 * What the cloud keeps next to the encrypted journal. The journal is encrypted with a random
 * data key; the data key is stored only wrapped, once with the user's secret key and once with
 * the recovery code. The server never sees the secret, the code or the data key.
 */
@Serializable
data class KeyFile(
    val version: Int = 1,
    val iterations: Int,
    val secretSalt: String,
    val secretWrapped: String,
    val recoverySalt: String,
    val recoveryWrapped: String,
)

@OptIn(ExperimentalEncodingApi::class)
class CloudVault(private val crypto: CryptoProvider, private val iterations: Int = DEFAULT_ITERATIONS) {

    class Created(val keyFile: KeyFile, val dataKey: ByteArray, val recoveryCode: String)

    /** New vault for [secret]. Show [Created.recoveryCode] once; it is the way back if the secret is forgotten. */
    suspend fun create(secret: String): Created {
        val dataKey = crypto.random(32)
        val code = RecoveryCode.generate(crypto)
        return Created(wrap(dataKey, secret, RecoveryCode.normalize(code)), dataKey, code)
    }

    /** The data key, or null when [secret] is wrong. */
    suspend fun unlock(keyFile: KeyFile, secret: String): ByteArray? =
        unwrap(keyFile.secretWrapped, keyFile.secretSalt, secret, keyFile.iterations)

    /** Forgot the secret: the recovery code opens the vault and sets [newSecret]. Null when the code is wrong. */
    suspend fun recover(keyFile: KeyFile, code: String, newSecret: String): Pair<KeyFile, ByteArray>? {
        val dataKey = unwrap(keyFile.recoveryWrapped, keyFile.recoverySalt, RecoveryCode.normalize(code), keyFile.iterations)
            ?: return null
        return rewrapSecret(keyFile, dataKey, newSecret) to dataKey
    }

    /** New secret, same data key and same recovery code: nothing has to be re-uploaded. */
    suspend fun changeSecret(keyFile: KeyFile, dataKey: ByteArray, newSecret: String): KeyFile = rewrapSecret(keyFile, dataKey, newSecret)

    suspend fun sealJournal(dataKey: ByteArray, state: JournalState): String =
        Base64.encode(crypto.seal(dataKey, JournalCodec.encode(state).encodeToByteArray()))

    /** Throws when the key is wrong or the blob was tampered with. */
    suspend fun openJournal(dataKey: ByteArray, blob: String): JournalState =
        JournalCodec.decode(crypto.open(dataKey, Base64.decode(blob)).decodeToString())

    // Same iteration count as the recovery wrap, so one KeyFile.iterations fits both.
    private suspend fun rewrapSecret(keyFile: KeyFile, dataKey: ByteArray, secret: String): KeyFile {
        val salt = crypto.random(16)
        val wrapped = crypto.seal(crypto.deriveKey(secret, salt, keyFile.iterations), dataKey)
        return keyFile.copy(secretSalt = Base64.encode(salt), secretWrapped = Base64.encode(wrapped))
    }

    private suspend fun wrap(dataKey: ByteArray, secret: String, code: String): KeyFile {
        val s1 = crypto.random(16)
        val s2 = crypto.random(16)
        return KeyFile(
            iterations = iterations,
            secretSalt = Base64.encode(s1),
            secretWrapped = Base64.encode(crypto.seal(crypto.deriveKey(secret, s1, iterations), dataKey)),
            recoverySalt = Base64.encode(s2),
            recoveryWrapped = Base64.encode(crypto.seal(crypto.deriveKey(code, s2, iterations), dataKey)),
        )
    }

    private suspend fun unwrap(wrapped: String, salt: String, secret: String, iterations: Int): ByteArray? = runCatching {
        crypto.open(crypto.deriveKey(secret, Base64.decode(salt), iterations), Base64.decode(wrapped))
    }.getOrNull()

    companion object {
        /** OWASP's figure for PBKDF2-HMAC-SHA256. */
        const val DEFAULT_ITERATIONS = 600_000

        private val json = Json { ignoreUnknownKeys = true }
        fun encodeKeyFile(k: KeyFile): String = json.encodeToString(KeyFile.serializer(), k)
        fun decodeKeyFile(text: String): KeyFile = json.decodeFromString(KeyFile.serializer(), text)
    }
}

/** 24 characters in Crockford base32 (120 random bits), shown as six groups: "7KQ2-…". */
object RecoveryCode {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"

    fun generate(crypto: CryptoProvider): String {
        val bytes = crypto.random(15)
        val out = StringBuilder()
        var buffer = 0
        var bits = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) {
                bits -= 5
                out.append(ALPHABET[(buffer shr bits) and 31])
            }
        }
        return out.chunked(4).joinToString("-")
    }

    /** Typed back by a person: any case, with or without dashes, O for 0 and I or L for 1. */
    fun normalize(code: String): String = code.uppercase()
        .filter { it.isLetterOrDigit() }
        .map { when (it) { 'O' -> '0'; 'I', 'L' -> '1'; else -> it } }
        .joinToString("")
}
