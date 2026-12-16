package com.necrosed.autophagic.scanner

import android.content.ContentUris
import android.content.Context
import android.database.Cursor
import android.os.Build
import android.provider.MediaStore
import com.necrosed.autophagic.core.Categories
import com.necrosed.autophagic.data.db.entity.BiomassItemEntity
import com.necrosed.autophagic.data.db.entity.MassClassNames
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

// ═══════════════════════════════════════════════════════════════
// MEDIA SCANNER
//
// FIXED: the old scanner queried Images, Video, Audio, Downloads and
// Files as five separate collections. MediaStore shares one _ID space,
// so a photo in Download/ was returned twice under two different URIs.
// Both rows hashed identically and were reported as "exact duplicates"
// of each other, and staging the "copy" for recycling would have
// trashed the ONLY file. There is now exactly one query, against the
// Files collection, so every physical file yields one row.
// ═══════════════════════════════════════════════════════════════

class MediaScanner(private val context: Context) {

    private val filesUri = MediaStore.Files.getContentUri("external")

    fun scanAsFlow(seenAt: Long): Flow<BiomassItemEntity> = flow {
        val (selection, args) = selection()
        val cursor = context.contentResolver.query(
            filesUri, projection(), selection, args,
            "${MediaStore.Files.FileColumns._ID} ASC"
        ) ?: return@flow

        cursor.use { c ->
            val id = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
            val name = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
            val size = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
            val added = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)
            val modified = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_MODIFIED)
            val mime = c.getColumnIndexOrThrow(MediaStore.Files.FileColumns.MIME_TYPE)
            val path = pathColumn(c)

            while (c.moveToNext()) {
                val fileName = c.getString(name) ?: continue
                emit(
                    BiomassItemEntity(
                        contentUri   = ContentUris.withAppendedId(filesUri, c.getLong(id)).toString(),
                        fileName     = fileName,
                        mimeType     = c.getString(mime) ?: "",
                        sizeBytes    = c.getLong(size),
                        dateAdded    = c.getLong(added) * 1000L,
                        dateModified = c.getLong(modified) * 1000L,
                        relativePath = if (path >= 0) c.getString(path) ?: "" else "",
                        massClass    = MassClassNames.STABLE,   // refined by SQL classification
                        scannedAt    = seenAt
                    )
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    private fun projection(): Array<String> {
        val cols = mutableListOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_ADDED,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.MIME_TYPE
        )
        cols += if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            MediaStore.Files.FileColumns.RELATIVE_PATH
        else
            @Suppress("DEPRECATION") MediaStore.Files.FileColumns.DATA
        return cols.toTypedArray()
    }

    private fun pathColumn(c: Cursor): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            c.getColumnIndex(MediaStore.Files.FileColumns.RELATIVE_PATH)
        else
            @Suppress("DEPRECATION") c.getColumnIndex(MediaStore.Files.FileColumns.DATA)

    /** Media of any kind, plus documents / archives / installers by MIME, plus Download/. */
    private fun selection(): Pair<String, Array<String>> {
        val mimes = listOf(
            "application/pdf", "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.ms-excel", "text/plain", "application/zip",
            "application/vnd.android.package-archive", "application/x-7z-compressed",
            "application/x-rar-compressed", "application/vnd.rar", "application/gzip"
        )
        val media = "${MediaStore.Files.FileColumns.MEDIA_TYPE} IN (" +
            "${MediaStore.Files.FileColumns.MEDIA_TYPE_IMAGE}," +
            "${MediaStore.Files.FileColumns.MEDIA_TYPE_VIDEO}," +
            "${MediaStore.Files.FileColumns.MEDIA_TYPE_AUDIO})"
        val mimeSel = "${MediaStore.Files.FileColumns.MIME_TYPE} IN (${mimes.joinToString(",") { "?" }})"
        val args = ArrayList<String>(mimes)
        var sel = "(($media) OR ($mimeSel)"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            sel += " OR ${MediaStore.Files.FileColumns.RELATIVE_PATH} LIKE ?"
            args += "Download/%"
        }
        sel += ") AND ${MediaStore.Files.FileColumns.SIZE} > 0"
        return sel to args.toTypedArray()
    }
}
