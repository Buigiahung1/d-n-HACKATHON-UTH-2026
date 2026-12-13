import AVFoundation
import Photos
import UIKit
import Vision
import WebKit

@main
final class App: UIResponder, UIApplicationDelegate {
    var window: UIWindow?

    func application(_ application: UIApplication, didFinishLaunchingWithOptions options: [UIApplication.LaunchOptionsKey: Any]? = nil) -> Bool {
        let window = UIWindow(frame: UIScreen.main.bounds)
        window.rootViewController = Inbox()
        self.window = window
        window.makeKeyAndVisible()
        return true
    }
}

final class Inbox: UIViewController, WKUIDelegate, WKNavigationDelegate, WKScriptMessageHandler, UIImagePickerControllerDelegate, UINavigationControllerDelegate {
    private let browser: WKWebView
    private var inboxPage: URL?

    override init(nibName nibNameOrNil: String?, bundle nibBundleOrNil: Bundle?) {
        let controller = WKUserContentController()
        let configuration = WKWebViewConfiguration()
        configuration.userContentController = controller
        browser = WKWebView(frame: .zero, configuration: configuration)
        super.init(nibName: nibNameOrNil, bundle: nibBundleOrNil)
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .systemBackground
        browser.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(browser)
        NSLayoutConstraint.activate([
            browser.topAnchor.constraint(equalTo: view.safeAreaLayoutGuide.topAnchor),
            browser.bottomAnchor.constraint(equalTo: view.bottomAnchor),
            browser.leadingAnchor.constraint(equalTo: view.leadingAnchor),
            browser.trailingAnchor.constraint(equalTo: view.trailingAnchor)
        ])
        browser.uiDelegate = self
        browser.navigationDelegate = self
        browser.configuration.userContentController.add(self, name: "camera")
        browser.configuration.userContentController.add(self, name: "photo")
        browser.configuration.userContentController.add(self, name: "zaloDashboard")
        guard let page = Bundle.main.url(forResource: "index", withExtension: "html", subdirectory: "ios") else {
            browser.loadHTMLString("<p>Thiếu giao diện trong gói cài.</p>", baseURL: nil)
            return
        }
        inboxPage = page.standardizedFileURL
        browser.loadFileURL(page, allowingReadAccessTo: page.deletingLastPathComponent())
    }

    func userContentController(_ userContentController: WKUserContentController, didReceive message: WKScriptMessage) {
        guard let action = message.body as? String else { return }
        if message.name == "zaloDashboard" {
            guard message.frameInfo.isMainFrame,
                  message.frameInfo.request.url?.standardizedFileURL == inboxPage,
                  presentedViewController == nil,
                  let origin = URLComponents(string: action),
                  origin.scheme == "https", origin.host?.isEmpty == false,
                  origin.user == nil, origin.password == nil,
                  origin.query == nil, origin.fragment == nil,
                  origin.path.isEmpty || origin.path == "/",
                  (1...65535).contains(origin.port ?? 443) else { return }
            let dashboard = ZaloDashboardController(origin: origin)
            present(UINavigationController(rootViewController: dashboard), animated: true)
        } else if message.name == "camera" && action == "camera" {
            requestCamera()
        } else if message.name == "photo" && action == "photo" {
            requestPhotoLibrary()
        }
    }

    private func requestCamera() {
        guard UIImagePickerController.isSourceTypeAvailable(.camera) else {
            showMessage("Thiết bị này không có camera.")
            return
        }
        AVCaptureDevice.requestAccess(for: .video) { [weak self] granted in
            DispatchQueue.main.async {
                guard let self else { return }
                if granted { self.presentPicker(source: .camera) }
                else { self.showSettingsPrompt("Hãy cấp quyền Camera trong Cài đặt để quét mã QR.") }
            }
        }
    }

    private func requestPhotoLibrary() {
        PHPhotoLibrary.requestAuthorization(for: .readWrite) { [weak self] status in
            DispatchQueue.main.async {
                guard let self else { return }
                if status == .authorized || status == .limited { self.presentPicker(source: .photoLibrary) }
                else { self.showSettingsPrompt("Hãy cấp quyền Ảnh trong Cài đặt để chọn ảnh QR.") }
            }
        }
    }

    private func presentPicker(source: UIImagePickerController.SourceType) {
        let picker = UIImagePickerController()
        picker.sourceType = source
        picker.delegate = self
        picker.allowsEditing = false
        present(picker, animated: true)
    }

    func imagePickerControllerDidCancel(_ picker: UIImagePickerController) { picker.dismiss(animated: true) }

    func imagePickerController(_ picker: UIImagePickerController, didFinishPickingMediaWithInfo info: [UIImagePickerController.InfoKey: Any]) {
        picker.dismiss(animated: true)
        guard let image = info[.originalImage] as? UIImage else {
            updateQRStatus("Không đọc được ảnh. Hãy thử lại.")
            return
        }
        decodeQR(in: image)
    }

