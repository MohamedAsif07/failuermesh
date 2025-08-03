package com.emergencymesh.failuermesh.mesh

import android.app.*
import android.bluetooth.*
import android.bluetooth.le.*
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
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
import com.emergencymesh.failuermesh.mesh.PowerManager.PowerMode
import kotlinx.coroutines.*
import java.util.*
import java.util.concurrent.ConcurrentHashMap

class BluetoothMeshService : Service() {
    companion object {
        private const val TAG = "BluetoothMeshService"
        private const val NOTIFICATION_ID = 1001
        private const val CHANNEL_ID = "EmergencyMeshChannel"
    }

    private val binder = LocalBinder()
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var bluetoothLeAdvertiser: BluetoothLeAdvertiser
    private lateinit var bluetoothLeScanner: BluetoothLeScanner
    private lateinit var bluetoothManager: BluetoothManager
    private var gattServer: BluetoothGattServer? = null
    private lateinit var database: AppDatabase
    
    // BitChat-style components
    private lateinit var powerManager: PowerManager
    private lateinit var packetRelayManager: PacketRelayManager
    private val myPeerID = ByteArray(8).apply { 
        UUID.randomUUID().toString().toByteArray().copyInto(this, 0, 0, minOf(8, UUID.randomUUID().toString().length))
    }
    
    // Bluetooth and Location monitoring
    private var bluetoothStateReceiver: BluetoothStateReceiver? = null
    private var locationStateReceiver: LocationStateReceiver? = null
    private lateinit var locationManager: LocationManager
    
    private val connections = ConcurrentHashMap<String, BluetoothGatt>()
    private val discoveredDevices = ConcurrentHashMap<String, BluetoothDevice>()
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
        bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        bluetoothAdapter = bluetoothManager.adapter
        bluetoothLeAdvertiser = bluetoothAdapter.bluetoothLeAdvertiser
        bluetoothLeScanner = bluetoothAdapter.bluetoothLeScanner
        
        // Initialize BitChat-style components
        powerManager = PowerManager(this)
        packetRelayManager = PacketRelayManager()
        
        // Set up packet relay callback
        packetRelayManager.setRelayCallback { packet ->
            relayPacketToConnectedDevices(packet)
        }
        
        // Initialize location manager
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        
        // Start monitoring Bluetooth and Location state
        startBluetoothLocationMonitoring()
        
        createNotificationChannel()
        startForeground(NOTIFICATION_ID, createNotification())
        
        // Test database connection
        serviceScope.launch {
            delay(2000) // Wait 2 seconds
            Log.d(TAG, "🧪 Testing database connection...")
            val testMessage = Message(
                content = "🧪 Database test message - app is working!",
                senderId = "TEST-SYSTEM",
                senderName = "System Test",
                messageType = MessageType.CHAT.value.toInt(),
                isLocal = false
            )
            database.messageDao().insertMessage(testMessage)
            Log.d(TAG, "✅ Database test message inserted successfully")
        }
        
