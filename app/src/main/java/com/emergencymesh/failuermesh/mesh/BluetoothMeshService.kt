package com.emergencymesh.failuermesh.mesh

import android.app.*
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import android.os.ParcelUuid
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import com.emergencymesh.failuermesh.R
import com.emergencymesh.failuermesh.data.AppDatabase
import com.emergencymesh.failuermesh.model.*
import kotlinx.coroutines.*
import java.util.*
import java.util.concurrent.ConcurrentHashMap

class BluetoothMeshService : Service() {
    companion object {
        private const val TAG = "BluetoothMeshService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "EmergencyMeshChannel"
        private const val SERVICE_UUID = "6BA1B218-15A8-4610-9F02-5EA1BCD6EFFE"
        private const val CHARACTERISTIC_MESSAGE = "6BA1B219-15A8-4610-9F02-5EA1BCD6EFFE"
        private const val CHARACTERISTIC_CONTROL = "6BA1B21A-15A8-4610-9F02-5EA1BCD6EFFE"
        private const val CHARACTERISTIC_INFO = "6BA1B21B-15A8-4610-9F02-5EA1BCD6EFFE"
    }

    private val binder = LocalBinder()
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var bluetoothLeAdvertiser: BluetoothLeAdvertiser
    private lateinit var bluetoothLeScanner: BluetoothLeScanner
    private lateinit var database: AppDatabase
    
    private val connections = ConcurrentHashMap<String, BluetoothGatt>()
    private val messageQueue = ConcurrentHashMap<String, MutableList<RoutedPacket>>()
    private val deviceId = UUID.randomUUID().toString()
    private val deviceName = "EmergencyMesh-${deviceId.take(8)}"
    
    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val _connectedPeers = MutableLiveData<List<Peer>>()
    val connectedPeers: LiveData<List<Peer>> = _connectedPeers

    inner class LocalBinder : Binder() {
        fun getService(): BluetoothMeshService = this@BluetoothMeshService
    }

    override fun onCreate() {
        super.onCreate()
        database = AppDatabase.getDatabase(this)
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        bluetoothLeAdvertiser = bluetoothAdapter.bluetoothLeAdvertiser
        bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner
        
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())
        
