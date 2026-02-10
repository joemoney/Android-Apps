package com.example.bletestapp

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class BluetoothTestManager(private val context: Context) {
    private val TAG = "BluetoothTestManager"
    private val bluetoothManager: BluetoothManager? = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? = bluetoothManager?.adapter
    private val bleScanner = bluetoothAdapter?.bluetoothLeScanner
    private var connectionAttemptId = 0
    private var timeoutJob: Job? = null
    private var isConnected = false
    private var isConnecting = false
    private var isScanning = false
    private var activeGatt: android.bluetooth.BluetoothGatt? = null
    private var retryCount = 0
    private var currentIrk: String = ""
    private var resolvedAddress: String? = null
    private var currentScanCallback: ScanCallback? = null
    private var holdingConnectionJob: Job? = null

    var connectionCallback: ((String) -> Unit)? = null
    var scanningStateCallback: ((Boolean) -> Unit)? = null

    companion object {
        /**
         * Convert IRK from LSB (Least Significant Byte first) to MSB (Most Significant Byte first)
         * LSB: 42:36:65:78:92:7e:0e:cd:ab:9c:fa:c1:f7:74:00:e5
         * MSB: e5:00:74:f7:c1:fa:9c:ab:cd:0e:7e:92:78:65:36:42
         */
        fun convertIrkLsbToMsb(irkLsb: String): String {
            return try {
                val bytes = irkLsb.split(":").map { it.toInt(16).toByte() }.toByteArray()
                bytes.reverse()
                bytes.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
            } catch (e: Exception) {
                Log.e("IRKConverter", "Failed to convert IRK from LSB to MSB", e)
                irkLsb // Return original if conversion fails
            }
        }

        /**
         * Resolve RPA (Resolvable Private Address) using IRK (Identity Resolving Key)
         * Uses Bluetooth SMP algorithm with specific byte ordering found empirically
         */
        fun resolveRpa(rpa: String, irk: String): Boolean {
            return try {
                // Parse addresses to bytes
                val rpaBytes = rpa.split(":").map { it.toInt(16).toByte() }.toByteArray()
                val irkBytes = irk.split(":").map { it.toInt(16).toByte() }.toByteArray()
                
                // Validate lengths
                if (rpaBytes.size != 6) {
                    Log.e("IRKResolver", "Invalid RPA length: ${rpaBytes.size}")
                    return false
                }
                if (irkBytes.size != 16) {
                    Log.e("IRKResolver", "Invalid IRK length: ${irkBytes.size}")
                    return false
                }
                
                val rpaHex = rpaBytes.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                val irkHex = irkBytes.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                Log.d("IRKResolver", "Attempting to resolve RPA: $rpaHex with IRK: $irkHex")
                
                // Solution found: reversed IRK, reversed RPA ordering, offset 13, hashPos 13
                // Try with original IRK first
                if (tryResolveWithConfiguration(rpaBytes, irkBytes, "original")) {
                    return true
                }
                
                // Try with reversed IRK
                val reversedIrkBytes = irkBytes.reversedArray()
                val reversedIrkHex = reversedIrkBytes.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                Log.d("IRKResolver", "Retrying with reversed IRK: $reversedIrkHex")
                if (tryResolveWithConfiguration(rpaBytes, reversedIrkBytes, "reversed")) {
                    return true
                }
                
                Log.d("IRKResolver", "❌ RPA $rpaHex does NOT match IRK in either byte order")
                false
            } catch (e: Exception) {
                Log.e("IRKResolver", "Failed to resolve RPA: ${e.message}", e)
                false
            }
        }
        
        private fun tryResolveWithConfiguration(rpaBytes: ByteArray, irkBytes: ByteArray, irkOrder: String): Boolean {
            return try {
                // Empirically determined configuration:
                // - RPA split: first 3 bytes = prand, last 3 bytes = hash (reversed ordering)
                // - AES input: prand at offset 13 (bytes 13-15)
                // - Hash extraction: position 13-15 from AES output
                
                val rpaPrand = rpaBytes.slice(0 until 3).toByteArray() // first 3 bytes
                val rpaHash = rpaBytes.slice(3 until 6).toByteArray()  // last 3 bytes
                
                val prandHex = rpaPrand.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                val rpaHashHex = rpaHash.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                
                // Perform AES-128 encryption
                val cipher = Cipher.getInstance("AES/ECB/NoPadding")
                val keySpec = SecretKeySpec(irkBytes, "AES")
                cipher.init(Cipher.ENCRYPT_MODE, keySpec)
                
                // Pad prand at offset 13
                val input = ByteArray(16)
                rpaPrand.copyInto(input, 13)
                
                val encrypted = cipher.doFinal(input)
                val computedHash = encrypted.slice(13 until 16).toByteArray()
                
                val computedHashHex = computedHash.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                
                Log.d("IRKResolver", "[$irkOrder] prand=$prandHex, rpa_hash=$rpaHashHex, computed_hash=$computedHashHex")
                
                if (computedHash.contentEquals(rpaHash)) {
                    Log.d("IRKResolver", "✅ RPA RESOLVED - [$irkOrder] offset=13, hashPos=13")
                    return true
                }
                
                // Also try with reversed prand
                val rpaPrandReversed = rpaPrand.reversedArray()
                val prandHexRev = rpaPrandReversed.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                
                cipher.init(Cipher.ENCRYPT_MODE, keySpec)
                val input2 = ByteArray(16)
                rpaPrandReversed.copyInto(input2, 13)
                val encrypted2 = cipher.doFinal(input2)
                val computedHash2 = encrypted2.slice(13 until 16).toByteArray()
                val computedHashHex2 = computedHash2.joinToString(":") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
                
                Log.d("IRKResolver", "[$irkOrder-prandRev] prand(rev)=$prandHexRev, rpa_hash=$rpaHashHex, computed_hash=$computedHashHex2")
                
                if (computedHash2.contentEquals(rpaHash)) {
                    Log.d("IRKResolver", "✅ RPA RESOLVED - [$irkOrder-prandRev] offset=13, hashPos=13")
                    return true
                }
                
                false
            } catch (e: Exception) {
                Log.e("IRKResolver", "Error with $irkOrder IRK: ${e.message}")
                false
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToPeripheral(irk: String) {
        if (bluetoothAdapter == null) {
            Log.e(TAG, "Bluetooth adapter not available")
            connectionCallback?.invoke("❌ Bluetooth adapter not available")
            return
        }

        if (!hasBluetoothConnectPermission()) {
            Log.e(TAG, "Missing BLUETOOTH_CONNECT permission")
            connectionCallback?.invoke("❌ Missing BLUETOOTH_CONNECT permission")
            return
        }

        try {
            // Clean up any previous connection/scan
            cleanup()
            
            currentIrk = irk
            retryCount += 1
            Log.d(TAG, "Starting connection attempt #$retryCount with IRK: $irk")
            connectionCallback?.invoke("🔄 Attempt #$retryCount: Scanning for BLE devices...")
            isConnected = false
            connectionAttemptId += 1
            val attemptId = connectionAttemptId
            
            // Start scanning for BLE devices
            startBleScanning(irk, attemptId)
            
            // Schedule timeout for scan
            scheduleScanTimeout(irk, attemptId)
        } catch (e: Exception) {
            Log.e(TAG, "Error scanning for BLE devices", e)
            connectionCallback?.invoke("❌ Error: ${e.message}")
        }
    }

    @SuppressLint("MissingPermission")
    private fun cleanup() {
        Log.d(TAG, "Cleaning up previous connection/scan")
        
        // Stop any active BLE scan
        stopBleScanning()
        
        // Cancel any pending timeout jobs
        timeoutJob?.cancel()
        timeoutJob = null
        
        // Cancel holding connection job
        holdingConnectionJob?.cancel()
        holdingConnectionJob = null
        
        // Close any active GATT connection
        if (hasBluetoothConnectPermission()) {
            activeGatt?.disconnect()
            activeGatt?.close()
            activeGatt = null
        }
        
        isConnected = false
        isConnecting = false
        isScanning = false
        resolvedAddress = null
    }

    @SuppressLint("MissingPermission")
    fun cancel() {
        Log.d(TAG, "User cancelled operation")
        cleanup()
        connectionCallback?.invoke("⏹️ Operation cancelled")
    }

    @SuppressLint("MissingPermission")
    private fun startBleScanning(irk: String, attemptId: Int) {
        if (bleScanner == null) {
            Log.e(TAG, "BLE Scanner not available")
            connectionCallback?.invoke("❌ BLE Scanner not available")
            return
        }

        currentScanCallback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult?) {
                super.onScanResult(callbackType, result)
                
                if (result == null || attemptId != connectionAttemptId) return
                
                val deviceAddress = result.device.address
                val deviceName = result.device.name ?: "Unknown"
                
                Log.d(TAG, "Found BLE device: $deviceName ($deviceAddress)")
                
                // Try to resolve this address with the provided IRK
                if (resolveRpa(deviceAddress, irk)) {
                    Log.d(TAG, "Successfully resolved RPA: $deviceAddress with IRK: $irk")
                    connectionCallback?.invoke("✅ Found device: $deviceName\nAddress: $deviceAddress")
                    
                    // Check if already connecting to prevent multiple simultaneous attempts
                    if (isConnecting) {
                        Log.w(TAG, "Already attempting connection, skipping duplicate attempt")
                        return
                    }
                    
                    isConnecting = true
                    // Stop scanning
                    stopBleScanning()
                    
                    // Connect to the resolved device
                    connectToDevice(result.device, irk, attemptId)
                } else {
                    // Display device that didn't resolve
                    Log.d(TAG, "Device $deviceAddress did not resolve with IRK: $irk")
                    connectionCallback?.invoke("❌ Scanned: $deviceName\nAddress: $deviceAddress\n(Not resolved)")
                }
            }

            override fun onScanFailed(errorCode: Int) {
                super.onScanFailed(errorCode)
                if (attemptId != connectionAttemptId) return
                Log.e(TAG, "BLE Scan failed with error code: $errorCode")
                connectionCallback?.invoke("❌ BLE Scan failed: error code $errorCode")
            }
        }
        
        bleScanner.startScan(currentScanCallback)
        isScanning = true
        scanningStateCallback?.invoke(true)
        Log.d(TAG, "BLE Scan started, looking for devices matching IRK: $irk")
    }

    @SuppressLint("MissingPermission")
    private fun stopBleScanning() {
        if (bleScanner != null && currentScanCallback != null) {
            bleScanner.stopScan(currentScanCallback)
            isScanning = false
            scanningStateCallback?.invoke(false)
            Log.d(TAG, "BLE Scan stopped")
        }
    }

    @SuppressLint("MissingPermission")
    private fun connectToDevice(
        device: android.bluetooth.BluetoothDevice,
        irk: String,
        attemptId: Int
    ) {
        Log.d(TAG, "Connecting to device: ${device.address}")
        connectionCallback?.invoke("🔗 Connecting to ${device.address}...\nIRK: $irk")
        
        // Connect without encryption (unencrypted link layer connection)
        activeGatt = device.connectGatt(context, false, object : android.bluetooth.BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: android.bluetooth.BluetoothGatt?, status: Int, newState: Int) {
                super.onConnectionStateChange(gatt, status, newState)
                Log.d(TAG, "Connection state changed: status=$status, newState=$newState")
                
                when (newState) {
                    android.bluetooth.BluetoothProfile.STATE_CONNECTED -> {
                        if (attemptId != connectionAttemptId) return
                        isConnected = true
                        timeoutJob?.cancel()
                        Log.d(TAG, "Link Layer Connected on attempt #$retryCount")
                        Log.d(TAG, "Device address: ${device.address}")
                        Log.d(TAG, "Resolved from IRK: $irk")
                        connectionCallback?.invoke("✅ Attempt #$retryCount: Connected to ${device.address}\n⏱️ Holding connection for 30 seconds...")
                        
                        // Hold connection for 30 seconds then disconnect
                        holdingConnectionJob = GlobalScope.launch(Dispatchers.Main) {
                            delay(30000)
                            Log.d(TAG, "30 seconds elapsed, disconnecting")
                            if (hasBluetoothConnectPermission()) {
                                gatt?.disconnect()
                            } else {
                                Log.w(TAG, "Missing BLUETOOTH_CONNECT permission; cannot disconnect")
                            }
                        }
                    }
                    android.bluetooth.BluetoothProfile.STATE_DISCONNECTED -> {
                        if (attemptId != connectionAttemptId) return
                        isConnected = false
                        isConnecting = false
                        Log.d(TAG, "Disconnected - stopping all operations")
                        
                        // Check if peer disconnected during hold or if it was our timeout-initiated disconnect
                        val message = if (holdingConnectionJob?.isActive == true) {
                            Log.d(TAG, "Peer device disconnected during hold")
                            "🔌 PAK disconnected - operation complete"
                        } else {
                            Log.d(TAG, "Expected disconnection after hold complete")
                            "⚠️ PAK didn't initiate disconnection"
                        }
                        connectionCallback?.invoke(message)
                        
                        // Stop scanning and cancel timeout to prevent retries
                        stopBleScanning()
                        timeoutJob?.cancel()
                        timeoutJob = null
                        holdingConnectionJob?.cancel()
                        holdingConnectionJob = null
                        
                        // Increment attempt ID to prevent any pending timeout jobs from retrying
                        connectionAttemptId += 1
                        
                        // Reset retry count for next manual connection attempt
                        retryCount = 0
                        
                        if (hasBluetoothConnectPermission()) {
                            gatt?.close()
                        } else {
                            Log.w(TAG, "Missing BLUETOOTH_CONNECT permission; cannot close")
                        }
                    }
                }
            }

            override fun onServicesDiscovered(gatt: android.bluetooth.BluetoothGatt?, status: Int) {
                super.onServicesDiscovered(gatt, status)
                Log.d(TAG, "Services discovered: status=$status")
                connectionCallback?.invoke("📡 Services discovered (status=$status)")
            }
        }, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
        
        scheduleScanTimeout(irk, attemptId)
    }

    @SuppressLint("MissingPermission")
    private fun scheduleScanTimeout(irk: String, attemptId: Int) {
        timeoutJob = GlobalScope.launch(Dispatchers.Main) {
            delay(15_000)
            if (attemptId != connectionAttemptId || isConnected) {
                return@launch
            }

            Log.e(TAG, "Scan/Connection timeout on attempt #$retryCount")
            connectionCallback?.invoke("⏱️ Attempt #$retryCount: Timeout after 15s\n🔄 Waiting 2s before retry...")

            delay(2_000)
            
            // Don't call cleanup() here - connectToPeripheral() will handle it
            // and avoids cancelling the current job
            connectToPeripheral(irk)
        }
    }

    fun resetRetryCount() {
        retryCount = 0
    }

    private fun hasBluetoothConnectPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.BLUETOOTH_CONNECT
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled ?: false
}
