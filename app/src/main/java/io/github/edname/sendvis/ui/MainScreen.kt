package io.github.edname.sendvis.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import io.github.edname.sendvis.BuildConfig
import io.github.edname.sendvis.R
import io.github.edname.sendvis.data.HistoryEntry
import io.github.edname.sendvis.data.Store
import io.github.edname.sendvis.update.Release

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    var showSettings by remember { mutableStateOf(false) }
    var qrFor by remember { mutableStateOf<String?>(null) }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia()) { vm.addUris(it) }
    val pickFiles = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.addUris(it) }

    val view = LocalView.current
    val uploading = vm.phase is Phase.Uploading
    DisposableEffect(uploading) {
        view.keepScreenOn = uploading
        onDispose { view.keepScreenOn = false }
    }
    LaunchedEffect(vm.notice) {
        vm.notice?.let { snackbar.showSnackbar(it); vm.notice = null }
    }

    // Reachability: a tall header pushes the main actions down into the thumb zone (middle of the screen);
    // it collapses to a normal top bar when the list is scrolled.
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val headerHeight = (windowHeight * 0.28f).coerceIn(152.dp, 260.dp)
    // With a result on screen the header collapses, so the QR code sits high and Copy/Share land mid-screen;
    // it expands again for a new upload.
    val showingResult = vm.phase is Phase.Done
    LaunchedEffect(showingResult) {
        val state = scroll.state
        val target = if (showingResult) state.heightOffsetLimit else 0f
        if (state.heightOffsetLimit != -Float.MAX_VALUE) {
            animate(state.heightOffset, target) { value, _ -> state.heightOffset = value }
        }
    }
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Default.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
                expandedHeight = headerHeight,
                scrollBehavior = scroll,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            vm.update?.let { u -> item { UpdateCard(u, onLater = vm::skipUpdate) } }
            when (val p = vm.phase) {
                is Phase.Done -> item { ResultCard(p.entry, onQr = { qrFor = it }, onNew = vm::reset) }
                is Phase.Uploading -> item { ProgressCard(vm, p) }
                is Phase.Failed -> item { ErrorCard(p.message, onRetry = vm::upload, onDismiss = vm::dismissError) }
                else -> {}
            }
            if (vm.phase !is Phase.Done && vm.phase !is Phase.Uploading) {
                item {
                    FilesCard(
                        vm,
                        onPickMedia = {
                            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
                        },
                        onPickFiles = { pickFiles.launch(arrayOf("*/*")) },
                    )
                }
            }
            if (vm.history.isNotEmpty()) {
                item {
                    Text(
                        stringResource(R.string.history),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                items(vm.history, key = { it.id }) { HistoryRow(it, onQr = { link -> qrFor = link }, onDelete = vm::delete) }
            }
            item {
                Text(
                    stringResource(R.string.footer, vm.server.toUri().host ?: vm.server),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
    }

    qrFor?.let { QrDialog(it, onDismiss = { qrFor = null }) }
    if (showSettings) SettingsDialog(vm, onDismiss = { showSettings = false })
}

@Composable
private fun FilesCard(vm: MainViewModel, onPickMedia: () -> Unit, onPickFiles: () -> Unit) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (vm.files.isEmpty()) {
                Text(stringResource(R.string.intro), style = MaterialTheme.typography.bodyMedium)
            }
            vm.files.forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            formatSize(f.size), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = { vm.remove(f) }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(R.string.remove))
                    }
                }
            }
            if (vm.phase is Phase.Preparing) LinearProgressIndicator(Modifier.fillMaxWidth())
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = onPickMedia, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    ButtonIcon(Icons.Default.Add)
                    Text(stringResource(R.string.add_photos))
                }
                FilledTonalButton(onClick = onPickFiles, contentPadding = ButtonDefaults.ButtonWithIconContentPadding) {
                    ButtonIcon(Icons.Default.Add)
                    Text(stringResource(R.string.add_files))
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Choice(
                    label = stringResource(R.string.expires_after),
                    value = vm.expireSeconds,
                    options = vm.config.expireTimes.filter { it <= vm.config.maxExpireSeconds },
                    text = { expireLabel(it) },
                    onPick = vm::setExpire,
                )
                Choice(
                    label = stringResource(R.string.downloads),
                    value = vm.downloads,
                    options = vm.config.downloadCounts.filter { it <= vm.config.maxDownloads },
                    text = { pluralStringResource(R.plurals.downloads, it, it) },
                    onPick = vm::setDownloadLimit,
                )
            }
            val total = vm.files.sumOf { it.size }
            Button(
                onClick = vm::upload,
                colors = primaryButtonColors(),
                enabled = vm.files.isNotEmpty() && vm.phase is Phase.Idle,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (vm.files.isEmpty()) stringResource(R.string.upload)
                    else stringResource(R.string.upload_n, vm.files.size, formatSize(total))
                )
            }
            // Limits come from the server's /config; shown in the error colour once the selection exceeds them.
            val c = vm.config
            val over = total > c.maxFileSize || vm.files.size > c.maxFilesPerArchive
            Text(
                pluralStringResource(R.plurals.limits_info, c.maxFilesPerArchive, formatSize(c.maxFileSize), c.maxFilesPerArchive),
                style = MaterialTheme.typography.bodySmall,
                color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun Choice(label: String, value: Int, options: List<Int>, text: @Composable (Int) -> String, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(
                onClick = { open = true },
                border = outlineBorder(),
                contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
            ) {
                Text(text(value))
                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { o ->
                    DropdownMenuItem(text = { Text(text(o)) }, onClick = { onPick(o); open = false })
                }
            }
        }
    }
}

