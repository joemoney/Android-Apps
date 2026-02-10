package com.example.bletestapp

import android.content.Intent
import android.os.Bundle

/**
 * Helper for creating intents with the IRK extra.
 * Used by shell commands which have issues with special characters in extras
 */
object BroadcastHelper {
    /**
     * Creates an intent with the given IRK value
     * Usage from adb:
     * adb shell am startservice -a com.example.bletestapp.BROADCAST_HELPER --es irk "42:..."
     */
    fun createConnectIntent(irk: String): Intent {
        val intent = Intent("com.example.bletestapp.CONNECT_PERIPHERAL")
        intent.putExtra("irk", irk)
        return intent
    }
}
