package com.emergencymesh.failuermesh.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID
import com.emergencymesh.failuermesh.model.LocationData

@Entity(tableName = "messages")
data class Message(
    @PrimaryKey
    val id: String = UUID.randomUUID().toString(),
    val content: String, // Encrypted content
    val senderId: String,
    val senderName: String,
    val timestamp: Long = System.currentTimeMillis(),
    val messageType: Int = 0, // Using Int for Room compatibility, 0 = CHAT
    val hopCount: Int = 0,
    val ttl: Int = 5, // Time to live for routing
    val isLocal: Boolean = false,
    val isDelivered: Boolean = false,
    val location: LocationData? = null
)

// Use the BitChat MessageType enum from BitchatPacket.kt
// This enum is now defined in BitchatPacket.kt with all the emergency types 