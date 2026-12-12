package com.saklaz.hatirlatici.geo

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.saklaz.hatirlatici.data.Prefs

/** Ev ve iş için konum sınırlarını (geofence) kurar. */
object GeofenceHelper {

    private fun pendingIntent(ctx: Context): PendingIntent {
        val intent = Intent(ctx, GeofenceReceiver::class.java)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= 31) flags = flags or PendingIntent.FLAG_MUTABLE
        return PendingIntent.getBroadcast(ctx, 2001, intent, flags)
    }

    fun hasLocation(ctx: Context) =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackground(ctx: Context) =
        Build.VERSION.SDK_INT < 29 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun registerAll(ctx: Context, onDone: ((String) -> Unit)? = null) {
        val app = ctx.applicationContext
        val prefs = Prefs(app)
        val client = LocationServices.getGeofencingClient(app)
        val pi = pendingIntent(app)
        client.removeGeofences(pi).addOnCompleteListener {
            if (!hasLocation(app)) {
                onDone?.invoke("Konum izni yok")
                return@addOnCompleteListener
            }
            val fences = listOf(Prefs.HOME, Prefs.WORK).mapNotNull { prefs.place(it) }.map { p ->
                Geofence.Builder()
                    .setRequestId(p.id)
                    .setCircularRegion(p.latitude, p.longitude, p.radius)
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(Geofence.GEOFENCE_TRANSITION_ENTER)
                    .setNotificationResponsiveness(30_000)
                    .build()
            }
            if (fences.isEmpty()) {
                onDone?.invoke("Kayıtlı yer yok")
                return@addOnCompleteListener
            }
            // Başlangıç tetiği yok: zaten evdeyken not yazınca hemen bildirim gelmesin.
            val req = GeofencingRequest.Builder().setInitialTrigger(0).addGeofences(fences).build()
            client.addGeofences(req, pi)
                .addOnSuccessListener { onDone?.invoke("Konum takibi açık") }
                .addOnFailureListener { e -> onDone?.invoke("Konum takibi kurulamadı: ${e.message}") }
        }
    }
}
