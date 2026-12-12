package com.saklaz.hatirlatici.remind

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.saklaz.hatirlatici.data.NoteStore
import com.saklaz.hatirlatici.data.Prefs
import com.saklaz.hatirlatici.data.Trigger
import java.util.Calendar

/** Alarm kurar: sabah/akşam hatırlatması ve saatli notlar. */
object Reminders {
    const val SLOT_MORNING = "morning"
    const val SLOT_EVENING = "evening"

    private fun am(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    private fun setAlarm(ctx: Context, at: Long, pi: PendingIntent) {
        val am = am(ctx)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    private fun dailyIntent(ctx: Context, slot: String): PendingIntent {
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_DAILY).putExtra("slot", slot)
        val code = if (slot == SLOT_MORNING) 1 else 2
        return PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun noteIntent(ctx: Context, noteId: String, flags: Int = PendingIntent.FLAG_UPDATE_CURRENT): PendingIntent? {
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_NOTE)
            .setData(android.net.Uri.parse("not://$noteId")).putExtra("id", noteId)
        return PendingIntent.getBroadcast(ctx, 100, i, flags or PendingIntent.FLAG_IMMUTABLE)
    }

    fun nextAt(minutesOfDay: Int): Long {
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minutesOfDay / 60)
            set(Calendar.MINUTE, minutesOfDay % 60)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (c.timeInMillis <= System.currentTimeMillis() + 1000) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    fun scheduleDaily(ctx: Context, slot: String) {
        val p = Prefs(ctx)
        val minutes = if (slot == SLOT_MORNING) p.morningMinutes else p.eveningMinutes
        setAlarm(ctx, nextAt(minutes), dailyIntent(ctx, slot))
    }

    /** Tüm alarmları yeniden kurar. */
    fun scheduleAll(ctx: Context) {
        scheduleDaily(ctx, SLOT_MORNING)
        scheduleDaily(ctx, SLOT_EVENING)
        val now = System.currentTimeMillis()
        for (n in NoteStore.all(ctx)) {
            if (n.trigger != Trigger.TIME) continue
            val due = n.dueAt
            if (n.isWaiting && due != null && due > now) {
                noteIntent(ctx, n.id)?.let { setAlarm(ctx, due, it) }
            } else {
                cancelNote(ctx, n.id)
            }
        }
        // Telefon kapalıyken zamanı geçmiş notlar
        Engine.fireOverdue(ctx).forEach { Notifier.show(ctx, it, "Saati geldi") }
    }

    fun cancelNote(ctx: Context, noteId: String) {
        noteIntent(ctx, noteId, PendingIntent.FLAG_NO_CREATE)?.let { am(ctx).cancel(it); it.cancel() }
    }
}
