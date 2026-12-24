import SwiftUI

/// Senkrechter ScrollView, der zeigt, dass es unten weitergeht: Der Text läuft weich aus,
/// darüber steht ein Pfeil. Am Ende (oder wenn alles passt) ist beides weg.
struct HintedScrollView<Content: View>: View {
    @ViewBuilder let content: Content

    @State private var hasMore = false
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ScrollView {
            content
                .onGeometryChange(for: Bool.self) { geo in
                    // Ein paar Punkte Rest (Rand unter dem Text) zählen nicht
                    guard let visible = geo.bounds(of: .scrollView) else { return false }
                    return geo.size.height - visible.maxY > 20
                } action: { more in
                    withAnimation(.easeOut(duration: 0.2)) { hasMore = more }
                }
        }
        .scrollBounceBehavior(.basedOnSize)
        .mask {
            VStack(spacing: 0) {
                Color.black
                LinearGradient(colors: [.black, .black.opacity(hasMore ? 0 : 1)], startPoint: .top, endPoint: .bottom)
                    .frame(height: 56)
            }
        }
        .overlay(alignment: .bottom) {
            if hasMore {
                Image(systemName: "chevron.compact.down")
                    .font(.system(size: 30, weight: .black))
                    .foregroundColor(.challengrYellow)
                    .symbolEffect(.pulse, isActive: !reduceMotion)
                    .padding(.bottom, 2)
                    .transition(.opacity)
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
            }
        }
    }
}
