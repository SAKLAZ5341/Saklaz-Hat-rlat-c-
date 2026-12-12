package com.saklaz.hatirlatici.geo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.saklaz.hatirlatici.remind.Reminders
import com.saklaz.hatirlatici.sync.SyncWorker

/** Telefon yeniden açılınca alarmları ve konum takibini yeniden kurar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ctx = context.applicationContext
        Reminders.scheduleAll(ctx)
        GeofenceHelper.registerAll(ctx)
        SyncWorker.schedulePeriodic(ctx)
    }
}
