# BLETestApp

A Bluetooth Low Energy test app that connects to a peripheral via an ADB broadcast.
Tested on Pixel 9 Pro userdebug builds; expected to work on any Android 12+ device
with BLE support.

## Features

- Receives ADB commands to connect to BLE peripherals
- Connects to a peripheral using IRK (Identity Resolving Key)
- Holds an unencrypted Link Layer connection for 5 seconds
- Disconnects automatically after the hold period

## Requirements

- Android 12+ (minSdk 31, target 34)
- Bluetooth enabled device
- BLE peripheral with a known IRK
- Android SDK and ADB

## Prerequisites

### Java Development Kit (JDK)

- Required: JDK 11 (matches project compile options)
- Check: `java -version`

### Android SDK

Install Android Studio or standalone SDK tools and ensure these are available:

- Android SDK Platform 34
- Android SDK Build Tools 34.x

Set the SDK path environment variable:

Windows (PowerShell):
```powershell
[Environment]::SetEnvironmentVariable("ANDROID_SDK_ROOT", "C:\Android\sdk", "User")
$env:ANDROID_SDK_ROOT
```

Windows (Command Prompt):
```cmd
setx ANDROID_SDK_ROOT C:\Android\sdk
echo %ANDROID_SDK_ROOT%
```

macOS/Linux:
```bash
export ANDROID_SDK_ROOT=/path/to/android/sdk
```

## Build and install

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Windows build:
```powershell
.\gradlew.bat :app:assembleDebug
```

## Quickstart (ADB)

1. Install the app and ensure Bluetooth is on.
2. Launch the app so the broadcast receiver is registered:
```bash
adb shell am start -n com.example.bletestapp/.MainActivity
```
3. Send a broadcast with the IRK:
```bash
adb shell am broadcast -a com.example.bletestapp.CONNECT_PERIPHERAL -es irk 42366578927e0ecdab9cfac1f77400e5
```

## IRK formats

The IRK is 16 bytes (128 bits). The app accepts:

- 32-char hex (no colons): `42366578927e0ecdab9cfac1f77400e5`
- Colon-delimited: `42:36:65:78:92:7e:0e:cd:ab:9c:fa:c1:f7:74:00:e5`
- URI based: `bletestapp://42366578927e0ecdab9cfac1f77400e5`

Examples:

```bash
adb shell am broadcast -a com.example.bletestapp.CONNECT_PERIPHERAL -es irk 42:36:65:78:92:7e:0e:cd:ab:9c:fa:c1:f7:74:00:e5
adb shell am broadcast -a com.example.bletestapp.CONNECT_PERIPHERAL -d bletestapp://42366578927e0ecdab9cfac1f77400e5
```

## What the app does

1. Receives the ADB broadcast command with an IRK
2. Initiates a GATT connection to the peripheral
3. Logs connection state changes
4. Holds the unencrypted connection for 5 seconds
5. Disconnects and closes the connection

## Permissions

The app requests these permissions at runtime when it starts:

- `BLUETOOTH` (Android 11 and below)
- `BLUETOOTH_CONNECT` (Android 12+)
- `BLUETOOTH_SCAN` (Android 12+)
- `BLUETOOTH_ADMIN`

## Logs

```bash
adb logcat | grep BLE
```

Detailed logs for key components:

```bash
adb logcat | grep -E "(MainActivity|BluetoothTestManager|AdbCommandReceiver)"
```

Example when a broadcast is received:

```
AdbCommandReceiver: === ADB BROADCAST RECEIVED ===
AdbCommandReceiver: Action: com.example.bletestapp.CONNECT_PERIPHERAL
AdbCommandReceiver: Extras: irk
```

## Implementation details

### BluetoothTestManager

- Manages the GATT connection lifecycle
- Handles connection state transitions
- Implements the 5-second hold using coroutines
- Provides status callbacks

### AdbCommandReceiver

- Broadcast receiver for ADB commands
- Validates permissions before connecting
- Extracts IRK from intent extras or URI data

### MainActivity

- Handles permission requests (Android 12+)
- Registers the broadcast receiver
- Provides UI status updates

## Troubleshooting

### Broadcast not received

If the ADB command completes but no logs appear:

1. Check the command syntax
2. Verify the app is running (foreground or background)
3. Check logcat: `adb logcat | grep AdbCommandReceiver`
4. Verify receiver registration in logs

### Broadcast command returns "Broadcast completed: result=0"

This is normal; it means the system queued the broadcast. Check logcat to confirm
it reached the app.

## Notes

- The app must be running when the ADB command is sent
- All operations are logged via Android Log (logcat)
- The GATT callback handles Bluetooth state transitions
- The 5-second timer runs on the main thread via coroutines

