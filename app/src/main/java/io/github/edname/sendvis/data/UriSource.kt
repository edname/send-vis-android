package io.github.edname.sendvis.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import io.github.edname.sendvis.send.UploadSource
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/** A file picked in the app or shared to it. */
class UriSource(
    private val resolver: ContentResolver,
    val uri: Uri,
    override val name: String,
    override val size: Long,
    override val type: String,
) : UploadSource {
    override fun open(): InputStream =
        resolver.openInputStream(uri) ?: throw java.io.IOException("cannot open $name")

    companion object {
        /**
         * Reads name, size and type of [uri]. When the provider does not tell the size, the content is copied to the
         * cache first: Send needs every file's exact size up front (it goes into the encrypted manifest).
         */
        fun from(context: Context, uri: Uri): UriSource {
            val resolver = context.contentResolver
            var name: String? = null
            var size = -1L
            runCatching {
                resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                    ?.use { c ->
                        if (c.moveToFirst()) {
                            val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            val si = c.getColumnIndex(OpenableColumns.SIZE)
                            if (ni >= 0 && !c.isNull(ni)) name = c.getString(ni)
                            if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
                        }
                    }
            }
            if (name.isNullOrBlank()) name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
            val ext = name!!.substringAfterLast('.', "").lowercase()
            val type = resolver.getType(uri)
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                ?: "application/octet-stream"
            if (uri.scheme == ContentResolver.SCHEME_FILE && size < 0) {
                size = uri.path?.let { File(it).length() } ?: -1
            }
            if (size < 0) {
                val dir = File(context.cacheDir, "shared").apply { mkdirs() }
                val copy = File.createTempFile("in", ".bin", dir)
                resolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
                    ?: throw java.io.IOException("cannot open $name")
                return UriSource(resolver, Uri.fromFile(copy), name!!, copy.length(), type)
            }
            return UriSource(resolver, uri, name!!, size, type)
        }
    }
}

/** Text shared to the app (no file), uploaded as a .txt file. */
class TextSource(text: String, override val name: String) : UploadSource {
    private val bytes = text.toByteArray(Charsets.UTF_8)
    override val size: Long = bytes.size.toLong()
    override val type: String = "text/plain"
    override fun open(): InputStream = ByteArrayInputStream(bytes)
}
