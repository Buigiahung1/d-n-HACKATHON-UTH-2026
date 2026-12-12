import ImageIO
import PhotosUI
import Shared
import SwiftUI
import UIKit
import Vision

struct ContentView: View {
    let engine: IosEngine
    let onSignOut: () -> Void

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
    @State private var confirmPaste = false
    @State private var showSamples = false
    @State private var photoPickerPresented = false
    @State private var cameraPresented = false
    @State private var infoPage: GuardInfo?
    @State private var historyHighOnly = false
    @State private var alertsHighOnly = false
    @AppStorage("seen-alert-cases-v1") private var seenAlerts = ""
    @FocusState private var editing: Bool


    var body: some View {
        VStack(spacing: 0) {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    switch tab {
                    case .check:
                        if let target { appendScreen(target) }
                        else { checkScreen }
                    case .alerts: feed(isAlert: true)
                    case .history: feed(isAlert: false)
                    case .settings: settingsScreen
                    }
                    if submitting { ProgressView("Đang phân tích…") }
                    if target == nil, let message { GuardHint(text: message, icon: "exclamationmark.circle") }
                }
                .padding(20)
                .frame(maxWidth: 600)
                .frame(maxWidth: .infinity)
            }
            .id(target?.caseId)
            .scrollDismissesKeyboard(.interactively)
            if !editing { tabBar }
        }
        .foregroundStyle(GuardUI.ink)
        .background(GuardUI.paper.ignoresSafeArea())
        .tint(GuardUI.blue)
        .photosPicker(isPresented: $photoPickerPresented, selection: $photo, matching: .images)
        .fullScreenCover(isPresented: $cameraPresented) {
            GuardCamera { data in
                cameraPresented = false
                if let data { Task { await readCapturedQr(data) } }
            }.ignoresSafeArea()
        }
        .sheet(item: $infoPage) { page in
            NavigationStack {
                ScrollView {
                    VStack(alignment: .leading, spacing: 14) {
                        ForEach(page.paragraphs, id: \.self) { paragraph in
                            GuardCard { Text(paragraph) }
                        }
                        if page == .news, let url = URL(string: "https://bocongan.gov.vn") {
                            Link(destination: url) { Label("Cổng thông tin Bộ Công an", systemImage: "link") }
                        }
                    }
                    .padding(20)
                }
                .background(GuardUI.paper.ignoresSafeArea())
                .foregroundStyle(GuardUI.ink)
                .navigationTitle(page.rawValue)
                .navigationBarTitleDisplayMode(.inline)
                .toolbar { Button("Đóng") { infoPage = nil } }
            }
        }
        .sheet(isPresented: $showSamples) {
            NavigationStack {
                ScrollView {
                    VStack(spacing: 12) {
                        sample("Yêu cầu gửi mã OTP", "Tài khoản sắp bị khóa. Gửi mã OTP để xác minh ngay.")
                        sample("Yêu cầu chuyển tiền", "Vui lòng chuyển tiền ngay để nhận phần thưởng.")
                        sample("Kiểm tra liên kết", "https://example.test")
                    }.padding(20)
                }
                .foregroundStyle(GuardUI.ink)
                .background(GuardUI.paper.ignoresSafeArea())
                .navigationTitle("Chọn mẫu kiểm tra")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar { Button("Hủy") { showSamples = false } }
            }
        }
        .onAppear { refreshHistory() }
        .task(id: photo) { await readPhoto(photo) }
        .alert("Đọc nội dung đã sao chép?", isPresented: $confirmPaste) {
            Button("Hủy", role: .cancel) {}
            Button("Cho phép dán") { pasteEvidence() }
        } message: {
            Text("AntiScam UTH chỉ đọc nội dung hiện có trong bộ nhớ tạm. Bạn có thể xem và sửa nội dung trước khi phân tích.")
        }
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
            }, duplicateEvidence: selection.duplicateEvidence)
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

    private var tabBar: some View {
        HStack(spacing: 2) {
            ForEach(Tab.allCases, id: \.self) { item in
                Button {
                    tab = item
                    message = nil
                } label: {
                    VStack(spacing: 4) {
                        Image(systemName: item.icon).font(.system(size: 18)).accessibilityHidden(true)
                        Text(item.rawValue).font(.caption2.weight(tab == item ? .bold : .medium))
                    }
                    .frame(maxWidth: .infinity, minHeight: 50)
                    .foregroundStyle(tab == item ? GuardUI.blue : GuardUI.muted)
                    .background(tab == item ? GuardUI.selected : .clear, in: Capsule())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(tab == item ? .isSelected : [])
                .disabled(submitting)
            }
        }
        .padding(5)
        .background(GuardUI.surface, in: Capsule())
        .overlay(Capsule().strokeBorder(GuardUI.border))
        .padding(.horizontal, 12)
        .padding(.bottom, 5)
    }

    private var checkScreen: some View {
        Group {
            HStack(spacing: 9) {
                Image(systemName: "checkmark.shield.fill").foregroundStyle(GuardUI.blue).accessibilityHidden(true)
                (Text("AntiScam ") + Text("UTH").foregroundColor(GuardUI.blue))
                    .font(.title3.weight(.bold))
                Spacer()
                Button { infoPage = .about } label: {
                    Image(systemName: "info.circle").frame(width: 44, height: 44)
                }
                .accessibilityLabel("Giới thiệu AntiScam UTH")
            }
            GuardHero(title: "Kiểm tra thủ công", caption: "Xử lý trên thiết bị") { infoPage = .help }

            Text("Kiểm tra nhanh").font(.headline).accessibilityAddTraits(.isHeader)
            evidenceEditor
            if readingPhoto {
                ProgressView("Đang đọc ảnh QR…")
            } else if let preview, previewPhoto == photo {
                qrConfirmation(preview)
            } else if !hasInput {
                Button("Chọn mẫu kiểm tra") { editing = false; showSamples = true }
                    .buttonStyle(GuardButton())
            } else {
                Button("Phân tích ngay") { editing = false; submit() }
                    .buttonStyle(GuardButton())
                    .disabled(submitting)
            }
            Label("Nội dung được xử lý trên thiết bị", systemImage: "checkmark.shield")
                .font(.footnote).foregroundStyle(GuardUI.muted)
                .frame(maxWidth: .infinity)
            HStack {
                Text("Cảnh báo gần đây").font(.headline)
                Spacer()
                Button("Xem tất cả") { editing = false; tab = .alerts }
                    .font(.footnote.weight(.semibold))
            }
            .padding(.top, 10)
            if let item = alerts.first { caseCard(item, isAlert: true) }
            else { GuardHint(text: "Cảnh báo từ nội dung đã kiểm tra sẽ xuất hiện ở đây.", icon: "bell") }
        }
    }

    private var hasInput: Bool {
        !input.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }

    private func appendScreen(_ item: CaseFile) -> some View {
        Group {
            Text("Bổ sung dữ kiện").font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
            GuardCard {
                Text("Hồ sơ đang bổ sung").font(.footnote).foregroundStyle(GuardUI.muted)
                Text(item.summary).font(.headline)
                Text("\(item.evidence.count) dữ kiện đã lưu").font(.footnote).foregroundStyle(GuardUI.muted)
            }
            GuardHint(text: "Trong app Tin nhắn, nhấn giữ tin cần kiểm tra và chọn Sao chép. Quay lại đây, chọn Dán nội dung và xác nhận.", icon: "message")
            evidenceEditor
            if let message { GuardHint(text: message, icon: "exclamationmark.circle") }
            if readingPhoto {
                ProgressView("Đang đọc ảnh QR…")
            } else if let preview, previewPhoto == photo {
                qrConfirmation(preview)
            } else {
                Button("Lưu dữ kiện") { editing = false; submit() }
                    .buttonStyle(GuardButton())
                    .disabled(!hasInput || submitting)
            }
            Button("Quay về hồ sơ") {
                target = nil
                input = ""
                message = nil
                clearPhoto()
                openCase(item)
            }
            .buttonStyle(GuardButton(primary: false))
            .disabled(submitting || readingPhoto)
        }
    }

    private var evidenceEditor: some View {
        GuardCard {
            ZStack(alignment: .topLeading) {
                if input.isEmpty {
                    Text("Nhập tin nhắn, đường dẫn hoặc số điện thoại cần kiểm tra…")
                        .foregroundStyle(GuardUI.muted)
                        .padding(.top, 8).padding(.horizontal, 4)
                        .allowsHitTesting(false).accessibilityHidden(true)
                }
                TextEditor(text: $input)
                    .scrollContentBackground(.hidden)
                    .frame(minHeight: 82, maxHeight: 105)
                    .focused($editing)
                    .disabled(submitting)
                    .accessibilityLabel("Nội dung cần kiểm tra")
            }
            HStack {
                Button {
                    editing = false
                    confirmPaste = true
                } label: {
                    Label("Dán nội dung", systemImage: "clipboard").frame(minHeight: 44)
                }
                Spacer()
                Menu {
                    Button("Chọn ảnh QR", systemImage: "photo") {
                        editing = false
                        photoPickerPresented = true
                    }
                    if UIImagePickerController.isSourceTypeAvailable(.camera) {
                        Button("Chụp mã QR", systemImage: "camera") {
                            editing = false
                            clearPhoto()
                            cameraPresented = true
                        }
                    }
                } label: {
                    Label("Ảnh QR", systemImage: "qrcode.viewfinder").frame(minHeight: 44)
                }
            }
            .font(.subheadline.weight(.semibold))
            .disabled(submitting || readingPhoto)
        }
    }

    private func qrConfirmation(_ preview: IosQrPreview) -> some View {
        Group {
            Text("Xác nhận thông tin").font(.title2.bold()).accessibilityAddTraits(.isHeader)
            GuardCard {
                Label(qrLabel(preview.kind), systemImage: "qrcode.viewfinder").font(.headline)
                Text(verbatim: preview.text).textSelection(.enabled).foregroundStyle(GuardUI.muted)
            }
            GuardHint(text: "Kiểm tra QR không thực hiện giao dịch. Hãy đối chiếu người nhận trước khi thanh toán.")
            Button(target == nil ? "Kiểm tra thông tin QR" : "Lưu dữ kiện QR") { submit(qr: preview) }
                .buttonStyle(GuardButton()).disabled(submitting)
            Button("Hủy") { clearPhoto() }.buttonStyle(GuardButton(primary: false)).disabled(submitting)
        }
    }

    private func sample(_ title: String, _ value: String) -> some View {
        GuardRow(title: title, subtitle: value, icon: "text.bubble") {
            clearPhoto()
            input = value
            showSamples = false
        }
    }

    private var alerts: [CaseFile] {
        history.filter { $0.risk.code == "high" || $0.risk.code == "caution" }
    }

    private func feed(isAlert: Bool) -> some View {
        let highOnly = isAlert ? alertsHighOnly : historyHighOnly
        let source = isAlert ? alerts : history
        let items = highOnly ? source.filter { $0.risk.code == "high" } : source
        return VStack(alignment: .leading, spacing: 14) {
            Text(isAlert ? "Cảnh báo" : "Lịch sử hồ sơ").font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
            Text(isAlert ? "Xem dấu hiệu đáng ngờ từ nội dung bạn đã kiểm tra." : "Mở lại kết quả và các bước xác minh.")
                .font(.subheadline).foregroundStyle(GuardUI.muted)
            Button {
                if isAlert { alertsHighOnly.toggle() } else { historyHighOnly.toggle() }
            } label: {
                Label("Chỉ xem nguy cơ cao", systemImage: highOnly ? "checkmark.circle.fill" : "line.3.horizontal.decrease")
                    .font(.footnote.weight(.semibold))
                    .padding(.horizontal, 12).frame(minHeight: 44)
                    .background(highOnly ? GuardUI.selected : GuardUI.surface, in: Capsule())
            }
            .accessibilityAddTraits(highOnly ? .isSelected : [])
            if items.isEmpty {
                GuardHint(text: isAlert ? "Chưa có cảnh báo phù hợp." : "Chưa có hồ sơ phù hợp.")
            } else {
                ForEach(items, id: \.caseId) { item in caseCard(item, isAlert: isAlert) }
            }
            if isAlert {
                GuardRow(title: "Bản tin phòng tránh", subtitle: "Xem nguồn chính thức", icon: "link") { infoPage = .news }
            }
        }
    }

    private func caseCard(_ item: CaseFile, isAlert: Bool) -> some View {
        Button { openCase(item) } label: {
            GuardCard {
                HStack {
                    RiskPill(code: item.risk.code)
                    Spacer()
                    if isAlert && !seenAlerts.split(separator: "|").contains(Substring(item.caseId)) {
                        Text("Chưa xem").font(.caption.weight(.semibold)).foregroundStyle(GuardUI.blue)
                    }
                }
                HStack {
                    Text(item.summary).font(.subheadline.weight(.semibold))
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(GuardUI.muted).accessibilityHidden(true)
                }
                Text(Date(timeIntervalSince1970: Double(item.updatedAtMillis) / 1000).formatted(date: .abbreviated, time: .shortened))
                    .font(.footnote).foregroundStyle(GuardUI.muted)
            }
        }
        .buttonStyle(.plain)
        .disabled(submitting)
    }

    private var settingsScreen: some View {
        Group {
            Text("Cài đặt").font(.largeTitle.bold()).accessibilityAddTraits(.isHeader)
            Text("Bạn quyết định nội dung được kiểm tra.").foregroundStyle(GuardUI.muted)
            GuardRow(title: "Nhập tin nhắn từ iPhone", subtitle: "Cách sao chép và cho phép dán", icon: "message") { infoPage = .messages }
            GuardRow(title: "Cách kiểm tra", subtitle: "Tin nhắn, liên kết và ảnh QR", icon: "info.circle") { infoPage = .help }
            GuardRow(title: "Bản tin phòng tránh", subtitle: "Nguồn thông tin chính thức", icon: "link") { infoPage = .news }
            GuardRow(title: "Quyền riêng tư", subtitle: "Cách lưu và xóa hồ sơ", icon: "lock.shield") { infoPage = .privacy }
            GuardRow(title: "Giới thiệu AntiScam UTH", subtitle: "PhanTom UTH", icon: "house") { infoPage = .about }
            if !history.isEmpty {
                Button("Xóa toàn bộ dữ liệu kiểm tra", role: .destructive) { confirmDeleteAll = true }
                    .frame(minHeight: 44)
                    .disabled(submitting)
            }
            Button("Đăng xuất", action: onSignOut)
                .buttonStyle(GuardButton(primary: false))
                .disabled(submitting)
        }
    }

    private func refreshHistory() {
        history = engine.history()
        let ids = Set(history.map(\.caseId))
        seenAlerts = seenAlerts.split(separator: "|").map(String.init).filter { ids.contains($0) }.joined(separator: "|")
    }

    private func openCase(_ item: CaseFile, duplicateEvidence: Bool = false) {
        var seen = Set(seenAlerts.split(separator: "|").map(String.init))
        seen.insert(item.caseId)
        seenAlerts = seen.sorted().joined(separator: "|")
        editing = false
        detail = CaseSelection(item: item, duplicateEvidence: duplicateEvidence)
    }

    private func pasteEvidence() {
        guard !submitting && !readingPhoto else { return }
        guard let copied = UIPasteboard.general.string,
              !copied.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            message = "Không nhận được văn bản. Hãy kiểm tra đã sao chép tin nhắn và cho phép dán khi iOS hỏi."
            return
        }
        clearPhoto()
        input = copied
        message = nil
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

    @MainActor
    private func readCapturedQr(_ data: Data) async {
        readingPhoto = true
        message = nil
        defer { readingPhoto = false }
        do {
            let text = try await Task.detached(priority: .userInitiated) { try decodeQr(data) }.value
            preview = engine.previewQr(text: text)
            if preview == nil { message = "Nội dung mã không được hỗ trợ." }
        } catch {
            message = (error as? QrImageError)?.message ?? QrImageError.unreadable.message
        }
    }

    private func submit(qr: IosQrPreview? = nil) {
        guard !submitting, qr != nil || hasInput else { return }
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
                    openCase(item, duplicateEvidence: caseId != nil && item.revision == revision)
                } else {
                    message = submissionMessage(result?.errorCode)
                }
            } catch {
                message = "Không thể lưu kết quả kiểm tra. Vui lòng thử lại."
            }
        }
    }

    private enum Tab: String, CaseIterable {
        case check = "Kiểm tra", alerts = "Cảnh báo", history = "Lịch sử", settings = "Cài đặt"

        var icon: String {
            switch self {
            case .check: "house"
            case .alerts: "bell"
            case .history: "clock"
            case .settings: "slider.horizontal.3"
            }
        }
    }
}

