package com.saklaz.hatirlatici.ui

import com.saklaz.hatirlatici.data.Note
import com.saklaz.hatirlatici.data.Trigger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val TR = Locale("tr", "TR")
fun formatDateTime(ms: Long): String = SimpleDateFormat("d MMMM EEE, HH:mm", TR).format(Date(ms))

fun describe(n: Note): String {
    if (n.done) return "Tamamlandı"
    val what = when (n.trigger) {
        Trigger.TIME -> "Saat: " + (n.dueAt?.let { formatDateTime(it) } ?: "-")
        else -> n.trigger.label
    }
    return if (n.isActive && n.trigger != Trigger.NONE) "$what · hatırlatılıyor" else if (n.isWaiting) "$what · bekliyor" else what
}
