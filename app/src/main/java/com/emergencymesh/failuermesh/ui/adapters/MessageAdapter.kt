package com.emergencymesh.failuermesh.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.emergencymesh.failuermesh.databinding.ItemMessageBinding
import com.emergencymesh.failuermesh.databinding.ItemSosMessageBinding
import com.emergencymesh.failuermesh.model.Message
import com.emergencymesh.failuermesh.model.MessageType
import java.text.SimpleDateFormat
import java.util.*

class MessageAdapter : ListAdapter<Message, RecyclerView.ViewHolder>(MessageDiffCallback()) {

    companion object {
        private const val VIEW_TYPE_MESSAGE = 0
        private const val VIEW_TYPE_SOS = 1
    }

    override fun getItemViewType(position: Int): Int {
        return when (getItem(position).messageType) {
            MessageType.SOS -> VIEW_TYPE_SOS
            else -> VIEW_TYPE_MESSAGE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_SOS -> {
                val binding = ItemSosMessageBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
                SOSMessageViewHolder(binding)
            }
            else -> {
                val binding = ItemMessageBinding.inflate(
                    LayoutInflater.from(parent.context), parent, false
                )
                MessageViewHolder(binding)
            }
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val message = getItem(position)
        when (holder) {
            is MessageViewHolder -> holder.bind(message)
            is SOSMessageViewHolder -> holder.bind(message)
        }
    }

    inner class MessageViewHolder(
        private val binding: ItemMessageBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(message: Message) {
            binding.textViewSender.text = message.senderName
            binding.textViewContent.text = message.content
            binding.textViewTime.text = formatTime(message.timestamp)
            
            if (message.isLocal) {
                binding.textViewSender.text = "You"
                binding.cardViewMessage.setCardBackgroundColor(
                    android.graphics.Color.parseColor("#E3F2FD")
                )
            } else {
                binding.cardViewMessage.setCardBackgroundColor(
                    android.graphics.Color.parseColor("#F5F5F5")
                )
            }
        }
    }

    inner class SOSMessageViewHolder(
        private val binding: ItemSosMessageBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(message: Message) {
            binding.textViewSosSender.text = message.senderName
            binding.textViewSosContent.text = message.content
            binding.textViewSosTime.text = formatTime(message.timestamp)
            
            if (message.isLocal) {
                binding.textViewSosSender.text = "You"
            }
        }
    }

    private fun formatTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
        return sdf.format(Date(timestamp))
    }
}

class MessageDiffCallback : DiffUtil.ItemCallback<Message>() {
    override fun areItemsTheSame(oldItem: Message, newItem: Message): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Message, newItem: Message): Boolean {
        return oldItem == newItem
    }
} 