private struct CaseSelection: Identifiable {
    let item: CaseFile
    let duplicateEvidence: Bool
    var id: String { item.caseId }
}

private struct CaseDetailView: View {
    let item: CaseFile
    let onAppend: () -> Void
    let onDelete: () -> Bool
    let duplicateEvidence: Bool
    @Environment(\.dismiss) private var dismiss
    @State private var confirmDelete = false
    @State private var deleteFailed = false
    @State private var previewShare = false

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 15) {
                    VStack(alignment: .leading, spacing: 10) {
                        RiskPill(code: item.risk.code)
                        Text(item.summary).font(.title2.bold()).accessibilityAddTraits(.isHeader)
                        Text("Phiên bản \(item.revision) · \(item.evidence.count) dữ kiện")
                            .font(.footnote).foregroundStyle(GuardUI.muted)
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .padding(16)
                    .background(riskInk(item.risk.code).opacity(0.12), in: RoundedRectangle(cornerRadius: 18))

                    if duplicateEvidence {
                        GuardHint(text: "Nội dung này đã có trong hồ sơ.", icon: "checkmark.circle")
                    }

                    if item.evidence.contains(where: { !$0.analysis.signals.isEmpty }) {
                        Text("Vì sao nội dung này đáng ngờ?").font(.headline).accessibilityAddTraits(.isHeader)
                        GuardCard {
                            ForEach(item.evidence, id: \.evidenceId) { evidence in
                                ForEach(Array(evidence.analysis.signals.enumerated()), id: \.offset) { _, signal in
                                    Label {
                                        VStack(alignment: .leading, spacing: 5) {
                                            Text(signal.reason).font(.subheadline.weight(.semibold))
                                            Text(verbatim: signal.excerptMasked).font(.footnote).foregroundStyle(GuardUI.muted)
                                        }
                                    } icon: {
                                        Image(systemName: "exclamationmark.bubble").foregroundStyle(riskInk(item.risk.code))
                                    }
                                }
                            }
                        }
                    }
                    Text("Bạn nên làm gì?").font(.headline).accessibilityAddTraits(.isHeader)
                    ForEach(Array(item.verificationSteps.enumerated()), id: \.offset) { _, step in
                        Text(step).foregroundStyle(GuardUI.muted)
                    }
                    DisclosureGroup("Dữ kiện đã lưu") {
                        ForEach(item.evidence, id: \.evidenceId) { evidence in
                            GuardCard {
                                Text(evidence.source.name == "QR" ? "Mã QR" : "Nội dung nhập").font(.headline)
                                Text(verbatim: evidence.contentMasked)
                            }
                        }
                    }
                    Button("Chia sẻ cảnh báo") { previewShare = true }.buttonStyle(GuardButton())
                    Button("Bổ sung dữ kiện", action: onAppend).buttonStyle(GuardButton(primary: false))
                    Button("Xóa hồ sơ", role: .destructive) { confirmDelete = true }.frame(minHeight: 44)
                }
                .padding(20)
                .frame(maxWidth: 600)
                .frame(maxWidth: .infinity)
            }
            .foregroundStyle(GuardUI.ink)
            .background(GuardUI.paper.ignoresSafeArea())
            .tint(GuardUI.blue)
            .navigationTitle("Kết quả phân tích")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { Button("Đóng") { dismiss() } }
            .sheet(isPresented: $previewShare) {
                let content = ([riskLabel(item.risk.code)] + item.verificationSteps).joined(separator: "\n")
                NavigationStack {
                    ScrollView {
                        VStack(spacing: 16) {
                            GuardCard { Text(content) }
                            GuardHint(text: "Bản chia sẻ chỉ chứa mức cảnh báo và hướng dẫn xác minh.")
                            ShareLink(item: content) { Text("Chọn ứng dụng") }.buttonStyle(GuardButton())
                        }.padding(20)
                    }
                    .background(GuardUI.paper.ignoresSafeArea())
                    .foregroundStyle(GuardUI.ink)
                    .navigationTitle("Xem trước cảnh báo")
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar { Button("Hủy") { previewShare = false } }
                }
            }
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

func riskLabel(_ risk: String) -> String {
    switch risk {
    case "high": "Nguy cơ cao"
    case "caution": "Cần thận trọng"
    case "no_signal": "Chưa thấy dấu hiệu"
    default: "Chưa đủ dữ kiện"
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
