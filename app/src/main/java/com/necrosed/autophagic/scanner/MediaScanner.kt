package com.necrosed.autophagic.scanner

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import com.necrosed.autophagic.data.db.entity.BiomassItemEntity
import com.necrosed.autophagic.data.db.entity.MassClassNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ═══════════════════════════════════════════════════════════════
// MEDIA SCANNER
//
// Ingests files from Android's MediaStore indexed collections.
// No MANAGE_EXTERNAL_STORAGE required.
//
// Collections scanned:
//   MediaStore.Images.Media      — photos, screenshots
//   MediaStore.Video.Media       — videos
//   MediaStore.Audio.Media       — music, recordings
//   MediaStore.Downloads         — downloaded files (API 29+)
//   MediaStore.Files             — documents, misc
//
// Files are ingested as BiomassItemEntity with preliminary
// mass classification. Hashing and deduplication happen
// separately in ContentHasher and PerceptualHasher.
// ═══════════════════════════════════════════════════════════════

class MediaScanner(private val context: Context) {

    data class IngestResult(
        val items: List<BiomassItemEntity>,
        val totalScanned: Int
    )

    suspend fun ingestAll(onProgress: suspend (Int) -> Unit = {}): IngestResult =
        withContext(Dispatchers.IO) {
            val items = mutableListOf<BiomassItemEntity>()
            items += scanImages(onProgress)
            items += scanVideo(onProgress)
            items += scanAudio(onProgress)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                items += scanDownloads(onProgress)
            }
            items += scanDocuments(onProgress)
            IngestResult(items.distinctBy { it.contentUri }, items.size)
        }

    // ─── IMAGES ─────────────────────────────────────────────────

    private suspend fun scanImages(onProgress: suspend (Int) -> Unit): List<BiomassItemEntity> {
        val items = mutableListOf<BiomassItemEntity>()
        val projection = baseProjection()
        val cursor = context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection, null, null,
            "${MediaStore.Images.Media.DATE_MODIFIED} DESC"
        ) ?: return items

        cursor.use { c ->
            val cols = ProjectionCols(c)
            while (c.moveToNext()) {
                val id   = c.getLong(cols.id)
                val uri  = Uri.withAppendedPath(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                items.add(buildEntity(c, cols, uri, "image/jpeg"))
                if (items.size % 50 == 0) onProgress(items.size)
            }
        }
        return items
    }

    // ─── VIDEO ──────────────────────────────────────────────────

    private suspend fun scanVideo(onProgress: suspend (Int) -> Unit): List<BiomassItemEntity> {
        val items = mutableListOf<BiomassItemEntity>()
        val cursor = context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            baseProjection(), null, null,
            "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        ) ?: return items

        cursor.use { c ->
            val cols = ProjectionCols(c)
            while (c.moveToNext()) {
                val id  = c.getLong(cols.id)
                val uri = Uri.withAppendedPath(
                    MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id.toString())
                items.add(buildEntity(c, cols, uri, "video/mp4"))
                if (items.size % 20 == 0) onProgress(items.size)
            }
        }
        return items
    }

    // ─── AUDIO ──────────────────────────────────────────────────

    private suspend fun scanAudio(onProgress: suspend (Int) -> Unit): List<BiomassItemEntity> {
        val items = mutableListOf<BiomassItemEntity>()
        val cursor = context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            baseProjection(), null, null,
            "${MediaStore.Audio.Media.DATE_MODIFIED} DESC"
        ) ?: return items

        cursor.use { c ->
            val cols = ProjectionCols(c)
            while (c.moveToNext()) {
                val id  = c.getLong(cols.id)
                val uri = Uri.withAppendedPath(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id.toString())
                items.add(buildEntity(c, cols, uri, "audio/mpeg"))
            }
        }
        return items
    }

    // ─── DOWNLOADS (API 29+) ────────────────────────────────────

    private suspend fun scanDownloads(onProgress: suspend (Int) -> Unit): List<BiomassItemEntity> {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q)
            return emptyList()

        val items = mutableListOf<BiomassItemEntity>()
        val cursor = context.contentResolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            baseProjection(), null, null,
            "${MediaStore.Downloads.DATE_MODIFIED} DESC"
        ) ?: return items

        cursor.use { c ->
            val cols = ProjectionCols(c)
            while (c.moveToNext()) {
                val id  = c.getLong(cols.id)
                val uri = Uri.withAppendedPath(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI, id.toString())
                items.add(buildEntity(c, cols, uri, "application/octet-stream"))
            }
        }
        return items
    }

    // ─── DOCUMENTS ──────────────────────────────────────────────

    private suspend fun scanDocuments(onProgress: suspend (Int) -> Unit): List<BiomassItemEntity> {
        val items = mutableListOf<BiomassItemEntity>()
        val selection = "${MediaStore.Files.FileColumns.MIME_TYPE} IN (?,?,?,?,?,?)"
        val selArgs   = arrayOf(
            "application/pdf",
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel",
            "text/plain",
            "application/zip"
        )
        val cursor = context.contentResolver.query(
            MediaStore.Files.getContentUri("external"),
            baseProjection(), selection, selArgs,
            "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        ) ?: return items

        cursor.use { c ->
            val cols = ProjectionCols(c)
            while (c.moveToNext()) {
                val id  = c.getLong(cols.id)
                val uri = Uri.withAppendedPath(
                    MediaStore.Files.getContentUri("external"), id.toString())
                items.add(buildEntity(c, cols, uri, "application/octet-stream"))
            }
        }
        return items
    }

    // ─── HELPERS ────────────────────────────────────────────────

    private fun baseProjection() = arrayOf(
        MediaStore.MediaColumns._ID,
        MediaStore.MediaColumns.DISPLAY_NAME,
        MediaStore.MediaColumns.SIZE,
        MediaStore.MediaColumns.DATE_ADDED,
        MediaStore.MediaColumns.DATE_MODIFIED,
        MediaStore.MediaColumns.MIME_TYPE,
        MediaStore.MediaColumns.RELATIVE_PATH
    )

    private inner class ProjectionCols(cursor: android.database.Cursor) {
        val id       = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
        val name     = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
        val size     = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
        val added    = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
        val modified = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
        val mime     = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
        val path     = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
    }

    private fun buildEntity(
        c: android.database.Cursor,
        cols: ProjectionCols,
        uri: Uri,
        defaultMime: String
    ): BiomassItemEntity {
        val dateModifiedSec = c.getLong(cols.modified)
        val dateModifiedMs  = dateModifiedSec * 1000L
        val dateAddedMs     = c.getLong(cols.added) * 1000L

        return BiomassItemEntity(
            contentUri    = uri.toString(),
            fileName      = c.getString(cols.name) ?: uri.lastPathSegment ?: "unknown",
            mimeType      = c.getString(cols.mime) ?: defaultMime,
            sizeBytes     = c.getLong(cols.size),
            dateAdded     = dateAddedMs,
            dateModified  = dateModifiedMs,
            relativePath  = c.getString(cols.path) ?: "",
            massClass     = MassClassNames.STABLE,   // preliminary — classifier will refine
            scannedAt     = System.currentTimeMillis()
        )
    }
}
