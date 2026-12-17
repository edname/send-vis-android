package io.github.edname.sendvis.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Human-readable size, e.g. "29.3 KB" or "299 KB" (no decimals from 100 up). */
fun formatSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val units = listOf("KB", "MB", "GB")
    var v = bytes / 1024.0
    var i = 0
    while (v >= 1024 && i < units.size - 1) { v /= 1024; i++ }
    // Locale.ROOT: the app is English-only, so always "2.5 GB" (not "2,5 GB").
    return if (v >= 100) "%.0f %s".format(Locale.ROOT, v, units[i]) else "%.1f %s".format(Locale.ROOT, v, units[i])
}

/** ISO 8601 date and 24-hour time in the phone's time zone, e.g. "2026-12-17 14:45"; the same in every locale. */
fun formatDateTime(epochMillis: Long): String =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))
