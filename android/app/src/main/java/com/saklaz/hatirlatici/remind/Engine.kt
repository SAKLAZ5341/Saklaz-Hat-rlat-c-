package com.saklaz.hatirlatici.remind

import android.content.Context
import com.saklaz.hatirlatici.data.Note
import com.saklaz.hatirlatici.data.NoteStore
import com.saklaz.hatirlatici.data.Trigger
import com.saklaz.hatirlatici.sync.SyncWorker

/** Notların ne zaman tetiklenip hatırlatılacağına karar veren yer. */
object Engine {

    private fun reasonFor(n: Note): String = when (n.trigger) {
        Trigger.HOME -> "Eve vardın"
        Trigger.WORK -> "İşe girdin"
        Trigger.TIME -> "Saati geldi"
        Trigger.PC -> "Bilgisayar notu"
        Trigger.NONE -> "Unutma"
    }

    /** Eve ya da işe girilince çağrılır. O yere bağlı, bitmemiş tüm notları getirir. */
    fun onPlaceEnter(ctx: Context, placeId: String) {
        val trigger = if (placeId == "home") Trigger.HOME else Trigger.WORK
        val now = System.currentTimeMillis()
        NoteStore.update(ctx) { n ->
            if (n.trigger == trigger && n.firedAt == null && !n.done && !n.deleted) n.copy(firedAt = now, updatedAt = now) else null
        }
        val list = NoteStore.all(ctx).filter { it.trigger == trigger && !it.done && !it.deleted }
        list.forEach { Notifier.show(ctx, it, reasonFor(it)) }
        if (list.isNotEmpty()) SyncWorker.now(ctx)
    }

    /** Saatli not zamanı gelince. */
    fun onTimeDue(ctx: Context, noteId: String) {
        val now = System.currentTimeMillis()
        val changed = NoteStore.update(ctx) { n ->
            if (n.id == noteId && n.firedAt == null && !n.done && !n.deleted) n.copy(firedAt = now, updatedAt = now) else null
        }
        val note = NoteStore.get(ctx, noteId) ?: return
        if (!note.done && !note.deleted) Notifier.show(ctx, note, reasonFor(note))
        if (changed.isNotEmpty()) SyncWorker.now(ctx)
    }

    /** Zamanı geçmiş saatli notları tetikler. */
    fun fireOverdue(ctx: Context): List<Note> {
        val now = System.currentTimeMillis()
        val fired = NoteStore.update(ctx) { n ->
            if (n.trigger == Trigger.TIME && n.firedAt == null && !n.done && !n.deleted && (n.dueAt ?: Long.MAX_VALUE) <= now)
                n.copy(firedAt = now, updatedAt = now) else null
        }
        if (fired.isNotEmpty()) SyncWorker.now(ctx)
        return fired
    }

    /** Sabah ve akşam: bitmemiş, tetiklenmiş tüm notları yeniden getirir. */
    fun nag(ctx: Context) {
        fireOverdue(ctx)
        NoteStore.all(ctx).filter { it.isActive }.forEach { Notifier.show(ctx, it, "Hâlâ bitmedi · " + reasonFor(it)) }
    }

    fun markDone(ctx: Context, noteId: String, done: Boolean = true) {
        val now = System.currentTimeMillis()
        NoteStore.update(ctx) { n -> if (n.id == noteId && n.done != done) n.copy(done = done, updatedAt = now) else null }
        if (done) {
            Notifier.cancel(ctx, noteId)
            Reminders.cancelNote(ctx, noteId)
        } else {
            Reminders.scheduleAll(ctx)
        }
        SyncWorker.now(ctx)
    }

    /** Bildirimdeki "1 saat ertele": not bir saat sonra yeniden gelir. */
    fun snooze(ctx: Context, noteId: String, delayMs: Long = 60 * 60 * 1000L) {
        val n = NoteStore.get(ctx, noteId) ?: return
        if (n.done || n.deleted) return
        Notifier.cancel(ctx, noteId)
        save(ctx, n.copy(trigger = Trigger.TIME, dueAt = System.currentTimeMillis() + delayMs, firedAt = null))
    }

    fun delete(ctx: Context, noteId: String) {
        val now = System.currentTimeMillis()
        NoteStore.update(ctx) { n -> if (n.id == noteId) n.copy(deleted = true, updatedAt = now) else null }
        Notifier.cancel(ctx, noteId)
        Reminders.cancelNote(ctx, noteId)
        SyncWorker.now(ctx)
    }

    /** Yeni ya da düzenlenmiş notu kaydeder. */
    fun save(ctx: Context, note: Note) {
        val now = System.currentTimeMillis()
        val firedAt = when {
            note.trigger == Trigger.NONE -> note.firedAt ?: now
            note.trigger == Trigger.TIME && (note.dueAt ?: 0) > now -> null
            else -> note.firedAt
        }
        NoteStore.put(ctx, note.copy(firedAt = firedAt, updatedAt = now))
        Reminders.scheduleAll(ctx)
        SyncWorker.now(ctx)
    }
}
