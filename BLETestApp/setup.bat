@echo off
REM Setup script for BLE Test App build environment

echo.
echo ======================================
echo BLE Test App - Environment Setup
echo ======================================
echo.

REM Check Java
echo Checking Java installation...
java -version >nul 2>&1
if %ERRORLEVEL% equ 0 (
    echo [OK] Java is installed
    java -version
) else (
    echo [ERROR] Java not found. Please install JDK 11 or later.
    exit /b 1
)

echo.
echo Checking ANDROID_HOME...
if defined ANDROID_HOME (
    echo [OK] ANDROID_HOME is set to: %ANDROID_HOME%
) else (
    echo [ERROR] ANDROID_HOME is not set.
    echo.
    echo Please set ANDROID_HOME to your Android SDK installation:
    echo   setx ANDROID_HOME "F:\Android\sdk"
    echo.
    echo Then restart PowerShell and run this script again.
    exit /b 1
)

echo.
echo Checking Android SDK platforms...
if exist "%ANDROID_HOME%\platforms" (
    echo [OK] Android SDK platforms folder found
    dir "%ANDROID_HOME%\platforms"
) else (
    echo [ERROR] Android SDK platforms not found at %ANDROID_HOME%\platforms
    echo Please ensure you have installed Android SDK API Level 34.
    exit /b 1
)

echo.
echo Checking ADB...
where adb >nul 2>&1
if %ERRORLEVEL% equ 0 (
    echo [OK] ADB is available
) else (
    echo [WARNING] ADB not found in PATH.
    if exist "%ANDROID_HOME%\platform-tools\adb.exe" (
        echo [INFO] ADB found at %ANDROID_HOME%\platform-tools\adb.exe
        echo Consider adding to PATH for convenience.
    ) else (
        echo [ERROR] ADB not found. Please check your Android SDK installation.
    )
)

echo.
echo ======================================
echo Setup complete! You can now build:
echo   .\gradlew build
echo ======================================
echo.
