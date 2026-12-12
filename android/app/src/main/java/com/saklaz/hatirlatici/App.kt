package com.saklaz.hatirlatici

import android.app.Application
import com.saklaz.hatirlatici.remind.Notifier
import com.saklaz.hatirlatici.remind.Reminders
import com.saklaz.hatirlatici.sync.SyncWorker

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannel(this)
        Reminders.scheduleAll(this)
        SyncWorker.schedulePeriodic(this)
    }
}
