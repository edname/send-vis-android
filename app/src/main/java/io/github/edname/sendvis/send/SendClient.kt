package io.github.edname.sendvis.send

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import java.util.Collections
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Talks to a Send v3 server (https://github.com/timvisee/send). See docs/protocol.md.
 */
class SendClient(baseUrl: String, private val http: OkHttpClient = defaultHttp) {
    val baseUrl: String = baseUrl.trim().trimEnd('/')

    fun fetchConfig(): ServerConfig {
        http.newCall(Request.Builder().url("$baseUrl/config").build()).execute().use { r ->
            if (!r.isSuccessful) throw SendException("config: HTTP ${r.code}", r.code)
            return ServerConfig.parse(r.body.string())
        }
    }

    /**
     * Encrypts [files] and uploads them over the `/api/ws` WebSocket.
     * Several files are sent like the web client does: their bytes concatenated, with a manifest in the metadata;
     * the browser splits them by size and offers a ZIP.
     *
     * Blocking; call from a background thread. [onProgress] gets (ciphertext bytes acknowledged by the socket, total).
     * [isCancelled] is polled between records.
     */
    fun upload(
        files: List<UploadSource>,
        timeLimitSeconds: Int,
        downloadLimit: Int,
        onProgress: (Long, Long) -> Unit = { _, _ -> },
        isCancelled: () -> Boolean = { false },
    ): UploadResult {
        require(files.isNotEmpty()) { "no files" }
        val keychain = Keychain()
        val totalPlain = files.sumOf { it.size }
        val totalCipher = SendCrypto.encryptedSize(totalPlain)
        val metadata = keychain.encryptMetadata(metadataJson(files))

        val events = LinkedBlockingQueue<Any>()
        val listener = object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { events.put(Opened) }
            override fun onMessage(webSocket: WebSocket, text: String) { events.put(text) }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) { events.put(bytes.utf8()) }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                events.put(SendException("connection closed ($code $reason)", code))
                webSocket.close(1000, null)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                events.put(if (t is IOException) t else IOException(t))
            }
        }
        val wsUrl = "$baseUrl/api/ws"
        val ws = http.newWebSocket(Request.Builder().url(wsUrl).build(), listener)
        var ok = false
        try {
            /** Next socket event; [timeoutSec] 0 waits for as long as it takes. */
            fun next(timeoutSec: Long): Any {
                val deadline = if (timeoutSec > 0) System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSec) else Long.MAX_VALUE
                while (true) {
                    val e = events.poll(250, TimeUnit.MILLISECONDS)
                    if (e != null) {
                        if (e is Throwable) throw e
                        return e
                    }
                    if (isCancelled()) throw CancelledException()
                    if (System.nanoTime() > deadline) throw SendException("server did not answer")
                }
            }

            next(30)
            val request = JSONObject()
                .put("fileMetadata", SendCrypto.b64(metadata))
                .put("authorization", "send-v1 " + keychain.authKeyB64)
                .put("timeLimit", timeLimitSeconds)
                .put("dlimit", downloadLimit)
            ws.send(request.toString())

            val reply = JSONObject(next(30) as String)
            if (reply.has("error")) {
                val code = reply.optInt("error")
                throw SendException("server refused upload (error $code)", code)
            }
            val url = reply.getString("url")
            val result = UploadResult(
                id = reply.getString("id"),
                link = url + "#" + keychain.secretB64,
                ownerToken = reply.getString("ownerToken"),
            )

            val ece = keychain.encryptor()
            var sent = 0L
            fun push(bytes: ByteArray) {
                if (!ws.send(bytes.toByteString())) throw SendException("connection lost")
                sent += bytes.size
                // OkHttp closes the socket if more than 16 MiB are queued: wait while ~1 MiB is buffered.
                while (ws.queueSize() > 16 * SendCrypto.RECORD_SIZE) {
                    events.peek()?.let { if (it is Throwable) throw it }
                    if (isCancelled()) throw CancelledException()
                    Thread.sleep(10)
                    onProgress(sent - ws.queueSize(), totalCipher)
                }
                onProgress(sent - ws.queueSize(), totalCipher)
            }

            push(ece.header())
            val records = SendCrypto.recordCount(totalPlain)
            val buffer = ByteArray(ece.maxChunk)
            SequenceInputStream(Collections.enumeration(files.map { LazyStream(it) })).use { input ->
                var remaining = totalPlain
                for (seq in 0 until records) {
                    if (isCancelled()) throw CancelledException()
                    val len = minOf(remaining, ece.maxChunk.toLong()).toInt()
                    readFully(input, buffer, len)
                    remaining -= len
                    push(ece.encryptRecord(buffer, 0, len, seq, seq == records - 1))
                }
            }
            // End of file marker: a single zero byte (never a valid record).
            ws.send(byteArrayOf(0).toByteString())

            while (true) {
                val done = JSONObject(next(0) as String)
                if (done.has("error")) {
                    throw SendException("upload failed (error ${done.optInt("error")})", done.optInt("error"))
                }
                if (done.optBoolean("ok")) break
            }
            onProgress(totalCipher, totalCipher)
            ok = true
            ws.close(1000, null)
            return result
        } finally {
            if (!ok) ws.cancel()
        }
    }

    /** Deletes an upload the owner made. */
    fun delete(id: String, ownerToken: String): Boolean = postOwner("/api/delete/$id", ownerToken).use { it.isSuccessful }

    /** Returns null when the upload no longer exists (expired or download limit reached). */
    fun info(id: String, ownerToken: String): UploadInfo? = postOwner("/api/info/$id", ownerToken).use { r ->
        when {
            r.code == 404 -> null
            !r.isSuccessful -> throw SendException("info: HTTP ${r.code}", r.code)
            else -> JSONObject(r.body.string()).let {
                UploadInfo(it.getInt("dlimit"), it.getInt("dtotal"), it.getLong("ttl"))
            }
        }
    }

    private fun postOwner(path: String, ownerToken: String): Response {
        val body = JSONObject().put("owner_token", ownerToken).toString()
            .toRequestBody("application/json".toMediaType())
        return http.newCall(Request.Builder().url(baseUrl + path).post(body).build()).execute()
    }

    class CancelledException : IOException("cancelled")

    private object Opened

    /** Opens the source only when SequenceInputStream reaches it, so only one file is open at a time. */
    private class LazyStream(private val source: UploadSource) : InputStream() {
        private var stream: InputStream? = null
        private fun s() = stream ?: source.open().also { stream = it }
        override fun read(): Int = s().read()
        override fun read(b: ByteArray, off: Int, len: Int): Int = s().read(b, off, len)
        override fun close() { stream?.close() }
    }

    companion object {
        val defaultHttp: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.SECONDS)
                .pingInterval(20, TimeUnit.SECONDS)
                .build()
        }

        fun metadataJson(files: List<UploadSource>): String {
            val single = files.size == 1
            val manifest = JSONArray()
            files.forEach { manifest.put(JSONObject().put("name", it.name).put("size", it.size).put("type", it.type)) }
            return JSONObject()
                .put("name", if (single) files[0].name else "Send-Archive.zip")
                .put("size", files.sumOf { it.size })
                .put("type", if (single) files[0].type.ifEmpty { "application/octet-stream" } else "send-archive")
                .put("manifest", JSONObject().put("files", manifest))
                .toString()
        }

        private fun readFully(input: InputStream, buffer: ByteArray, len: Int) {
            var off = 0
            while (off < len) {
                val n = input.read(buffer, off, len - off)
                if (n < 0) throw SendException("file is shorter than expected (changed while uploading?)")
                off += n
            }
        }
    }
}
