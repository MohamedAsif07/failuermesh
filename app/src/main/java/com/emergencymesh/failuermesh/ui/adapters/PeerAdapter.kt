package com.emergencymesh.failuermesh.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.emergencymesh.failuermesh.databinding.ItemPeerBinding
import com.emergencymesh.failuermesh.model.ConnectionState
import com.emergencymesh.failuermesh.model.Peer
import java.text.SimpleDateFormat
import java.util.*

class PeerAdapter : ListAdapter<Peer, PeerAdapter.PeerViewHolder>(PeerDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PeerViewHolder {
        val binding = ItemPeerBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return PeerViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PeerViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class PeerViewHolder(
        private val binding: ItemPeerBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(peer: Peer) {
            binding.textViewPeerName.text = peer.name
            binding.textViewPeerAddress.text = peer.bluetoothAddress
            binding.textViewLastSeen.text = "Last seen: ${formatTime(peer.lastSeen)}"
            
            // Set connection status
            val statusText = when (peer.connectionState) {
                ConnectionState.CONNECTED -> "Connected"
                ConnectionState.CONNECTING -> "Connecting..."
                ConnectionState.DISCONNECTED -> "Disconnected"
                ConnectionState.RECONNECTING -> "Reconnecting..."
                ConnectionState.DISCOVERING -> "Discovering..."
            }
            binding.textViewConnectionStatus.text = statusText
            
            // Set status color
            val statusColor = when (peer.connectionState) {
                ConnectionState.CONNECTED -> android.graphics.Color.GREEN
                ConnectionState.CONNECTING, ConnectionState.RECONNECTING -> android.graphics.Color.YELLOW
                ConnectionState.DISCOVERING -> android.graphics.Color.BLUE
                ConnectionState.DISCONNECTED -> android.graphics.Color.RED
            }
            binding.textViewConnectionStatus.setTextColor(statusColor)
            
            // Set signal strength
            if (peer.signalStrength > -100) {
                binding.textViewSignalStrength.text = "Signal: ${peer.signalStrength} dBm"
                val signalColor = when {
                    peer.signalStrength > -50 -> android.graphics.Color.GREEN
                    peer.signalStrength > -70 -> android.graphics.Color.YELLOW
                    else -> android.graphics.Color.RED
                }
                binding.textViewSignalStrength.setTextColor(signalColor)
            } else {
                binding.textViewSignalStrength.text = "Signal: Unknown"
            }
            
            // Set battery level
            if (peer.batteryLevel >= 0) {
                binding.textViewBatteryLevel.text = "Battery: ${peer.batteryLevel}%"
                val batteryColor = when {
                    peer.batteryLevel > 50 -> android.graphics.Color.GREEN
                    peer.batteryLevel > 20 -> android.graphics.Color.YELLOW
                    else -> android.graphics.Color.RED
                }
                binding.textViewBatteryLevel.setTextColor(batteryColor)
            } else {
                binding.textViewBatteryLevel.text = "Battery: Unknown"
            }
        }
        
        private fun formatTime(timestamp: Long): String {
            val sdf = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            return sdf.format(Date(timestamp))
        }
    }
}

class PeerDiffCallback : DiffUtil.ItemCallback<Peer>() {
    override fun areItemsTheSame(oldItem: Peer, newItem: Peer): Boolean {
        return oldItem.id == newItem.id
    }

    override fun areContentsTheSame(oldItem: Peer, newItem: Peer): Boolean {
        return oldItem == newItem
    }
} 