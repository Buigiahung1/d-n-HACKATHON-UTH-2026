import ImageIO
import PhotosUI
import Shared
import SwiftUI
import Vision

struct ContentView: View {
    let engine: IosEngine

    @State private var tab = Tab.check
    @State private var history: [CaseFile] = []
    @State private var detail: CaseSelection?
    @State private var target: CaseFile?
    @State private var input = ""
    @State private var photo: PhotosPickerItem?
    @State private var preview: IosQrPreview?
    @State private var previewPhoto: PhotosPickerItem?
    @State private var readingPhoto = false
    @State private var submitting = false
    @State private var message: String?
    @State private var confirmDeleteAll = false

    var body: some View {
        TabView(selection: $tab) {
            NavigationStack {
                Form {
                    if target != nil {
                        Section {
                            Label("Đang bổ sung vào hồ sơ", systemImage: "folder.badge.plus")
                            Button("Tạo hồ sơ mới") { target = nil }
                                .disabled(submitting)
                        }
                    }
                    Section("Tin nhắn, số điện thoại hoặc liên kết") {
                        TextField("Dán nội dung cần kiểm tra", text: $input, axis: .vertical)
                            .lineLimit(3...8)
                        Button("Kiểm tra nội dung") { submit() }
                            .disabled(submitting || input.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                    Section("Mã QR") {
                        PhotosPicker(selection: $photo, matching: .images) {
                            Label("Chọn ảnh QR", systemImage: "qrcode.viewfinder")
                        }
                        .disabled(submitting)
                        if readingPhoto {
                            ProgressView("Đang đọc ảnh")
                        } else if let preview, previewPhoto == photo {
                            LabeledContent("Loại", value: qrLabel(preview.kind))
                            Text(verbatim: preview.text)
                                .textSelection(.enabled)
                            Button("Xác nhận kiểm tra QR") { submit(qr: preview) }
                                .disabled(submitting)
                            Button("Hủy ảnh") { clearPhoto() }
                                .disabled(submitting)
                        }
                    }
                    if submitting {
                        ProgressView("Đang phân tích")
                    }
                    if let message {
                        Text(message).foregroundStyle(.secondary)
                    }
                }
                .navigationTitle("Kiểm tra")
            }
            .tabItem { Label("Kiểm tra", systemImage: "checkmark.shield") }
            .tag(Tab.check)

            NavigationStack {
                Group {
                    if history.isEmpty {
                        ContentUnavailableView("Chưa có hồ sơ", systemImage: "clock")
                    } else {
                        List(history, id: \.caseId) { item in
                            Button { detail = CaseSelection(item: item) } label: {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(riskLabel(item.risk.code)).font(.headline)
                                    Text(item.summary).foregroundStyle(.secondary)
                                }
                            }
                            .buttonStyle(.plain)
                            .disabled(submitting)
                        }
                    }
                }
                .navigationTitle("Lịch sử")
                .toolbar {
                    if !history.isEmpty {
                        Button("Xóa tất cả", role: .destructive) { confirmDeleteAll = true }
                            .disabled(submitting)
                    }
                }
            }
            .tabItem { Label("Lịch sử", systemImage: "clock") }
            .tag(Tab.history)
        }
        .onAppear { refreshHistory() }
        .task(id: photo) { await readPhoto(photo) }
        .sheet(item: $detail) { selection in
            CaseDetailView(item: selection.item, onAppend: {
                target = selection.item
                clearPhoto()
                input = ""
                message = nil
                tab = .check
                detail = nil
            }, onDelete: {
                if engine.delete(caseId: selection.item.caseId) {
                    if target?.caseId == selection.item.caseId { target = nil }
                    refreshHistory()
                    detail = nil
                } else {
                    return false
                }
                return true
            })
        }
        .confirmationDialog("Xóa toàn bộ hồ sơ?", isPresented: $confirmDeleteAll, titleVisibility: .visible) {
            Button("Xóa toàn bộ", role: .destructive) {
                if engine.delete(caseId: nil) {
                    target = nil
                    refreshHistory()
                } else {
                    tab = .check
                    message = "Không thể xóa dữ liệu trên thiết bị."
                }
            }
        }
    }

    private func refreshHistory() {
        history = engine.history()
    }

    private func clearPhoto() {
        photo = nil
        preview = nil
        previewPhoto = nil
        readingPhoto = false
    }

    @MainActor
    private func readPhoto(_ item: PhotosPickerItem?) async {
        preview = nil
        guard let item else {
            readingPhoto = false
            return
        }
        readingPhoto = true
        message = nil
        defer {
            if photo == item { readingPhoto = false }
        }
        do {
            guard let bytes = try await item.loadTransferable(type: Data.self) else {
                throw QrImageError.unreadable
            }
            let text = try await Task.detached(priority: .userInitiated) {
                try decodeQr(bytes)
            }.value
            guard !Task.isCancelled, photo == item else { return }
            preview = engine.previewQr(text: text)
            previewPhoto = item
            if preview == nil { message = "Nội dung mã không được hỗ trợ." }
        } catch {
            guard !Task.isCancelled, photo == item else { return }
            message = (error as? QrImageError)?.message ?? QrImageError.unreadable.message
        }
    }

    private func submit(qr: IosQrPreview? = nil) {
        guard !submitting else { return }
        let caseId = target?.caseId
        let revision = target?.revision ?? 0
        let text = input
        submitting = true
        message = nil
        Task { @MainActor in
            defer { submitting = false }
            do {
                let result: IosCheckResult?
                if let qr {
                    result = try await engine.checkQr(preview: qr, caseId: caseId, revision: revision)
                } else {
                    result = try await engine.checkText(text: text, caseId: caseId, revision: revision)
                }
                if let item = result?.caseFile {
                    target = nil
                    input = ""
                    clearPhoto()
                    refreshHistory()
                    detail = CaseSelection(item: item)
                } else {
                    message = submissionMessage(result?.errorCode)
                }
            } catch {
                message = "Không thể lưu kết quả kiểm tra. Vui lòng thử lại."
            }
        }
    }

    private enum Tab: Hashable { case check, history }
}

private struct CaseSelection: Identifiable {
    let item: CaseFile
    var id: String { item.caseId }
}

private struct CaseDetailView: View {
    let item: CaseFile
    let onAppend: () -> Void
    let onDelete: () -> Bool
    @Environment(\.dismiss) private var dismiss
    @State private var confirmDelete = false
    @State private var deleteFailed = false