    private func decodeQR(in image: UIImage) {
        guard let cgImage = image.cgImage else {
            updateQRStatus("Không đọc được ảnh. Hãy thử lại.")
            return
        }
        let request = VNDetectBarcodesRequest { [weak self] request, error in
            let codes = (request.results as? [VNBarcodeObservation] ?? []).filter { $0.symbology == .QR }
            DispatchQueue.main.async {
                if error != nil {
                    self?.updateQRStatus("Giải mã QR lỗi; chưa kiểm tra.")
                } else if codes.count > 1 {
                    self?.updateQRStatus("Ảnh có nhiều QR. Hãy chọn ảnh chỉ có một mã.")
                } else if let value = codes.first?.payloadString, !value.isEmpty, value.utf8.count <= 4096 {
                    // JSON string serialization prevents payloads from becoming executable JS.
                    let data = try? JSONSerialization.data(withJSONObject: [value])
                    if let data, let json = String(data: data, encoding: .utf8) {
                        self?.browser.evaluateJavaScript("window.receiveQrPayload.apply(null, \(json))")
                    }
                } else {
                    self?.updateQRStatus("Không nhận diện được mã QR trong ảnh. Hãy đưa mã vào giữa khung rồi thử lại.")
                }
            }
        }
        request.symbologies = [.QR]
        DispatchQueue.global(qos: .userInitiated).async {
            do { try VNImageRequestHandler(cgImage: cgImage, options: [:]).perform([request]) }
            catch { DispatchQueue.main.async { self.updateQRStatus("Giải mã QR lỗi; chưa kiểm tra.") } }
        }
    }

    private func updateQRStatus(_ message: String) {
        let encoded = (try? JSONSerialization.data(withJSONObject: [message]))
            .flatMap { String(data: $0, encoding: .utf8) } ?? "[\"QR\"]"
        browser.evaluateJavaScript("document.querySelector('#qr-status').textContent = \(encoded.dropFirst().dropLast())")
    }

    private func showMessage(_ message: String) {
        let alert = UIAlertController(title: "AntiScam UTH", message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "Đóng", style: .default))
        present(alert, animated: true)
    }

    private func showSettingsPrompt(_ message: String) {
        let alert = UIAlertController(title: "Cần cấp quyền", message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "Để sau", style: .cancel))
        alert.addAction(UIAlertAction(title: "Mở Cài đặt", style: .default) { _ in
            guard let url = URL(string: UIApplication.openSettingsURLString) else { return }
            UIApplication.shared.open(url)
        })
        present(alert, animated: true)
    }

    func webView(_ webView: WKWebView, didFinish navigation: WKNavigation!) {
        webView.evaluateJavaScript("document.querySelector('#open-install').hidden = true")
    }

    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard let url = navigationAction.request.url else { decisionHandler(.cancel); return }
        if url.isFileURL { decisionHandler(.allow); return }
        decisionHandler(.cancel)
        if url.scheme == "https" && navigationAction.navigationType == .linkActivated { UIApplication.shared.open(url) }
    }
}

private final class ZaloDashboardController: UIViewController, WKNavigationDelegate {
    private let origin: URLComponents
    private let dashboard = WKWebView(frame: .zero, configuration: WKWebViewConfiguration())

    init(origin: URLComponents) {
        self.origin = origin
        super.init(nibName: nil, bundle: nil)
    }

    required init?(coder: NSCoder) { fatalError("init(coder:) has not been implemented") }

    override func loadView() { view = dashboard }

    override func viewDidLoad() {
        super.viewDidLoad()
        title = "Bot Zalo AntiScam UTH"
        navigationItem.leftBarButtonItem = UIBarButtonItem(
            barButtonSystemItem: .close, target: self, action: #selector(closeDashboard)
        )
        dashboard.navigationDelegate = self
        navigationItem.rightBarButtonItem = UIBarButtonItem(
            barButtonSystemItem: .refresh, target: self, action: #selector(openDashboard)
        )
        openDashboard()
    }

    @objc private func openDashboard() {
        var entry = origin
        entry.path = "/"
        entry.fragment = "/bots"
        if let url = entry.url { dashboard.load(URLRequest(url: url)) }
    }

    @objc private func closeDashboard() { dismiss(animated: true) }

    func webView(_ webView: WKWebView, decidePolicyFor navigationAction: WKNavigationAction,
                 decisionHandler: @escaping (WKNavigationActionPolicy) -> Void) {
        guard let url = navigationAction.request.url,
              let target = URLComponents(url: url, resolvingAgainstBaseURL: false),
              target.scheme == "https",
              target.host?.lowercased() == origin.host?.lowercased(),
              (target.port ?? 443) == (origin.port ?? 443),
              target.user == nil, target.password == nil else {
            decisionHandler(.cancel)
            return
        }
        decisionHandler(.allow)
    }
}
