package com.saklaz.hatirlatici.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        val pending = goAsync()
        Thread {
            try {
                when (intent.action) {
                    ACTION_DAILY -> {
                        val slot = intent.getStringExtra("slot") ?: Reminders.SLOT_MORNING
                        Reminders.scheduleDaily(ctx, slot)
                        Engine.nag(ctx)
                    }
                    ACTION_NOTE -> intent.getStringExtra("id")?.let { Engine.onTimeDue(ctx, it) }
                }
            } finally {
                pending.finish()
            }
        }.start()
    }

    companion object {
        const val ACTION_DAILY = "com.saklaz.hatirlatici.DAILY"
        const val ACTION_NOTE = "com.saklaz.hatirlatici.NOTE"
    }
}
