//
//  GamePrimaryButton.swift
//  Challengr
//
//  Created by Sebastian Lehner  on 17.02.26.
//


import SwiftUI

struct GamePrimaryButton: View {
    // MARK: - Input (Eingaben)
    let title: String
    var icon: String? = nil
    var color: Color = .challengrYellow
    /// Nebenaktion: nur Umriss, `color` färbt den Rand
    var quiet = false
    var isLoading = false
    var fullWidth = true
    let action: () -> Void

    // MARK: - Body (UI-Aufbau)
    var body: some View {
        Button(action: action) {
            HStack(spacing: 8) {
                if isLoading {
                    ProgressView().tint(quiet ? .white : GameButtonStyle.textColor(on: color))
                } else if let icon {
                    Image(systemName: icon).accessibilityHidden(true)
                }
                Text(title.uppercased())
            }
        }
        .buttonStyle(GameButtonStyle(color: color, quiet: quiet, fullWidth: fullWidth))
    }
}

struct GameCard<Content: View>: View {
    // MARK: - Input (Eingaben)
    let content: Content

    // MARK: - Init (Initialisierung)
    init(@ViewBuilder content: () -> Content) {
        self.content = content()
    }

    // MARK: - Body (UI-Aufbau)
    var body: some View {
        VStack(spacing: 12) {
            content
        }
        .padding(18)
        .background(
            RoundedRectangle(cornerRadius: GameRadius.large)
                .fill(Color.challengrSurface)
        )
        .shadow(color: .black.opacity(0.45), radius: 18, x: 0, y: 10)
    }
}
