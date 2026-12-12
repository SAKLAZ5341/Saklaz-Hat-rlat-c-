package com.saklaz.hatirlatici.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File

/** Notlara eklenen dosyaların telefondaki kopyaları ve yükleme sırası. */
object Attachments {
    const val MAX_SIZE = 500L * 1024 * 1024

    private fun dir(ctx: Context) = File(ctx.applicationContext.filesDir, "dosyalar").apply { mkdirs() }

    fun localFile(ctx: Context, ref: FileRef): File {
        val safe = ref.name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        return File(File(dir(ctx), ref.id).apply { mkdirs() }, safe)
    }

    fun isLocal(ctx: Context, ref: FileRef) = localFile(ctx, ref).let { it.exists() && it.length() == ref.size }

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("yuklemeler", Context.MODE_PRIVATE)

    fun pending(ctx: Context): Set<String> = sp(ctx).getStringSet("bekleyen", emptySet()) ?: emptySet()

    @Synchronized
    fun markPending(ctx: Context, id: String, pending: Boolean) {
        val set = pending(ctx).toMutableSet()
        if (pending) set.add(id) else set.remove(id)
        sp(ctx).edit().putStringSet("bekleyen", set).apply()
    }

    /** Seçilen ya da paylaşılan dosyayı uygulamanın içine kopyalar. Ağır iş: arka planda çağır. */
    fun import(ctx: Context, uri: Uri): FileRef? {
        val cr = ctx.contentResolver
        var name = "dosya"
        var size = -1L
        cr.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0) c.getString(ni)?.let { name = it }
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
            }
        }
        if (size > MAX_SIZE) return null
        val mime = cr.getType(uri) ?: "application/octet-stream"
        val tmp = FileRef(name = name, size = 0, mime = mime, chunks = 1)
        val target = localFile(ctx, tmp)
        val copied = cr.openInputStream(uri)?.use { input -> target.outputStream().use { input.copyTo(it) } } ?: return null
        if (copied > MAX_SIZE) {
            target.delete()
            return null
        }
        val ref = tmp.copy(size = copied, chunks = FileRef.chunksFor(copied))
        markPending(ctx, ref.id, true)
        return ref
    }

    fun open(ctx: Context, ref: FileRef) {
        val f = localFile(ctx, ref)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", f)
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, ref.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(Intent.createChooser(i, ref.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(ctx, "Bu dosyayı açacak uygulama yok", Toast.LENGTH_SHORT).show()
        }
    }

    /** Silinen notların dosyalarını telefondan da kaldırır. */
    fun cleanup(ctx: Context, notes: List<Note>) {
        val alive = notes.filter { !it.deleted }.flatMap { n -> n.files.map { it.id } }.toSet()
        dir(ctx).listFiles()?.forEach { if (it.name !in alive) it.deleteRecursively() }
    }
}
