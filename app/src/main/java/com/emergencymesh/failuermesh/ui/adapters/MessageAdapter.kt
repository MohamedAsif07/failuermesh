package com.emergencymesh.failuermesh.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.emergencymesh.failuermesh.R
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
            MessageType.SOS.value.toInt() -> VIEW_TYPE_SOS
            else -> VIEW_TYPE_MESSAGE
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        return when (viewType) {
            VIEW_TYPE_SOS -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_message, parent, false)
                SOSMessageViewHolder(view)
            }
            else -> {
                val view = LayoutInflater.from(parent.context)
                    .inflate(R.layout.item_message, parent, false)
                MessageViewHolder(view)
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

    inner class MessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        fun bind(message: Message) {
            val localMessageLayout = itemView.findViewById<View>(R.id.localMessageLayout)
            val remoteMessageLayout = itemView.findViewById<View>(R.id.remoteMessageLayout)
            val sosMessageLayout = itemView.findViewById<View>(R.id.sosMessageLayout)
            
            // Hide all layouts first
            localMessageLayout.visibility = View.GONE
            remoteMessageLayout.visibility = View.GONE
            sosMessageLayout.visibility = View.GONE
            
            if (message.isLocal) {
                // Show local message (right aligned)
                localMessageLayout.visibility = View.VISIBLE
                val localMessageText = itemView.findViewById<android.widget.TextView>(R.id.localMessageText)
                val localMessageTime = itemView.findViewById<android.widget.TextView>(R.id.localMessageTime)
                
                localMessageText.text = message.content
                localMessageTime.text = formatTime(message.timestamp)
            } else {
                // Show remote message (left aligned)
                remoteMessageLayout.visibility = View.VISIBLE
                val remoteSenderName = itemView.findViewById<android.widget.TextView>(R.id.remoteSenderName)
                val remoteMessageText = itemView.findViewById<android.widget.TextView>(R.id.remoteMessageText)
                val remoteMessageTime = itemView.findViewById<android.widget.TextView>(R.id.remoteMessageTime)
                
                remoteSenderName.text = message.senderName
                remoteMessageText.text = message.content
                remoteMessageTime.text = formatTime(message.timestamp)
            }
        }
    }

    inner class SOSMessageViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {

        fun bind(message: Message) {
            val localMessageLayout = itemView.findViewById<View>(R.id.localMessageLayout)
            val remoteMessageLayout = itemView.findViewById<View>(R.id.remoteMessageLayout)
            val sosMessageLayout = itemView.findViewById<View>(R.id.sosMessageLayout)
            
            // Hide all layouts first
            localMessageLayout.visibility = View.GONE
            remoteMessageLayout.visibility = View.GONE
            sosMessageLayout.visibility = View.VISIBLE
            
            val sosMessageText = itemView.findViewById<android.widget.TextView>(R.id.sosMessageText)
            val sosMessageContent = itemView.findViewById<android.widget.TextView>(R.id.sosMessageContent)
            
            sosMessageText.text = "🚨 SOS EMERGENCY 🚨"
            sosMessageContent.text = message.content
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