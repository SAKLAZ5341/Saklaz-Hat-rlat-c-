package com.saklaz.hatirlatici.sync

import android.content.Context
import com.saklaz.hatirlatici.data.Attachments
import com.saklaz.hatirlatici.data.FileRef
import com.saklaz.hatirlatici.data.Note
import com.saklaz.hatirlatici.data.NoteStore
import com.saklaz.hatirlatici.data.Prefs
import com.saklaz.hatirlatici.remind.Notifier
import com.saklaz.hatirlatici.remind.Reminders
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL

/** Notları senkron sunucusuyla eşitler: tüm yerel notları gönderir, birleşik listeyi alır. */
object SyncClient {

    /** Hata yoksa null, varsa Türkçe hata metni döner. */
    fun run(ctx: Context): String? {
        val prefs = Prefs(ctx)
        if (prefs.syncUrl.isBlank() || prefs.syncKey.isBlank()) return "Senkron ayarı yapılmadı"
        return try {
            uploadPending(ctx, prefs)?.let { return it.also { e -> prefs.lastSyncError = e } }
            val arr = JSONArray()
            NoteStore.all(ctx).forEach { arr.put(it.toJson()) }
            val body = JSONObject().put("notes", arr).toString().toByteArray(Charsets.UTF_8)

            val conn = (URL(prefs.syncUrl + "/sync").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15000
                readTimeout = 20000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Authorization", "Bearer " + prefs.syncKey)
            }
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            if (code == 401) return "Senkron anahtarı yanlış".also { prefs.lastSyncError = it }
            if (code !in 200..299) return "Sunucu hatası ($code)".also { prefs.lastSyncError = it }
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val notes = JSONObject(text).getJSONArray("notes")
            val remote = (0 until notes.length()).map { Note.fromJson(notes.getJSONObject(it)) }
            val known = NoteStore.all(ctx).map { it.id }.toSet()
            if (NoteStore.merge(ctx, remote) > 0) Reminders.scheduleAll(ctx)
            // İlk senkron hariç: başka yerden gelen ve hemen geçerli olan yeni notu bildir
            if (prefs.lastSync > 0) {
                remote.filter { it.id !in known && it.isActive }.forEach {
                    Notifier.show(ctx, it, if (it.id.startsWith("inbox-")) "Claude'a söylediğin not" else "Yeni not")
                }
            }
            Attachments.cleanup(ctx, NoteStore.all(ctx))
            prefs.lastSync = System.currentTimeMillis()
            prefs.lastSyncError = ""
            null
        } catch (e: Exception) {
            ("Bağlantı kurulamadı: " + (e.message ?: e.javaClass.simpleName)).also { prefs.lastSyncError = it }
        }
    }

    private fun open(prefs: Prefs, path: String, method: String) =
        (URL(prefs.syncUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15000
            readTimeout = 120000
            setRequestProperty("Authorization", "Bearer " + prefs.syncKey)
        }

    /** Henüz sunucuya gitmemiş dosyaları 8 MB'lık parçalar halinde yükler. */
    private fun uploadPending(ctx: Context, prefs: Prefs): String? {
        val pending = Attachments.pending(ctx)
        if (pending.isEmpty()) return null
        val refs = NoteStore.all(ctx).filter { !it.deleted }.flatMap { it.files }.associateBy { it.id }
        for (id in pending) {
            val ref = refs[id]
            val f = ref?.let { Attachments.localFile(ctx, it) }
            if (ref == null || f == null || !f.exists()) {
                Attachments.markPending(ctx, id, false)
                continue
            }
            RandomAccessFile(f, "r").use { raf ->
                for (i in 0 until ref.chunks) {
                    val start = i.toLong() * FileRef.CHUNK
                    val len = minOf(FileRef.CHUNK.toLong(), maxOf(0L, ref.size - start)).toInt()
                    val buf = ByteArray(len)
                    raf.seek(start)
                    raf.readFully(buf)
                    val conn = open(prefs, "/files/$id/$i", "PUT").apply {
                        doOutput = true
                        setFixedLengthStreamingMode(len)
                        setRequestProperty("Content-Type", "application/octet-stream")
                    }
                    conn.outputStream.use { it.write(buf) }
                    val code = conn.responseCode
                    conn.disconnect()
                    if (code == 401) return "Senkron anahtarı yanlış"
                    if (code !in 200..299) return "Dosya yüklenemedi: ${ref.name} ($code)"
                }
            }
            Attachments.markPending(ctx, id, false)
        }
        return null
    }

    /** Başka cihazdan gelen dosyayı indirir. Hata yoksa null döner. */
    fun download(ctx: Context, ref: FileRef): String? {
        val prefs = Prefs(ctx)
        if (prefs.syncUrl.isBlank() || prefs.syncKey.isBlank()) return "Senkron ayarı yapılmadı"
        val target = Attachments.localFile(ctx, ref)
        val tmp = File(target.parentFile, target.name + ".indiriliyor")
        return try {
            tmp.outputStream().use { out ->
                for (i in 0 until ref.chunks) {
                    val conn = open(prefs, "/files/${ref.id}/$i", "GET")
                    val code = conn.responseCode
                    if (code == 404) return "Dosya henüz sunucuda yok, diğer cihaz yükleyince açılır"
                    if (code !in 200..299) return "İndirme hatası ($code)"
                    conn.inputStream.use { it.copyTo(out) }
                    conn.disconnect()
                }
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
                tmp.delete()
            }
            null
        } catch (e: Exception) {
            tmp.delete()
            "İndirilemedi: " + (e.message ?: e.javaClass.simpleName)
        }
    }
}
