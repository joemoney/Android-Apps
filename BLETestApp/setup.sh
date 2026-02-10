#!/bin/bash

# Setup script for BLE Test App build environment

echo ""
echo "======================================"
echo "BLE Test App - Environment Setup"
echo "======================================"
echo ""

# Check Java
echo "Checking Java installation..."
if command -v java &> /dev/null; then
    echo "[OK] Java is installed"
    java -version
else
    echo "[ERROR] Java not found. Please install JDK 11 or later."
    exit 1
fi

echo ""
echo "Checking ANDROID_HOME..."
if [ -n "$ANDROID_HOME" ]; then
    echo "[OK] ANDROID_HOME is set to: $ANDROID_HOME"
else
    echo "[ERROR] ANDROID_HOME is not set."
    echo ""
    echo "Please set ANDROID_HOME to your Android SDK installation:"
    echo "  export ANDROID_HOME=/path/to/android/sdk"
    echo ""
    echo "Add to ~/.bashrc or ~/.zshrc to persist:"
    echo "  echo 'export ANDROID_HOME=/path/to/android/sdk' >> ~/.bashrc"
    echo ""
    exit 1
fi

echo ""
echo "Checking Android SDK platforms..."
if [ -d "$ANDROID_HOME/platforms" ]; then
    echo "[OK] Android SDK platforms folder found"
    ls "$ANDROID_HOME/platforms"
else
    echo "[ERROR] Android SDK platforms not found at $ANDROID_HOME/platforms"
    echo "Please ensure you have installed Android SDK API Level 34."
    exit 1
fi

echo ""
echo "Checking ADB..."
if command -v adb &> /dev/null; then
    echo "[OK] ADB is available"
else
    if [ -f "$ANDROID_HOME/platform-tools/adb" ]; then
        echo "[INFO] ADB found at $ANDROID_HOME/platform-tools/adb"
        echo "Consider adding to PATH: export PATH=\$PATH:\$ANDROID_HOME/platform-tools"
    else
        echo "[ERROR] ADB not found. Please check your Android SDK installation."
    fi
fi

echo ""
echo "======================================"
echo "Setup complete! You can now build:"
echo "  ./gradlew build"
echo "======================================"
echo ""
