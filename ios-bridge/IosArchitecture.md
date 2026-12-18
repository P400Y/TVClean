# TVClean Platform Compatibility: Android vs iOS

## Android Phones (Native Standalone Support)
- **How it works**: Install `com.tvclean.app` (`:app`) directly on any Android 8.0+ phone.
- **Discovery & Pairing**: Native `NsdManager` discovers `_adb-tls-pairing._tcp` and `_adb-tls-connect._tcp` services on your local Wi-Fi, pairs over TLS 1.3 + SPAKE2, and opens authenticated ADB TCP sockets directly from the phone.
- **TV Launcher**: Install `com.tvclean.launcher` (`:tvclean-launcher`) directly on Android TV / Google TV.
- **Requirements**: No PC, Mac, or cloud server required.

## iPhone & iPad (iOS Support via PWA + Local Companion Bridge)
- **Why iOS differs**: Apple iOS restricts unprivileged background mDNS, requires Local Network Bonjour entitlements, and App Store guidelines restrict standalone third-party ADB device-debugging utilities from shipping raw shell/package-removal ADB tools directly on iOS.
- **How TVClean works on iOS today**:
  1. **Safari / Add to Home Screen (PWA)**: Run the TVClean Node.js server (`npm run dev` or `npm start`) on a Mac, Windows PC, or Raspberry Pi on the same home Wi-Fi, open it in Safari on your iPhone/iPad, and tap **Share -> Add to Home Screen**.
  2. **Native SwiftUI Companion (`ios-bridge/TvCleanIosClient.swift`)**: Connects over your home Wi-Fi (`NSAllowsLocalNetworking`) to the same local TVClean bridge using `Info.plist` Local Network permissions.
