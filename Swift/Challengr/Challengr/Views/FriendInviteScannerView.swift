import SwiftUI
import AVFoundation

struct FriendInviteScannerView: View {
    let ownPlayerId: String
    var onDidSendRequest: () -> Void

    @Environment(\.dismiss) private var dismiss
    @State private var isSending: Bool = false
    @State private var errorText: String? = nil
    @State private var failedCode: String?

    private let friendsService = FriendsService()

    var body: some View {
        VStack(spacing: 0) {
            GameHeader(String(localized: "QR scannen").uppercased(), onClose: { dismiss() })
            ZStack(alignment: .bottom) {
                QRCodeScannerRepresentable(isPaused: isSending) { raw in
                    handleScan(raw)
                }
                .ignoresSafeArea(edges: .bottom)

                VStack(spacing: 10) {
                    if let err = errorText { hint(err, highlight: .challengrRed) }

                    if isSending {
                        HStack(spacing: 10) {
                            ProgressView().tint(.white)
                            hint(String(localized: "Sende Anfrage…"))
                        }
                    } else {
                        hint(String(localized: "QR-Code scannen"))
                    }
                }
                .padding(.horizontal, 20)
                .padding(.bottom, 24)
            }
        }
        .background(GameStyle.background.ignoresSafeArea())
        .environment(\.colorScheme, .dark)
    }

    private func hint(_ text: String, highlight: Color? = nil) -> some View {
        Text(text)
            .gameFont(.body, .bold)
            .foregroundStyle(.white)
            .multilineTextAlignment(.center)
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .background(RoundedRectangle(cornerRadius: GameRadius.small, style: .continuous)
                .fill(highlight ?? Color.challengrDark.opacity(0.85)))
    }

    private func handleScan(_ raw: String) {
        // Der Scanner meldet denselben Code laufend; nach einem Fehler erst einen anderen wieder senden
        guard !isSending, raw != failedCode else { return }
        errorText = nil
        failedCode = raw

        guard let fromPlayerId = FriendInvitePayload.parse(raw) else {
            errorText = String(localized: "Ungültiger QR-Code (kein Challengr Invite).")
            return
        }

        guard fromPlayerId != ownPlayerId else {
            errorText = String(localized: "Das ist dein eigener Code.")
            return
        }

        isSending = true

        Task {
            do {
                try await friendsService.sendFriendRequest(from: ownPlayerId, to: fromPlayerId)
                await MainActor.run {
                    isSending = false
                    onDidSendRequest()
                    dismiss()
                }
            } catch {
                await MainActor.run {
                    isSending = false
                    errorText = String(localized: "Konnte Anfrage nicht senden.")
                }
                // Netzfehler: derselbe Code darf nach kurzer Pause noch einmal
                try? await Task.sleep(for: .seconds(3))
                if failedCode == raw { failedCode = nil }
            }
        }
    }
}

private struct QRCodeScannerRepresentable: UIViewControllerRepresentable {
    let isPaused: Bool
    var onCode: (String) -> Void

    func makeUIViewController(context: Context) -> QRCodeScannerViewController {
        let vc = QRCodeScannerViewController()
        vc.onCode = onCode
        return vc
    }

    func updateUIViewController(_ uiViewController: QRCodeScannerViewController, context: Context) {
        uiViewController.isPaused = isPaused
        uiViewController.onCode = onCode
    }
}

private final class QRCodeScannerViewController: UIViewController, AVCaptureMetadataOutputObjectsDelegate {
    nonisolated deinit {} // sonst Absturz beim Freigeben, siehe DeinitTests
    var onCode: ((String) -> Void)?
    var isPaused = false

    private let session = AVCaptureSession()
    private var previewLayer: AVCaptureVideoPreviewLayer?

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .black

        guard let videoDevice = AVCaptureDevice.default(for: .video),
              let videoInput = try? AVCaptureDeviceInput(device: videoDevice),
              session.canAddInput(videoInput)
        else {
            return
        }

        session.addInput(videoInput)

        let metadataOutput = AVCaptureMetadataOutput()
        guard session.canAddOutput(metadataOutput) else { return }
        session.addOutput(metadataOutput)

        metadataOutput.setMetadataObjectsDelegate(self, queue: DispatchQueue.main)
        metadataOutput.metadataObjectTypes = [.qr]

        let preview = AVCaptureVideoPreviewLayer(session: session)
        preview.videoGravity = .resizeAspectFill
        preview.frame = view.layer.bounds
        view.layer.addSublayer(preview)
        previewLayer = preview

        // Simple overlay frame
        let overlay = UIView()
        overlay.layer.borderColor = UIColor.white.withAlphaComponent(0.7).cgColor
        overlay.layer.borderWidth = 2
        overlay.layer.cornerRadius = GameRadius.medium
        overlay.backgroundColor = UIColor.clear
        overlay.translatesAutoresizingMaskIntoConstraints = false
        view.addSubview(overlay)

        NSLayoutConstraint.activate([
            overlay.centerXAnchor.constraint(equalTo: view.centerXAnchor),
            overlay.centerYAnchor.constraint(equalTo: view.centerYAnchor),
            overlay.widthAnchor.constraint(equalToConstant: 260),
            overlay.heightAnchor.constraint(equalToConstant: 260)
        ])
    }

    override func viewDidLayoutSubviews() {
        super.viewDidLayoutSubviews()
        previewLayer?.frame = view.layer.bounds
    }

    override func viewWillAppear(_ animated: Bool) {
        super.viewWillAppear(animated)
        if !session.isRunning {
            session.startRunning()
        }
    }

    override func viewWillDisappear(_ animated: Bool) {
        super.viewWillDisappear(animated)
        if session.isRunning {
            session.stopRunning()
        }
    }

    func metadataOutput(_ output: AVCaptureMetadataOutput,
                        didOutput metadataObjects: [AVMetadataObject],
                        from connection: AVCaptureConnection) {
        guard let obj = metadataObjects.first as? AVMetadataMachineReadableCodeObject,
              obj.type == .qr,
              let value = obj.stringValue
        else { return }

        if !isPaused { onCode?(value) }
    }
}
