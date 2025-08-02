package com.emergencymesh.failuermesh.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "messages")
data class Message(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val content: String, // Encrypted content
    val senderId: String,
    val senderName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val messageType: MessageType = MessageType.CHAT,
    val hopCount: Int = 0,
    val ttl: Int = 5, // Time to live for routing
    val isLocal: Boolean = false,
    val isDelivered: Boolean = false,
    val location: LocationData? = null
)

enum class MessageType {
    CHAT,
    SOS,
    NETWORK_CONTROL,
    KEEP_ALIVE
}

data class LocationData(
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float,
    val timestamp: Long = System.currentTimeMillis()
) 