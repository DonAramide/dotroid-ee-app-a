package com.dotroid.ee.integrationlab.common

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

data class ConsoleLine(
    val id: String,
    val title: String,
    val subtitle: String,
    val tone: Tone = Tone.NEUTRAL,
) {
    enum class Tone { NEUTRAL, SUCCESS, WARNING, DANGER, INFO }
}

class ConsoleLineAdapter : RecyclerView.Adapter<ConsoleLineAdapter.Holder>() {
    var onClick: (ConsoleLine) -> Unit = {}
    private val items = mutableListOf<ConsoleLine>()

    fun submit(lines: List<ConsoleLine>) {
        items.clear()
        items.addAll(lines)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_console_line, parent, false)
        return Holder(view)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = items[position]
        holder.title.text = item.title
        holder.subtitle.text = item.subtitle
        val color = when (item.tone) {
            ConsoleLine.Tone.SUCCESS -> R.color.green
            ConsoleLine.Tone.WARNING -> R.color.amber
            ConsoleLine.Tone.DANGER -> R.color.red
            ConsoleLine.Tone.INFO -> R.color.blue
            ConsoleLine.Tone.NEUTRAL -> R.color.muted
        }
        holder.title.setTextColor(ContextCompat.getColor(holder.itemView.context, color))
        holder.itemView.setOnClickListener { onClick(item) }
    }

    override fun getItemCount(): Int = items.size

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val title: TextView = view.findViewById(R.id.line_title)
        val subtitle: TextView = view.findViewById(R.id.line_subtitle)
    }
}
