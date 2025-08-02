package com.emergencymesh.failuermesh.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "peers")
data class Peer(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val bluetoothAddress: String,
    val lastSeen: Long = System.currentTimeMillis(),
    val connectionState: ConnectionState = ConnectionState.DISCONNECTED,
    val signalStrength: Int = -100, // dBm
    val batteryLevel: Int = -1, // -1 = unknown, 0-100 = percentage
    val capabilities: Int = 0, // Bitmap of capabilities
    val location: LocationData? = null
)

enum class ConnectionState {
    DISCOVERING,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
    RECONNECTING
}

// Capability flags
object PeerCapabilities {
    const val MESSAGE_RELAY = 1 shl 0
    const val LOCATION_SHARING = 1 shl 1
    const val EMERGENCY_ALERTS = 1 shl 2
    const val BATTERY_MONITORING = 1 shl 3
    const val ENCRYPTION_SUPPORT = 1 shl 4
} 