@Composable
private fun expireLabel(seconds: Int): String = when {
    seconds % 86_400 == 0 -> pluralStringResource(R.plurals.days, seconds / 86_400, seconds / 86_400)
    seconds % 3600 == 0 -> pluralStringResource(R.plurals.hours, seconds / 3600, seconds / 3600)
    else -> pluralStringResource(R.plurals.minutes, seconds / 60, seconds / 60)
}

@Composable
private fun ProgressCard(vm: MainViewModel, p: Phase.Uploading) {
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val fraction = if (p.total > 0) (p.sent.toFloat() / p.total).coerceIn(0f, 1f) else 0f
            Text(stringResource(R.string.uploading), style = MaterialTheme.typography.titleMedium)
            vm.files.forEach { Text("• ${it.name}", maxLines = 1, overflow = TextOverflow.Ellipsis) }
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
            Text("${(fraction * 100).toInt()} %  ·  ${formatSize(p.sent)} / ${formatSize(p.total)}")
            OutlinedButton(onClick = vm::cancel, border = outlineBorder()) { Text(stringResource(R.string.cancel)) }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit, onDismiss: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, color = MaterialTheme.colorScheme.onErrorContainer)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onRetry, colors = primaryButtonColors()) { Text(stringResource(R.string.retry)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        }
    }
}

@Composable
private fun ResultCard(entry: HistoryEntry, onQr: (String) -> Unit, onNew: () -> Unit) {
    val context = LocalContext.current
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.done_title), style = MaterialTheme.typography.titleMedium)
            Text(expiryText(entry), style = MaterialTheme.typography.bodySmall)
            SelectionContainer {
                Text(entry.link, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall)
            }
            QrCode(entry.link, Modifier.fillMaxWidth(0.6f).align(Alignment.CenterHorizontally))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { copyLink(context, entry.link) }, colors = primaryButtonColors()) {
                    Text(stringResource(R.string.copy))
                }
                Button(
                    onClick = { shareLink(context, entry) },
                    colors = primaryButtonColors(),
                    contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                ) {
                    ButtonIcon(Icons.Default.Share)
                    Text(stringResource(R.string.share))
                }
                // On the primaryContainer card a tonal button would almost vanish; outline it in primary instead.
                OutlinedButton(
                    onClick = { onQr(entry.link) },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                ) { Text(stringResource(R.string.qr)) }
            }
            TextButton(onClick = onNew) { Text(stringResource(R.string.new_upload)) }
        }
    }
}

