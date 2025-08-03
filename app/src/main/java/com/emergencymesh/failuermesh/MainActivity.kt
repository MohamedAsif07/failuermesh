package com.emergencymesh.failuermesh

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.ViewModelProvider
import androidx.viewpager2.widget.ViewPager2
import com.emergencymesh.failuermesh.data.AppDatabase
import com.emergencymesh.failuermesh.databinding.ActivityMainBinding
import com.emergencymesh.failuermesh.mesh.BluetoothMeshService
import com.emergencymesh.failuermesh.ui.MainPagerAdapter
import com.emergencymesh.failuermesh.viewmodel.MainViewModel
import com.google.android.material.tabs.TabLayoutMediator

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var viewModel: MainViewModel
    private var meshService: BluetoothMeshService? = null

    companion object {
        private const val TAG = "MainActivity"
        
        // Define all required permissions based on Android version
        private val REQUIRED_PERMISSIONS = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12+ (API 31+)
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        } else {
            // Android 11 and below
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        }
        
        // Add notification permission for Android 13+
        private val NOTIFICATION_PERMISSION = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            emptyArray()
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        handlePermissionResult(permissions)
    }

    private val bluetoothEnableLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            Log.d(TAG, "✅ Bluetooth enabled by user")
            checkLocationEnabled()
        } else {
            Log.w(TAG, "❌ Bluetooth enable request denied")
            showBluetoothRequiredDialog()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        
        ViewCompat.setOnApplyWindowInsetsListener(binding.main) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        viewModel = ViewModelProvider(this)[MainViewModel::class.java]
        
        setupUI()
        checkAllPermissions()
    }

    private fun setupUI() {
        val pagerAdapter = MainPagerAdapter(this)
        binding.viewPager.adapter = pagerAdapter
        binding.viewPager.orientation = ViewPager2.ORIENTATION_HORIZONTAL

        TabLayoutMediator(binding.tabLayout, binding.viewPager) { tab, position ->
            tab.text = when (position) {
                0 -> "Messages"
                1 -> "Network"
                2 -> "Settings"
                else -> ""
            }
        }.attach()
        
        // Setup SOS FAB
        binding.fabSOS.setOnClickListener {
            viewModel.sendSOSMessage()
            Toast.makeText(this, "🚨 SOS Emergency Message Sent! 🚨", Toast.LENGTH_LONG).show()
        }
        
        // Setup toolbar menu
        binding.toolbar.setOnMenuItemClickListener { menuItem ->
            when (menuItem.itemId) {
                R.id.action_settings -> {
                    // Handle settings
                    Toast.makeText(this, "Settings", Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.action_about -> {
                    // Handle about
                    Toast.makeText(this, "Emergency Mesh Network v1.0", Toast.LENGTH_SHORT).show()
                    true
                }
                R.id.action_help -> {
                    // Handle help
                    Toast.makeText(this, "Help", Toast.LENGTH_SHORT).show()
                    true
                }
                else -> false
            }
        }
        
        // Observe network status
        observeNetworkStatus()
    }
    
    private fun observeNetworkStatus() {
        viewModel.peers.observe(this) { peers ->
            val connectedCount = peers.count { it.connectionState == com.emergencymesh.failuermesh.model.ConnectionState.CONNECTED }
            val totalCount = peers.size
            
            binding.connectedDevicesText.text = "Connected Devices: $connectedCount"
            
            val statusText = when {
                connectedCount > 0 -> "Network Status: Connected ($connectedCount devices)"
                totalCount > 0 -> "Network Status: Discovering ($totalCount found)"
                else -> "Network Status: Searching..."
            }
            binding.networkStatusText.text = statusText
        }
    }

    private fun checkAllPermissions() {
        Log.d(TAG, "🔐 Checking all permissions...")
        
        // Check if all required permissions are granted
        val allPermissionsGranted = REQUIRED_PERMISSIONS.all { permission ->
            ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }
        
        // Check notification permission for Android 13+
        val notificationPermissionGranted = if (NOTIFICATION_PERMISSION.isNotEmpty()) {
            ContextCompat.checkSelfPermission(this, NOTIFICATION_PERMISSION[0]) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        
        if (allPermissionsGranted && notificationPermissionGranted) {
            Log.d(TAG, "✅ All permissions granted")
            checkBluetoothEnabled()
        } else {
            Log.d(TAG, "📋 Requesting permissions...")
            requestPermissions()
        }
    }

    private fun requestPermissions() {
        val permissionsToRequest = mutableListOf<String>()
        
        // Add required permissions
        REQUIRED_PERMISSIONS.forEach { permission ->
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(permission)
            }
        }
        
        // Add notification permission for Android 13+
        if (NOTIFICATION_PERMISSION.isNotEmpty()) {
            if (ContextCompat.checkSelfPermission(this, NOTIFICATION_PERMISSION[0]) != PackageManager.PERMISSION_GRANTED) {
                permissionsToRequest.add(NOTIFICATION_PERMISSION[0])
            }
        }
        
        if (permissionsToRequest.isNotEmpty()) {
            Log.d(TAG, "📋 Requesting ${permissionsToRequest.size} permissions: ${permissionsToRequest.joinToString()}")
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            Log.d(TAG, "✅ All permissions already granted")
            checkBluetoothEnabled()
        }
    }

    private fun handlePermissionResult(permissions: Map<String, Boolean>) {
        Log.d(TAG, "📋 Permission result: $permissions")
        
        val allGranted = permissions.values.all { it }
        
        if (allGranted) {
            Log.d(TAG, "✅ All permissions granted")
            checkBluetoothEnabled()
        } else {
            Log.w(TAG, "❌ Some permissions denied")
            showPermissionRequiredDialog()
        }
    }

    private fun showPermissionRequiredDialog() {
        val message = buildString {
            appendLine("Emergency Mesh Network requires these permissions to function:")
            appendLine()
            appendLine("• Bluetooth: To discover and connect to nearby devices")
            appendLine("• Location: Required for Bluetooth scanning on Android")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appendLine("• Notifications: To show emergency alerts")
            }
            appendLine()
            appendLine("Without these permissions, the mesh network cannot work.")
        }

        AlertDialog.Builder(this)
            .setTitle("Permissions Required")
            .setMessage(message)
            .setPositiveButton("Grant Permissions") { _, _ ->
                requestPermissions()
            }
            .setNegativeButton("Open Settings") { _, _ ->
                openAppSettings()
            }
            .setNeutralButton("Exit") { _, _ ->
                finish()
            }
            .setCancelable(false)
            .show()
    }

    private fun checkBluetoothEnabled() {
        Log.d(TAG, "🔵 Checking Bluetooth status...")
        
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter

        if (!bluetoothAdapter.isEnabled) {
            Log.d(TAG, "🔵 Bluetooth is disabled, requesting enable...")
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            bluetoothEnableLauncher.launch(enableBtIntent)
        } else {
            Log.d(TAG, "✅ Bluetooth is enabled")
            checkLocationEnabled()
        }
    }

    private fun checkLocationEnabled() {
        Log.d(TAG, "📍 Checking Location status...")
        
        val locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val locationEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                            locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        
        if (!locationEnabled) {
            Log.d(TAG, "📍 Location is disabled, showing dialog...")
            showLocationRequiredDialog()
        } else {
            Log.d(TAG, "✅ Location is enabled")
            startMeshService()
        }
    }

    private fun showBluetoothRequiredDialog() {
        AlertDialog.Builder(this)
            .setTitle("Bluetooth Required")
            .setMessage("Emergency Mesh Network needs Bluetooth to discover and connect to nearby devices. Please enable Bluetooth in your device settings.")
            .setPositiveButton("Open Settings") { _, _ ->
                val intent = Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                startActivity(intent)
            }
            .setNegativeButton("Exit") { _, _ ->
                finish()
            }
            .setCancelable(false)
            .show()
    }

    private fun showLocationRequiredDialog() {
        AlertDialog.Builder(this)
            .setTitle("Location Required")
            .setMessage("Emergency Mesh Network needs location access to discover nearby devices via Bluetooth. Please enable location services.")
            .setPositiveButton("Open Settings") { _, _ ->
                val intent = Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                startActivity(intent)
            }
            .setNegativeButton("Exit") { _, _ ->
                finish()
            }
            .setCancelable(false)
            .show()
    }

    private fun openAppSettings() {
        try {
            val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = android.net.Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open app settings", e)
            val intent = Intent(android.provider.Settings.ACTION_SETTINGS)
            startActivity(intent)
        }
    }

    private fun startMeshService() {
        Log.d(TAG, "🚀 Starting Emergency Mesh Network service...")
        val serviceIntent = Intent(this, BluetoothMeshService::class.java)
        startForegroundService(serviceIntent)
        bindMeshService()
    }

    private var serviceConnection: android.content.ServiceConnection? = null

    private fun bindMeshService() {
        val serviceIntent = Intent(this, BluetoothMeshService::class.java)
        serviceConnection = object : android.content.ServiceConnection {
            override fun onServiceConnected(name: android.content.ComponentName?, service: android.os.IBinder?) {
                meshService = (service as BluetoothMeshService.LocalBinder).getService()
                // Initialize ViewModel with database before setting service
                viewModel.initialize(AppDatabase.getDatabase(this@MainActivity))
                viewModel.setMeshService(meshService)
                Log.d(TAG, "✅ Mesh service connected")
            }

            override fun onServiceDisconnected(name: android.content.ComponentName?) {
                meshService = null
                viewModel.setMeshService(null)
                Log.d(TAG, "❌ Mesh service disconnected")
            }
        }
        bindService(serviceIntent, serviceConnection!!, Context.BIND_AUTO_CREATE)
    }

    override fun onResume() {
        super.onResume()
        // Check permissions when returning from settings
        checkAllPermissions()
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceConnection?.let { connection ->
            try {
                unbindService(connection)
            } catch (e: IllegalArgumentException) {
                // Service was already unbound or not bound
                Log.w(TAG, "Service was already unbound", e)
            }
        }
        serviceConnection = null
    }
}