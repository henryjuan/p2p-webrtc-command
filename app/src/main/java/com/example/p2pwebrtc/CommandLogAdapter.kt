package com.example.p2pwebrtc

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.p2pwebrtc.databinding.ItemCommandEventBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class CommandLogAdapter : ListAdapter<CommandEvent, CommandLogAdapter.CommandViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CommandViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val binding = ItemCommandEventBinding.inflate(inflater, parent, false)
        return CommandViewHolder(binding)
    }

    override fun onBindViewHolder(holder: CommandViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class CommandViewHolder(private val binding: ItemCommandEventBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(event: CommandEvent) {
            val directionLabel = when (event.direction) {
                CommandDirection.SENT -> "Sent"
                CommandDirection.RECEIVED -> "Received"
            }
            binding.textCommandLabel.text = "$directionLabel • ${event.label}"
            binding.textCommandMeta.text = "${timeFormatter.format(Date(event.timestamp))} | ${event.commandId} | payload=${event.payload}"
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<CommandEvent>() {
        override fun areItemsTheSame(oldItem: CommandEvent, newItem: CommandEvent): Boolean = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: CommandEvent, newItem: CommandEvent): Boolean = oldItem == newItem
    }

    companion object {
        private val timeFormatter = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
    }
}
