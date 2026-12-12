package com.saklaz.hatirlatici.data

import android.content.Context
import org.json.JSONArray
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** Notları telefonda bir JSON dosyasında saklar. */
object NoteStore {
    private val lock = Any()
    private var cache: MutableMap<String, Note>? = null
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private fun file(ctx: Context) = File(ctx.applicationContext.filesDir, "notes.json")

    private fun load(ctx: Context): MutableMap<String, Note> {
        cache?.let { return it }
        val map = LinkedHashMap<String, Note>()
        val f = file(ctx)
        if (f.exists()) {
            try {
                val arr = JSONArray(f.readText())
                for (i in 0 until arr.length()) {
                    val n = Note.fromJson(arr.getJSONObject(i))
                    map[n.id] = n
                }
            } catch (_: Exception) {
            }
        }
        cache = map
        return map
    }

    private fun save(ctx: Context, map: Map<String, Note>) {
        val arr = JSONArray()
        map.values.forEach { arr.put(it.toJson()) }
        val f = file(ctx)
        val tmp = File(f.parentFile, "notes.json.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(f)
    }

    fun all(ctx: Context): List<Note> = synchronized(lock) { load(ctx).values.toList() }

    fun visible(ctx: Context): List<Note> = all(ctx).filter { !it.deleted }

    fun get(ctx: Context, id: String): Note? = synchronized(lock) { load(ctx)[id] }

    fun put(ctx: Context, note: Note) {
        synchronized(lock) {
            val map = load(ctx)
            map[note.id] = note
            save(ctx, map)
        }
        notifyListeners()
    }

    /** Birden çok notu değiştirir. [change] null dönerse not değişmez. */
    fun update(ctx: Context, change: (Note) -> Note?): List<Note> {
        val changed = ArrayList<Note>()
        synchronized(lock) {
            val map = load(ctx)
            for (n in map.values.toList()) {
                val c = change(n) ?: continue
                map[c.id] = c
                changed.add(c)
            }
            if (changed.isNotEmpty()) save(ctx, map)
        }
        if (changed.isNotEmpty()) notifyListeners()
        return changed
    }

    /** Sunucudan gelen notları birleştirir. Değişen yerel not sayısını döner. */
    fun merge(ctx: Context, remote: List<Note>): Int {
        var count = 0
        synchronized(lock) {
            val map = load(ctx)
            for (r in remote) {
                val cur = map[r.id]
                if (cur == null || r.updatedAt > cur.updatedAt) {
                    map[r.id] = r
                    count++
                }
            }
            if (count > 0) save(ctx, map)
        }
        if (count > 0) notifyListeners()
        return count
    }

    fun addListener(l: () -> Unit) = listeners.add(l)
    fun removeListener(l: () -> Unit) = listeners.remove(l)
    private fun notifyListeners() = listeners.forEach { it() }
}
