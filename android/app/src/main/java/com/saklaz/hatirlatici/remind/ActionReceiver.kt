package com.saklaz.hatirlatici.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Bildirimdeki "Tamamlandı" düğmesi. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DONE) return
        val id = intent.getStringExtra("id") ?: return
        Engine.markDone(context.applicationContext, id)
    }

    companion object {
        const val ACTION_DONE = "com.saklaz.hatirlatici.DONE"
    }
}
