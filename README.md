# Emergency Mesh Networking Application

A decentralized, off-grid communication system that enables emergency messaging when traditional networks (cellular, WiFi) are unavailable. The application creates a Bluetooth Low Energy (BLE) mesh network where devices can relay messages to extend communication range across multiple hops.

## 🚨 Key Features

### Core Functionality
- **Decentralized P2P Network**: No central server required
- **Multi-hop Communication**: Messages relay through intermediate devices
- **Dynamic Routing**: Automatic path discovery and message forwarding
- **Self-healing**: Network automatically reconfigures when nodes join/leave
- **Emergency SOS**: One-tap emergency alert broadcasting
- **Off-grid Operation**: Works without internet or cellular connectivity

### Security & Privacy
- **End-to-End Encryption**: Noise Protocol Framework implementation
- **Perfect Forward Secrecy**: New keys for each session
- **Zero-knowledge Authentication**: No personal data required
- **Message Compression**: LZ4 compression for efficient transmission

### User Experience
- **Three-Tab Interface**: Messages, Network, and Settings
- **Real-time Status**: Network health and peer information
- **Emergency Features**: SOS button with location sharing
- **Battery Optimization**: Efficient power management

## 🏗️ Architecture

### Technical Stack
```
Frontend: Android Native (Kotlin)
Backend: Local SQLite Database
Networking: Bluetooth Low Energy (BLE)
Encryption: Noise Protocol Framework
Compression: LZ4
UI Framework: Android Views + RecyclerView
Architecture: MVVM with Repository Pattern
```

### Core Components

#### 1. Bluetooth Mesh Service
- **Device Discovery**: Scan for nearby mesh devices
- **Connection Management**: Establish/maintain BLE connections
- **Message Routing**: Forward messages to appropriate destinations
- **Network Topology**: Track connected peers and their capabilities

#### 2. Noise Protocol Encryption
- **Handshake**: Establish encrypted channel using Noise XX pattern
- **Key Exchange**: Generate shared secret using Curve25519
- **Message Encryption**: Encrypt messages with ChaCha20-Poly1305
- **Perfect Forward Secrecy**: New keys for each session

#### 3. Message Processing Pipeline
```
User Input → Message Creation → Encryption → Compression → Packet Formation → BLE Transmission
                                                                                    ↓
Message Display ← Decryption ← Decompression ← Packet Reception ← BLE Reception ← Network
```

## 📱 User Interface

### Main Tabs

#### 1. Messages Tab
- Chat interface with message history
- Real-time message updates
- SOS emergency button
- Message input with send functionality

#### 2. Network Tab
- Connected peers list
- Network status indicators
- Signal strength and battery levels
- Connection state monitoring

#### 3. Settings Tab
- Network configuration options
- Privacy and security settings
- Data management tools
- App information and about

## 🔧 Installation & Setup

### Prerequisites
- Android device with Bluetooth Low Energy support
- Android 8.0 (API 26) or higher
- Location permissions (required for BLE scanning)

### Build Instructions

1. **Clone the repository**
   ```bash
   git clone https://github.com/yourusername/emergency-mesh.git
   cd emergency-mesh
   ```

2. **Open in Android Studio**
   - Open the project in Android Studio
   - Sync Gradle files
   - Install required dependencies

3. **Build and Run**
   - Connect an Android device or start an emulator
   - Click "Run" in Android Studio
   - Grant necessary permissions when prompted

### Permissions Required
- **Bluetooth**: Scan, connect, and advertise
- **Location**: Required for BLE scanning
- **Background Activity**: For continuous mesh operation

## 🚀 Usage Guide

### First Launch
1. **Permission Setup**: Grant Bluetooth and location permissions
2. **Bluetooth Enable**: Enable Bluetooth if not already enabled
3. **Network Discovery**: App automatically scans for nearby mesh devices
4. **Ready to Use**: Start sending messages when peers are connected

### Sending Messages
1. **Regular Messages**: Type in the input field and tap "Send"
2. **Emergency SOS**: Tap the red "SOS EMERGENCY" button
3. **Message Routing**: Messages automatically relay through the mesh network

### Network Monitoring
- **Status Indicator**: Check network health in the Network tab
- **Peer Information**: View connected devices and their status
- **Signal Strength**: Monitor connection quality
- **Battery Levels**: Track peer device battery status

## 🔒 Security Features

### Encryption Implementation
- **Noise Protocol**: Industry-standard cryptographic protocol
- **Key Management**: Secure storage in Android Keystore
- **Session Keys**: Unique encryption keys per connection
- **Message Integrity**: Tamper detection and prevention

### Privacy Protection
- **No Personal Data**: No phone numbers, emails, or personal info required
- **Local Storage**: All data stored locally on device
- **Anonymous Operation**: No account creation or registration needed
- **Minimal Permissions**: Only essential permissions requested

## 📊 Network Performance

### Expected Metrics
- **Message Delivery Rate**: >95% successful delivery
- **Network Latency**: <5 seconds end-to-end
- **Connection Stability**: >90% uptime
- **Battery Impact**: <10% additional drain
- **Network Range**: Extends beyond direct Bluetooth range through relaying

### Scalability
- **Peer Capacity**: 10-50 concurrent peers
- **Message Throughput**: 100+ messages per minute
- **Network Diameter**: 3-5 hops maximum
- **Geographic Coverage**: Extends range through multi-hop routing

## 🛠️ Development

### Project Structure
```
app/src/main/java/com/emergencymesh/failuermesh/
├── mesh/           # Core networking components
├── security/       # Encryption implementation
├── data/           # Database and repositories
├── ui/             # User interface components
├── viewmodel/      # MVVM view models
├── util/           # Utility classes
└── model/          # Data models
```

### Key Dependencies
- `androidx.room:room-runtime` - Database ORM
- `androidx.recyclerview:recyclerview` - Message display
- `org.lz4:lz4-java` - Message compression
- `com.google.code.gson:gson` - JSON serialization
- `kotlinx-coroutines` - Asynchronous operations

### Testing Strategy
- **Unit Tests**: Individual component testing
- **Integration Tests**: Service interaction testing
- **Network Simulation**: Multi-device mesh testing
- **Performance Tests**: Battery and memory usage
- **Security Tests**: Encryption and authentication validation

## 🤝 Contributing

### Development Guidelines
1. **Code Style**: Follow Kotlin coding conventions
2. **Architecture**: Maintain MVVM pattern
3. **Testing**: Write unit tests for new features
4. **Documentation**: Update README for significant changes
5. **Security**: Review encryption implementations

### Testing the Mesh Network
1. **Multi-device Setup**: Install on multiple Android devices
2. **Network Formation**: Devices automatically discover each other
3. **Message Testing**: Send messages between devices
4. **Range Testing**: Test message relay through intermediate devices
5. **Emergency Testing**: Test SOS functionality

## 📄 License

This project is licensed under the MIT License - see the [LICENSE](LICENSE) file for details.

## 🙏 Acknowledgments

- **Noise Protocol**: For secure communication framework
- **LZ4**: For efficient message compression
- **Android Bluetooth API**: For BLE mesh networking
- **Room Database**: For local data persistence

## 🆘 Emergency Use

This application is designed for emergency situations when traditional communication networks are unavailable. It provides:

- **Immediate Communication**: No setup or registration required
- **Reliable Messaging**: Works in disaster scenarios
- **Privacy Protection**: No tracking or surveillance
- **Battery Efficiency**: Optimized for extended use

**Important**: This application is not a replacement for emergency services. Always contact official emergency services when possible.

---

**Emergency Mesh** - Keeping communities connected when it matters most. 