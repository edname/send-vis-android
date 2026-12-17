package io.github.edname.sendvis.update

import android.content.Context
import android.os.Build
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** A newer version published on GitHub Releases. */
data class Release(val version: String, val pageUrl: String, val apkUrl: String?)

/**
 * Asks GitHub for the latest release of this app. Only notifies: the APK is downloaded by the browser and installed
 * by the system, so the app needs no install permission. Off for copies installed by an F-Droid client, which
 * updates them itself. The only data sent is a plain HTTPS request to api.github.com.
 */
object UpdateChecker {
    const val REPO = "edname/send-vis-android"
    private const val LATEST = "https://api.github.com/repos/$REPO/releases/latest"

    /** Installer packages of F-Droid and its common alternative clients. */
    private val FDROID_INSTALLERS = setOf(
        "org.fdroid.fdroid", "org.fdroid.basic", "org.fdroid.fdroid.privileged",
        "com.looker.droidify", "com.machiav3lli.fdroid", "eu.bubu1.fdroidclassic", "in.sunilpaulmathew.izzyondroid",
    )

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    }

    fun installedFromFdroid(context: Context): Boolean = installer(context) in FDROID_INSTALLERS

    private fun installer(context: Context): String? = runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(context.packageName)
        }
    }.getOrNull()

    /** The latest release if it is newer than [currentVersion]; null otherwise or on any error. Blocking. */
    fun newerThan(currentVersion: String): Release? = runCatching {
        val request = Request.Builder().url(LATEST).header("Accept", "application/vnd.github+json").build()
        http.newCall(request).execute().use { r ->
            if (!r.isSuccessful) return null
            parse(r.body.string())
        }
    }.getOrNull()?.takeIf { isNewer(it.version, currentVersion) }

    /** Parses GitHub's "latest release" JSON; drafts and pre-releases are ignored. */
    fun parse(json: String): Release? {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val assets = o.optJSONArray("assets")
        val apk = assets?.let { a ->
            (0 until a.length()).map { a.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
        }
        return Release(o.getString("tag_name").removePrefix("v"), o.getString("html_url"), apk)
    }

    /** Numeric comparison of dotted versions ("0.10.0" > "0.9.1"); anything after "-" is ignored. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
