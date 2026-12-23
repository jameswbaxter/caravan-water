---
id: CW-HOW-build-and-install-the-app
title: "Build and install the app"
status: current
status_since: 2026-12-23
summary: "Build the Caravan Water APK from source on Linux, run its unit tests, and install it on a phone over wireless adb."
last_verified: 2026-12-23
---

# Build and install the app

## Before you start

- A JDK 21 that includes `javac`. Some distributions ship a JDK 21 package that has only the runtime, and Gradle then stops with "does not provide the required capabilities: [JAVA_COMPILER]". A Temurin build unpacked under `~/.jdks/` works.
- The Android SDK with `platforms;android-35` and `build-tools;35.0.0`, for example under `~/Android/Sdk`.
- `adb`, and a phone on Android 12 or later with **Developer options → Wireless debugging** on.
- The Gradle wrapper in `android/` downloads Gradle 8.11.1 on first use, and the build downloads its dependencies, so the first build needs a network connection.

## Steps

1. Point the build at the SDK:

   ```sh
   cd android
   echo "sdk.dir=$HOME/Android/Sdk" > local.properties
   ```

2. Run the unit tests and build the debug APK:

   ```sh
   JAVA_HOME=$(ls -d ~/.jdks/jdk-21*) ./gradlew testDebugUnitTest assembleDebug
   ```

3. Pair this computer with the phone once. On the phone, open **Wireless debugging → Pair device with pairing code**, then run the command with the IP address, port and code it shows:

   ```sh
   adb pair 192.168.1.132:36065 499509
   ```

4. Connect, using the IP address and port at the top of the **Wireless debugging** screen. That port differs from the pairing port, and it changes each time wireless debugging restarts:

   ```sh
   adb connect 192.168.1.132:46427
   ```

5. Install, and force-stop eFlow so it releases the meter:

   ```sh
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   adb shell am force-stop src.filter.eFlow
   ```

## How to know it worked

- Step 2 ends with `BUILD SUCCESSFUL`, and `app/build/test-results/testDebugUnitTest/` reports 0 failures.
- Step 5 prints `Success`, and **Caravan Water** is in the phone's app list.
- If `adb connect` says "Connection refused" or "No route to host", the phone's IP address or port has changed. `nmap -p <port> --open 192.168.1.0/24` finds the phone by its port.

Next: [pair the meter](pair-the-meter.md).
