package io.github.edname.sendvis.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.net.toUri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.edname.sendvis.BuildConfig
import io.github.edname.sendvis.R
import io.github.edname.sendvis.data.HistoryEntry
import io.github.edname.sendvis.data.Store
import io.github.edname.sendvis.data.TextSource
import io.github.edname.sendvis.data.UriSource
import io.github.edname.sendvis.send.SendClient
import io.github.edname.sendvis.send.SendException
import io.github.edname.sendvis.send.ServerConfig
import io.github.edname.sendvis.send.UploadSource
import io.github.edname.sendvis.update.Release
import io.github.edname.sendvis.update.UpdateChecker
import java.io.File
import java.io.IOException

sealed interface Phase {
    data object Idle : Phase
    data object Preparing : Phase
    data class Uploading(val sent: Long, val total: Long) : Phase
    data class Done(val entry: HistoryEntry) : Phase
    data class Failed(val message: String) : Phase
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)

    val files = mutableStateListOf<UploadSource>()
    var phase by mutableStateOf<Phase>(Phase.Idle)
        private set
    var config by mutableStateOf(ServerConfig.FALLBACK)
        private set
    var server by mutableStateOf(store.server)
        private set
    var expireSeconds by mutableIntStateOf(0)
        private set
    var downloads by mutableIntStateOf(0)
        private set
    var autoUpload by mutableStateOf(store.autoUploadOnShare)
        private set
    var history by mutableStateOf(store.history.filter { it.expiresAt > System.currentTimeMillis() })
        private set
    /** Updates come from F-Droid for copies it installed; the GitHub check is then hidden. */
    val fromFdroid = UpdateChecker.installedFromFdroid(app)
    var checkUpdates by mutableStateOf(store.checkUpdates)
        private set
    /** A newer release on GitHub, shown as a card until downloaded or skipped. */
    var update by mutableStateOf<Release?>(null)
        private set
    /** One-shot notice for a snackbar (e.g. skipped files). */
    var notice by mutableStateOf<String?>(null)

    @Volatile private var cancelled = false
    private var refreshJob: Job? = null

    init {
        applyConfig(ServerConfig.FALLBACK)
        loadConfig()
        checkForUpdate()
    }

    private fun checkForUpdate() {
        if (fromFdroid || !checkUpdates) return
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { UpdateChecker.newerThan(BuildConfig.VERSION_NAME) }
            if (r != null && r.version != store.skippedVersion) update = r
        }
    }

    fun changeCheckUpdates(on: Boolean) {
        checkUpdates = on
        store.checkUpdates = on
        if (on) checkForUpdate() else update = null
    }

    /** "Later": hide this version for good; the next one is offered again. */
    fun skipUpdate() {
        store.skippedVersion = update?.version
        update = null
    }

    /**
     * Drops history entries the server no longer has (download limit reached, expired or deleted elsewhere).
     * Called from MainActivity.onResume; a check still running is not started twice.
     */
    fun refreshHistory() {
        val snapshot = history
        if (snapshot.isEmpty() || refreshJob?.isActive == true) return
        refreshJob = viewModelScope.launch {
            val gone = withContext(Dispatchers.IO) {
                snapshot.filter { e ->
                    runCatching { SendClient(e.server).info(e.id, e.ownerToken) == null }.getOrDefault(false)
                }.map { it.id }.toSet()
            }
            if (gone.isNotEmpty()) {
                history = history.filter { it.id !in gone }
                store.history = history
            }
        }
    }

    private fun str(id: Int, vararg args: Any) = getApplication<Application>().getString(id, *args)
    private fun plural(id: Int, n: Int) = getApplication<Application>().resources.getQuantityString(id, n, n)

    private fun applyConfig(c: ServerConfig) {
        config = c
        expireSeconds = store.expireSeconds.takeIf { it in c.expireTimes } ?: c.defaultExpire
        downloads = store.downloads.takeIf { it in c.downloadCounts } ?: c.defaultDownloads
    }

    private fun loadConfig() {
        val url = server
        viewModelScope.launch {
            val c = withContext(Dispatchers.IO) { runCatching { SendClient(url).fetchConfig() }.getOrNull() }
            if (c != null && url == server) applyConfig(c)
        }
    }

    fun setExpire(seconds: Int) { expireSeconds = seconds; store.expireSeconds = seconds }
    fun setDownloadLimit(n: Int) { downloads = n; store.downloads = n }
    fun changeAutoUpload(on: Boolean) { autoUpload = on; store.autoUploadOnShare = on }

    /** Returns false when [url] is not a usable https/http address. */
    fun setServerUrl(url: String): Boolean {
        val clean = url.trim().trimEnd('/')
        val parsed = clean.toUri()
        if (parsed.scheme !in listOf("https", "http") || parsed.host.isNullOrEmpty()) return false
        server = clean
        store.server = clean
        applyConfig(ServerConfig.FALLBACK)
        loadConfig()
        return true
    }

    val busy: Boolean get() = phase is Phase.Preparing || phase is Phase.Uploading

    /** Adds picked or shared files; [startUpload] begins right away (share target). */
    fun addUris(uris: List<Uri>, startUpload: Boolean = false) {
        if (busy || uris.isEmpty()) return
        if (phase !is Phase.Idle) reset()
        phase = Phase.Preparing
        viewModelScope.launch {
            var failed = 0
            val added = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    runCatching { UriSource.from(getApplication(), uri) }.getOrElse { failed++; null }
                }
            }
            val empty = added.count { it.size == 0L }
            added.filter { it.size > 0 }.forEach { add -> if (files.none { it is UriSource && it.uri == add.uri }) files.add(add) }
            phase = Phase.Idle
            if (failed + empty > 0) notice = plural(R.plurals.files_skipped, failed + empty)
            if (startUpload && files.isNotEmpty()) upload()
        }
    }

    fun addText(text: String, subject: String?, startUpload: Boolean = false) {
        if (busy) return
        if (phase !is Phase.Idle) reset()
        val base = subject?.replace(Regex("[\\\\/:*?\"<>|\\n]"), " ")?.trim()?.take(60)?.ifEmpty { null }
            ?: str(R.string.text_file_name)
        files.add(TextSource(text, "$base.txt"))
        if (startUpload) upload()
    }

    fun remove(file: UploadSource) { if (!busy) files.remove(file) }

    fun upload() {
        if (busy || files.isEmpty()) return
        val list = files.toList()
        val total = list.sumOf { it.size }
        val c = config
        when {
            list.size > c.maxFilesPerArchive -> { phase = Phase.Failed(plural(R.plurals.error_too_many, c.maxFilesPerArchive)); return }
            total > c.maxFileSize -> { phase = Phase.Failed(str(R.string.error_too_big, formatSize(c.maxFileSize))); return }
        }
        val url = server
        val expire = expireSeconds
        val limit = downloads
        cancelled = false
        phase = Phase.Uploading(0, 1)
        viewModelScope.launch {
            try {
                val started = System.currentTimeMillis()
                val result = withContext(Dispatchers.IO) {
                    SendClient(url).upload(list, expire, limit,
                        onProgress = { sent, all -> phase = Phase.Uploading(sent, all) },
                        isCancelled = { cancelled })
                }
                val entry = HistoryEntry(
                    id = result.id, server = url, link = result.link, ownerToken = result.ownerToken,
                    name = if (list.size == 1) list[0].name else plural(R.plurals.n_files, list.size),
                    fileCount = list.size, size = total, createdAt = started,
                    expiresAt = started + expire * 1000L, downloadLimit = limit,
                )
                history = listOf(entry) + history.filter { it.id != entry.id }
                store.history = history
                files.clear()
                clearCache()
                phase = Phase.Done(entry)
            } catch (e: SendClient.CancelledException) {
                phase = Phase.Idle
            } catch (e: SendException) {
                phase = Phase.Failed(
                    when (e.code) {
                        400 -> str(R.string.error_rejected)
                        413 -> str(R.string.error_too_big, formatSize(c.maxFileSize))
                        else -> str(R.string.error_upload, e.message ?: "")
                    }
                )
            } catch (e: IOException) {
                phase = Phase.Failed(str(R.string.error_network, e.message ?: e.javaClass.simpleName))
            } catch (e: Exception) {
                phase = Phase.Failed(str(R.string.error_upload, e.message ?: e.javaClass.simpleName))
            }
        }
    }

    fun cancel() { cancelled = true }

    /** Back to an empty form (keeps history). */
    fun reset() {
        if (busy) return
        phase = Phase.Idle
    }

    fun dismissError() { if (phase is Phase.Failed) phase = Phase.Idle }

    fun delete(entry: HistoryEntry) {
        history = history.filter { it.id != entry.id }
        store.history = history
        if ((phase as? Phase.Done)?.entry?.id == entry.id) phase = Phase.Idle
        viewModelScope.launch(Dispatchers.IO) {
            // Best effort: the entry is already gone locally; if the server is unreachable the upload simply expires.
            try { SendClient(entry.server).delete(entry.id, entry.ownerToken) } catch (_: IOException) {}
        }
    }

    private fun clearCache() {
        File(getApplication<Application>().cacheDir, "shared").listFiles()?.forEach { it.delete() }
    }

    override fun onCleared() { cancelled = true }
}
