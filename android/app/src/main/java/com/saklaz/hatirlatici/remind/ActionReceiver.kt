package com.saklaz.hatirlatici.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Bildirimdeki "Tamamlandı" ve "1 saat ertele" düğmeleri. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        when (intent.action) {
            ACTION_DONE -> Engine.markDone(context.applicationContext, id)
            ACTION_SNOOZE -> Engine.snooze(context.applicationContext, id)
        }
    }

    companion object {
        const val ACTION_DONE = "com.saklaz.hatirlatici.DONE"
        const val ACTION_SNOOZE = "com.saklaz.hatirlatici.SNOOZE"
    }
}
