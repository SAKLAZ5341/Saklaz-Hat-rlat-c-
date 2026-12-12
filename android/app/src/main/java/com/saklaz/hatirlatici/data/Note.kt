package com.saklaz.hatirlatici.data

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
        )
    }
}
