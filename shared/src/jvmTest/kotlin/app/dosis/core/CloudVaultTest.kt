package app.dosis.core

import app.dosis.core.cloud.CloudVault
import app.dosis.core.cloud.CryptoProvider
import app.dosis.core.cloud.RecoveryCode
import app.dosis.core.journal.JournalState
import app.dosis.core.model.Medicine
import kotlinx.coroutines.runBlocking
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Same javax.crypto code as the Android app's provider. */
private object JvmCrypto : CryptoProvider {
    private val rng = SecureRandom()
    override fun random(size: Int) = ByteArray(size).also { rng.nextBytes(it) }
    override suspend fun deriveKey(secret: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(secret.toCharArray(), salt, iterations, 256)).encoded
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

class CloudVaultTest {
    private val vault = CloudVault(JvmCrypto, iterations = 1_000)
    private val state = JournalState(mapOf("m" to Medicine("m", "Omeprazol", "20 mg")))

    @Test
    fun secretOpensTheJournalAndAWrongOneDoesNot() = runBlocking<Unit> {
        val created = vault.create("mi clave larga")
        val blob = vault.sealJournal(created.dataKey, state)
        assertTrue("Omeprazol" !in blob)
        val key = assertNotNull(vault.unlock(created.keyFile, "mi clave larga"))
        assertEquals(state, vault.openJournal(key, blob))
        assertNull(vault.unlock(created.keyFile, "otra clave"))
        assertFailsWith<Exception> { vault.openJournal(JvmCrypto.random(32), blob) }
    }

    @Test
    fun theRecoveryCodeSetsANewSecretAndTheOldOneStopsWorking() = runBlocking<Unit> {
        val created = vault.create("olvidada")
        val blob = vault.sealJournal(created.dataKey, state)
        // Typed by hand: lower case, no dashes, O instead of 0.
        val typed = created.recoveryCode.lowercase().replace("-", " ").replace('0', 'o')
        val (keyFile, key) = assertNotNull(vault.recover(created.keyFile, typed, "nueva clave"))
        assertEquals(state, vault.openJournal(key, blob))
        assertNotNull(vault.unlock(keyFile, "nueva clave"))
        assertNull(vault.unlock(keyFile, "olvidada"))
        assertNull(vault.recover(created.keyFile, "AAAA-AAAA-AAAA-AAAA-AAAA-AAAA", "x"))
        // The same code still works after the change.
        assertNotNull(vault.recover(keyFile, created.recoveryCode, "otra más"))
    }

    @Test
    fun recoveryCodeLooksRightAndKeyFileRoundTrips() = runBlocking<Unit> {
        val code = RecoveryCode.generate(JvmCrypto)
        assertTrue(Regex("^[0-9A-HJKMNP-TV-Z]{4}(-[0-9A-HJKMNP-TV-Z]{4}){5}$").matches(code), code)
        val created = vault.create("clave")
        assertEquals(created.keyFile, CloudVault.decodeKeyFile(CloudVault.encodeKeyFile(created.keyFile)))
    }
}
