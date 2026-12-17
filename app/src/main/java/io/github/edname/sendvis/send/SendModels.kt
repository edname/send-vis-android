package io.github.edname.sendvis.send

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.io.InputStream

/** One file to upload. [open] must return exactly [size] bytes. */
interface UploadSource {
    val name: String
    val size: Long
    val type: String
    fun open(): InputStream
}

data class UploadResult(
    val id: String,
    /** Full link including the secret fragment, e.g. https://send.vis.ee/download/abc/#secret */
    val link: String,
    val ownerToken: String,
)

/** Limits and defaults published by the server at `/config`. */
data class ServerConfig(
    val maxFileSize: Long,
    val maxDownloads: Int,
    val maxExpireSeconds: Int,
    val maxFilesPerArchive: Int,
    val downloadCounts: List<Int>,
    val expireTimes: List<Int>,
    val defaultDownloads: Int,
    val defaultExpire: Int,
) {
    companion object {
        /** What send.vis.ee published on 2026-12-17 (docs/protocol.md). */
        val FALLBACK = ServerConfig(
            maxFileSize = 2_684_354_560L,
            maxDownloads = 20,
            maxExpireSeconds = 259_200,
            maxFilesPerArchive = 64,
            downloadCounts = listOf(1, 2, 3, 5, 10, 20),
            expireTimes = listOf(300, 3600, 86_400, 259_200),
            defaultDownloads = 1,
            defaultExpire = 86_400,
        )

        fun parse(json: String): ServerConfig {
            val o = JSONObject(json)
            val limits = o.getJSONObject("LIMITS")
            val defaults = o.getJSONObject("DEFAULTS")
            fun ints(a: JSONArray) = List(a.length()) { a.getInt(it) }
            return ServerConfig(
                maxFileSize = limits.getLong("MAX_FILE_SIZE"),
                maxDownloads = limits.getInt("MAX_DOWNLOADS"),
                maxExpireSeconds = limits.getInt("MAX_EXPIRE_SECONDS"),
                maxFilesPerArchive = limits.optInt("MAX_FILES_PER_ARCHIVE", 64),
                downloadCounts = ints(defaults.getJSONArray("DOWNLOAD_COUNTS")),
                expireTimes = ints(defaults.getJSONArray("EXPIRE_TIMES_SECONDS")),
                defaultDownloads = defaults.getInt("DOWNLOADS"),
                defaultExpire = defaults.getInt("EXPIRE_SECONDS"),
            )
        }
    }
}

/** Remaining downloads and lifetime of an upload, from `/api/info/:id`. */
data class UploadInfo(val downloadLimit: Int, val downloadCount: Int, val ttlMillis: Long)

class SendException(message: String, val code: Int? = null) : IOException(message)
