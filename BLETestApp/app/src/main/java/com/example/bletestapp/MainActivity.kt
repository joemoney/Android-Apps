package com.example.bletestapp

import android.Manifest
import android.content.Context
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {
    private val TAG = "MainActivity"
    private val PERMISSION_REQUEST_CODE = 1001
    private lateinit var statusTextView: TextView
    private lateinit var cancelButton: Button
    private lateinit var bluetoothManager: BluetoothTestManager
    private var adbCommandReceiver: AdbCommandReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bluetoothManager = (application as BleTestApp).bluetoothManager
        
        // Set up UI with cancel button and scrollable text
        val mainLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        
        cancelButton = Button(this).apply {
            text = "Cancel"
            isEnabled = false
            setOnClickListener {
                bluetoothManager.cancel()
                updateStatusUI("⏹️ Cancelled")
            }
        }
        
        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            )
        }
        
        val textView = TextView(this).apply {
            text = "BLE Test App\n\nApp is running.\nWaiting for ADB command..."
            textSize = 14f
            setPadding(20, 20, 20, 20)
        }
        
        scrollView.addView(textView)
        mainLayout.addView(cancelButton)
        mainLayout.addView(scrollView)
        
        setContentView(mainLayout)
        statusTextView = textView

        // Initialize Bluetooth manager
        bluetoothManager.connectionCallback = { status ->
            runOnUiThread {
                val timestamp = java.text.SimpleDateFormat("HH:mm:ss").format(java.util.Date())
                val currentText = statusTextView.text.toString()
                statusTextView.text = "[$timestamp] $status\n\n$currentText"
                Log.d(TAG, "Status: $status")
            }
        }

        // Set callback to enable/disable cancel button based on scanning state
        bluetoothManager.scanningStateCallback = { isScanning ->
            runOnUiThread {
                cancelButton.isEnabled = isScanning
            }
        }

        // Request permissions
        requestBluetoothPermissions()

        // Register ADB command receiver
        registerAdbCommandReceiver()
    }

    private fun requestBluetoothPermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH
            )
        }

        val missingPermissions = permissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missingPermissions.isNotEmpty()) {
            ActivityCompat.requestPermissions(
                this,
                missingPermissions.toTypedArray(),
                PERMISSION_REQUEST_CODE
            )
        } else {
            Log.d(TAG, "All permissions already granted")
            bluetoothManager.resetRetryCount()
            updateStatusUI("✅ Permissions granted - Ready for ADB command")
        }
    }

    private fun registerAdbCommandReceiver() {
        adbCommandReceiver = AdbCommandReceiver()
        val intentFilter = IntentFilter("com.example.bletestapp.CONNECT_PERIPHERAL")
        
        ContextCompat.registerReceiver(
            this,
            adbCommandReceiver!!,
            intentFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        
        Log.d(TAG, "ADB command receiver registered")
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                Log.d(TAG, "All permissions granted")
                bluetoothManager.resetRetryCount()
                updateStatusUI("✅ Permissions granted - Ready for ADB command")
            } else {
                Log.e(TAG, "Some permissions denied")
                updateStatusUI("❌ Some permissions denied")
            }
        }
    }

    private fun updateStatusUI(status: String) {
        runOnUiThread {
            val timestamp = java.text.SimpleDateFormat("HH:mm:ss").format(java.util.Date())
            val currentText = statusTextView.text.toString()
            statusTextView.text = "[$timestamp] $status\n\n$currentText"
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (adbCommandReceiver != null) {
            unregisterReceiver(adbCommandReceiver)
        }
    }
}
