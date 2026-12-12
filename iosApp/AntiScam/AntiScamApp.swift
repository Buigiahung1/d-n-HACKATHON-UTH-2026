import SwiftUI
import Shared

@main
struct AntiScamApp: App {
    var body: some Scene {
        WindowGroup { AppContent() }
    }
}

private struct AppContent: View {
    @State private var signedIn = false
    @State private var engine: IosEngine?
    @State private var loadFailed = false
    @State private var attempts = 0

    var body: some View {
        Group {
            if !signedIn {
                AccountView { signedIn = true }
            } else if let engine {
                ContentView(engine: engine, onSignOut: { signedIn = false })
            } else if loadFailed {
                ContentUnavailableView {
                    Label("Không thể mở AntiScam UTH", systemImage: "exclamationmark.circle")
                } description: {
                    Text("Không đọc được mô hình hoặc hồ sơ trên thiết bị.")
                } actions: {
                    Button("Thử lại") { attempts += 1 }
                }
            } else {
                ProgressView("Đang tải bộ phân tích")
            }
        }
        .task(id: attempts) {
            loadFailed = false
            do {
                engine = try await Task.detached(priority: .userInitiated) {
                    let directory = try FileManager.default.url(
                        for: .applicationSupportDirectory, in: .userDomainMask, appropriateFor: nil, create: true
                    ).appendingPathComponent("AntiScam", isDirectory: true)
                    let services = try PlatformServices(directory: directory)
                    guard let model = Bundle.main.url(forResource: "sms-weights", withExtension: "json") else {
                        throw CocoaError(.fileNoSuchFile)
                    }
                    let loaded: IosEngine? = try IosEngineFactory.shared.open(
                        weightsJson: String(contentsOf: model, encoding: .utf8),
                        snapshot: services.loadSnapshot(),
                        platform: services
                    )
                    guard let loaded else { throw CocoaError(.fileReadCorruptFile) }
                    return loaded
                }.value
            } catch {
                loadFailed = true
            }
        }
    }
}