        startMeshNetwork()
    }

    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        stopMeshNetwork()
    }

    private fun startMeshNetwork() {
        serviceScope.launch {
            startAdvertising()
            startScanning()
            startMessageProcessing()
        }
    }

    private fun stopMeshNetwork() {
        connections.values.forEach { gatt ->
            try {
                if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    gatt.close()
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Permission denied for Bluetooth operation", e)
            }
        }
        connections.clear()
        try {
            if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_ADVERTISE) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                bluetoothLeAdvertiser.stopAdvertising(null)
            }
            if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                bluetoothLeScanner.stopScan(scanCallback)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission denied for Bluetooth operation", e)
        }
    }

    private fun startAdvertising() {
        try {
            if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_ADVERTISE) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                val settings = AdvertiseSettings.Builder()
                    .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                    .setConnectable(true)
                    .setTimeout(0)
                    .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                    .build()

                val data = AdvertiseData.Builder()
                    .setIncludeDeviceName(false) // Remove device name to reduce size
                    .addServiceUuid(ParcelUuid(UUID.fromString(SERVICE_UUID)))
                    .build()

                bluetoothLeAdvertiser.startAdvertising(settings, data, advertiseCallback)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission denied for Bluetooth advertising", e)
        }
    }

    private fun startScanning() {
        try {
            if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                val filters = listOf(
                    ScanFilter.Builder()
                        .setServiceUuid(ParcelUuid(UUID.fromString(SERVICE_UUID)))
                        .build()
                )

                val settings = ScanSettings.Builder()
                    .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                    .setReportDelay(0) // Report results immediately
                    .build()

                Log.d(TAG, "Starting BLE scan for mesh devices...")
                bluetoothLeScanner.startScan(filters, settings, scanCallback)
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission denied for Bluetooth scanning", e)
        }
    }

    private fun startMessageProcessing() {
        serviceScope.launch {
            while (isActive) {
                processMessageQueue()
                delay(100) // Process every 100ms
            }
        }
        
        // Periodic scanning and connection management
        serviceScope.launch {
            while (isActive) {
                delay(10000) // Every 10 seconds
                restartScanningIfNeeded()
                cleanupDisconnectedPeers()
            }
        }
    }

    private suspend fun processMessageQueue() {
        messageQueue.forEach { (peerId, packets) ->
            val peer = connections[peerId]
            if (peer != null && packets.isNotEmpty()) {
                val packet = packets.removeAt(0)
                sendPacketToPeer(peer, packet)
            }
        }
    }

    fun sendMessage(content: String, messageType: MessageType = MessageType.CHAT) {
        serviceScope.launch {
            val message = Message(
                content = content,
                senderId = deviceId,
                senderName = deviceName,
                messageType = messageType,
                isLocal = true
            )
            
            database.messageDao().insertMessage(message)
            
            val packet = RoutedPacket(
                messageId = message.id,
                sourceId = deviceId,
                destinationId = null, // Broadcast
                content = content,
                messageType = messageType,
                ttl = 5,
                hopCount = 0
            )
            
            broadcastPacket(packet)
        }
    }

    private fun broadcastPacket(packet: RoutedPacket) {
        connections.values.forEach { gatt ->
            sendPacketToPeer(gatt, packet)
        }
    }

    private fun sendPacketToPeer(gatt: BluetoothGatt, packet: RoutedPacket) {
        try {
            if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                val service = gatt.getService(UUID.fromString(SERVICE_UUID))
                val messageChar = service?.getCharacteristic(UUID.fromString(CHARACTERISTIC_MESSAGE))
                
                if (messageChar != null) {
                    // Serialize packet to JSON
                    val packetJson = serializePacket(packet)
                    val packetBytes = packetJson.toByteArray(Charsets.UTF_8)
                    
                    // Write to characteristic
                    messageChar.value = packetBytes
                    gatt.writeCharacteristic(messageChar)
                    
                    Log.d(TAG, "Sent packet to ${gatt.device.address}: ${packet.messageId}")
                } else {
                    Log.w(TAG, "Message characteristic not found for ${gatt.device.address}")
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission denied for sending packet", e)
        } catch (e: Exception) {
            Log.e(TAG, "Error sending packet to ${gatt.device.address}", e)
        }
    }

    private fun serializePacket(packet: RoutedPacket): String {
        return """
        {
            "messageId": "${packet.messageId}",
            "sourceId": "${packet.sourceId}",
            "destinationId": ${if (packet.destinationId != null) "\"${packet.destinationId}\"" else "null"},
            "content": "${packet.content}",
            "messageType": "${packet.messageType}",
            "ttl": ${packet.ttl},
            "hopCount": ${packet.hopCount},
            "timestamp": ${packet.timestamp},
            "encrypted": ${packet.encrypted},
            "compressed": ${packet.compressed}
        }
        """.trimIndent()
    }

    private fun deserializePacket(jsonString: String): RoutedPacket? {
        return try {
            // Simple JSON parsing (in production, use a proper JSON library)
            val lines = jsonString.lines()
            val messageId = extractValue(lines, "messageId")
            val sourceId = extractValue(lines, "sourceId")
            val destinationId = extractValue(lines, "destinationId").takeIf { it != "null" }
            val content = extractValue(lines, "content")
            val messageType = MessageType.valueOf(extractValue(lines, "messageType"))
            val ttl = extractValue(lines, "ttl").toInt()
            val hopCount = extractValue(lines, "hopCount").toInt()
            val timestamp = extractValue(lines, "timestamp").toLong()
            val encrypted = extractValue(lines, "encrypted").toBoolean()
            val compressed = extractValue(lines, "compressed").toBoolean()
            
            RoutedPacket(
                messageId = messageId,
                sourceId = sourceId,
                destinationId = destinationId,
                content = content,
                messageType = messageType,
                ttl = ttl,
                hopCount = hopCount,
                timestamp = timestamp,
                encrypted = encrypted,
                compressed = compressed
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error deserializing packet: $jsonString", e)
            null
        }
    }

    private fun extractValue(lines: List<String>, key: String): String {
        val line = lines.find { it.contains("\"$key\"") }
        return line?.substringAfter(":")?.trim()?.removeSurrounding("\"", ",")?.removeSurrounding("\"") ?: ""
    }

    private fun handleIncomingPacket(packet: RoutedPacket) {
        serviceScope.launch {
            // Check TTL
            if (packet.ttl <= 0) {
                Log.d(TAG, "Packet TTL expired: ${packet.messageId}")
                return@launch
            }

            // Check if duplicate
            if (isDuplicatePacket(packet.messageId)) {
                Log.d(TAG, "Duplicate packet received: ${packet.messageId}")
                return@launch
            }

            // Store message if it's for us or we need to relay
            if (packet.destinationId == null || packet.destinationId == deviceId) {
                val message = Message(
                    id = packet.messageId,
                    content = packet.content,
                    senderId = packet.sourceId,
                    senderName = "Unknown", // Will be updated from peer info
                    messageType = packet.messageType,
                    hopCount = packet.hopCount,
                    ttl = packet.ttl
                )
                database.messageDao().insertMessage(message)
            }

            // Relay packet if TTL > 1
            if (packet.ttl > 1) {
                val relayPacket = packet.copy(
                    ttl = packet.ttl - 1,
                    hopCount = packet.hopCount + 1
                )
                broadcastPacket(relayPacket)
            }
        }
    }

    private fun isDuplicatePacket(messageId: String): Boolean {
        // Simple duplicate detection - in production, use a more sophisticated approach
        return false
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
            Log.d(TAG, "BLE Advertising started successfully")
        }

        override fun onStartFailure(errorCode: Int) {
            Log.e(TAG, "BLE Advertising failed to start: $errorCode")
        }
    }

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            try {
                if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    val device = result.device
                    Log.d(TAG, "Discovered device: ${device.address} (${device.name})")
                    
                    // Don't connect to ourselves
                    if (device.address != bluetoothAdapter.address) {
                        connectToDevice(device)
                    }
                }
            } catch (e: SecurityException) {
                Log.w(TAG, "Permission denied for Bluetooth scan result", e)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "BLE scan failed with error: $errorCode")
            // Restart scanning after a delay
            serviceScope.launch {
                delay(5000)
                startScanning()
            }
        }
    }

    private fun connectToDevice(device: BluetoothDevice) {
        try {
            if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                if (!connections.containsKey(device.address)) {
                    Log.d(TAG, "Connecting to device: ${device.address}")
                    val gatt = device.connectGatt(this, false, gattCallback)
                    connections[device.address] = gatt
                    
                    // Add peer to database
                    serviceScope.launch {
                        val peer = Peer(
                            name = device.name ?: "Unknown Device",
                            bluetoothAddress = device.address,
                            connectionState = ConnectionState.CONNECTING
                        )
                        database.peerDao().insertPeer(peer)
                    }
                }
            }
        } catch (e: SecurityException) {
            Log.w(TAG, "Permission denied for Bluetooth connection", e)
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    Log.d(TAG, "Connected to GATT server: ${gatt.device.address}")
                    updatePeerConnectionState(gatt.device.address, ConnectionState.CONNECTED)
                    try {
                        if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                            gatt.discoverServices()
                        }
                    } catch (e: SecurityException) {
                        Log.w(TAG, "Permission denied for GATT service discovery", e)
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    Log.d(TAG, "Disconnected from GATT server: ${gatt.device.address}")
                    connections.remove(gatt.device.address)
                    updatePeerConnectionState(gatt.device.address, ConnectionState.DISCONNECTED)
                }
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "Services discovered for: ${gatt.device.address}")
                setupServiceCharacteristics(gatt)
            } else {
                Log.e(TAG, "Service discovery failed for: ${gatt.device.address}, status: $status")
            }
        }

        override fun onCharacteristicChanged(gatt: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
            when (characteristic.uuid.toString()) {
                CHARACTERISTIC_MESSAGE -> {
                    handleIncomingMessage(characteristic.value)
                }
            }
        }
    }

    private fun setupServiceCharacteristics(gatt: BluetoothGatt) {
        val service = gatt.getService(UUID.fromString(SERVICE_UUID))
        service?.let {
            val messageChar = it.getCharacteristic(UUID.fromString(CHARACTERISTIC_MESSAGE))
            messageChar?.let { char ->
                gatt.setCharacteristicNotification(char, true)
            }
        }
    }

    private fun handleIncomingMessage(data: ByteArray) {
        try {
            val jsonString = String(data, Charsets.UTF_8)
            val packet = deserializePacket(jsonString)
            
            if (packet != null) {
                Log.d(TAG, "Received packet: ${packet.messageId} from ${packet.sourceId}")
                handleIncomingPacket(packet)
            } else {
                Log.w(TAG, "Failed to deserialize packet: $jsonString")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error handling incoming message", e)
        }
    }

    private fun updatePeerConnectionState(address: String, state: ConnectionState) {
        serviceScope.launch {
            database.peerDao().updatePeerConnectionState(address, state)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Emergency Mesh Network",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Emergency mesh networking service"
        }
        
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.createNotificationChannel(channel)
    }

    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Emergency Mesh Network")
            .setContentText("Mesh network is active")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private suspend fun restartScanningIfNeeded() {
        try {
            if (checkSelfPermission(android.Manifest.permission.BLUETOOTH_SCAN) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                Log.d(TAG, "Restarting BLE scan...")
                bluetoothLeScanner.stopScan(scanCallback)
                delay(1000) // Wait a bit
                startScanning()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error restarting scan", e)
        }
    }

    private fun cleanupDisconnectedPeers() {
        serviceScope.launch {
            val cutoffTime = System.currentTimeMillis() - 30000 // 30 seconds
            database.peerDao().deleteOldPeers(cutoffTime)
        }
    }
} 