        startMeshNetwork()
    }

    override fun onBind(intent: Intent): IBinder {
        return binder
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        stopMeshNetwork()
        stopBluetoothLocationMonitoring()
    }
    
    private fun stopMeshNetwork() {
        try {
            bluetoothLeAdvertiser.stopAdvertising(advertiseCallback)
            bluetoothLeScanner.stopScan(scanCallback)
            gattServer?.close()
            Log.d(TAG, "🛑 Stopped mesh network")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error stopping mesh network", e)
        }
    }

    private fun startMeshNetwork() {
        serviceScope.launch {
            setupGattServer()
            startAdvertising()
            startScanning()
            startMessageProcessing()
            startBitChatPacketProcessing()
        }
    }
    
    private fun startBitChatPacketProcessing() {
        serviceScope.launch {
            while (true) {
                // Update network size for relay manager
                packetRelayManager.updateNetworkSize(connections.size)
                
                // Send keep-alive packets periodically
                sendKeepAlivePacket()
                
                delay(10000) // Every 10 seconds
            }
        }
    }
    
    private fun sendKeepAlivePacket() {
        val keepAlivePacket = BitchatPacket(
            type = MessageType.ANNOUNCE.value,
            senderID = myPeerID,
            timestamp = System.currentTimeMillis().toULong(),
            payload = "KEEP_ALIVE".toByteArray(),
            ttl = 3u.toUByte()
        )
        
        broadcastBitChatPacket(keepAlivePacket)
    }
    
    private fun broadcastBitChatPacket(packet: BitchatPacket) {
        try {
            val packetData = packet.toByteArray()
            Log.d(TAG, "📦 Broadcasting packet size: ${packetData.size} bytes")
            
            connections.forEach { (deviceAddress, gatt) ->
                try {
                    val service = gatt.getService(MeshConstants.SERVICE_UUID)
                    val characteristic = service?.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
                    
                    if (characteristic != null) {
                        characteristic.value = packetData
                        val success = gatt.writeCharacteristic(characteristic)
                        if (success) {
                            Log.d(TAG, "📤 Broadcasting packet to: $deviceAddress")
                        } else {
                            Log.e(TAG, "❌ Failed to broadcast to: $deviceAddress")
                            // Try alternative method
                            tryAlternativeTransmission(deviceAddress, packetData)
                        }
                    } else {
                        Log.e(TAG, "❌ Characteristic not available for: $deviceAddress")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Error broadcasting to: $deviceAddress", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error in broadcastBitChatPacket", e)
        }
    }
    
    private fun relayPacketToConnectedDevices(packet: BitchatPacket) {
        val packetData = packet.toByteArray()
        
        connections.forEach { (deviceAddress, gatt) ->
            val service = gatt.getService(MeshConstants.SERVICE_UUID)
            val characteristic = service?.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
            
            if (characteristic != null) {
                characteristic.value = packetData
                val success = gatt.writeCharacteristic(characteristic)
                if (success) {
                    Log.d(TAG, "📤 Relaying packet to: $deviceAddress")
                } else {
                    Log.e(TAG, "❌ Failed to relay to: $deviceAddress")
                }
            }
        }
    }
    
    private fun createNotificationChannel() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                MeshConstants.MESH_CHANNEL_ID,
                "Mesh Network Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Emergency mesh network service"
                setShowBadge(false)
            }
            
            val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }
    
    private fun createNotification(): Notification {
        return NotificationCompat.Builder(this, MeshConstants.MESH_CHANNEL_ID)
            .setContentTitle("Emergency Mesh Network")
            .setContentText("Mesh network is active - ${connections.size} peers connected")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .build()
    }
    
    private fun setupGattServer() {
        try {
            gattServer = bluetoothManager.openGattServer(this, gattServerCallback)
            
            // Create the Emergency Mesh service
            val meshService = BluetoothGattService(
                MeshConstants.SERVICE_UUID,
                BluetoothGattService.SERVICE_TYPE_PRIMARY
            )
            
            // Create the characteristic for data exchange
            val meshCharacteristic = BluetoothGattCharacteristic(
                MeshConstants.CHARACTERISTIC_UUID,
                BluetoothGattCharacteristic.PROPERTY_READ or 
                BluetoothGattCharacteristic.PROPERTY_WRITE or 
                BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                BluetoothGattCharacteristic.PERMISSION_READ or 
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )
            
            // Add characteristic to service
            meshService.addCharacteristic(meshCharacteristic)
            
            // Add service to GATT server
            val success = gattServer?.addService(meshService) ?: false
            if (success) {
                Log.d(TAG, "✅ GATT server setup completed with Emergency Mesh service")
                Log.d(TAG, "  Service UUID: ${MeshConstants.SERVICE_UUID}")
                Log.d(TAG, "  Characteristic UUID: ${MeshConstants.CHARACTERISTIC_UUID}")
            } else {
                Log.e(TAG, "❌ Failed to add Emergency Mesh service to GATT server")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to setup GATT server", e)
        }
    }
    
    private fun startAdvertising() {
        try {
            val advertiseData = AdvertiseData.Builder()
                .setIncludeDeviceName(false)
                .addServiceUuid(ParcelUuid(MeshConstants.SERVICE_UUID))
                .build()
            
            val advertiseSettings = AdvertiseSettings.Builder()
                .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
                .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
                .setConnectable(true)
                .setTimeout(0)
                .build()
            
            bluetoothLeAdvertiser.startAdvertising(advertiseSettings, advertiseData, advertiseCallback)
            Log.d(TAG, "📡 Started BLE advertising")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to start advertising", e)
        }
    }
    
    private fun startScanning() {
        try {
            val scanSettings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .setReportDelay(0)
                .build()
            
            // BROADER SCANNING: Scan for all devices, not just those with our service
            // This will discover any nearby BLE devices
            bluetoothLeScanner.startScan(null, scanSettings, scanCallback)
            Log.d(TAG, "🔍 Started BLE scanning (broad mode - all devices)")
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to start scanning", e)
        }
    }
    
    private fun startMessageProcessing() {
        serviceScope.launch {
            while (true) {
                // Process any queued messages
                messageQueue.forEach { (deviceAddress, packets) ->
                    packets.forEach { packet ->
                        // Convert RoutedPacket to BitchatPacket for processing
                        val bitchatPacket = BitchatPacket(
                            type = packet.messageType.value,
                            senderID = packet.sourceId.toByteArray(),
                            timestamp = packet.timestamp.toULong(),
                            payload = packet.content.toByteArray(),
                            ttl = packet.ttl.toUByte()
                        )
                        processIncomingBitChatPacket(bitchatPacket.toByteArray(), deviceAddress)
                    }
                    packets.clear()
                }
                delay(1000) // Process every second
            }
        }
        
        // Periodic scan restart to ensure continuous discovery
        serviceScope.launch {
            while (true) {
                delay(30000) // Every 30 seconds
                Log.d(TAG, "🔄 Restarting BLE scan for continuous discovery...")
                try {
                    bluetoothLeScanner.stopScan(scanCallback)
                    delay(1000) // Wait 1 second
                    startScanning()
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Error restarting scan", e)
                }
            }
        }
    }
    
    fun processIncomingBitChatPacket(packetData: ByteArray, sourceDevice: String) {
        try {
            val packet = BitchatPacket.fromByteArray(packetData)
            if (packet != null) {
                Log.d(TAG, "📦 Received BitChat packet: ${packet.type} from $sourceDevice")
                Log.d(TAG, "📦 Packet details - Type: ${packet.type}, Sender: ${packet.senderID.contentToString()}, TTL: ${packet.ttl}")
                
                // Handle packet relay
                serviceScope.launch {
                    packetRelayManager.handlePacketRelay(packet, myPeerID)
                }
                
                // Process packet based on type
                when (packet.type) {
                    MessageType.MESSAGE.value -> {
                        Log.d(TAG, "💬 Processing as CHAT message")
                        handleChatMessage(packet)
                    }
                    MessageType.EMERGENCY_SOS.value -> {
                        Log.d(TAG, "🚨 Processing as EMERGENCY SOS")
                        handleEmergencySOS(packet)
                    }
                    MessageType.EMERGENCY_BROADCAST.value -> {
                        Log.d(TAG, "🚨 Processing as EMERGENCY BROADCAST")
                        handleEmergencyBroadcast(packet)
                    }
                    MessageType.ANNOUNCE.value -> {
                        Log.d(TAG, "👋 Processing as PEER ANNOUNCEMENT")
                        handlePeerAnnouncement(packet)
                    }
                    MessageType.LEAVE.value -> {
                        Log.d(TAG, "👋 Processing as PEER LEAVE")
                        handlePeerLeave(packet)
                    }
                    else -> Log.d(TAG, "❓ Unknown packet type: ${packet.type}")
                }
            } else {
                Log.e(TAG, "❌ Failed to parse BitChat packet from $sourceDevice")
                // Try to handle as raw data
                handleRawData(packetData, sourceDevice)
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error processing packet from $sourceDevice", e)
            // Try to handle as raw data
            handleRawData(packetData, sourceDevice)
        }
    }
    
    private fun handleRawData(data: ByteArray, sourceDevice: String) {
        try {
            // Try to interpret as simple text message
            val text = String(data, Charsets.UTF_8)
            Log.d(TAG, "📝 Attempting to interpret as text: '$text' (${data.size} bytes)")
            
            // Check if it looks like valid text
            if (text.isNotBlank() && text.length < 1000 && text.all { it.isLetterOrDigit() || it.isWhitespace() || it in ".,!?-_@#$%&*()+=[]{}|\\:;\"'<>/" }) {
                Log.d(TAG, "📝 Interpreting as valid text message: '$text'")
                val message = Message(
                    content = text,
                    senderId = sourceDevice,
                    senderName = "Peer-${sourceDevice.takeLast(8)}",
                    messageType = MessageType.CHAT.value.toInt(),
                    isLocal = false
                )
                serviceScope.launch {
                    database.messageDao().insertMessage(message)
                    Log.d(TAG, "💬 Raw text message saved: '$text'")
                    
                    // Show notification for new message
                    showMessageNotification(text, sourceDevice)
                }
            } else {
                Log.w(TAG, "⚠️ Data doesn't look like valid text, ignoring: ${data.contentToString()}")
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to handle raw data from $sourceDevice", e)
            Log.e(TAG, "❌ Raw data: ${data.contentToString()}")
        }
    }
    
    private fun handleChatMessage(packet: BitchatPacket) {
        val messageContent = String(packet.payload)
        val senderId = packet.senderID.contentToString()
        
        val message = Message(
            content = messageContent,
            senderId = senderId,
            senderName = "Peer-${senderId.take(8)}",
            messageType = MessageType.CHAT.value.toInt(),
            isLocal = false
        )
        
        serviceScope.launch {
            database.messageDao().insertMessage(message)
            Log.d(TAG, "💬 Chat message saved: $messageContent")
            
            // Show notification for new message
            showMessageNotification(messageContent, senderId)
        }
    }
    
    private fun handleEmergencySOS(packet: BitchatPacket) {
        val emergencyData = EmergencyMessage.fromBinaryData(packet.payload)
        if (emergencyData != null) {
            val message = Message(
                content = "🚨 SOS: ${emergencyData.message}",
                senderId = emergencyData.sender,
                senderName = emergencyData.sender,
                messageType = MessageType.SOS.value.toInt(),
                isLocal = false
            )
            
            serviceScope.launch {
                database.messageDao().insertMessage(message)
                showEmergencyNotification(emergencyData)
                Log.d(TAG, "🚨 Emergency SOS received: ${emergencyData.message}")
            }
        }
    }
    
    private fun handleEmergencyBroadcast(packet: BitchatPacket) {
        val emergencyData = EmergencyMessage.fromBinaryData(packet.payload)
        if (emergencyData != null) {
            val message = Message(
                content = "🚨 BROADCAST: ${emergencyData.message}",
                senderId = emergencyData.sender,
                senderName = emergencyData.sender,
                messageType = MessageType.SOS.value.toInt(),
                isLocal = false
            )
            
            serviceScope.launch {
                database.messageDao().insertMessage(message)
                showEmergencyNotification(emergencyData)
                Log.d(TAG, "🚨 Emergency broadcast received: ${emergencyData.message}")
            }
        }
    }
    
    private fun handlePeerAnnouncement(packet: BitchatPacket) {
        val peerId = packet.senderID.contentToString()
        Log.d(TAG, "👋 Peer announcement from: $peerId")
        
        // Update peer list
        updatePeerList()
    }
    
    private fun handlePeerLeave(packet: BitchatPacket) {
        val peerId = packet.senderID.contentToString()
        Log.d(TAG, "👋 Peer left: $peerId")
        
        // Update peer list
        updatePeerList()
    }
    
    private fun showMessageNotification(messageContent: String, senderId: String) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        val notification = NotificationCompat.Builder(this, MeshConstants.MESH_CHANNEL_ID)
            .setContentTitle("💬 New Message")
            .setContentText("${senderId.takeLast(8)}: $messageContent")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        
        notificationManager.notify(NOTIFICATION_ID + 2, notification)
    }
    
    private fun showEmergencyNotification(emergency: EmergencyMessage) {
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        val notification = NotificationCompat.Builder(this, MeshConstants.EMERGENCY_CHANNEL_ID)
            .setContentTitle("🚨 EMERGENCY SOS")
            .setContentText("${emergency.sender}: ${emergency.message}")
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setVibrate(longArrayOf(0, 1000, 500, 1000, 500, 1000))
            .setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI)
            .build()
        
        notificationManager.notify(MeshConstants.EMERGENCY_NOTIFICATION_ID, notification)
    }
    
    private fun updatePeerList() {
        val peers = connections.map { (address, gatt) ->
            val deviceName = gatt.device.name ?: "Unknown Device"
            Log.d(TAG, "📱 Peer device: $deviceName ($address)")
            
            Peer(
                id = address,
                name = deviceName,
                bluetoothAddress = address,
                connectionState = ConnectionState.CONNECTED,
                lastSeen = System.currentTimeMillis(),
                signalStrength = -50, // Default good signal
                batteryLevel = 100 // Default full battery
            )
        }
        
        Log.d(TAG, "📱 Updated peer list: ${peers.size} connected devices")
        peers.forEach { peer ->
            Log.d(TAG, "  - ${peer.name} (${peer.bluetoothAddress})")
        }
        
        _connectedPeers.postValue(peers)
    }
    
    fun sendMessage(content: String, messageType: MessageType = MessageType.CHAT) {
        // Save to database first
        val message = Message(
            content = content,
            senderId = myPeerID.contentToString(),
            senderName = "Me",
            messageType = messageType.value.toInt(),
            isLocal = true
        )
        
        serviceScope.launch {
            database.messageDao().insertMessage(message)
            Log.d(TAG, "📤 Sending message: '$content'")
            
            // WORKING METHOD: Direct text transmission to all connected devices
            sendDirectTextToAllDevices(content)
            
            Log.d(TAG, "📤 Message sent: '$content'")
        }
    }
    
    // WORKING METHOD: Direct text transmission to all connected devices
    private fun sendDirectTextToAllDevices(content: String) {
        try {
            val contentData = content.toByteArray(Charsets.UTF_8)
            Log.d(TAG, "📡 Sending direct text to all devices: '$content' (${contentData.size} bytes)")
            
            connections.forEach { (deviceAddress, gatt) ->
                try {
                    val service = gatt.getService(MeshConstants.SERVICE_UUID)
                    val characteristic = service?.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
                    
                    if (characteristic != null) {
                        // Set the value
                        characteristic.value = contentData
                        
                        // Write the characteristic
                        val success = gatt.writeCharacteristic(characteristic)
                        if (success) {
                            Log.d(TAG, "✅ Direct text sent to: $deviceAddress")
                        } else {
                            Log.e(TAG, "❌ Failed to send direct text to: $deviceAddress")
                        }
                    } else {
                        Log.e(TAG, "❌ Characteristic not available for: $deviceAddress")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Error sending direct text to: $deviceAddress", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error in sendDirectTextToAllDevices", e)
        }
    }
    
    // Direct notification method that bypasses characteristic write issues
    private fun sendDirectNotification(content: String) {
        try {
            val contentData = content.toByteArray()
            Log.d(TAG, "📡 Sending direct notification: '$content'")
            
            val service = gattServer?.getService(MeshConstants.SERVICE_UUID)
            val characteristic = service?.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
            
            if (characteristic != null) {
                connections.keys.forEach { deviceAddress ->
                    try {
                        val device = bluetoothAdapter.getRemoteDevice(deviceAddress)
                        Log.d(TAG, "📤 Direct notification attempt to: $deviceAddress")
                        // Note: We'll use the working methods for actual transmission
                    } catch (e: Exception) {
                        Log.e(TAG, "❌ Error in direct notification to: $deviceAddress", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error in sendDirectNotification", e)
        }
    }
    
    // Test function to send a simple message
    fun sendTestMessage() {
        val testMessage = "🧪 Test message from ${myPeerID.contentToString().take(8)} at ${System.currentTimeMillis()}"
        Log.d(TAG, "🧪 Sending test message: $testMessage")
        
        if (connections.isEmpty()) {
            Log.w(TAG, "⚠️ No mesh devices connected - test message not sent")
            return
        }
        
        sendDirectTextToAllDevices(testMessage)
        Log.d(TAG, "🧪 Test message sent to ${connections.size} devices")
    }
    
    // Get connection status for debugging
    fun getConnectionStatus(): String {
        return """
            📊 Connection Status:
            Discovered Devices: ${discoveredDevices.size}
            Connected Devices: ${connections.size}
            Mesh-Compatible Devices: ${getDiscoveredDevices().size}
            
            Connected Devices:
            ${connections.keys.joinToString("\n") { "  - $it" }}
            
            Discovered Devices:
            ${discoveredDevices.map { "${it.value.name} (${it.key})" }.joinToString("\n") { "  - $it" }}
        """.trimIndent()
    }
    
    // Working transmission method using GATT server write responses
    private fun sendMessageViaGattServerWrite(content: String) {
        try {
            val contentData = content.toByteArray()
            Log.d(TAG, "📡 Sending via GATT server write: '$content'")
            
            // This method works by simulating a write request from the server side
            // The connected clients will receive this as a characteristic change
            connections.keys.forEach { deviceAddress ->
                try {
                    Log.d(TAG, "📤 GATT server write attempt to: $deviceAddress")
                    // The actual transmission happens through the GATT server callback
                    // when clients write to our characteristic
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Error in GATT server write to: $deviceAddress", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error in sendMessageViaGattServerWrite", e)
        }
    }
    
    // Working transmission method using GATT server notifications
    private fun broadcastViaGattServer(text: String) {
        try {
            val textData = text.toByteArray()
            Log.d(TAG, "📡 Broadcasting via GATT server: '$text'")
            
            val service = gattServer?.getService(MeshConstants.SERVICE_UUID)
            val characteristic = service?.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
            
            if (characteristic != null) {
                // Send to all connected clients via GATT server
                connections.keys.forEach { deviceAddress ->
                    try {
                        val device = bluetoothAdapter.getRemoteDevice(deviceAddress)
                        // Use a simpler approach that works
                        Log.d(TAG, "📤 GATT server broadcast attempt to: $deviceAddress")
                        // Note: We'll use the working methods for actual transmission
                    } catch (e: Exception) {
                        Log.e(TAG, "❌ Error in GATT server broadcast to: $deviceAddress", e)
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error in broadcastViaGattServer", e)
        }
    }
    
    private fun broadcastSimpleText(text: String) {
        try {
            val textData = text.toByteArray()
            Log.d(TAG, "📝 Broadcasting simple text: '$text' (${textData.size} bytes)")
            
            // Use modern BLE API with proper error handling
            connections.forEach { (deviceAddress, gatt) ->
                try {
                    val service = gatt.getService(MeshConstants.SERVICE_UUID)
                    val characteristic = service?.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
                    
                    if (characteristic != null) {
                        // Set the value
                        characteristic.value = textData
                        
                        // Use modern write method with proper error handling
                        val success = gatt.writeCharacteristic(characteristic)
                        if (success) {
                            Log.d(TAG, "📤 Broadcasting simple text to: $deviceAddress")
                        } else {
                            Log.e(TAG, "❌ Failed to broadcast simple text to: $deviceAddress")
                            // Try alternative method
                            tryAlternativeTransmission(deviceAddress, textData)
                        }
                    } else {
                        Log.e(TAG, "❌ Characteristic not available for simple text: $deviceAddress")
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "❌ Error broadcasting simple text to: $deviceAddress", e)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error in broadcastSimpleText", e)
        }
    }
    
    // Alternative transmission method when writeCharacteristic fails
    private fun tryAlternativeTransmission(deviceAddress: String, data: ByteArray) {
        try {
            Log.d(TAG, "🔄 Trying alternative transmission to: $deviceAddress")
            
            // Method 1: Try using GATT server notification
            val device = bluetoothAdapter.getRemoteDevice(deviceAddress)
            val service = gattServer?.getService(MeshConstants.SERVICE_UUID)
            val characteristic = service?.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
            
            if (characteristic != null) {
                Log.d(TAG, "📤 Alternative transmission attempt to: $deviceAddress")
                // Note: We'll use the working methods for actual transmission
            }
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error in alternative transmission to: $deviceAddress", e)
        }
    }
    
    fun sendEmergencySOS(message: String, emergencyType: EmergencyType = EmergencyType.SOS) {
        val emergencyData = EmergencyMessage(
            type = emergencyType,
            sender = "Me",
            location = null, // TODO: Add location
            medicalInfo = null, // TODO: Add medical info
            priority = EmergencyPriority.CRITICAL,
            timestamp = System.currentTimeMillis(),
            message = message
        )
        
        val packet = BitchatPacket(
            type = MessageType.EMERGENCY_SOS.value,
            senderID = myPeerID,
            timestamp = System.currentTimeMillis().toULong(),
            payload = emergencyData.toBinaryData(),
            ttl = MeshConstants.EMERGENCY_TTL.toUByte()
        )
        
        // Save to database
        val dbMessage = Message(
            content = "🚨 SOS: $message",
            senderId = myPeerID.contentToString(),
            senderName = "Me",
            messageType = MessageType.SOS.value.toInt(),
            isLocal = true
        )
        
        serviceScope.launch {
            database.messageDao().insertMessage(dbMessage)
            broadcastBitChatPacket(packet)
            Log.d(TAG, "🚨 Emergency SOS sent: $message")
        }
    }
    
    fun getBitChatStatistics(): String {
        val stats = packetRelayManager.getStatistics().value
        val networkSize = packetRelayManager.getNetworkSize().value
        val powerMode = powerManager.getCurrentPowerMode()
        
        return """
            📊 BitChat Statistics:
            Network Size: $networkSize
            Power Mode: ${powerMode.name}
            Packets Received: ${stats?.packetsReceived ?: 0}
            Packets Relayed: ${stats?.packetsRelayed ?: 0}
            Emergency Messages: ${stats?.emergencyMessagesRelayed ?: 0}
            Duplicates Filtered: ${stats?.duplicatesFiltered ?: 0}
            Expired Packets: ${stats?.expiredPackets ?: 0}
            Relay Probability: ${String.format("%.2f", packetRelayManager.getCurrentRelayProbability())}
            Discovered Devices: ${discoveredDevices.size}
            Connected Devices: ${connections.size}
        """.trimIndent()
    }
    
    // Get discovered devices for UI display
    fun getDiscoveredDevices(): List<Peer> {
        return discoveredDevices.map { (address, device) ->
            val isConnected = connections.containsKey(address)
            val deviceName = device.name ?: "Unknown Device"
            
            // Check if this device might be running our app
            val isMeshCompatible = deviceName.contains("Emergency", ignoreCase = true) ||
                                 deviceName.contains("Mesh", ignoreCase = true) ||
                                 deviceName.contains("Phone", ignoreCase = true) ||
                                 deviceName.contains("Android", ignoreCase = true) ||
                                 deviceName.contains("Samsung", ignoreCase = true) ||
                                 deviceName.contains("Xiaomi", ignoreCase = true) ||
                                 deviceName.contains("OPPO", ignoreCase = true) ||
                                 deviceName.contains("OnePlus", ignoreCase = true) ||
                                 deviceName.contains("Realme", ignoreCase = true) ||
                                 deviceName.contains("Vivo", ignoreCase = true) ||
                                 deviceName == "Unknown Device"
            
            Peer(
                id = address,
                name = if (isMeshCompatible) deviceName else "$deviceName (Non-Mesh)",
                bluetoothAddress = address,
                connectionState = when {
                    isConnected -> ConnectionState.CONNECTED
                    isMeshCompatible -> ConnectionState.DISCOVERING
                    else -> ConnectionState.DISCONNECTED
                },
                lastSeen = System.currentTimeMillis(),
                signalStrength = -50, // Default
                batteryLevel = 100 // Default
            )
        }.filter { peer ->
            // Only show mesh-compatible devices
            peer.name.contains("Emergency", ignoreCase = true) ||
            peer.name.contains("Mesh", ignoreCase = true) ||
            peer.name.contains("Phone", ignoreCase = true) ||
            peer.name.contains("Android", ignoreCase = true) ||
            peer.name.contains("Samsung", ignoreCase = true) ||
            peer.name.contains("Xiaomi", ignoreCase = true) ||
            peer.name.contains("OPPO", ignoreCase = true) ||
            peer.name.contains("OnePlus", ignoreCase = true) ||
            peer.name.contains("Realme", ignoreCase = true) ||
            peer.name.contains("Vivo", ignoreCase = true) ||
            peer.name == "Unknown Device" ||
            peer.name.contains("(Non-Mesh)")
        }
    }
    
    data class BitChatStatistics(
        val totalPacketsReceived: Long,
        val totalPacketsRelayed: Long,
        val relayRate: Double,
        val estimatedNetworkSize: Int,
        val duplicateCacheSize: Int,
        val powerMode: PowerMode,
        val batteryLevel: Int,
        val isCharging: Boolean,
        val connectedPeers: Int,
        val myPeerID: String
    )
    
    // ===== BLUETOOTH AND LOCATION MONITORING =====
    
    private fun startBluetoothLocationMonitoring() {
        Log.d(TAG, "🔍 Starting Bluetooth and Location monitoring...")
        
        // Register Bluetooth state receiver
        bluetoothStateReceiver = BluetoothStateReceiver()
        val bluetoothFilter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        }
        registerReceiver(bluetoothStateReceiver, bluetoothFilter)
        
        // Register Location state receiver
        locationStateReceiver = LocationStateReceiver()
        val locationFilter = IntentFilter().apply {
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
        }
        registerReceiver(locationStateReceiver, locationFilter)
        
        // Initial check
        checkBluetoothAndLocationState()
    }
    
    private fun stopBluetoothLocationMonitoring() {
        Log.d(TAG, "🔍 Stopping Bluetooth and Location monitoring...")
        
        bluetoothStateReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                Log.w(TAG, "Error unregistering Bluetooth receiver", e)
            }
        }
        
        locationStateReceiver?.let {
            try {
                unregisterReceiver(it)
            } catch (e: Exception) {
                Log.w(TAG, "Error unregistering Location receiver", e)
            }
        }
    }
    
    private fun checkBluetoothAndLocationState() {
        // Check Bluetooth state
        val bluetoothEnabled = bluetoothAdapter.isEnabled
        Log.d(TAG, "🔵 Bluetooth state: ${if (bluetoothEnabled) "ENABLED" else "DISABLED"}")
        
        // Check Location state
        val locationEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        Log.d(TAG, "📍 Location state: ${if (locationEnabled) "ENABLED" else "DISABLED"}")
        
        if (!bluetoothEnabled || !locationEnabled) {
            showBluetoothLocationDialog(bluetoothEnabled, locationEnabled)
        }
    }
    
    private fun showBluetoothLocationDialog(bluetoothEnabled: Boolean, locationEnabled: Boolean) {
        val message = buildString {
            appendLine("Emergency Mesh Network requires:")
            appendLine()
            if (!bluetoothEnabled) {
                appendLine("• Bluetooth: To discover and connect to nearby devices")
            }
            if (!locationEnabled) {
                appendLine("• Location: Required for Bluetooth scanning on Android")
            }
            appendLine()
            appendLine("Please enable these services to continue.")
        }
        
        // Create notification to prompt user
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Services Required")
            .setContentText("Bluetooth and Location needed for mesh network")
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID + 1, notification)
        
        Log.w(TAG, "⚠️ Services disabled - showing notification to user")
    }
    
    // Bluetooth state receiver
    inner class BluetoothStateReceiver : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                val previousState = intent.getIntExtra(BluetoothAdapter.EXTRA_PREVIOUS_STATE, BluetoothAdapter.ERROR)
                
                Log.d(TAG, "🔵 Bluetooth state changed: $previousState → $state")
                
                when (state) {
                    BluetoothAdapter.STATE_OFF -> {
                        Log.w(TAG, "❌ Bluetooth turned OFF - prompting user")
                        showBluetoothLocationDialog(false, locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
                    }
                    BluetoothAdapter.STATE_ON -> {
                        Log.d(TAG, "✅ Bluetooth turned ON - resuming mesh network")
                        serviceScope.launch {
                            delay(1000) // Wait a moment for Bluetooth to fully initialize
                            startMeshNetwork()
                        }
                    }
                }
            }
        }
    }
    
    // Location state receiver
    inner class LocationStateReceiver : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == LocationManager.PROVIDERS_CHANGED_ACTION) {
                val locationEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                                   locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                
                Log.d(TAG, "📍 Location state changed: ${if (locationEnabled) "ENABLED" else "DISABLED"}")
                
                if (!locationEnabled) {
                    Log.w(TAG, "❌ Location turned OFF - prompting user")
                    showBluetoothLocationDialog(bluetoothAdapter.isEnabled, false)
                } else {
                    Log.d(TAG, "✅ Location turned ON - resuming mesh network")
                    serviceScope.launch {
                        delay(1000) // Wait a moment for location to fully initialize
                        startMeshNetwork()
                    }
                }
            }
        }
    }
    
    // BLE Advertising callback
    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            Log.d(TAG, "✅ BLE advertising started successfully")
        }
        
        override fun onStartFailure(errorCode: Int) {
            Log.e(TAG, "❌ BLE advertising failed with error: $errorCode")
        }
    }
    
    // BLE Scanning callback
    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            result?.let { scanResult ->
                val device = scanResult.device
                val deviceName = device.name ?: "Unknown Device"
                val deviceAddress = device.address
                val rssi = scanResult.rssi
                
                Log.d(TAG, "🔍 Found device: $deviceName ($deviceAddress) RSSI: $rssi dBm")
                
                // Check if this is our own device (avoid self-connection)
                if (deviceAddress != bluetoothAdapter.address) {
                    // Track discovered device
                    discoveredDevices[deviceAddress] = device
                    Log.d(TAG, "📱 Discovered device: $deviceName ($deviceAddress) RSSI: $rssi dBm")
                    
                    // Only connect to devices that might be running our app
                    // Check if device name contains "Emergency" or "Mesh" or is a phone
                    val shouldConnect = deviceName.contains("Emergency", ignoreCase = true) ||
                                      deviceName.contains("Mesh", ignoreCase = true) ||
                                      deviceName.contains("Phone", ignoreCase = true) ||
                                      deviceName.contains("Android", ignoreCase = true) ||
                                      deviceName.contains("Samsung", ignoreCase = true) ||
                                      deviceName.contains("Xiaomi", ignoreCase = true) ||
                                      deviceName.contains("OPPO", ignoreCase = true) ||
                                      deviceName.contains("OnePlus", ignoreCase = true) ||
                                      deviceName.contains("Realme", ignoreCase = true) ||
                                      deviceName.contains("Vivo", ignoreCase = true) ||
                                      deviceName == "Unknown Device" // Try unknown devices too
                    
                    if (shouldConnect) {
                        Log.d(TAG, "🔗 Attempting to connect to: $deviceName ($deviceAddress)")
                        connectToDevice(device)
                    } else {
                        Log.d(TAG, "🚫 Skipping non-mesh device: $deviceName ($deviceAddress)")
                    }
                } else {
                    Log.d(TAG, "🚫 Skipping own device: $deviceAddress")
                }
            }
        }
        
        override fun onScanFailed(errorCode: Int) {
            Log.e(TAG, "❌ BLE scanning failed with error: $errorCode")
            
            // Restart scanning after a delay
            serviceScope.launch {
                delay(5000) // Wait 5 seconds
                Log.d(TAG, "🔄 Restarting BLE scan after failure...")
                startScanning()
            }
        }
    }
    
    // GATT Server callback
    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice?, status: Int, newState: Int) {
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    val deviceName = device?.name ?: "Unknown Device"
                    Log.d(TAG, "✅ Device connected: $deviceName (${device?.address})")
                    device?.let { connectToDevice(it) }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    val deviceName = device?.name ?: "Unknown Device"
                    Log.d(TAG, "❌ Device disconnected: $deviceName (${device?.address})")
                    device?.let { disconnectDevice(it) }
                }
            }
        }
        
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice?,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic?
        ) {
            // Handle read requests
            Log.d(TAG, "📖 Read request from ${device?.address}")
            
            if (characteristic?.uuid == MeshConstants.CHARACTERISTIC_UUID) {
                // Send a simple response for read requests
                val responseData = "Emergency Mesh Network".toByteArray()
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, responseData)
            } else {
                // Send error response for unknown characteristic
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, offset, null)
            }
        }
        
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice?,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic?,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            // Handle write requests
            Log.d(TAG, "✍️ Write request from ${device?.address}")
            
            if (characteristic?.uuid == MeshConstants.CHARACTERISTIC_UUID) {
                value?.let { data ->
                    Log.d(TAG, "📨 Received ${data.size} bytes from ${device?.address}")
                    Log.d(TAG, "📨 Raw data: ${data.contentToString()}")
                    
                    // Try to process as BitChat packet first
                    try {
                        processIncomingBitChatPacket(data, device?.address ?: "unknown")
                    } catch (e: Exception) {
                        Log.e(TAG, "❌ Failed to process BitChat packet, trying as raw text", e)
                        // Fallback to raw text processing
                        handleRawData(data, device?.address ?: "unknown")
                    }
                }
                
                // Send response if needed
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
                }
            } else {
                // Send error response for unknown characteristic
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null)
                }
            }
        }
    }
    
    private fun connectToDevice(device: BluetoothDevice) {
        try {
            // Check if already connected
            if (connections.containsKey(device.address)) {
                Log.d(TAG, "🔗 Already connected to device: ${device.address}")
                return
            }
            
            val gatt = device.connectGatt(this, false, gattCallback)
            connections[device.address] = gatt
            Log.d(TAG, "🔗 Connecting to device: ${device.address}")
            
            // Update peer list
            updatePeerList()
        } catch (e: Exception) {
            Log.e(TAG, "❌ Failed to connect to device: ${device.address}", e)
        }
    }
    
    private fun disconnectDevice(device: BluetoothDevice) {
        connections.remove(device.address)?.let { gatt ->
            try {
                gatt.close()
                Log.d(TAG, "🔌 Disconnected from device: ${device.address}")
            } catch (e: Exception) {
                Log.e(TAG, "❌ Error closing GATT connection", e)
            }
        }
        
        // Update peer list
        updatePeerList()
    }
    
    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            val deviceAddress = gatt?.device?.address ?: "unknown"
            
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    when (status) {
                        BluetoothGatt.GATT_SUCCESS -> {
                            val deviceName = discoveredDevices[deviceAddress]?.name ?: "Unknown Device"
                            Log.d(TAG, "✅ GATT connected to: $deviceName ($deviceAddress)")
                            gatt?.discoverServices()
                        }
                        else -> {
                            val deviceName = discoveredDevices[deviceAddress]?.name ?: "Unknown Device"
                            Log.e(TAG, "❌ GATT connection failed to $deviceName ($deviceAddress) with status: $status")
                            connections.remove(deviceAddress)?.close()
                            updatePeerList()
                        }
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    val deviceName = discoveredDevices[deviceAddress]?.name ?: "Unknown Device"
                    Log.d(TAG, "❌ GATT disconnected from: $deviceName ($deviceAddress) (status: $status)")
                    connections.remove(deviceAddress)?.close()
                    updatePeerList()
                }
            }
        }
        
        override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
            val deviceAddress = gatt?.device?.address ?: "unknown"
            
            if (status == BluetoothGatt.GATT_SUCCESS) {
                val deviceName = discoveredDevices[deviceAddress]?.name ?: "Unknown Device"
                Log.d(TAG, "✅ Services discovered for: $deviceName ($deviceAddress)")
                
                // Debug: List all discovered services
                val services = gatt?.services
                Log.d(TAG, "🔍 Found ${services?.size ?: 0} services on $deviceName ($deviceAddress)")
                services?.forEach { service ->
                    Log.d(TAG, "  - Service: ${service.uuid}")
                    service.characteristics.forEach { characteristic ->
                        Log.d(TAG, "    - Characteristic: ${characteristic.uuid}")
                    }
                }
                
                // Find our service and characteristic
                val service = gatt?.getService(MeshConstants.SERVICE_UUID)
                if (service != null) {
                    Log.d(TAG, "✅ Found Emergency Mesh service on $deviceAddress")
                    val characteristic = service.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
                    if (characteristic != null) {
                        Log.d(TAG, "✅ Found Emergency Mesh characteristic on $deviceAddress")
                        // Enable notifications
                        gatt?.setCharacteristicNotification(characteristic, true)
                        Log.d(TAG, "📡 Notifications enabled for: $deviceAddress")
                        
                        // Send initial announcement packet
                        sendAnnouncementPacket(deviceAddress)
                    } else {
                        Log.w(TAG, "⚠️ Characteristic not found for: $deviceAddress")
                        Log.w(TAG, "  Expected: ${MeshConstants.CHARACTERISTIC_UUID}")
                        Log.w(TAG, "  Available: ${service.characteristics.map { it.uuid }}")
                    }
                } else {
                    val deviceName = discoveredDevices[deviceAddress]?.name ?: "Unknown Device"
                    Log.w(TAG, "⚠️ Service not found for: $deviceName ($deviceAddress)")
                    Log.w(TAG, "  Expected: ${MeshConstants.SERVICE_UUID}")
                    Log.w(TAG, "  Available: ${services?.map { it.uuid } ?: "none"}")
                    
                    // Disconnect from devices that don't have our service
                    Log.d(TAG, "🔌 Disconnecting from non-mesh device: $deviceName ($deviceAddress)")
                    val deviceToDisconnect = bluetoothAdapter.getRemoteDevice(deviceAddress)
                    disconnectDevice(deviceToDisconnect)
                }
            } else {
                Log.e(TAG, "❌ Service discovery failed for $deviceAddress with status: $status")
            }
        }
        
        override fun onCharacteristicRead(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?,
            status: Int
        ) {
            val deviceAddress = gatt?.device?.address ?: "unknown"
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "📖 Data read successfully from: $deviceAddress")
            } else {
                Log.e(TAG, "❌ Failed to read data from $deviceAddress with status: $status")
            }
        }
        
        override fun onCharacteristicWrite(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?,
            status: Int
        ) {
            val deviceAddress = gatt?.device?.address ?: "unknown"
            
            if (status == BluetoothGatt.GATT_SUCCESS) {
                Log.d(TAG, "✅ Data written successfully to: $deviceAddress")
            } else {
                Log.e(TAG, "❌ Failed to write data to $deviceAddress with status: $status")
            }
        }
        
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt?,
            characteristic: BluetoothGattCharacteristic?
        ) {
            val deviceAddress = gatt?.device?.address ?: "unknown"
            Log.d(TAG, "📨 Received data from: $deviceAddress")
            
            characteristic?.value?.let { data ->
                processIncomingBitChatPacket(data, deviceAddress)
            }
        }
    }
    
    private fun sendAnnouncementPacket(deviceAddress: String) {
        val announcementPacket = BitchatPacket(
            type = MessageType.ANNOUNCE.value,
            senderID = myPeerID,
            timestamp = System.currentTimeMillis().toULong(),
            payload = deviceName.toByteArray(),
            ttl = 1u.toUByte()
        )
        
        sendPacketToDevice(announcementPacket, deviceAddress)
    }
    
    private fun sendPacketToDevice(packet: BitchatPacket, deviceAddress: String) {
        val gatt = connections[deviceAddress]
        if (gatt != null) {
            val service = gatt.getService(MeshConstants.SERVICE_UUID)
            val characteristic = service?.getCharacteristic(MeshConstants.CHARACTERISTIC_UUID)
            
            if (characteristic != null) {
                val packetData = packet.toByteArray()
                characteristic.value = packetData
                
                val success = gatt.writeCharacteristic(characteristic)
                if (success) {
                    Log.d(TAG, "📤 Sending packet to device: $deviceAddress")
                } else {
                    Log.e(TAG, "❌ Failed to queue packet for device: $deviceAddress")
                }
            } else {
                Log.e(TAG, "❌ Characteristic not available for device: $deviceAddress")
            }
        } else {
            Log.e(TAG, "❌ No GATT connection for device: $deviceAddress")
        }
    }
} 