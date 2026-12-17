package io.github.edname.sendvis.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import io.github.edname.sendvis.R

/**
 * Square QR code of [text]. Black on white in the light theme; inverted (white on black) in the dark theme so an OLED
 * screen stays mostly dark. Phone cameras and current scanner apps read inverted codes.
 */
@Composable
fun QrCode(text: String, modifier: Modifier = Modifier, inverted: Boolean = isSystemInDarkTheme()) {
    val bitmap = remember(text, inverted) { qrBitmap(text, inverted) }
    Image(
        bitmap,
        contentDescription = stringResource(R.string.qr),
        filterQuality = FilterQuality.None, // keep module edges sharp when scaled up
        modifier = modifier.aspectRatio(1f),
    )
}

/** One pixel per module, with a quiet zone of 4 modules in the background colour. */
private fun qrBitmap(text: String, inverted: Boolean): ImageBitmap {
    val hints = mapOf(EncodeHintType.MARGIN to 4, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M)
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, hints)
    val dark = 0xFF000000.toInt()
    val light = 0xFFFFFFFF.toInt()
    val (on, off) = if (inverted) light to dark else dark to light
    val pixels = IntArray(m.width * m.height) { i -> if (m.get(i % m.width, i / m.width)) on else off }
    return Bitmap.createBitmap(pixels, m.width, m.height, Bitmap.Config.ARGB_8888).asImageBitmap()
}
