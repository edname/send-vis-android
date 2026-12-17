package io.github.edname.sendvis.send

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream
import kotlin.random.Random

class SendCryptoTest {
    /** RFC 8188 section 3.1 example: "I am the walrus", rs = 4096. */
    @Test
    fun rfc8188Example() {
        val ikm = SendCrypto.unb64("yqdlZ-tYemfogSmv7Ws5PQ")
        val salt = SendCrypto.unb64("I1BsxtFttlv3u_Oo94xnmw")
        val ece = Ece(ikm, salt, rs = 4096)
        val plain = "I am the walrus".toByteArray()
        val body = ece.header() + ece.encryptRecord(plain, 0, plain.size, 0, last = true)
        assertEquals("I1BsxtFttlv3u_Oo94xnmwAAEAAA-NAVub2qFgBEuQKRapoZu-IxkIva3MEB1PD-ly8Thjg", SendCrypto.b64(body))
    }

    /** RFC 5869 test case 1. */
    @Test
    fun hkdfVector() {
        val ikm = ByteArray(22) { 0x0b }
        val salt = ByteArray(13) { it.toByte() }
        val info = ByteArray(10) { (0xf0 + it).toByte() }
        val okm = SendCrypto.hkdf(ikm, salt, info, 42)
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            okm.joinToString("") { "%02x".format(it) },
        )
    }

    @Test
    fun encryptedSizeMatchesSendFormula() {
        // Send: 21 + size + 17 * ceil(size / 65519)
        assertEquals(21L + 1 + 17, SendCrypto.encryptedSize(1))
        assertEquals(21L + 65519 + 17, SendCrypto.encryptedSize(65519))
        assertEquals(21L + 65520 + 34, SendCrypto.encryptedSize(65520))
    }

    @Test
    fun multiRecordRoundTrip() {
        val keychain = Keychain()
        val ece = keychain.encryptor()
        val data = Random(1).nextBytes(SendCrypto.CHUNK_SIZE * 2 + 1000)
        val out = ByteArrayOutputStream()
        out.write(ece.header())
        val records = SendCrypto.recordCount(data.size.toLong())
        assertEquals(3L, records)
        var pos = 0
        for (seq in 0 until records) {
            val len = minOf(SendCrypto.CHUNK_SIZE, data.size - pos)
            val rec = ece.encryptRecord(data, pos, len, seq, seq == records - 1)
            if (seq < records - 1) assertEquals(SendCrypto.RECORD_SIZE, rec.size)
            out.write(rec)
            pos += len
        }
        val body = out.toByteArray()
        assertEquals(SendCrypto.encryptedSize(data.size.toLong()), body.size.toLong())
        val decrypted = Ece(keychain.secret, body.copyOfRange(0, 16)).decryptAll(body)
        assertArrayEquals(data, decrypted)
    }

    @Test
    fun metadataRoundTrip() {
        val k = Keychain()
        val json = """{"name":"a.jpg","size":3}"""
        assertEquals(json, Keychain(k.secret).decryptMetadata(k.encryptMetadata(json)))
        assertEquals(64, k.authKey.size)
    }
}
