package io.github.edname.sendvis.send

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Client-side cryptography of the Send v3 protocol (timvisee/send, formerly Firefox Send), see docs/protocol.md.
 *
 * Everything here is plain JVM code so it can be unit-tested without Android.
 */
object SendCrypto {
    /** ECE record size used by Send. */
    const val RECORD_SIZE = 65536
    const val TAG_LENGTH = 16
    /** salt(16) + rs(4) + idlen(1), keyid is empty. */
    const val HEADER_LENGTH = 21
    /** Plaintext bytes per record: rs - tag - 1 delimiter byte. */
    const val CHUNK_SIZE = RECORD_SIZE - TAG_LENGTH - 1

    private val random = SecureRandom()

    fun randomBytes(n: Int): ByteArray = ByteArray(n).also { random.nextBytes(it) }

    /** Same as Send's `encryptedSize()`: size of the uploaded ciphertext for [size] plaintext bytes. */
    fun encryptedSize(size: Long, rs: Int = RECORD_SIZE): Long {
        val overhead = TAG_LENGTH + 1L
        val records = (size + (rs - overhead) - 1) / (rs - overhead)
        return HEADER_LENGTH + size + overhead * records
    }

    /** Number of ECE records for [size] plaintext bytes (always at least one). */
    fun recordCount(size: Long, rs: Int = RECORD_SIZE): Long {
        val chunk = rs - TAG_LENGTH - 1L
        return maxOf(1L, (size + chunk - 1) / chunk)
    }

    /** RFC 5869 HKDF with HMAC-SHA-256. An empty salt means HashLen zero bytes, like WebCrypto. */
    fun hkdf(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(32) else salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)
        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        val out = ByteArrayOutputStream()
        var t = ByteArray(0)
        var counter = 1
        while (out.size() < length) {
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            out.write(t)
            counter++
        }
        return out.toByteArray().copyOf(length)
    }

    /** Send's arrayToB64: base64url without padding. */
    fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun unb64(text: String): ByteArray = Base64.getUrlDecoder().decode(text.trim().trimEnd('='))

    fun aesGcm(mode: Int, key: ByteArray, iv: ByteArray, data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(TAG_LENGTH * 8, iv))
        return cipher.doFinal(data)
    }
}

/**
 * The per-upload secret and the keys derived from it (Send's `Keychain`).
 * The secret goes into the link fragment (`#…`) and never reaches the server.
 */
class Keychain(val secret: ByteArray = SendCrypto.randomBytes(16)) {
    init {
        require(secret.size == 16) { "Send secret must be 16 bytes" }
    }

    /** AES-128-GCM key for the metadata. */
    val metaKey: ByteArray = SendCrypto.hkdf(secret, ByteArray(0), "metadata".toByteArray(), 16)

    /** HMAC-SHA-256 key; WebCrypto derives HMAC keys with the hash block size, 64 bytes. */
    val authKey: ByteArray = SendCrypto.hkdf(secret, ByteArray(0), "authentication".toByteArray(), 64)

    val secretB64: String get() = SendCrypto.b64(secret)
    val authKeyB64: String get() = SendCrypto.b64(authKey)

    /** Metadata is encrypted with an all-zero IV: the key is used only once per upload. */
    fun encryptMetadata(json: String): ByteArray =
        SendCrypto.aesGcm(Cipher.ENCRYPT_MODE, metaKey, ByteArray(12), json.toByteArray(Charsets.UTF_8))

    fun decryptMetadata(data: ByteArray): String =
        String(SendCrypto.aesGcm(Cipher.DECRYPT_MODE, metaKey, ByteArray(12), data), Charsets.UTF_8)

    /** `send-v1 <HMAC(authKey, nonce)>` header for owner-less download / info requests. */
    fun authHeader(nonceB64: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(authKey, "HmacSHA256"))
        return "send-v1 " + SendCrypto.b64(mac.doFinal(SendCrypto.unb64(nonceB64)))
    }

    fun encryptor(salt: ByteArray = SendCrypto.randomBytes(16)) = Ece(secret, salt)
}

/** RFC 8188 "aes128gcm" content encoding, the way Send's ece.js uses it. */
class Ece(ikm: ByteArray, private val salt: ByteArray, private val rs: Int = SendCrypto.RECORD_SIZE) {
    private val key = SendCrypto.hkdf(ikm, salt, "Content-Encoding: aes128gcm\u0000".toByteArray(), 16)
    private val nonceBase = SendCrypto.hkdf(ikm, salt, "Content-Encoding: nonce\u0000".toByteArray(), 12)
    private val cipher = Cipher.getInstance("AES/GCM/NoPadding")

    val maxChunk: Int get() = rs - SendCrypto.TAG_LENGTH - 1

    fun header(): ByteArray = ByteArray(SendCrypto.HEADER_LENGTH).also {
        salt.copyInto(it, 0)
        it[16] = (rs ushr 24).toByte()
        it[17] = (rs ushr 16).toByte()
        it[18] = (rs ushr 8).toByte()
        it[19] = rs.toByte()
        it[20] = 0
    }

    private fun nonce(seq: Long): ByteArray {
        require(seq in 0..0xFFFFFFFFL) { "record sequence number exceeds limit" }
        val n = nonceBase.copyOf()
        for (i in 0 until 4) {
            n[8 + i] = (n[8 + i].toInt() xor (seq ushr (24 - 8 * i)).toInt()).toByte()
        }
        return n
    }

    /**
     * Encrypts one record. Non-final records are padded to the full record size with a 0x01 delimiter,
     * the final one gets a 0x02 delimiter and no padding (Send's `pad()`).
     */
    fun encryptRecord(data: ByteArray, offset: Int, length: Int, seq: Long, last: Boolean): ByteArray {
        require(length + SendCrypto.TAG_LENGTH < rs) { "data too large for record size" }
        val plainLength = if (last) length + 1 else rs - SendCrypto.TAG_LENGTH
        val plain = ByteArray(plainLength)
        System.arraycopy(data, offset, plain, 0, length)
        plain[length] = if (last) 2 else 1
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce(seq)))
        return cipher.doFinal(plain)
    }

    /** Decrypts a complete aes128gcm body (header + records); used by tests. */
    fun decryptAll(body: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        var pos = SendCrypto.HEADER_LENGTH
        var seq = 0L
        while (pos < body.size) {
            val end = minOf(pos + rs, body.size)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, nonce(seq)))
            val plain = cipher.doFinal(body, pos, end - pos)
            val last = end == body.size
            var i = plain.size - 1
            while (i >= 0 && plain[i] == 0.toByte()) i--
            check(i >= 0) { "no delimiter" }
            check(plain[i] == (if (last) 2 else 1).toByte()) { "bad delimiter" }
            out.write(plain, 0, i)
            pos = end
            seq++
        }
        return out.toByteArray()
    }
}
