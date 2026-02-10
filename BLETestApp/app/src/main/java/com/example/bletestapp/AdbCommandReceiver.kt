package com.example.bletestapp

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat

class AdbCommandReceiver : BroadcastReceiver() {
    private val TAG = "AdbCommandReceiver"

    companion object {
        /**
         * Convert 32-char hex format (no colons) to colon-delimited format
         * Input: "42366578927e0ecdab9cfac1f77400e5"
         * Output: "42:36:65:78:92:7e:0e:cd:ab:9c:fa:c1:f7:74:00:e5"
         */
        fun formatIrk(hex: String): String {
            return if (hex.length == 32 && !hex.contains(":")) {
                // Convert from 32-char hex to colon-delimited format
                hex.chunked(2).joinToString(":")
            } else if (hex.length == 47 && hex.contains(":")) {
                // Already in colon-delimited format
                hex
            } else {
                // Return as-is and let the caller handle validation
                hex
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        Log.d(TAG, "=== ADB BROADCAST RECEIVED ===")
        Log.d(TAG, "Action: ${intent.action}")
        Log.d(TAG, "Extras: ${intent.extras?.keySet()?.joinToString()}")
        
        // Send status update to UI
        val app = context.applicationContext as BleTestApp
        app.bluetoothManager.connectionCallback?.invoke("📡 Broadcast received: ${intent.action}")
        
        // Check if permissions are granted
        val hasBluetoothPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.BLUETOOTH
            ) == PackageManager.PERMISSION_GRANTED
        }

        if (!hasBluetoothPermission) {
            Log.e(TAG, "Bluetooth permissions not granted")
            return
        }

        when (intent.action) {
            "com.example.bletestapp.CONNECT_PERIPHERAL" -> {
                // Try getting IRK from string extra first
                var irk = intent.getStringExtra("irk")
                
                // If not found as extra, try parsing from URI data
                if (irk == null && intent.data != null) {
                    irk = intent.data.toString().removePrefix("bletestapp://")
                    Log.d(TAG, "IRK from URI data: $irk")
                }
                
                if (irk != null && irk.isNotEmpty()) {
                    // Convert to colon-delimited format if needed
                    val formattedIrk = formatIrk(irk)
                    Log.d(TAG, "IRK raw: $irk")
                    Log.d(TAG, "IRK formatted: $formattedIrk")
                    Log.d(TAG, "Connecting to peripheral with IRK: $formattedIrk")
                    val app = context.applicationContext as BleTestApp
                    app.bluetoothManager.connectToPeripheral(formattedIrk)
                } else {
                    Log.e(TAG, "IRK not provided in intent")
                }
            }
            else -> {
                Log.w(TAG, "Unknown action: ${intent.action}")
            }
        }
    }
}
