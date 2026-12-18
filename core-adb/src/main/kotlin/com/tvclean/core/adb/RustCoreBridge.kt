package com.tvclean.core.adb

/**
 * JNI bridge into TVClean's native compiled Rust engine (`libtvclean_core.so`).
 * When running inside the Android APK with NDK libs (`arm64-v8a`, `armeabi-v7a`, `x86_64`),
 * packet framing, wire validation, and TV package safety classification execute natively in Rust.
 * Falls back cleanly during headless JVM unit tests if the `.so` binary is absent.
 */
object RustCoreBridge {
    val isNativeLoaded: Boolean = try {
        System.loadLibrary("tvclean_core")
        true
    } catch (_: UnsatisfiedLinkError) {
        false
    }

    @JvmStatic
    external fun nativeEncodePacket(command: Int, arg0: Int, arg1: Int, payload: ByteArray): ByteArray

    @JvmStatic
    external fun nativeDecodeHeader(headerBytes: ByteArray): IntArray

    @JvmStatic
    external fun nativeClassifyPackageRisk(
        packageName: String,
        apkPath: String,
        isDisabled: Boolean
    ): Int
}
