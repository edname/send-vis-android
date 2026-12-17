package io.github.edname.sendvis.send

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import kotlin.random.Random

/**
 * Real upload to a Send server; skipped unless `-Psendvis.liveTest=<server>` is given (docs/testing.md).
 * Prints the link so it can be opened in a browser. Optional: `-Psendvis.liveMulti=1` (two files),
 * `-Psendvis.liveExpire=<s>`, `-Psendvis.liveDownloads=<n>`, `-Psendvis.liveDelete=1` (delete afterwards).
 */
class SendClientLiveTest {
    @Test
    fun upload() {
        val server = System.getProperty("sendvis.liveTest").orEmpty()
        assumeTrue(server.isNotEmpty())
        val bytes = Random(2).nextBytes(150_000)
        val text = "Hello from SendVis test\n".toByteArray()
        fun src(n: String, b: ByteArray, t: String) = object : UploadSource {
            override val name = n
            override val size = b.size.toLong()
            override val type = t
            override fun open() = ByteArrayInputStream(b)
        }
        val files = if (System.getProperty("sendvis.liveMulti") == "1")
            listOf(src("random.bin", bytes, "application/octet-stream"), src("hello.txt", text, "text/plain"))
        else listOf(src("hello.txt", text, "text/plain"))
        val client = SendClient(server)
        val expire = System.getProperty("sendvis.liveExpire")?.toInt() ?: 300
        val downloads = System.getProperty("sendvis.liveDownloads")?.toInt() ?: 1
        val result = client.upload(files, expire, downloads)
        println("LIVE LINK: ${result.link}")
        println("LIVE OWNER: ${result.id} ${result.ownerToken}")
        val info = client.info(result.id, result.ownerToken)
        println("LIVE INFO: $info")
        assertEquals(downloads, info!!.downloadLimit)
        if (System.getProperty("sendvis.liveDelete") == "1") {
            assertEquals(true, client.delete(result.id, result.ownerToken))
            assertEquals(null, client.info(result.id, result.ownerToken))
            println("LIVE DELETED")
        }
    }
}