@Composable
private fun HistoryRow(entry: HistoryEntry, onQr: (String) -> Unit, onDelete: (HistoryEntry) -> Unit) {
    val context = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatSize(entry.size)} · ${expiryText(entry)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { confirm = true }) {
                    Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete))
                }
            }
            Row {
                TextButton(onClick = { copyLink(context, entry.link) }) { Text(stringResource(R.string.copy)) }
                TextButton(onClick = { shareLink(context, entry) }) { Text(stringResource(R.string.share)) }
                TextButton(onClick = { onQr(entry.link) }) { Text(stringResource(R.string.qr)) }
            }
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_text, entry.name)) },
            confirmButton = { TextButton(onClick = { confirm = false; onDelete(entry) }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun expiryText(entry: HistoryEntry): String {
    val time = formatDateTime(entry.expiresAt)
    return stringResource(R.string.expiry_info, time, pluralStringResource(R.plurals.downloads, entry.downloadLimit, entry.downloadLimit))
}

@Composable
private fun QrDialog(link: String, onDismiss: () -> Unit) {
    // Fallback for scanners that cannot read the inverted (white-on-black) code of the dark theme.
    var classic by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            if (isSystemInDarkTheme()) {
                TextButton(onClick = { classic = !classic }) { Text(stringResource(R.string.qr_invert)) }
            }
        },
        text = { QrCode(link, Modifier.fillMaxWidth(), inverted = isSystemInDarkTheme() && !classic) },
    )
}

@Composable
private fun SettingsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var server by remember { mutableStateOf(vm.server) }
    var invalid by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = server,
                    onValueChange = { server = it; invalid = false },
                    label = { Text(stringResource(R.string.server)) },
                    supportingText = { Text(stringResource(if (invalid) R.string.server_invalid else R.string.server_hint)) },
                    isError = invalid,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (server.trimEnd('/') != Store.DEFAULT_SERVER) {
                    TextButton(onClick = { server = Store.DEFAULT_SERVER }) { Text(stringResource(R.string.server_reset)) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.auto_upload), Modifier.weight(1f))
                    Switch(checked = vm.autoUpload, onCheckedChange = vm::changeAutoUpload, colors = switchColors())
                }
                if (vm.fromFdroid) {
                    Text(stringResource(R.string.updates_fdroid), style = MaterialTheme.typography.bodyMedium)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.check_updates), Modifier.weight(1f))
                        Switch(checked = vm.checkUpdates, onCheckedChange = vm::changeCheckUpdates, colors = switchColors())
                    }
                }
                Text(
                    stringResource(R.string.about, BuildConfig.VERSION_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { if (vm.setServerUrl(server)) onDismiss() else invalid = true }) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A newer version on GitHub: the browser downloads the APK, the system installs it. */
@Composable
private fun UpdateCard(release: Release, onLater: () -> Unit) {
    val context = LocalContext.current
    OutlinedCard(Modifier.fillMaxWidth(), border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.update_title, release.version), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.update_text),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, (release.apkUrl ?: release.pageUrl).toUri())) },
                    colors = primaryButtonColors(),
                ) { Text(stringResource(R.string.update_download)) }
                TextButton(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, release.pageUrl.toUri())) }) {
                    Text(stringResource(R.string.update_whats_new))
                }
                TextButton(onClick = onLater) { Text(stringResource(R.string.update_later)) }
            }
        }
    }
}

private fun copyLink(context: Context, link: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("Send", link))
    // Android 13+ shows its own clipboard confirmation.
    if (android.os.Build.VERSION.SDK_INT < 33) Toast.makeText(context, R.string.copied, Toast.LENGTH_SHORT).show()
}

private fun shareLink(context: Context, entry: HistoryEntry) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, entry.link)
        putExtra(Intent.EXTRA_SUBJECT, entry.name)
    }
    val chooser = Intent.createChooser(send, null).apply {
        // Do not offer SendVis itself as a target for its own link.
        putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, MainActivity::class.java)))
    }
    context.startActivity(chooser)
}

/** Leading icon inside a button, sized and spaced as Material 3 specifies. */
@Composable
private fun ButtonIcon(icon: ImageVector) {
    Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
}

/** Outlined buttons use the full-strength `outline` colour so their edge is clearly visible in both themes. */
@Composable
private fun outlineBorder() = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
