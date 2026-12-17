package io.github.edname.sendvis.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat

/** The only screen: pick or receive files, upload them, show the link and the history. */
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleShare(intent)
        setContent { SendVisTheme { MainScreen(vm) } }
    }

    /** Every return to the app re-checks the history, so uploads downloaded elsewhere disappear right away. */
    override fun onResume() {
        super.onResume()
        vm.refreshHistory()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    /** ACTION_SEND / ACTION_SEND_MULTIPLE from the gallery, a file manager or any other app. */
    private fun handleShare(intent: Intent?) {
        intent ?: return
        val auto = vm.autoUpload
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
                if (uri != null) {
                    vm.addUris(listOf(uri), startUpload = auto)
                } else {
                    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
                    if (!text.isNullOrEmpty()) vm.addText(text, intent.getStringExtra(Intent.EXTRA_SUBJECT), startUpload = auto)
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val uris = IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    ?: intent.clipData?.let { clip -> (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri } }
                if (!uris.isNullOrEmpty()) vm.addUris(uris.toList(), startUpload = auto)
            }
        }
    }
}
