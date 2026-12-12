import SwiftUI
import UIKit

enum GuardUI {
    static let paper = color(0xF2F5F9, 0x101827)
    static let surface = color(0xFFFFFF, 0x19263A)
    static let ink = color(0x10213E, 0xE9F1FD)
    static let muted = color(0x526889, 0xAFBED4)
    static let border = color(0xD8E2F1, 0x334863)
    static let blue = color(0x1554E8, 0x93B7FF)
    static let selected = color(0xE1EFFA, 0x263D5C)
    static let primary = LinearGradient(colors: [color(0x2465E8), color(0x1A46BD)], startPoint: .leading, endPoint: .trailing)

    static func color(_ light: Int, _ dark: Int? = nil) -> Color {
        Color(uiColor: UIColor { traits in
            let hex = traits.userInterfaceStyle == .dark ? dark ?? light : light
            return UIColor(
                red: CGFloat((hex >> 16) & 255) / 255, green: CGFloat((hex >> 8) & 255) / 255,
                blue: CGFloat(hex & 255) / 255, alpha: 1
            )
        })
    }
}

struct GuardCard<Content: View>: View {
    @ViewBuilder let content: Content

    var body: some View {
        VStack(alignment: .leading, spacing: 10) { content }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(16)
            .background(GuardUI.surface, in: RoundedRectangle(cornerRadius: 18))
            .overlay(RoundedRectangle(cornerRadius: 18).strokeBorder(GuardUI.border))
    }
}

struct GuardButton: ButtonStyle {
    @Environment(\.isEnabled) var enabled
    var primary = true

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.subheadline.weight(.semibold))
            .frame(maxWidth: .infinity, minHeight: 48)
            .padding(.horizontal, 12)
            .foregroundStyle(primary ? Color.white : GuardUI.blue)
            .background {
                if primary {
                    RoundedRectangle(cornerRadius: 18).fill(GuardUI.primary)
                } else {
                    RoundedRectangle(cornerRadius: 18).fill(GuardUI.surface)
                }
            }
            .overlay {
                if !primary { RoundedRectangle(cornerRadius: 18).strokeBorder(GuardUI.border) }
            }
            .opacity(enabled ? (configuration.isPressed ? 0.75 : 1) : 0.5)
    }
}

struct GuardHero: View {
    let title: String
    let caption: String
    var action: (() -> Void)?

    var body: some View {
        VStack(alignment: .leading, spacing: 9) {
            Text(caption.uppercased()).font(.caption2.weight(.bold)).tracking(1)
                .foregroundStyle(Color(red: 0.72, green: 0.86, blue: 0.98))
            Text(title).font(.title3.weight(.bold)).accessibilityAddTraits(.isHeader)
            if let action {
                Button(action: action) {
                    Label("Cách kiểm tra", systemImage: "chevron.right")
                        .labelStyle(.titleAndIcon)
                        .font(.footnote.weight(.semibold))
                        .padding(.horizontal, 12)
                        .frame(minHeight: 44)
                        .background(.white.opacity(0.13), in: Capsule())
                        .overlay(Capsule().strokeBorder(.white.opacity(0.85)))
                }
                .buttonStyle(.plain)
            }
        }
        .foregroundStyle(.white)
        .frame(maxWidth: .infinity, minHeight: 116, alignment: .leading)
        .padding(20)
        .background {
            LinearGradient(colors: [GuardUI.color(0x0A1930), GuardUI.color(0x163D7A), GuardUI.color(0x128597)],
                           startPoint: .topLeading, endPoint: .bottomTrailing)
        }
        .overlay(alignment: .trailing) {
            ZStack {
                ForEach([56, 86, 118, 152], id: \.self) { diameter in
                    Circle().strokeBorder(.mint.opacity(0.23)).frame(width: CGFloat(diameter), height: CGFloat(diameter))
                }
                Image(systemName: "checkmark.shield").font(.system(size: 36)).foregroundStyle(.mint)
            }
            .offset(x: 20)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
        }
        .clipShape(RoundedRectangle(cornerRadius: 20))
    }
}

