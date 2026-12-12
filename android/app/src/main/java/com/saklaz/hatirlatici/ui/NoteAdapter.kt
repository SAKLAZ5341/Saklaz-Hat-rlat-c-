package com.saklaz.hatirlatici.ui

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.saklaz.hatirlatici.R
import com.saklaz.hatirlatici.data.Note
import com.saklaz.hatirlatici.databinding.ItemNoteBinding

class NoteAdapter(
    private val onToggle: (Note, Boolean) -> Unit,
    private val onEdit: (Note) -> Unit,
    private val onDelete: (Note) -> Unit,
) : RecyclerView.Adapter<NoteAdapter.VH>() {

    private var items: List<Note> = emptyList()

    fun submit(list: List<Note>) {
        items = list
        notifyDataSetChanged()
    }

    class VH(val b: ItemNoteBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        VH(ItemNoteBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, position: Int) {
        val n = items[position]
        val ctx = h.b.root.context
        h.b.text.text = n.text
        h.b.text.paintFlags = if (n.done) h.b.text.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        else h.b.text.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        h.b.text.alpha = if (n.done) 0.5f else 1f
        h.b.meta.text = describe(n) + if (n.files.isEmpty()) "" else " · ${n.files.size} dosya"
        h.b.meta.setTextColor(
            ContextCompat.getColor(ctx, if (n.isActive) R.color.accent else R.color.brand)
        )
        h.b.done.setOnCheckedChangeListener(null)
        h.b.done.isChecked = n.done
        h.b.done.setOnCheckedChangeListener { _, checked -> onToggle(n, checked) }
        h.b.card.setOnClickListener { onEdit(n) }
        h.b.card.setOnLongClickListener { onDelete(n); true }
    }
}
