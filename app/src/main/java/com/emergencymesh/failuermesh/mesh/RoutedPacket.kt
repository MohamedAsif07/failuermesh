package com.emergencymesh.failuermesh.mesh

import com.emergencymesh.failuermesh.model.MessageType

data class RoutedPacket(
    val messageId: String,
    val sourceId: String,
    val destinationId: String?, // null for broadcast
    val content: String,
    val messageType: MessageType,
    val ttl: Int, // Time to live
    val hopCount: Int = 0,
    val timestamp: Long = System.currentTimeMillis(),
    val encrypted: Boolean = true,
    val compressed: Boolean = true
) {
    fun isValid(): Boolean {
        return messageId.isNotEmpty() && 
               sourceId.isNotEmpty() && 
               content.isNotEmpty() && 
               ttl > 0
    }
    
    fun shouldRelay(): Boolean {
        return ttl > 1
    }
    
    fun createRelayPacket(): RoutedPacket {
        return copy(
            ttl = ttl - 1,
            hopCount = hopCount + 1
        )
    }
} 