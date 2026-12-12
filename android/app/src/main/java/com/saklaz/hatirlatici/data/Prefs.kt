package com.saklaz.hatirlatici.data

import android.content.Context

/** Telefondaki ayarlar. */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("ayarlar", Context.MODE_PRIVATE)

    var syncUrl: String
        get() = sp.getString("syncUrl", "") ?: ""
        set(v) = sp.edit().putString("syncUrl", v.trim().trimEnd('/')).apply()

    var syncKey: String
        get() = sp.getString("syncKey", "") ?: ""
        set(v) = sp.edit().putString("syncKey", v.trim()).apply()

    var lastSync: Long
        get() = sp.getLong("lastSync", 0L)
        set(v) = sp.edit().putLong("lastSync", v).apply()

    var lastSyncError: String
        get() = sp.getString("lastSyncError", "") ?: ""
        set(v) = sp.edit().putString("lastSyncError", v).apply()

    /** Dakika cinsinden gün içi saat, ör. 9*60 = 09:00 */
    var morningMinutes: Int
        get() = sp.getInt("morning", 9 * 60)
        set(v) = sp.edit().putInt("morning", v).apply()

    var eveningMinutes: Int
        get() = sp.getInt("evening", 20 * 60)
        set(v) = sp.edit().putInt("evening", v).apply()

    fun place(id: String): Place? {
        if (!sp.contains("$id.latBits")) return null
        return Place(
            id = id,
            latitude = java.lang.Double.longBitsToDouble(sp.getLong("$id.latBits", 0L)),
            longitude = java.lang.Double.longBitsToDouble(sp.getLong("$id.lngBits", 0L)),
            radius = sp.getFloat("$id.radius", 150f),
        )
    }

    fun setPlace(p: Place) {
        sp.edit()
            .putLong("${p.id}.latBits", java.lang.Double.doubleToLongBits(p.latitude))
            .putLong("${p.id}.lngBits", java.lang.Double.doubleToLongBits(p.longitude))
            .putFloat("${p.id}.radius", p.radius)
            .apply()
    }

    fun clearPlace(id: String) {
        sp.edit().remove("$id.latBits").remove("$id.lngBits").remove("$id.radius").apply()
    }

    companion object {
        const val HOME = "home"
        const val WORK = "work"
    }
}

data class Place(val id: String, val latitude: Double, val longitude: Double, val radius: Float)

fun Int.asClock(): String = String.format("%02d:%02d", this / 60, this % 60)
