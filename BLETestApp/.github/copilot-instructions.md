# BLE Test App - Project Setup Complete

## Project Overview

This is a Bluetooth Low Energy test application designed for Pixel 9 Pro with userdebug builds. The app receives ADB commands to connect to BLE peripheral devices via their IRK (Identity Resolving Key).

## Key Features Implemented

1. **ADB Command Integration** - Receives broadcast commands with peripheral IRK
2. **Link Layer Connection** - Connects to BLE peripherals using GATT
3. **5-Second Hold** - Maintains unencrypted connection for exactly 5 seconds
4. **Auto-Disconnect** - Automatically disconnects after timeout
5. **Permission Handling** - Full Android 12+ runtime permission support

## Project Structure

```
BLETestApp/
├── app/
│   ├── src/main/
│   │   ├── java/com/example/bletestapp/
│   │   │   ├── MainActivity.kt              # Activity with UI and receiver registration
│   │   │   ├── BluetoothTestManager.kt      # GATT connection and 5-second logic
│   │   │   └── AdbCommandReceiver.kt        # Broadcast receiver for ADB commands
│   │   ├── AndroidManifest.xml              # Permissions and receiver declaration
│   │   └── res/
│   │       └── values/
│   │           ├── strings.xml
│   │           └── themes.xml
│   └── build.gradle.kts
├── build.gradle.kts                         # Root build config
├── settings.gradle.kts
└── README.md
```

## Building the App

To build and test:

```bash
# Build APK
./gradlew build

# Install on Pixel 9 Pro
adb install app/build/outputs/apk/debug/app-debug.apk

# Launch app
adb shell am start -n com.example.bletestapp/.MainActivity
```

## Testing with ADB

Once the app is running, send a connection command:

```bash
adb shell am broadcast -a com.example.bletestapp.CONNECT_PERIPHERAL \
  --es irk "XX:XX:XX:XX:XX:XX" \
  com.example.bletestapp
```

Monitor logs with:
```bash
adb logcat | grep -E "(MainActivity|BluetoothTestManager|AdbCommandReceiver)"
```

## Technical Implementation

### BluetoothTestManager
- Creates GATT connection to remote device
- Implements BluetoothGattCallback for state transitions
- Uses Kotlin coroutines for 5-second delay
- Automatically disconnects and closes GATT after timeout

### AdbCommandReceiver
- Exported broadcast receiver for ADB commands
- Validates Bluetooth permissions before connection
- Extracts IRK from intent extras

### MainActivity
- Requests runtime permissions (Android 12+)
- Registers/unregisters broadcast receiver
- Provides UI feedback for connection status
- Updates UI on permission grants

## Permissions Granted

- BLUETOOTH - Legacy Bluetooth operations
- BLUETOOTH_ADMIN - Bluetooth administration
- BLUETOOTH_SCAN - BLE scanning (Android 12+)
- BLUETOOTH_CONNECT - BLE connection (Android 12+)
- ACCESS_FINE_LOCATION - Required for BLE on some devices

## Next Steps

1. Install Android SDK and build tools
2. Build the APK using `./gradlew build`
3. Deploy to Pixel 9 Pro userdebug device
4. Test with provided ADB commands