struct GuardRow: View {
    let title: String
    let subtitle: String
    let icon: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            GuardCard {
                HStack(spacing: 12) {
                    Image(systemName: icon)
                        .font(.headline).foregroundStyle(GuardUI.blue)
                        .frame(width: 44, height: 44)
                        .background(GuardUI.selected, in: RoundedRectangle(cornerRadius: 14))
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 4) {
                        Text(title).font(.subheadline.weight(.semibold))
                        Text(subtitle).font(.footnote).foregroundStyle(GuardUI.muted)
                    }
                    Spacer()
                    Image(systemName: "chevron.right").foregroundStyle(GuardUI.muted).accessibilityHidden(true)
                }
            }
        }
        .buttonStyle(.plain)
    }
}

struct GuardHint: View {
    let text: String
    var icon = "info.circle"

    var body: some View {
        Label(text, systemImage: icon)
            .font(.footnote)
            .foregroundStyle(GuardUI.muted)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(14)
            .background(GuardUI.selected, in: RoundedRectangle(cornerRadius: 15))
    }
}

struct RiskPill: View {
    let code: String

    var body: some View {
        Label(riskLabel(code), systemImage: code == "high" || code == "caution" ? "exclamationmark.triangle" : "shield")
            .font(.caption.weight(.semibold))
            .foregroundStyle(riskInk(code))
            .padding(.horizontal, 10).padding(.vertical, 6)
            .background(riskInk(code).opacity(0.10), in: RoundedRectangle(cornerRadius: 9))
    }
}

func riskInk(_ code: String) -> Color {
    switch code {
    case "high": GuardUI.color(0xBA1B26, 0xFFAFB4)
    case "caution": GuardUI.color(0x925100, 0xFACC81)
    case "no_signal": GuardUI.color(0x087561, 0x84E3CC)
    default: GuardUI.muted
    }
}

enum GuardInfo: String, Identifiable {
    case help = "Cách kiểm tra"
    case messages = "Nhập tin nhắn từ iPhone"
    case privacy = "Quyền riêng tư"
    case news = "Bản tin phòng tránh"
    case about = "Giới thiệu AntiScam UTH"

    var id: String { rawValue }
    var paragraphs: [String] {
        switch self {
        case .help:
            ["Dán nội dung đáng ngờ và chọn Phân tích ngay. Với QR, chọn ảnh rồi xác nhận dữ kiện đã đọc.",
             "Đọc dấu hiệu và các bước xác minh. Bạn có thể bổ sung nội dung vào hồ sơ từ Lịch sử."]
        case .messages:
            ["Trong app Tin nhắn, nhấn giữ tin nhắn và chọn Sao chép.",
             "Mở tab Kiểm tra hoặc mở hồ sơ và chọn Bổ sung dữ kiện. Chọn Dán nội dung, xác nhận rồi xem lại nội dung trước khi lưu.",
             "iOS không cấp quyền cho AntiScam UTH đọc hoặc đồng bộ toàn bộ hộp thư."]
        case .privacy:
            ["App xử lý nội dung trên iPhone. Hồ sơ giữ dữ kiện đã che và kết quả kiểm tra.",
             "Bạn có thể xóa từng hồ sơ hoặc xóa toàn bộ trong Cài đặt."]
        case .news:
            ["Xem thông tin và ngày đăng tại trang nguồn chính thức."]
        case .about:
            ["AntiScam UTH · PhanTom UTH", "Kiểm tra trước khi tin."]
        }
    }
}

struct GuardCamera: UIViewControllerRepresentable {
    let onCapture: (Data?) -> Void

    func makeCoordinator() -> Coordinator { Coordinator(onCapture: onCapture) }

    func makeUIViewController(context: Context) -> UIImagePickerController {
        let picker = UIImagePickerController()
        picker.sourceType = .camera
        picker.delegate = context.coordinator
        return picker
    }

    func updateUIViewController(_ uiViewController: UIImagePickerController, context: Context) {}

    final class Coordinator: NSObject, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
        let onCapture: (Data?) -> Void

        init(onCapture: @escaping (Data?) -> Void) { self.onCapture = onCapture }

        func imagePickerControllerDidCancel(_ picker: UIImagePickerController) { onCapture(nil) }

        func imagePickerController(
            _ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]
        ) {
            onCapture((info[.originalImage] as? UIImage)?.jpegData(compressionQuality: 0.92))
        }
    }
}
