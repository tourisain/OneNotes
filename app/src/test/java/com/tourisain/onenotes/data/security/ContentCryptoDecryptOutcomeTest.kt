package com.tourisain.onenotes.data.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * ContentCrypto itself needs the Android keystore, so the "failed" versus "empty" contract it relies on is
 * covered through the pure helper it delegates to.
 */
class ContentCryptoDecryptOutcomeTest {
    @Test
    fun keepsSuccessfulEmptyPlaintextDistinctFromFailure() {
        val plaintext = decryptOutcomeOrNull("enc:v1:payload", isEncrypted = true) { "" }

        assertEquals("", plaintext)
    }

    @Test
    fun returnsNullWhenDecryptionFails() {
        val plaintext = decryptOutcomeOrNull("enc:v1:payload", isEncrypted = true) { error("keystore key is gone") }

        assertNull(plaintext)
    }

    @Test
    fun returnsPlaintextWhenDecryptionSucceeds() {
        val plaintext = decryptOutcomeOrNull("enc:v2:payload", isEncrypted = true) { "[]" }

        assertEquals("[]", plaintext)
    }

    @Test
    fun passesUnencryptedValuesThroughWithoutDecrypting() {
        val plaintext = decryptOutcomeOrNull("[]", isEncrypted = false) { error("must not decrypt plain values") }

        assertEquals("[]", plaintext)
    }
}
