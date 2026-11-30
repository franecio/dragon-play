package com.dragon.play

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class CardAdapter(
    private var items: List<CatalogItem>,
    private val isFavorite: (String) -> Boolean,
    private val onClick: (CatalogItem) -> Unit,
    private val onLongClick: (CatalogItem) -> Unit
) : RecyclerView.Adapter<CardAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val root: View = view
        val initials: TextView = view.findViewById(R.id.initials)
        val kind: TextView = view.findViewById(R.id.kind)
        val star: TextView = view.findViewById(R.id.star)
        val title: TextView = view.findViewById(R.id.title)
        val sub: TextView = view.findViewById(R.id.sub)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_card, parent, false)
        return Holder(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.initials.text = initialsOf(item.title)
        holder.kind.text = item.typeLabel()
        holder.title.text = item.title
        holder.sub.text = item.source
        holder.star.text = if (isFavorite(item.id)) "★" else "☆"
        holder.star.setTextColor(
            if (isFavorite(item.id)) 0xFFE50914.toInt() else 0xFFFFFFFF.toInt()
        )

        holder.root.setOnClickListener { onClick(item) }
        holder.root.setOnLongClickListener {
            onLongClick(item)
            true
        }
        holder.root.onFocusChangeListener = View.OnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.045f else 1f
            v.animate().scaleX(scale).scaleY(scale).setDuration(130).start()
            v.elevation = if (hasFocus) 18f else 0f
        }
    }

    fun submit(list: List<CatalogItem>) {
        items = list
        notifyDataSetChanged()
    }

    private fun initialsOf(title: String): String {
        val words = title.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val letters = words.take(2).mapNotNull { it.firstOrNull()?.uppercaseChar() }
        return if (letters.isEmpty()) "DP" else letters.joinToString("")
    }
}
