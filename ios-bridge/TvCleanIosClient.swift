import SwiftUI

struct ConnectedTvDTO: Decodable {
    let host: String
    let port: Int
    let modelName: String
    let manufacturer: String
    let androidVersion: String
    let sdkInt: Int
    let storageUsedKb: Int
    let storageTotalKb: Int
}

struct StatusResponse: Decodable {
    let connected: Bool
    let tv: ConnectedTvDTO?
}

@MainActor
final class TvCleanBridgeViewModel: ObservableObject {
    @Published var bridgeBaseUrl: String = "http://192.168.1.10:3000"
    @Published var tvHost: String = ""
    @Published var pairingPort: String = ""
    @Published var pairingCode: String = ""
    @Published var connectPort: String = "5555"
    @Published var connectedTv: ConnectedTvDTO?
    @Published var feedbackMessage: String?
    @Published var isError: Bool = false
    @Published var isBusy = false

    func refreshStatus() async {
        guard let url = URL(string: "\(bridgeBaseUrl)/api/adb/status") else { return }
        do {
            let (data, _) = try await URLSession.shared.data(from: url)
            let decoded = try JSONDecoder().decode(StatusResponse.self, from: data)
            self.connectedTv = decoded.connected ? decoded.tv : nil
        } catch {
            self.isError = true
            self.feedbackMessage = "Bridge unreachable: \(error.localizedDescription)"
        }
    }

    func pairAndConnect() async {
        isBusy = true
        feedbackMessage = nil
        isError = false
        defer { isBusy = false }

        do {
            if let pPort = Int(pairingPort), pairingCode.count == 6 {
                try await postJson(path: "/api/adb/pair", body: [
                    "host": tvHost,
                    "pairingPort": pPort,
                    "pairingCode": pairingCode
                ])
                pairingCode = ""
            }
            let cPort = Int(connectPort) ?? 5555
            try await postJson(path: "/api/adb/connect", body: [
                "host": tvHost,
                "connectPort": cPort
            ])
            await refreshStatus()
        } catch {
            isError = true
            feedbackMessage = error.localizedDescription
        }
    }

    func runQuickAction(_ action: String, summary: String) async {
        isBusy = true
        feedbackMessage = nil
        isError = false
        defer { isBusy = false }
        do {
            try await postJson(path: "/api/adb/execute", body: [
                "action": action,
                "params": [:]
            ])
            feedbackMessage = summary
        } catch {
            isError = true
            feedbackMessage = error.localizedDescription
        }
    }

    func disconnect() async {
        try? await postJson(path: "/api/adb/disconnect", body: [:])
        connectedTv = nil
    }

    private func postJson(path: String, body: [String: Any]) async throws {
        guard let url = URL(string: "\(bridgeBaseUrl)\(path)") else {
            throw URLError(.badURL)
        }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.setValue("application/json", forHTTPHeaderField: "Content-Type")
        req.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (data, resp) = try await URLSession.shared.data(for: req)
        if let http = resp as? HTTPURLResponse, http.statusCode >= 400 {
            let msg = (try? JSONSerialization.jsonObject(with: data) as? [String: Any])?["error"] as? String
            throw NSError(domain: "TVClean", code: http.statusCode, userInfo: [
                NSLocalizedDescriptionKey: msg ?? "Bridge request failed"
            ])
        }
    }
}

private struct LiquidGlassCard<Content: View>: View {
    @ViewBuilder let content: () -> Content

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            content()
        }
        .padding(20)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 24, style: .continuous)
                .strokeBorder(
                    LinearGradient(
                        colors: [Color.white.opacity(0.28), Color.white.opacity(0.06)],
                        startPoint: .topLeading,
                        endPoint: .bottomTrailing
                    ),
                    lineWidth: 1
                )
        )
        .shadow(color: .black.opacity(0.35), radius: 22, x: 0, y: 12)
    }
}

private struct GlassField: View {
    let label: String
    let placeholder: String
    @Binding var text: String
    var keyboard: UIKeyboardType = .default

    var body: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text(label)
                .font(.caption.weight(.medium))
                .foregroundStyle(.secondary)
            TextField(placeholder, text: $text)
                .keyboardType(keyboard)
                .autocorrectionDisabled()
                .textInputAutocapitalization(.never)
                .padding(.horizontal, 14)
                .padding(.vertical, 12)
                .background(Color.white.opacity(0.06), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(
                    RoundedRectangle(cornerRadius: 14, style: .continuous)
                        .strokeBorder(Color.white.opacity(0.14), lineWidth: 1)
                )
        }
    }
}

struct TvCleanIosHomeView: View {
    @StateObject private var vm = TvCleanBridgeViewModel()
    @State private var showTutorial = true
    @State private var tutorialStep = 0

    private let tutorialSteps: [(title: String, detail: String)] = [
        ("1. Unlock Developer Options", "On your TV, open Settings -> System -> About and click Android TV OS build 7 times until Developer Options unlocks."),
        ("2. Enable USB Debugging", "Open Settings -> System -> Developer options, switch USB debugging ON, and approve the prompt on your TV."),
        ("3. Enable Wireless Debugging", "Right below USB debugging, turn Wireless debugging ON and select Always allow on your home Wi-Fi."),
        ("4. Copy Pairing Code & Port", "Open Wireless debugging to read the IP & Connection Port, then tap Pair device with pairing code for your 6-digit code.")
    ]

