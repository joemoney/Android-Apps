package com.example.bletestapp

import android.app.Application

class BleTestApp : Application() {
    lateinit var bluetoothManager: BluetoothTestManager
        private set

    override fun onCreate() {
        super.onCreate()
        bluetoothManager = BluetoothTestManager(applicationContext)
    }
}
