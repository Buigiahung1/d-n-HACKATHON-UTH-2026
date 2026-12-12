import SwiftUI

struct AccountView: View {
    let onSignIn: () -> Void

    @State private var registering = false
    @State private var email = ""
    @State private var password = ""
    @State private var confirmation = ""
    @State private var error: String?
    @State private var registered = false

    private var title: String { registering ? "Đăng ký" : "Đăng nhập" }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                HStack(spacing: 8) {
                    Image("uth-brand")
                        .resizable().scaledToFit()
                        .frame(width: 34, height: 34)
                        .clipShape(Circle())
                        .accessibilityHidden(true)
                    Text("AntiScam ") + Text("UTH").foregroundColor(GuardUI.blue)
                }
                .font(.headline)
                .padding(.bottom, 14)

                Text(title)
                    .font(.largeTitle.bold())
                    .accessibilityAddTraits(.isHeader)
                Text("Tài khoản mẫu · Chỉ dùng thông tin thử.")
                    .font(.footnote)
                    .foregroundStyle(GuardUI.muted)

                VStack(alignment: .leading, spacing: 12) {
                    accountField("Email") {
                        TextField("Nhập địa chỉ email", text: $email)
                            .keyboardType(.emailAddress)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .accessibilityLabel("Email")
                            .padding(.horizontal, 14)
                            .frame(minHeight: 48)
                    }
                    accountField("Mật khẩu") {
                        AccountPasswordField(title: "Mật khẩu", value: $password)
                            .id(registering)
                    }
                    if registering {
                        accountField("Xác nhận mật khẩu") {
                            AccountPasswordField(title: "Xác nhận mật khẩu", value: $confirmation)
                        }
                    }
                }

                if let error {
                    Text(error).font(.footnote).foregroundStyle(.red)
                } else if registered {
                    Text("Đăng ký mẫu thành công. Hãy nhập lại mật khẩu để đăng nhập.")
                        .font(.footnote).foregroundStyle(GuardUI.blue)
                }

                VStack(spacing: 8) {
                    Button(title, action: submit)
                        .buttonStyle(GuardButton())
                    Button(registering ? "Đã có tài khoản? Đăng nhập" : "Tạo tài khoản") {
                        switchScreen(registering: !registering)
                    }
                    .buttonStyle(GuardButton(primary: false))
                }
            }
            .frame(maxWidth: 420, alignment: .leading)
            .padding(.horizontal, 20)
            .padding(.vertical, 28)
            .frame(maxWidth: .infinity)
        }
        .scrollDismissesKeyboard(.interactively)
        .background(GuardUI.paper.ignoresSafeArea())
        .foregroundStyle(GuardUI.ink)
        .tint(GuardUI.blue)
    }

    private func accountField<Content: View>(_ label: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            Text(label).font(.subheadline.weight(.semibold)).accessibilityHidden(true)
            content()
                .background(GuardUI.surface, in: RoundedRectangle(cornerRadius: 12))
                .overlay(RoundedRectangle(cornerRadius: 12).strokeBorder(GuardUI.border).allowsHitTesting(false))
        }
    }

    private func switchScreen(registering: Bool) {
        self.registering = registering
        password = ""
        confirmation = ""
        error = nil
        registered = false
    }

    private func submit() {
        email = email.trimmingCharacters(in: .whitespacesAndNewlines)
        if email.range(of: #"^[^\s@]+@[^\s@.]+(?:\.[^\s@.]+)+$"#, options: .regularExpression) == nil {
            error = "Nhập địa chỉ email hợp lệ."
        } else if password.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            error = "Nhập mật khẩu."
        } else if registering && password != confirmation {
            error = "Hai mật khẩu chưa khớp."
        } else if registering {
            switchScreen(registering: false)
            registered = true
        } else {
            onSignIn()
        }
    }
}

private struct AccountPasswordField: View {
    let title: String
    @Binding var value: String
    @State private var visible = false

    var body: some View {
        HStack(spacing: 0) {
            Group {
                if visible {
                    TextField("••••••••", text: $value)
                } else {
                    SecureField("••••••••", text: $value)
                }
            }
            .autocorrectionDisabled()
            .textInputAutocapitalization(.never)
            .accessibilityLabel(title)
            .padding(.leading, 14)

            Button {
                visible.toggle()
            } label: {
                Image(systemName: visible ? "eye" : "eye.slash")
                    .frame(width: 48, height: 48)
            }
            .buttonStyle(.plain)
            .foregroundStyle(GuardUI.muted)
            .accessibilityLabel(visible ? "Ẩn \(title.lowercased())" : "Hiện \(title.lowercased())")
        }
    }
}
