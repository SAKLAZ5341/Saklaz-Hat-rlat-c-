package com.saklaz.hatirlatici.ui

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.RadioButton
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.saklaz.hatirlatici.R
import com.saklaz.hatirlatici.data.Attachments
import com.saklaz.hatirlatici.data.FileRef
import com.saklaz.hatirlatici.data.Note
import com.saklaz.hatirlatici.data.asSize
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

    // Açık not penceresinin dosya listesi
    private var dialogFiles: MutableList<FileRef>? = null
    private var renderFiles: (() -> Unit)? = null
    private val pickFiles = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        importUris(uris)
    }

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
        if (savedInstanceState == null) handleShare(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Başka uygulamadan "Paylaş > Saklaz Hatırlatıcı" ile gelen dosya ve yazıları yeni nota koyar. */
    @Suppress("DEPRECATION")
    private fun handleShare(i: Intent?) {
        if (i == null) return
        val uris: List<Uri> = when (i.action) {
            Intent.ACTION_SEND -> listOfNotNull(i.getParcelableExtra(Intent.EXTRA_STREAM) as? Uri)
            Intent.ACTION_SEND_MULTIPLE -> i.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM).orEmpty()
            else -> return
        }
        val text = i.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
        i.action = null
        showNoteDialog(null, text, uris)
    }

    private fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        lifecycleScope.launch {
            var failed = 0
            for (u in uris) {
                val ref = withContext(Dispatchers.IO) { runCatching { Attachments.import(applicationContext, u) }.getOrNull() }
                if (ref == null) failed++ else dialogFiles?.add(ref)
                renderFiles?.invoke()
            }
            if (failed > 0) Toast.makeText(
                this@MainActivity,
                "$failed dosya eklenemedi (en çok 500 MB olabilir)",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    private fun openFile(ref: FileRef) {
        if (Attachments.isLocal(this, ref)) {
            Attachments.open(this, ref)
            return
        }
        Toast.makeText(this, "İndiriliyor: " + ref.name, Toast.LENGTH_SHORT).show()
        lifecycleScope.launch {
            val err = withContext(Dispatchers.IO) { SyncClient.download(applicationContext, ref) }
            if (err == null) Attachments.open(this@MainActivity, ref)
            else Toast.makeText(this@MainActivity, err, Toast.LENGTH_LONG).show()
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

    private fun showNoteDialog(existing: Note?, sharedText: String = "", sharedUris: List<Uri> = emptyList()) {
        val d = DialogNoteBinding.inflate(layoutInflater)
        d.text.setText(existing?.text ?: sharedText)
        val files = (existing?.files ?: emptyList()).toMutableList()
        dialogFiles = files
        val pad = (8 * resources.displayMetrics.density).toInt()
        fun render() {
            d.files.removeAllViews()
            files.forEach { ref ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val name = TextView(this).apply {
                    text = ref.name + "  (" + ref.size.asSize() + ")"
                    setPadding(0, pad, pad, pad)
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.brand))
                    setOnClickListener { openFile(ref) }
                }
                row.addView(name, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                val remove = TextView(this).apply {
                    text = "Kaldır"
                    setPadding(pad, pad, 0, pad)
                    setOnClickListener {
                        files.remove(ref)
                        render()
                    }
                }
                row.addView(remove)
                d.files.addView(row)
            }
        }
        renderFiles = { render() }
        render()
        d.addFile.setOnClickListener { pickFiles.launch(arrayOf("*/*")) }
        importUris(sharedUris)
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
        dialog.setOnDismissListener {
            if (dialogFiles === files) {
                dialogFiles = null
                renderFiles = null
            }
        }
        dialog.setOnShowListener {
            dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
                val text = d.text.text?.toString()?.trim().orEmpty()
                val t = selected()
                if (text.isEmpty() && files.isNotEmpty()) {
                    d.text.setText(files.joinToString(", ") { it.name })
                }
                if (d.text.text.isNullOrBlank()) {
                    d.text.error = "Not boş olamaz"
                    return@setOnClickListener
                }
                if (t == Trigger.TIME && dueAt == null) {
                    Toast.makeText(this, "Önce tarih ve saat seç", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                val triggerChanged = existing != null && (existing.trigger != t || existing.dueAt != dueAt)
                val finalText = d.text.text?.toString()?.trim().orEmpty()
                val note = (existing ?: Note(text = finalText)).copy(
                    text = finalText,
                    files = files.toList(),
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
