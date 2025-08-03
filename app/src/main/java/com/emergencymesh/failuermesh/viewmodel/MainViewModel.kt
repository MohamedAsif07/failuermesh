package com.emergencymesh.failuermesh.viewmodel

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.emergencymesh.failuermesh.data.AppDatabase
import com.emergencymesh.failuermesh.mesh.BluetoothMeshService
import com.emergencymesh.failuermesh.model.Message
import com.emergencymesh.failuermesh.model.MessageType
import com.emergencymesh.failuermesh.model.Peer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainViewModel : ViewModel() {
    private lateinit var database: AppDatabase
    private var meshService: BluetoothMeshService? = null

    private val _messages = MutableLiveData<List<Message>>()
    val messages: LiveData<List<Message>> = _messages

    private val _peers = MutableLiveData<List<Peer>>()
    val peers: LiveData<List<Peer>> = _peers

    private val _connectedPeerCount = MutableLiveData<Int>(0)
    val connectedPeerCount: LiveData<Int> = _connectedPeerCount

    private val _networkStatus = MutableLiveData<NetworkStatus>(NetworkStatus.DISCONNECTED)
    val networkStatus: LiveData<NetworkStatus> = _networkStatus

    fun initialize(database: AppDatabase) {
        this.database = database
        loadMessages()
        loadPeers()
        observeConnectedPeers()
        
        // Periodically refresh messages
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(5000) // Every 5 seconds
                loadMessages()
            }
        }
    }

    fun setMeshService(service: BluetoothMeshService?) {
        meshService = service
        updateNetworkStatus()
    }

    fun sendMessage(content: String, messageType: MessageType = MessageType.CHAT) {
        meshService?.sendMessage(content, messageType)
    }

    fun sendSOSMessage(location: String? = null) {
        val sosContent = "SOS - Emergency Alert${location?.let { " at $it" } ?: ""}"
        sendMessage(sosContent, MessageType.SOS)
    }

    private fun loadMessages() {
        viewModelScope.launch(Dispatchers.IO) {
            val messages = database.messageDao().getAllMessagesSync()
            _messages.postValue(messages)
        }
    }

    private fun loadPeers() {
        viewModelScope.launch(Dispatchers.Main) {
            database.peerDao().getAllPeers().observeForever { peers ->
                _peers.value = peers
            }
        }
    }

    private fun observeConnectedPeers() {
        viewModelScope.launch(Dispatchers.Main) {
            database.peerDao().getConnectedPeerCount().observeForever { count ->
                _connectedPeerCount.value = count
                updateNetworkStatus()
            }
        }
    }

    private fun updateNetworkStatus() {
        val status = when {
            meshService == null -> NetworkStatus.DISCONNECTED
            _connectedPeerCount.value == null || _connectedPeerCount.value == 0 -> NetworkStatus.SEARCHING
            (_connectedPeerCount.value ?: 0) < 3 -> NetworkStatus.WEAK
            else -> NetworkStatus.STRONG
        }
        _networkStatus.postValue(status)
    }

    fun getNetworkStatusText(): String {
        return when (_networkStatus.value) {
            NetworkStatus.DISCONNECTED -> "Disconnected"
            NetworkStatus.SEARCHING -> "Searching for peers..."
            NetworkStatus.WEAK -> "Weak network (${_connectedPeerCount.value ?: 0} peers)"
            NetworkStatus.STRONG -> "Strong network (${_connectedPeerCount.value ?: 0} peers)"
            null -> "Unknown"
        }
    }

    fun getMessagesByType(messageType: MessageType): LiveData<List<Message>> {
        return database.messageDao().getMessagesByType(messageType)
    }

    fun getSOSMessages(): LiveData<List<Message>> {
        return database.messageDao().getSOSMessages()
    }

    fun getConnectedPeers(): LiveData<List<Peer>> {
        // Return discovered devices from the service instead of database
        val discoveredPeers = meshService?.getDiscoveredDevices() ?: emptyList()
        _peers.postValue(discoveredPeers)
        return _peers
    }

    fun clearAllMessages() {
        viewModelScope.launch(Dispatchers.IO) {
            database.messageDao().deleteAllMessages()
        }
    }

    fun sendTestMessage() {
        sendMessage("🧪 Test message via mesh network - no internet required!", MessageType.CHAT)
    }
    
    fun sendTestDatabaseMessage() {
        viewModelScope.launch(Dispatchers.IO) {
            val testMessage = Message(
                content = "🧪 Manual test message - Database is working! Time: ${System.currentTimeMillis()}",
                senderId = "MANUAL-TEST",
                senderName = "Manual Test",
                messageType = MessageType.CHAT.value.toInt(),
                isLocal = false
            )
            database.messageDao().insertMessage(testMessage)
        }
    }

    override fun onCleared() {
        super.onCleared()
        // Clean up any resources
    }
}

enum class NetworkStatus {
    DISCONNECTED,
    SEARCHING,
    WEAK,
    STRONG
} 