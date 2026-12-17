package io.github.edname.sendvis.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/** One finished upload kept on this device (the link contains the secret, so it never leaves the phone). */
data class HistoryEntry(
    val id: String,
    val server: String,
    val link: String,
    val ownerToken: String,
    val name: String,
    val fileCount: Int,
    val size: Long,
    val createdAt: Long,
    val expiresAt: Long,
    val downloadLimit: Int,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("server", server).put("link", link).put("ownerToken", ownerToken)
        .put("name", name).put("fileCount", fileCount).put("size", size)
        .put("createdAt", createdAt).put("expiresAt", expiresAt).put("downloadLimit", downloadLimit)

    companion object {
        fun fromJson(o: JSONObject) = HistoryEntry(
            id = o.getString("id"),
            server = o.getString("server"),
            link = o.getString("link"),
            ownerToken = o.getString("ownerToken"),
            name = o.getString("name"),
            fileCount = o.optInt("fileCount", 1),
            size = o.optLong("size"),
            createdAt = o.optLong("createdAt"),
            expiresAt = o.optLong("expiresAt"),
            downloadLimit = o.optInt("downloadLimit", 1),
        )
    }
}

/** Settings and upload history in SharedPreferences. */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("sendvis", Context.MODE_PRIVATE)

    var server: String
        get() = prefs.getString("server", DEFAULT_SERVER) ?: DEFAULT_SERVER
        set(value) = prefs.edit { putString("server", value) }

    /** 0 = take the server's default. */
    var expireSeconds: Int
        get() = prefs.getInt("expire", 0)
        set(value) = prefs.edit { putInt("expire", value) }

    var downloads: Int
        get() = prefs.getInt("downloads", 0)
        set(value) = prefs.edit { putInt("downloads", value) }

    /** Start uploading right away when files are shared to the app. */
    var autoUploadOnShare: Boolean
        get() = prefs.getBoolean("autoUpload", true)
        set(value) = prefs.edit { putBoolean("autoUpload", value) }

    /** Look for a newer version on GitHub when the app starts (not used for F-Droid installs). */
    var checkUpdates: Boolean
        get() = prefs.getBoolean("checkUpdates", true)
        set(value) = prefs.edit { putBoolean("checkUpdates", value) }

    /** Version the user chose to skip with "Later"; it is not offered again. */
    var skippedVersion: String?
        get() = prefs.getString("skippedVersion", null)
        set(value) = prefs.edit { putString("skippedVersion", value) }

    var history: List<HistoryEntry>
        get() {
            val raw = prefs.getString("history", null) ?: return emptyList()
            return runCatching {
                val a = JSONArray(raw)
                List(a.length()) { HistoryEntry.fromJson(a.getJSONObject(it)) }
            }.getOrDefault(emptyList())
        }
        set(value) {
            val a = JSONArray()
            value.take(MAX_HISTORY).forEach { a.put(it.toJson()) }
            prefs.edit { putString("history", a.toString()) }
        }

    companion object {
        const val DEFAULT_SERVER = "https://send.vis.ee"
        const val MAX_HISTORY = 50
    }
}
