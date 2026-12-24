import SwiftUI
import CoreImage.CIFilterBuiltins

/// Shows a QR code that encodes a friend-invite payload.
///
/// Payload format (v1):
/// challengr://friend-invite?from=<playerId>
struct FriendInviteQRView: View {
    let ownPlayerId: String

    private let context = CIContext()
    private let filter = CIFilter.qrCodeGenerator()

    @Environment(\.dismiss) private var dismiss

    var body: some View {
        VStack(spacing: 0) {
            GameHeader(String(localized: "Einladung").uppercased(), onClose: { dismiss() })
            ScrollView {
                VStack(spacing: 16) {
                    Text("QR-Code vorzeigen")
                        .gameFont(.title, .black)
                        .foregroundStyle(.white)

                    Text("Die andere Person scannt den Code und bekommt automatisch eine Freundesanfrage.")
                        .gameFont(.body, .medium)
                        .foregroundStyle(GameStyle.secondaryText)
                        .multilineTextAlignment(.center)
                        .fixedSize(horizontal: false, vertical: true)

                    let payload = FriendInvitePayload.v1(fromPlayerId: ownPlayerId).asURLString()

                    // Weißer Rand muss bleiben, sonst lesen Kameras den Code schlecht
                    Image(uiImage: generateQRCode(from: payload))
                        .interpolation(.none)
                        .resizable()
                        .scaledToFit()
                        .frame(maxWidth: 260, maxHeight: 260)
                        .padding(18)
                        .background(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous).fill(Color.white))
                        .overlay(RoundedRectangle(cornerRadius: GameRadius.large, style: .continuous)
                            .stroke(Color.challengrYellow, lineWidth: 4))
                        .accessibilityLabel("QR anzeigen")

                    Text(payload)
                        .gameFont(.caption, .medium)
                        .foregroundStyle(GameStyle.secondaryText)
                        .multilineTextAlignment(.center)
                        .textSelection(.enabled)
                }
                .frame(maxWidth: .infinity)
                .padding(.horizontal, 24)
                .padding(.top, 8)
                .padding(.bottom, 24)
            }
        }
        .background(GameStyle.background.ignoresSafeArea())
        .environment(\.colorScheme, .dark)
    }

    private func generateQRCode(from string: String) -> UIImage {
        let data = Data(string.utf8)
        filter.setValue(data, forKey: "inputMessage")

        guard let outputImage = filter.outputImage else {
            return UIImage(systemName: "xmark.circle") ?? UIImage()
        }

        // Scale up sharply
        let scaled = outputImage.transformed(by: CGAffineTransform(scaleX: 10, y: 10))
        if let cgimg = context.createCGImage(scaled, from: scaled.extent) {
            return UIImage(cgImage: cgimg)
        }

        return UIImage(systemName: "xmark.circle") ?? UIImage()
    }
}
