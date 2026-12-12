import CryptoKit
import Foundation
import Security
import Shared

final class PlatformServices: NSObject, IosPlatform {
    private let snapshotURL: URL
    private let key: SymmetricKey

    init(directory: URL) throws {
        var storage = directory
        try FileManager.default.createDirectory(at: storage, withIntermediateDirectories: true)
        var settings = URLResourceValues()
        settings.isExcludedFromBackup = true
        try storage.setResourceValues(settings)
        snapshotURL = storage.appendingPathComponent("cases-v1.json")
        key = try Self.loadKey()
    }

    func loadSnapshot() throws -> String? {
        do {
            return try String(contentsOf: snapshotURL, encoding: .utf8)
        } catch let error as NSError where error.domain == NSCocoaErrorDomain &&
            error.code == NSFileReadNoSuchFileError {
            return nil
        }
    }

    func saveSnapshot(snapshot: String) -> Bool {
        do {
            try Data(snapshot.utf8).write(to: snapshotURL, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
            return true
        } catch {
            return false
        }
    }

    func normalizeNfc(text: String) -> String { text.precomposedStringWithCanonicalMapping }

    func fingerprint(text: String) -> String {
        let code = HMAC<SHA256>.authenticationCode(for: Data(text.utf8), using: key)
        return code.map { String(format: "%02x", $0) }.joined()
    }

    func generateCaseId() -> String { UUID().uuidString.lowercased() }
    func nowMillis() -> Int64 { Int64(Date().timeIntervalSince1970 * 1_000) }

    func webOrigin(url: String) -> String? {
        guard url.rangeOfCharacter(from: .whitespacesAndNewlines.union(.controlCharacters)) == nil,
              let parts = URLComponents(string: url),
              let scheme = parts.scheme?.lowercased(), ["http", "https"].contains(scheme),
              let host = parts.percentEncodedHost, !host.isEmpty,
              !host.contains("%"), host.unicodeScalars.allSatisfy({ $0.isASCII }) else { return nil }
        if let port = parts.port { return "\(scheme)://\(host):\(port)" }
        return "\(scheme)://\(host)"
    }

    private static func loadKey() throws -> SymmetricKey {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: (Bundle.main.bundleIdentifier ?? "com.uth.antiscam.ios") + ".case-hmac",
            kSecAttrAccount as String: "local-v1",
        ]
        var read = query
        read[kSecReturnData as String] = true
        var result: CFTypeRef?
        let status = SecItemCopyMatching(read as CFDictionary, &result)
        if status == errSecSuccess, let data = result as? Data, data.count == 32 {
            return SymmetricKey(data: data)
        }
        guard status == errSecItemNotFound else { throw KeyError.unavailable }
        let key = SymmetricKey(size: .bits256)
        var add = query
        add[kSecValueData as String] = key.withUnsafeBytes { Data($0) }
        add[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        guard SecItemAdd(add as CFDictionary, nil) == errSecSuccess else { throw KeyError.unavailable }
        return key
    }

    private enum KeyError: Error { case unavailable }
}
