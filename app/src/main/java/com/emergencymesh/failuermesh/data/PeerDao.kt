package com.emergencymesh.failuermesh.data

import androidx.lifecycle.LiveData
import androidx.room.*
import com.emergencymesh.failuermesh.model.ConnectionState
import com.emergencymesh.failuermesh.model.Peer

@Dao
interface PeerDao {
    @Query("SELECT * FROM peers ORDER BY lastSeen DESC")
    fun getAllPeers(): LiveData<List<Peer>>

    @Query("SELECT * FROM peers WHERE connectionState = 'CONNECTED' ORDER BY lastSeen DESC")
    fun getConnectedPeers(): LiveData<List<Peer>>

    @Query("SELECT * FROM peers WHERE connectionState = 'DISCONNECTED' ORDER BY lastSeen DESC")
    suspend fun getDisconnectedPeers(): List<Peer>

    @Query("SELECT * FROM peers WHERE bluetoothAddress = :address")
    suspend fun getPeerByAddress(address: String): Peer?

    @Query("SELECT * FROM peers WHERE id = :id")
    suspend fun getPeerById(id: String): Peer?

    @Query("SELECT COUNT(*) FROM peers WHERE connectionState = 'CONNECTED'")
    fun getConnectedPeerCount(): LiveData<Int>

    @Query("SELECT * FROM peers WHERE lastSeen > :since ORDER BY lastSeen DESC")
    fun getRecentPeers(since: Long): LiveData<List<Peer>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeer(peer: Peer)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPeers(peers: List<Peer>)

    @Update
    suspend fun updatePeer(peer: Peer)

    @Delete
    suspend fun deletePeer(peer: Peer)

    @Query("UPDATE peers SET connectionState = :state, lastSeen = :timestamp WHERE bluetoothAddress = :address")
    suspend fun updatePeerConnectionState(address: String, state: ConnectionState, timestamp: Long = System.currentTimeMillis())

    @Query("UPDATE peers SET signalStrength = :signalStrength WHERE bluetoothAddress = :address")
    suspend fun updatePeerSignalStrength(address: String, signalStrength: Int)

    @Query("UPDATE peers SET batteryLevel = :batteryLevel WHERE bluetoothAddress = :address")
    suspend fun updatePeerBatteryLevel(address: String, batteryLevel: Int)

    @Query("DELETE FROM peers WHERE lastSeen < :timestamp")
    suspend fun deleteOldPeers(timestamp: Long)
} 