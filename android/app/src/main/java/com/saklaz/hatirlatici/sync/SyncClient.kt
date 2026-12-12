package com.saklaz.hatirlatici.sync

import android.content.Context
import com.saklaz.hatirlatici.data.Note
import com.saklaz.hatirlatici.data.NoteStore
import com.saklaz.hatirlatici.data.Prefs
import com.saklaz.hatirlatici.remind.Reminders
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** Notları senkron sunucusuyla eşitler: tüm yerel notları gönderir, birleşik listeyi alır. */
object SyncClient {

    /** Hata yoksa null, varsa Türkçe hata metni döner. */
    fun run(ctx: Context): String? {
        val prefs = Prefs(ctx)
        if (prefs.syncUrl.isBlank() || prefs.syncKey.isBlank()) return "Senkron ayarı yapılmadı"
        return try {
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
            if (NoteStore.merge(ctx, remote) > 0) Reminders.scheduleAll(ctx)
            prefs.lastSync = System.currentTimeMillis()
            prefs.lastSyncError = ""
            null
        } catch (e: Exception) {
            ("Bağlantı kurulamadı: " + (e.message ?: e.javaClass.simpleName)).also { prefs.lastSyncError = it }
        }
    }
}
