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
