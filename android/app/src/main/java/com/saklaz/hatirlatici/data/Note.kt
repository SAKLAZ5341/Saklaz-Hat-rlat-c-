package com.saklaz.hatirlatici.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Tetikleyici türleri. Kodlar sunucu ve bilgisayar uygulamasıyla aynıdır. */
enum class Trigger(val code: String, val label: String) {
    NONE("none", "Hemen (sabah-akşam hatırlat)"),
    TIME("time", "Belirli bir saatte"),
    HOME("home", "Eve varınca"),
    WORK("work", "İşe girince"),
    PC("pc", "Bilgisayarı açınca");

    companion object {
        fun of(code: String?): Trigger = entries.firstOrNull { it.code == code } ?: NONE
    }
}

data class Note(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val trigger: Trigger = Trigger.NONE,
    val dueAt: Long? = null,
    /** Tetiklendiği an. Doluysa ve not bitmediyse sabah-akşam hatırlatılır. */
    val firedAt: Long? = null,
    val done: Boolean = false,
    val deleted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val files: List<FileRef> = emptyList(),
) {
    val isActive: Boolean get() = firedAt != null && !done && !deleted
    val isWaiting: Boolean get() = firedAt == null && !done && !deleted

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("text", text)
        put("trigger", trigger.code)
        put("dueAt", dueAt ?: JSONObject.NULL)
        put("firedAt", firedAt ?: JSONObject.NULL)
        put("done", done)
        put("deleted", deleted)
        put("createdAt", createdAt)
        put("updatedAt", updatedAt)
        put("files", JSONArray().apply { files.forEach { put(it.toJson()) } })
    }

    companion object {
        private fun JSONObject.optLongOrNull(key: String): Long? =
            if (!has(key) || isNull(key)) null else optLong(key)

        fun fromJson(o: JSONObject): Note = Note(
            id = o.getString("id"),
            text = o.optString("text", ""),
            trigger = Trigger.of(o.optString("trigger", "none")),
            dueAt = o.optLongOrNull("dueAt"),
            firedAt = o.optLongOrNull("firedAt"),
            done = o.optBoolean("done", false),
            deleted = o.optBoolean("deleted", false),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", 0L),
            files = o.optJSONArray("files")?.let { a -> (0 until a.length()).map { FileRef.fromJson(a.getJSONObject(it)) } } ?: emptyList(),
        )
    }
}

/** Nota eklenmiş dosya (resim, video, PDF...). İçeriği sunucuda parça parça durur. */
data class FileRef(
    val id: String = "file-" + UUID.randomUUID().toString(),
    val name: String,
    val size: Long,
    val mime: String,
    val chunks: Int,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("name", name); put("size", size); put("mime", mime); put("chunks", chunks)
    }

    companion object {
        const val CHUNK = 8 * 1024 * 1024

        fun chunksFor(size: Long): Int = maxOf(1, ((size + CHUNK - 1) / CHUNK).toInt())

        fun fromJson(o: JSONObject) = FileRef(
            id = o.getString("id"),
            name = o.optString("name", "dosya"),
            size = o.optLong("size", 0L),
            mime = o.optString("mime", "application/octet-stream"),
            chunks = o.optInt("chunks", 1),
        )
    }
}

fun Long.asSize(): String = when {
    this >= 1024L * 1024 -> String.format("%.1f MB", this / 1048576.0)
    this >= 1024 -> "${this / 1024} KB"
    else -> "$this B"
}
