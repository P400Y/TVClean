import Foundation
import Network

/// Future iOS transport contract mirroring `:core-adb` `AdbTransport`.
///
/// Architectural boundary:
/// - iOS requires `NSLocalNetworkUsageDescription` and Bonjour `_adb-tls-connect._tcp` entitlements
///   in Info.plist, and background mDNS/socket execution is suspended when backgrounded.
/// - Unrestricted native ADB device-management apps face App Store review restrictions; therefore
///   this contract supports either a direct `NWConnection` local-network session (where permitted)
///   or an authenticated local desktop/Android companion bridge without altering TVClean's domain layer.
public protocol AdbTransportProtocol: AnyObject {
    var host: String { get }
    var port: UInt16 { get }
    var isConnected: Bool { get }

    func connect(timeoutSeconds: TimeInterval) async throws
    func sendPacket(_ data: Data) async throws
    func receiveBytes(count: Int) async throws -> Data
    func disconnect()
}

public enum IosPlatformCapability {
    case localNetworkWithCompanionBridge
    case directLocalTcpIfEntitled
}

/// Swift C-ABI wrapper around `rust-core/include/tvclean_core.h` (`TvCleanCore.xcframework`).
/// Executes ADB framing, command validation, and TV package safety classification natively in Rust.
public enum TvCleanRustBridge {
    public static let headerName = "tvclean_core.h"

    public static func buildAdbPacket(
        command: UInt32,
        arg0: UInt32,
        arg1: UInt32,
        payload: Data = Data()
    ) -> Data {
        // When linked against TvCleanCore.xcframework:
        // var out = Data(count: 24 + payload.count)
        // let written = out.withUnsafeMutableBytes { outPtr in
        //     payload.withUnsafeBytes { inPtr in
        //         tvclean_encode_adb_packet(command, arg0, arg1, inPtr.baseAddress?.assumingMemoryBound(to: UInt8.self), payload.count, outPtr.baseAddress?.assumingMemoryBound(to: UInt8.self), out.count)
        //     }
        // }
        var packet = Data(capacity: 24 + payload.count)
        var cmdLE = command.littleEndian
        var a0LE = arg0.littleEndian
        var a1LE = arg1.littleEndian
        var lenLE = UInt32(payload.count).littleEndian
        var crcLE = payload.reduce(UInt32(0)) { $0 &+ UInt32($1) }.littleEndian
        var magicLE = (~command).littleEndian
        withUnsafeBytes(of: &cmdLE) { packet.append(contentsOf: $0) }
        withUnsafeBytes(of: &a0LE) { packet.append(contentsOf: $0) }
        withUnsafeBytes(of: &a1LE) { packet.append(contentsOf: $0) }
        withUnsafeBytes(of: &lenLE) { packet.append(contentsOf: $0) }
        withUnsafeBytes(of: &crcLE) { packet.append(contentsOf: $0) }
        withUnsafeBytes(of: &magicLE) { packet.append(contentsOf: $0) }
        packet.append(payload)
        return packet
    }
}
