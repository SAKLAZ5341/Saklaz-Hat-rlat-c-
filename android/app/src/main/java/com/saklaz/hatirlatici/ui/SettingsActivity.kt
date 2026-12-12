package com.saklaz.hatirlatici.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.saklaz.hatirlatici.data.Place
import com.saklaz.hatirlatici.data.Prefs
import com.saklaz.hatirlatici.data.asClock
import com.saklaz.hatirlatici.databinding.ActivitySettingsBinding
import com.saklaz.hatirlatici.geo.GeofenceHelper
import com.saklaz.hatirlatici.remind.Reminders
import com.saklaz.hatirlatici.sync.SyncClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {
    private lateinit var b: ActivitySettingsBinding
    private lateinit var prefs: Prefs
    private var pendingPlace: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(b.root)
        prefs = Prefs(this)
        b.toolbar.setNavigationIcon(com.saklaz.hatirlatici.R.drawable.ic_back)
        b.toolbar.setNavigationOnClickListener { finish() }

        b.setHome.setOnClickListener { savePlace(Prefs.HOME) }
        b.setWork.setOnClickListener { savePlace(Prefs.WORK) }
        b.bgPermission.setOnClickListener { askBackground() }

        b.morning.setOnClickListener { pickTime(true) }
        b.evening.setOnClickListener { pickTime(false) }

        b.syncUrl.setText(prefs.syncUrl)
        b.syncKey.setText(prefs.syncKey)
        b.saveSync.setOnClickListener {
            var url = b.syncUrl.text?.toString()?.trim().orEmpty()
            if (url.isNotEmpty() && !url.startsWith("http")) url = "https://$url"
            prefs.syncUrl = url
            prefs.syncKey = b.syncKey.text?.toString().orEmpty()
            b.syncResult.text = "Eşitleniyor..."
            lifecycleScope.launch {
                val err = withContext(Dispatchers.IO) { SyncClient.run(applicationContext) }
                b.syncResult.text = err ?: "Eşitlendi, bilgisayarla bağlantı tamam."
            }
        }

        b.battery.setOnClickListener {
            try {
                @SuppressLint("BatteryLife")
                val i = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
                startActivity(i)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        fun placeText(id: String, name: String) =
            prefs.place(id)?.let { "$name: kayıtlı (%.5f, %.5f)".format(it.latitude, it.longitude) } ?: "$name: kayıtlı değil"
        b.homeStatus.text = placeText(Prefs.HOME, "Ev")
        b.workStatus.text = placeText(Prefs.WORK, "İş")
        val bg = GeofenceHelper.hasBackground(this)
        b.geoStatus.text = when {
            !GeofenceHelper.hasLocation(this) -> "Konum izni verilmedi."
            !bg -> "Uygulama kapalıyken de çalışması için konuma \"Her zaman izin ver\" seçilmeli."
            else -> "Konum izni tamam."
        }
        b.bgPermission.visibility = if (bg) View.GONE else View.VISIBLE
        b.morning.text = "Sabah " + prefs.morningMinutes.asClock()
        b.evening.text = "Akşam " + prefs.eveningMinutes.asClock()
        val pm = getSystemService(PowerManager::class.java)
        b.battery.visibility = if (pm.isIgnoringBatteryOptimizations(packageName)) View.GONE else View.VISIBLE
        if (prefs.lastSyncError.isNotBlank()) b.syncResult.text = prefs.lastSyncError
    }

    private fun pickTime(morning: Boolean) {
        val cur = if (morning) prefs.morningMinutes else prefs.eveningMinutes
        TimePickerDialog(this, { _, h, m ->
            if (morning) prefs.morningMinutes = h * 60 + m else prefs.eveningMinutes = h * 60 + m
            Reminders.scheduleDaily(this, if (morning) Reminders.SLOT_MORNING else Reminders.SLOT_EVENING)
            refresh()
        }, cur / 60, cur % 60, true).show()
    }

    private fun savePlace(id: String) {
        if (!GeofenceHelper.hasLocation(this)) {
            pendingPlace = id
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 20)
            return
        }
        fetchAndSave(id)
    }

    @SuppressLint("MissingPermission")
    private fun fetchAndSave(id: String) {
        Toast.makeText(this, "Konum alınıyor...", Toast.LENGTH_SHORT).show()
        LocationServices.getFusedLocationProviderClient(this)
            .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
            .addOnSuccessListener { loc ->
                if (loc == null) {
                    Toast.makeText(this, "Konum alınamadı. Konumun açık olduğundan emin ol.", Toast.LENGTH_LONG).show()
                    return@addOnSuccessListener
                }
                prefs.setPlace(Place(id, loc.latitude, loc.longitude, 150f))
                GeofenceHelper.registerAll(this) { msg -> runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() } }
                refresh()
                if (!GeofenceHelper.hasBackground(this)) askBackground()
            }
            .addOnFailureListener { e -> Toast.makeText(this, "Konum alınamadı: ${e.message}", Toast.LENGTH_LONG).show() }
    }

    private fun askBackground() {
        if (Build.VERSION.SDK_INT < 29) return
        MaterialAlertDialogBuilder(this)
            .setTitle("Konuma her zaman izin ver")
            .setMessage("Eve ya da işe vardığını uygulama kapalıyken de anlayabilmem için açılacak ekranda \"Her zaman izin ver\" seçeneğini seç.")
            .setPositiveButton("Tamam") { _, _ ->
                requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 21)
            }
            .setNegativeButton("Sonra", null)
            .show()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 20 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            pendingPlace?.let { fetchAndSave(it) }
        }
        if (requestCode == 21) GeofenceHelper.registerAll(this)
        pendingPlace = null
        refresh()
    }
}
