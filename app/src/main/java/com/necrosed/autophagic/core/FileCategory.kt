package com.necrosed.autophagic.core

// ═══════════════════════════════════════════════════════════════
// FILE CATEGORY — pure Kotlin (no Android deps, unit-testable)
// ═══════════════════════════════════════════════════════════════

enum class FileCategory { VIDEO, IMAGE, AUDIO, APK, ARCHIVE, DOCUMENT, CODE_DATA, OTHER, FOLDER }

object Categories {

    private val VIDEO = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v", "ts", "flv", "wmv")
    private val IMAGE = setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "raw", "dng", "svg", "avif")
    private val AUDIO = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "wma", "amr", "mid")
    private val APK = setOf("apk", "apks", "xapk", "aab", "obb")
    private val ARCHIVE = setOf("zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "xz", "iso", "img")
    private val DOCUMENT = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "epub", "odt", "csv", "rtf")
    private val CODE_DATA = setOf("json", "xml", "db", "sqlite", "log", "kt", "java", "py", "js", "html", "css", "yaml", "yml", "bin", "dat")

    fun extensionOf(fileName: String): String {
        val dot = fileName.lastIndexOf('.')
        return if (dot <= 0 || dot == fileName.length - 1) "" else fileName.substring(dot + 1).lowercase()
    }

    fun of(ext: String, mime: String = ""): FileCategory = when {
        ext in VIDEO || mime.startsWith("video/") -> FileCategory.VIDEO
        ext in IMAGE || mime.startsWith("image/") -> FileCategory.IMAGE
        ext in AUDIO || mime.startsWith("audio/") -> FileCategory.AUDIO
        ext in APK -> FileCategory.APK
        ext in ARCHIVE -> FileCategory.ARCHIVE
        ext in DOCUMENT -> FileCategory.DOCUMENT
        ext in CODE_DATA -> FileCategory.CODE_DATA
        else -> FileCategory.OTHER
    }

    /** Heuristic only. Never a claim that a file is safe to delete. */
    fun looksLikeCacheOrTemp(path: String, name: String): Boolean {
        val p = path.lowercase()
        val n = name.lowercase()
        return n.endsWith(".tmp") || n.endsWith(".temp") || n.endsWith(".crdownload") ||
            n.endsWith(".part") || p.contains("/cache/") || p.contains("/.cache/") ||
            p.contains("/.thumbnails/") || p.contains("/.trash")
    }
}
