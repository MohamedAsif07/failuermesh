package com.emergencymesh.failuermesh.data

import androidx.lifecycle.LiveData
import androidx.room.*
import com.emergencymesh.failuermesh.model.Message
import com.emergencymesh.failuermesh.model.MessageType

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages ORDER BY timestamp DESC")
    fun getAllMessages(): LiveData<List<Message>>

    @Query("SELECT * FROM messages ORDER BY timestamp DESC")
    suspend fun getAllMessagesSync(): List<Message>

    @Query("SELECT * FROM messages WHERE messageType = :messageType ORDER BY timestamp DESC")
    fun getMessagesByType(messageType: MessageType): LiveData<List<Message>>

    @Query("SELECT * FROM messages WHERE senderId = :senderId ORDER BY timestamp DESC")
    fun getMessagesBySender(senderId: String): LiveData<List<Message>>

    @Query("SELECT * FROM messages WHERE isLocal = 1 ORDER BY timestamp DESC")
    fun getLocalMessages(): LiveData<List<Message>>

    @Query("SELECT * FROM messages WHERE messageType = 'SOS' ORDER BY timestamp DESC LIMIT 50")
    fun getSOSMessages(): LiveData<List<Message>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: Message)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<Message>)

    @Update
    suspend fun updateMessage(message: Message)

    @Delete
    suspend fun deleteMessage(message: Message)

    @Query("DELETE FROM messages WHERE timestamp < :timestamp")
    suspend fun deleteOldMessages(timestamp: Long)

    @Query("SELECT COUNT(*) FROM messages WHERE messageType = 'SOS' AND timestamp > :since")
    suspend fun getSOSMessageCount(since: Long): Int

    @Query("DELETE FROM messages")
    suspend fun deleteAllMessages()
} 