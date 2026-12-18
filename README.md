# TVClean — Complete Smart TV Management Suite

TVClean is a multi-module project powered by a **native Rust core (`rust-core`)** for zero-copy ADB framing, command allowlist validation, and TV package safety classification, paired with thin Kotlin/Jetpack Compose UI shells on Android (One UI 9) and SwiftUI on iOS (Liquid Glass). There is **zero Java code** in the codebase.

## Project Structure

- `rust-core` — Native Rust crate (`tvclean_core`, `cdylib` + `staticlib` + `tvclean-cli`) compiled via `cargo-ndk` for Android (`libtvclean_core.so` via JNI) and `aarch64-apple-ios` for iOS (`TvCleanCore.xcframework` via C-ABI FFI `include/tvclean_core.h`).
- `:core-adb` — Pure Kotlin/JNI bridge (`RustCoreBridge`), TLS/SPAKE2 pairing (`AdbPairingProtocol`, `Spake2P256`), and transport interface (`AdbTransport`).
- `:app` — TVClean mobile controller app for Android phones (`minSdk 26`, `targetSdk 35`, `src/main/kotlin`) styled in Samsung One UI 9. Includes NSD mDNS TV discovery, Wireless Debugging pairing, Room database, and 7 management modules.
- `:tvclean-launcher` — Android TV Leanback/Compose launcher APK (`minSdk 26`, `targetSdk 35`, `src/main/kotlin`) with D-pad focus navigation and pinned favourites.
- `ios-bridge` — SwiftUI Liquid Glass iOS client calling `rust-core` C-ABI FFI and local network bridge.

## Build & Installation Instructions

### Prerequisites
- Rust toolchain (`rustup`, `cargo`, `cargo-ndk`) + Android NDK
- Android Studio Ladybug (2024.2.1+) or newer
- JDK 17 & Android SDK Platform 35

### 1. Test & Compile the Native Rust Core (`rust-core`)
```bash
cd android-project/rust-core
cargo test
# Build Android native shared libraries (.so for arm64-v8a, armeabi-v7a, x86_64):
cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o ../app/src/main/jniLibs build --release
# Optional iOS static library:
cargo build --release --target aarch64-apple-ios
```

### 2. Building the Android Phone App (`:app`)
```bash
cd android-project
./gradlew :app:buildRustCore :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk
```
Install on your Android phone:
```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 3. Building the Custom TV Launcher (`:tvclean-launcher`)
```bash
./gradlew :tvclean-launcher:assembleDebug
# Output: tvclean-launcher/build/outputs/apk/debug/tvclean-launcher-debug.apk
```
Sideload onto your Android TV / Google TV after pairing:
```bash
adb connect <TV_IP>:<CONNECT_PORT>
adb install -r tvclean-launcher/build/outputs/apk/debug/tvclean-launcher-debug.apk
```

## Security & Operational Boundaries

1. **Pairing codes are never persisted**: 6-digit Wireless Debugging pairing codes are held in memory only for the active SPAKE2 handshake and cleared immediately after completion.
2. **ADB Identity Keys**: 2048-bit RSA keys are generated locally and persisted via Android Keystore (`EncryptedSharedPreferences`).
3. **No arbitrary shell execution**: Every ADB operation passes through `CommandValidator`, validating IP addresses, ports, and strict package-name syntax (`^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z0-9_]+)+$`).
4. **No `pm clear` in storage cleanup**: Storage cleanup strictly uses safe cache trimming (`pm trim-caches`) and read-only diagnostics; user data is never wiped.
5. **System-critical package lock**: Core Android, input, networking, settings, and active launcher packages are locked against disable/uninstall unless safety conditions are met.
