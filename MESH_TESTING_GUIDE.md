# 📱 Emergency Mesh Network - Testing Guide

## ✅ **Both Devices Need the Same App**

**YES** - Both mobile devices must have the **same Emergency Mesh app** installed for mesh networking to work.

### **Why Both Devices Need the Same App:**
- Custom BLE service UUID: `6BA1B218-15A8-4610-9F02-5EA1BCD6EFFE`
- Custom message characteristics for communication
- Same packet format (JSON) for message exchange
- Same mesh routing protocol (TTL, hop count, etc.)

## 🔧 **Setup Instructions**

### **Step 1: Install on Both Devices**
1. Install the Emergency Mesh app on **Device A**
2. Install the Emergency Mesh app on **Device B**
3. Both devices must have **Bluetooth enabled**

### **Step 2: Grant Permissions**
When you open the app, grant these permissions:
- ✅ **Bluetooth** (SCAN, CONNECT, ADVERTISE)
- ✅ **Location** (required for BLE scanning)
- ✅ **Foreground Service** (for background operation)

### **Step 3: Enable Bluetooth**
- Make sure Bluetooth is **ON** on both devices
- The app will automatically start advertising and scanning

## 📡 **How Discovery Works**

### **Automatic Discovery Process:**
1. **Device A** starts advertising its presence via BLE
2. **Device B** scans and discovers Device A
3. **Device B** connects to Device A automatically
4. **Device A** also discovers and connects to Device B
5. Both devices form a **mesh network**

### **What You Should See:**
- **Network Status**: Changes from "Searching" to "Weak" or "Strong"
- **Connected Peers**: Shows number of connected devices
- **Logs**: Check logcat for discovery messages

## 🧪 **Testing Steps**

### **Test 1: Basic Discovery**
1. Open app on **Device A**
2. Open app on **Device B**
3. Wait 10-30 seconds for devices to discover each other
4. Check **Network** tab - should show connected peers

### **Test 2: Send Messages**
1. On **Device A**, go to **Messages** tab
2. Type a message and tap **Send**
3. On **Device B**, check **Messages** tab
4. You should see the message appear **without internet**

### **Test 3: Test Mesh Button**
1. On **Device A**, tap **🧪 Test Mesh Network**
2. This sends a test message via mesh network
3. Check **Device B** - message should appear instantly

### **Test 4: SOS Emergency**
1. On **Device A**, tap **🚨 SOS EMERGENCY 🚨**
2. This sends an emergency alert
3. Check **Device B** - SOS message should appear

## 🔍 **Troubleshooting**

### **If Devices Don't Discover Each Other:**

1. **Check Bluetooth Permissions:**
   ```
   Settings → Apps → Emergency Mesh → Permissions
   Make sure all Bluetooth permissions are granted
   ```

2. **Check Location Permissions:**
   ```
   Settings → Apps → Emergency Mesh → Permissions
   Make sure Location permission is granted
   ```

3. **Restart Bluetooth:**
   ```
   Settings → Bluetooth → Turn OFF → Turn ON
   ```

4. **Check Logs:**
   ```
   adb logcat | grep BluetoothMeshService
   Look for "Discovered device" and "Connected to GATT server"
   ```

### **If Devices Connect But Messages Don't Work:**

1. **Check Service Discovery:**
   ```
   adb logcat | grep "Found mesh service"
   Should show "Found mesh service for: [device address]"
   ```

2. **Check Message Characteristics:**
   ```
   adb logcat | grep "Found message characteristic"
   Should show "Found message characteristic for: [device address]"
   ```

3. **Check Message Sending:**
   ```
   adb logcat | grep "Sent packet"
   Should show "Sent packet to [device address]"
   ```

### **Common Issues:**

1. **"Permission denied" errors:**
   - Reinstall app and grant all permissions again

2. **"BLE Advertising failed":**
   - Make sure Bluetooth is enabled
   - Check if another app is using BLE

3. **"No devices found":**
   - Wait longer (up to 30 seconds)
   - Move devices closer together
   - Restart the app

4. **"Service not found" errors:**
   - This indicates the custom BLE service isn't being discovered
   - Check if both devices have the same app version
   - Restart both devices and try again

## 📊 **Expected Behavior**

### **Network Status Indicators:**
- **"Disconnected"**: No mesh service running
- **"Searching"**: Looking for other devices
- **"Weak"**: 1-2 peers connected
- **"Strong"**: 3+ peers connected

### **Message Types:**
- **Chat**: Regular messages
- **SOS**: Emergency alerts (red background)
- **Network Control**: System messages

## 🎯 **Success Criteria**

✅ **Devices discover each other automatically**
✅ **Messages sent without internet**
✅ **Real-time message delivery**
✅ **SOS emergency alerts work**
✅ **Network status updates correctly**

## 📱 **Testing on Multiple Devices**

For testing with 3+ devices:
1. Install app on all devices
2. Open app on all devices
3. Send messages from any device
4. Messages should reach all devices in the mesh network

## 🔧 **Latest Fixes Applied**

### **Fixed Issues:**
1. **Service Unbinding Crash**: Fixed improper service connection handling
2. **Better Logging**: Added detailed logs for service discovery and message handling
3. **Error Handling**: Added try-catch blocks for service operations

### **Current Status:**
- ✅ **Discovery**: Working (devices find each other)
- ✅ **Connection**: Working (GATT connections established)
- ⚠️ **Message Service**: Needs testing (may need service UUID fix)
- ✅ **App Stability**: Fixed crash on app close

The mesh network will automatically route messages through intermediate devices to reach all connected peers! 