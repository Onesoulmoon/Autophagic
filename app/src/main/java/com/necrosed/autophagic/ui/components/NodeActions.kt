package com.necrosed.autophagic.ui.components

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.necrosed.autophagic.data.db.entity.FsNodeEntity
import java.io.File

// ═══════════════════════════════════════════════════════════════
// Android-side actions on a node: open, share, copy path
// ═══════════════════════════════════════════════════════════════

/** Hooks that need an Activity; provided by MainActivity. */
interface AppActions {
    fun requestAllFilesAccess()
    fun shareText(title: String, text: String)
    fun requestUsageAccess()
    fun openAppSettings(pkg: String)
}

private fun uriFor(context: Context, n: FsNodeEntity): Uri? = try {
    n.uri?.let(Uri::parse) ?: FileProvider.getUriForFile(context, "${context.packageName}.files", File(n.path))
} catch (_: Exception) { null }

private fun mimeFor(n: FsNodeEntity): String =
    n.mime.ifBlank { MimeTypeMap.getSingleton().getMimeTypeFromExtension(n.ext) ?: "*/*" }

fun openNode(context: Context, n: FsNodeEntity) {
    val uri = uriFor(context, n) ?: return toast(context, "CANNOT OPEN THIS ITEM")
    val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeFor(n)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { context.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (_: ActivityNotFoundException) { toast(context, "NO APP CAN OPEN THIS FILE TYPE") }
}

fun shareNode(context: Context, n: FsNodeEntity) {
    val uri = uriFor(context, n) ?: return toast(context, "CANNOT SHARE THIS ITEM")
    val i = Intent(Intent.ACTION_SEND).setType(mimeFor(n)).putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try { context.startActivity(Intent.createChooser(i, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    catch (_: ActivityNotFoundException) { toast(context, "NOTHING TO SHARE WITH") }
}

fun copyPath(context: Context, path: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("path", path))
    toast(context, "PATH COPIED")
}

private fun toast(context: Context, msg: String) = Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