    var body: some View {
        NavigationStack {
            List {
                Section(riskLabel(item.risk.code)) { Text(item.summary) }
                Section("Các bước xác minh") {
                    ForEach(Array(item.verificationSteps.enumerated()), id: \.offset) { _, step in
                        Text(step)
                    }
                }
                Section("Dữ kiện") {
                    ForEach(item.evidence, id: \.evidenceId) { evidence in
                        VStack(alignment: .leading, spacing: 5) {
                            Text(evidence.source.name == "QR" ? "Mã QR" : "Nội dung nhập").font(.headline)
                            Text(verbatim: evidence.contentMasked)
                            ForEach(Array(evidence.analysis.signals.enumerated()), id: \.offset) { _, signal in
                                Text(signal.reason).font(.footnote).foregroundStyle(.secondary)
                            }
                        }
                    }
                }
                Section {
                    Button("Bổ sung dữ kiện", action: onAppend)
                    ShareLink(item: ([riskLabel(item.risk.code)] + item.verificationSteps).joined(separator: "\n")) {
                        Label("Chia sẻ hướng dẫn xác minh", systemImage: "square.and.arrow.up")
                    }
                    Button("Xóa hồ sơ", role: .destructive) { confirmDelete = true }
                }
            }
            .navigationTitle("Hồ sơ kiểm tra")
            .toolbar { Button("Đóng") { dismiss() } }
            .confirmationDialog("Xóa hồ sơ này?", isPresented: $confirmDelete, titleVisibility: .visible) {
                Button("Xóa hồ sơ", role: .destructive) { deleteFailed = !onDelete() }
            }
            .alert("Không thể xóa hồ sơ", isPresented: $deleteFailed) {
                Button("Đóng", role: .cancel) {}
            }
        }
    }
}

private func decodeQr(_ data: Data) throws -> String {
    let options: [CFString: Any] = [
        kCGImageSourceCreateThumbnailFromImageAlways: true,
        kCGImageSourceCreateThumbnailWithTransform: true,
        kCGImageSourceThumbnailMaxPixelSize: 2560,
    ]
    guard let source = CGImageSourceCreateWithData(data as CFData, nil),
          let image = CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary) else {
        throw QrImageError.unreadable
    }
    let request = VNDetectBarcodesRequest()
    request.symbologies = [.qr]
    try VNImageRequestHandler(cgImage: image, options: [:]).perform([request])
    let results = request.results ?? []
    if results.count > 1 { throw QrImageError.multiple }
    guard let text = results.first?.payloadStringValue else { throw QrImageError.noCode }
    return text
}

private enum QrImageError: Error {
    case unreadable, noCode, multiple
    var message: String {
        switch self {
        case .unreadable: "Không đọc được ảnh. Hãy chọn ảnh khác."
        case .noCode: "Không tìm thấy mã QR trong ảnh."
        case .multiple: "Ảnh có nhiều mã QR. Hãy chọn ảnh chỉ chứa một mã."
        }
    }
}

private func qrLabel(_ kind: String) -> String {
    switch kind {
    case "LINK": "Liên kết"
    case "PAYMENT": "Thanh toán"
    case "TEXT": "Văn bản"
    default: "Định dạng khác"
    }
}

private func riskLabel(_ risk: String) -> String {
    switch risk {
    case "high": "Nguy cơ cao"
    case "caution": "Cần thận trọng"
    case "no_signal": "Chưa phát hiện dấu hiệu"
    default: "Chưa đủ căn cứ"
    }
}

private func submissionMessage(_ code: String?) -> String {
    switch code {
    case "EMPTY_PAYLOAD": "Hãy nhập nội dung cần kiểm tra."
    case "CASE_NOT_FOUND": "Hồ sơ đã hết hạn hoặc đã bị xóa. Hãy tạo hồ sơ mới."
    case "REVISION_CONFLICT": "Hồ sơ đã thay đổi. Hãy mở lại hồ sơ và thử lại."
    case "STORAGE_ERROR": "Không thể lưu kết quả trên thiết bị."
    default: "Không thể phân tích nội dung. Vui lòng thử lại."
    }
}
