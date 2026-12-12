package dev.kipkit.launcher.runtime

import java.util.Locale

internal class MimeType(
    val type: String,
    val charset: String?,
)

private const val UTF8 = "utf-8"

private val BY_EXTENSION =
    mapOf(
        "html" to MimeType("text/html", UTF8),
        "htm" to MimeType("text/html", UTF8),
        "js" to MimeType("text/javascript", UTF8),
        "mjs" to MimeType("text/javascript", UTF8),
        "css" to MimeType("text/css", UTF8),
        "json" to MimeType("application/json", UTF8),
        "map" to MimeType("application/json", UTF8),
        "webmanifest" to MimeType("application/manifest+json", UTF8),
        "txt" to MimeType("text/plain", UTF8),
        "csv" to MimeType("text/csv", UTF8),
        "xml" to MimeType("application/xml", UTF8),
        "svg" to MimeType("image/svg+xml", UTF8),
        "wasm" to MimeType("application/wasm", null),
        "png" to MimeType("image/png", null),
        "jpg" to MimeType("image/jpeg", null),
        "jpeg" to MimeType("image/jpeg", null),
        "gif" to MimeType("image/gif", null),
        "webp" to MimeType("image/webp", null),
        "avif" to MimeType("image/avif", null),
        "ico" to MimeType("image/x-icon", null),
        "woff" to MimeType("font/woff", null),
        "woff2" to MimeType("font/woff2", null),
        "ttf" to MimeType("font/ttf", null),
        "otf" to MimeType("font/otf", null),
        "mp3" to MimeType("audio/mpeg", null),
        "ogg" to MimeType("audio/ogg", null),
        "wav" to MimeType("audio/wav", null),
        "m4a" to MimeType("audio/mp4", null),
        "mp4" to MimeType("video/mp4", null),
        "webm" to MimeType("video/webm", null),
        "pdf" to MimeType("application/pdf", null),
    )

private val FALLBACK = MimeType("application/octet-stream", null)

internal fun mimeTypeOf(fileName: String): MimeType = BY_EXTENSION[fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)] ?: FALLBACK
