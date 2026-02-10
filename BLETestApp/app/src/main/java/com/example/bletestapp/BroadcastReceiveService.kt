package com.example.bletestapp

import android.app.IntentService
import android.content.Intent
import android.util.Log

/**
 * Service that handles incoming broadcast intents for connecting to peripherals.
 * This avoids issues with ADB command line parsing of complex strings.
 */
class BroadcastReceiveService : IntentService("BroadcastReceiveService") {
    private val TAG = "BroadcastReceiveService"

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

    override fun onHandleIntent(intent: Intent?) {
        if (intent == null) return

        Log.d(TAG, "=== SERVICE BROADCAST RECEIVED ===")
        Log.d(TAG, "Action: ${intent.action}")
        Log.d(TAG, "Extras: ${intent.extras?.keySet()?.joinToString()}")

        when (intent.action) {
            "com.example.bletestapp.CONNECT_PERIPHERAL" -> {
                // Try getting IRK from extras
                var irk = intent.getStringExtra("irk")
                
                // Also check data URI if string extra wasn't found
                if (irk == null && intent.data != null) {
                    irk = intent.data.toString().removePrefix("bletestapp://")
                }
                
                if (irk != null && irk.isNotEmpty()) {
                    // Convert to colon-delimited format if needed
                    val formattedIrk = formatIrk(irk)
                    Log.d(TAG, "IRK raw: $irk")
                    Log.d(TAG, "IRK formatted: $formattedIrk")
                    Log.d(TAG, "Connecting to peripheral with IRK: $formattedIrk")
                    val app = applicationContext as BleTestApp
                    app.bluetoothManager.connectionCallback?.invoke("🔗 Connecting via service: $formattedIrk")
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
