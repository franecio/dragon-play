package com.dragon.play

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

class ExtAdapter(
    private var items: List<ExtensionInfo>,
    private val installed: (String) -> Boolean,
    private val countOf: (String) -> Int,
    private val busy: (String) -> Boolean,
    private val onClick: (ExtensionInfo) -> Unit
) : RecyclerView.Adapter<ExtAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val root: View = view
        val name: TextView = view.findViewById(R.id.name)
        val version: TextView = view.findViewById(R.id.version)
        val desc: TextView = view.findViewById(R.id.desc)
        val tags: TextView = view.findViewById(R.id.tags)
        val action: TextView = view.findViewById(R.id.action)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_ext, parent, false)
        return Holder(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val ext = items[position]
        val isOn = installed(ext.id)
        val isBusy = busy(ext.id)
        val n = if (isOn) countOf(ext.id) else ext.count

        holder.name.text = ext.name
        holder.version.text = "v" + ext.version
        holder.desc.text = ext.desc
        holder.tags.text = ext.tags + "  ·  " + n + " títulos"

        holder.action.text = when {
            isBusy -> "…"
            isOn -> "REMOVER"
            else -> "INSTALAR"
        }
        val ctx = holder.action.context
        holder.action.background = ContextCompat.getDrawable(
            ctx, if (isOn) R.drawable.bg_ghost else R.drawable.bg_button
        )
        holder.action.setTextColor(
            if (isOn) Color.parseColor("#FF8A93") else Color.WHITE
        )

        holder.root.setOnClickListener { if (!isBusy) onClick(ext) }
        holder.root.onFocusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.02f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(120).start()
        }
    }

    fun submit(list: List<ExtensionInfo>) {
        items = list
        notifyDataSetChanged()
    }
}
