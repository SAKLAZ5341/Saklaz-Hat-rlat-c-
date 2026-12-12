package com.saklaz.hatirlatici.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RadioButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.saklaz.hatirlatici.R
import com.saklaz.hatirlatici.data.Note
import com.saklaz.hatirlatici.data.NoteStore
import com.saklaz.hatirlatici.data.Prefs
import com.saklaz.hatirlatici.data.Trigger
import com.saklaz.hatirlatici.databinding.ActivityMainBinding
import com.saklaz.hatirlatici.databinding.DialogNoteBinding
import com.saklaz.hatirlatici.remind.Engine
import com.saklaz.hatirlatici.sync.SyncClient
import com.saklaz.hatirlatici.sync.SyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class MainActivity : AppCompatActivity() {
    private lateinit var b: ActivityMainBinding
    private lateinit var adapter: NoteAdapter
    private val listener: () -> Unit = { runOnUiThread { refresh() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)

        b.toolbar.inflateMenu(R.menu.main)
        b.toolbar.setOnMenuItemClickListener {
            when (it.itemId) {
                R.id.action_settings -> startActivity(Intent(this, SettingsActivity::class.java))
                R.id.action_sync -> syncNow(showResult = true)
            }
            true
        }

        adapter = NoteAdapter(
            onToggle = { n, checked -> Engine.markDone(this, n.id, checked) },
            onEdit = { showNoteDialog(it) },
            onDelete = { n ->
                MaterialAlertDialogBuilder(this)
                    .setTitle("Not silinsin mi?")
                    .setMessage(n.text)
                    .setPositiveButton("Sil") { _, _ -> Engine.delete(this, n.id) }
                    .setNegativeButton("Vazgeç", null)
                    .show()
            },
        )
        b.list.layoutManager = LinearLayoutManager(this)
        b.list.adapter = adapter
        b.fab.setOnClickListener { showNoteDialog(null) }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
    }

    override fun onResume() {
        super.onResume()
        NoteStore.addListener(listener)
        refresh()
        syncNow(showResult = false)
    }

    override fun onPause() {
        super.onPause()
        NoteStore.removeListener(listener)
    }

    private fun refresh() {
        val list = NoteStore.visible(this).sortedWith(
            compareBy<Note>({ if (it.done) 2 else if (it.isActive) 0 else 1 }, { -it.updatedAt })
        )
        adapter.submit(list)
        b.empty.visibility = if (list.isEmpty()) View.VISIBLE else View.GONE

        val prefs = Prefs(this)
        b.syncStatus.text = when {
            prefs.syncUrl.isBlank() -> "Bilgisayarla senkron henüz ayarlanmadı (Ayarlar)"
            prefs.lastSyncError.isNotBlank() -> "Senkron sorunu: " + prefs.lastSyncError
            prefs.lastSync > 0 -> "Son eşitleme: " + formatDateTime(prefs.lastSync)
            else -> "Henüz eşitlenmedi"
        }

        val warnings = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) warnings.add("Bildirim izni kapalı, hatırlatma gösteremem.")
        val needsPlace = list.any { !it.done && (it.trigger == Trigger.HOME || it.trigger == Trigger.WORK) }
        if (needsPlace && (prefs.place(Prefs.HOME) == null || prefs.place(Prefs.WORK) == null))
            warnings.add("Ev ya da iş konumu kayıtlı değil. Ayarlar'dan kaydet.")
        b.banner.text = warnings.joinToString("\n")
        b.banner.visibility = if (warnings.isEmpty()) View.GONE else View.VISIBLE
        b.banner.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
    }

    private fun syncNow(showResult: Boolean) {
        if (!showResult) {
            SyncWorker.now(this)
            return
        }
        lifecycleScope.launch {
            val err = withContext(Dispatchers.IO) { SyncClient.run(applicationContext) }
            Toast.makeText(this@MainActivity, err ?: "Eşitlendi", Toast.LENGTH_SHORT).show()
            refresh()
        }
    }

    private fun showNoteDialog(existing: Note?) {
        val d = DialogNoteBinding.inflate(layoutInflater)
        d.text.setText(existing?.text ?: "")
        var dueAt: Long? = existing?.dueAt
        val buttons = HashMap<Int, Trigger>()
        Trigger.entries.forEach { t ->
            val rb = RadioButton(this).apply { text = t.label; id = View.generateViewId() }
            d.triggers.addView(rb)
            buttons[rb.id] = t
            if ((existing?.trigger ?: Trigger.NONE) == t) rb.isChecked = true
        }
        fun selected(): Trigger = buttons[d.triggers.checkedRadioButtonId] ?: Trigger.NONE
        fun updateUi() {
            val t = selected()
            d.pickTime.visibility = if (t == Trigger.TIME) View.VISIBLE else View.GONE
            d.pickTime.text = dueAt?.let { "Saat: " + formatDateTime(it) } ?: "Tarih ve saat seç"
            d.hint.text = when (t) {
                Trigger.NONE -> "Not hemen etkin olur, bitirene kadar her sabah ve akşam hatırlatırım."
                Trigger.TIME -> "O saatte telefon titrer, bilgisayarda da bildirim çıkar."
                Trigger.HOME -> "Eve vardığında telefon titrer."
                Trigger.WORK -> "İşe girdiğinde telefon titrer."
                Trigger.PC -> "Bilgisayarı açtığında ekrana gelir."
            } + " Tamamlandı demezsen sabah ve akşam yeniden gelir."
        }
        d.triggers.setOnCheckedChangeListener { _, _ -> updateUi() }
        d.pickTime.setOnClickListener {
            val c = Calendar.getInstance().apply { dueAt?.let { timeInMillis = it } ?: add(Calendar.HOUR_OF_DAY, 1) }
            DatePickerDialog(this, { _, y, m, day ->
                TimePickerDialog(this, { _, h, min ->
                    c.set(y, m, day, h, min, 0)
                    c.set(Calendar.MILLISECOND, 0)
                    dueAt = c.timeInMillis
                    updateUi()
                }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true).show()
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }
        updateUi()

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(if (existing == null) "Yeni not" else "Notu düzenle")
            .setView(d.root)
            .setPositiveButton("Kaydet", null)
            .setNegativeButton("Vazgeç", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val text = d.text.text?.toString()?.trim().orEmpty()
                val t = selected()
                if (text.isEmpty()) {
                    d.text.error = "Not boş olamaz"
                    return@setOnClickListener
                }
                if (t == Trigger.TIME && dueAt == null) {
                    Toast.makeText(this, "Önce tarih ve saat seç", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val triggerChanged = existing != null && (existing.trigger != t || existing.dueAt != dueAt)
                val note = (existing ?: Note(text = text)).copy(
                    text = text,
                    trigger = t,
                    dueAt = if (t == Trigger.TIME) dueAt else null,
                    firedAt = if (existing == null || triggerChanged) null else existing.firedAt,
                    done = if (triggerChanged) false else (existing?.done ?: false),
                )
                Engine.save(this, note)
                dialog.dismiss()
            }
        }
        dialog.show()
    }
}
