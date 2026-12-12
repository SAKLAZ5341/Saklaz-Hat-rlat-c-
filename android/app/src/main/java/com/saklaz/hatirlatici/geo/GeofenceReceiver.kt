package com.saklaz.hatirlatici.geo

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.saklaz.hatirlatici.remind.Engine

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError() || event.geofenceTransition != Geofence.GEOFENCE_TRANSITION_ENTER) return
        val ids = event.triggeringGeofences?.map { it.requestId } ?: return
        val pending = goAsync()
        Thread {
            try {
                ids.distinct().forEach { Engine.onPlaceEnter(context.applicationContext, it) }
            } finally {
                pending.finish()
            }
        }.start()
    }
}
