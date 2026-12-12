package com.saklaz.hatirlatici.remind

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.saklaz.hatirlatici.R
import com.saklaz.hatirlatici.data.Note
import com.saklaz.hatirlatici.ui.MainActivity

object Notifier {
    const val CHANNEL = "hatirlatma"
    private val VIBRATION = longArrayOf(0, 400, 200, 400, 200, 600)

    fun createChannel(ctx: Context) {
        val ch = NotificationChannel(CHANNEL, "Hatırlatmalar", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Notların hatırlatma bildirimleri"
            enableVibration(true)
            vibrationPattern = VIBRATION
        }
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    fun notificationId(noteId: String): Int = noteId.hashCode() and 0x7FFFFFFF

    fun show(ctx: Context, note: Note, reason: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return

        val nid = notificationId(note.id)
        val open = PendingIntent.getActivity(
            ctx, nid, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val done = PendingIntent.getBroadcast(
            ctx, nid,
            Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_DONE).putExtra("id", note.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snooze = PendingIntent.getBroadcast(
            ctx, nid + 1,
            Intent(ctx, ActionReceiver::class.java).setAction(ActionReceiver.ACTION_SNOOZE).putExtra("id", note.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setColor(ContextCompat.getColor(ctx, R.color.brand))
            .setContentTitle(reason)
            .setContentText(note.text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(note.text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVibrate(VIBRATION)
            .setAutoCancel(false)
            .setContentIntent(open)
            .addAction(0, "Tamamlandı", done)
            .addAction(0, "1 saat ertele", snooze)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(nid, n)
        } catch (_: SecurityException) {
        }
    }

    fun cancel(ctx: Context, noteId: String) {
        NotificationManagerCompat.from(ctx).cancel(notificationId(noteId))
    }
}