    var body: some View {
        NavigationStack {
            ZStack {
                LinearGradient(
                    colors: [Color(red: 0.02, green: 0.04, blue: 0.08), Color(red: 0.04, green: 0.08, blue: 0.16)],
                    startPoint: .topLeading,
                    endPoint: .bottomTrailing
                )
                .ignoresSafeArea()

                RadialGradient(
                    colors: [Color.blue.opacity(0.22), Color.clear],
                    center: .top,
                    startRadius: 20,
                    endRadius: 380
                )
                .ignoresSafeArea()

                ScrollView {
                    VStack(spacing: 18) {
                        if vm.connectedTv == nil {
                            LiquidGlassCard {
                                HStack {
                                    Text("TV Setup Tutorial")
                                        .font(.headline)
                                    Spacer()
                                    Button(showTutorial ? "Hide" : "Show") {
                                        showTutorial.toggle()
                                    }
                                    .font(.caption.weight(.semibold))
                                    .foregroundStyle(.blue)
                                }

                                if showTutorial {
                                    let current = tutorialSteps[tutorialStep]
                                    Text("Step \(tutorialStep + 1) of \(tutorialSteps.count) · \(current.title)")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(.blue)
                                    Text(current.detail)
                                        .font(.subheadline)
                                        .foregroundStyle(.secondary)
                                    HStack(spacing: 10) {
                                        Button("Previous") {
                                            if tutorialStep > 0 { tutorialStep -= 1 }
                                        }
                                        .buttonStyle(.bordered)
                                        .buttonBorderShape(.capsule)
                                        .disabled(tutorialStep == 0)

                                        Spacer()

                                        Button(tutorialStep < tutorialSteps.count - 1 ? "Next Step" : "Ready to Connect") {
                                            if tutorialStep < tutorialSteps.count - 1 {
                                                tutorialStep += 1
                                            } else {
                                                showTutorial = false
                                            }
                                        }
                                        .buttonStyle(.borderedProminent)
                                        .buttonBorderShape(.capsule)
                                    }
                                }
                            }
                        }

                        if let tv = vm.connectedTv {
                            LiquidGlassCard {
                                HStack {
                                    VStack(alignment: .leading, spacing: 4) {
                                        Text("\(tv.manufacturer) \(tv.modelName)")
                                            .font(.title3.weight(.semibold))
                                        Text("Android \(tv.androidVersion) · \(tv.host):\(tv.port)")
                                            .font(.footnote.monospaced())
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Button("Disconnect") {
                                        Task { await vm.disconnect() }
                                    }
                                    .buttonStyle(.bordered)
                                    .buttonBorderShape(.capsule)
                                }

                                if tv.storageTotalKb > 0 {
                                    let usedGb = Double(tv.storageUsedKb) / 1_048_576.0
                                    let totalGb = max(Double(tv.storageTotalKb) / 1_048_576.0, 0.1)
                                    VStack(alignment: .leading, spacing: 6) {
                                        HStack {
                                            Text("Internal Storage")
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                            Spacer()
                                            Text(String(format: "%.1f / %.1f GB", usedGb, totalGb))
                                                .font(.caption.monospaced())
                                        }
                                        ProgressView(value: min(1.0, usedGb / totalGb))
                                            .tint(.blue)
                                    }
                                }

                                HStack(spacing: 10) {
                                    Button("Revert All Ads") {
                                        Task { await vm.runQuickAction("revert_all_ads", summary: "Reverted Private DNS & ad tracking.") }
                                    }
                                    .buttonStyle(.borderedProminent)
                                    .buttonBorderShape(.capsule)

                                    Button("TV Settings") {
                                        Task { await vm.runQuickAction("launch_tv_settings", summary: "Opened Android TV Settings.") }
                                    }
                                    .buttonStyle(.bordered)
                                    .buttonBorderShape(.capsule)
                                }
                            }
                        }

                        LiquidGlassCard {
                            Text("Local TVClean Bridge")
                                .font(.headline)
                            GlassField(
                                label: "Mac / PC / Raspberry Pi Bridge URL",
                                placeholder: "http://192.168.1.10:3000",
                                text: $vm.bridgeBaseUrl,
                                keyboard: .URL
                            )
                        }

                        LiquidGlassCard {
                            Text("Television Wireless Debugging")
                                .font(.headline)
                            GlassField(label: "TV IP Address", placeholder: "192.168.1.45", text: $vm.tvHost)
                            HStack(spacing: 12) {
                                GlassField(label: "Pairing Port (optional)", placeholder: "37419", text: $vm.pairingPort, keyboard: .numberPad)
                                GlassField(label: "6-Digit Code", placeholder: "482910", text: $vm.pairingCode, keyboard: .numberPad)
                            }
                            GlassField(label: "ADB Connection Port", placeholder: "5555", text: $vm.connectPort, keyboard: .numberPad)

                            Button {
                                Task { await vm.pairAndConnect() }
                            } label: {
                                Text(vm.isBusy ? "Connecting..." : "Pair & Connect TV")
                                    .font(.subheadline.weight(.semibold))
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 12)
                            }
                            .buttonStyle(.borderedProminent)
                            .buttonBorderShape(.capsule)
                            .disabled(vm.isBusy || vm.tvHost.isEmpty)
                        }

                        if let message = vm.feedbackMessage {
                            LiquidGlassCard {
                                Text(message)
                                    .font(.subheadline)
                                    .foregroundStyle(vm.isError ? .red : .blue)
                            }
                        }
                    }
                    .padding(20)
                }
            }
            .navigationTitle("TVClean")
            .preferredColorScheme(.dark)
            .task { await vm.refreshStatus() }
        }
    }
}
