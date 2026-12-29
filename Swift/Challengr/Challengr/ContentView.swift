//
//  ContentView.swift
//  Challengr
//
//  Created by Julian Richter on 15.10.25.
//

import SwiftUI
import MapKit
import CoreLocation
import CoreLocationUI
import Combine

struct ContentView: View {
    @StateObject private var auth = KeycloakAuthService()
    @StateObject private var inviteFlow = FriendInviteFlow()
    @State private var showOnboarding = OnboardingView.shouldShow
    /// Bestehende Spieler einmal fragen, wer sie auf der Karte sieht
    @State private var askVisibility = false

    // MARK: - Body (UI-Aufbau)
    var body: some View {
        Group {
            #if DEBUG
            if ProcessInfo.processInfo.environment["AUDIT_TOON_DEMO"] != nil {
                ToonMapDemo()
            } else if let demo = ProcessInfo.processInfo.environment["AUDIT_CHALLENGE_DEMO"] {
                ChallengeDemo(kind: demo)
            } else if let demo = ProcessInfo.processInfo.environment["AUDIT_RESULT_DEMO"] {
                ResultDemo(kind: demo)
            } else {
                content
            }
            #else
            content
            #endif
        }
    }

    @ViewBuilder
    private var content: some View {
        Group {
            if auth.isAuthenticated {
                if let ban = auth.ban {
                    BannedView(ban: ban, auth: auth)
                } else if let playerId = auth.playerId, showOnboarding {
                    // Vor der Karte: sie schickt den Standort, und der Spieler soll vorher wählen, wer ihn sieht
                    OnboardingView(playerId: playerId) {
                        showOnboarding = false
                    }
                } else if let playerId = auth.playerId {
                    MapView(
                        ownPlayerId: playerId,
                        ownPlayerName: auth.playerName,
                        auth: auth
                    )
                    // Als Overlay, damit eine Herausforderung (fullScreenCover der Karte) trotzdem aufgeht
                    .overlay {
                        if askVisibility {
                            VisibilityQuestionView(playerId: playerId) { askVisibility = false }
                                .transition(.opacity)
                        }
                    }
                    .animation(.easeInOut(duration: 0.25), value: askVisibility)
                    .task(id: playerId) {
                        askVisibility = false
                        guard !VisibilityQuestionView.isSkipped,
                              let me = try? await PlayerLocationService().loadPlayerById(id: playerId) else { return }
                        askVisibility = MapVisibility.needsAnswer(me)
                    }
                } else {
                    LoadingScreen(error: auth.errorMessage)
                }
            } else if auth.isRestoring {
                // Gespeicherter Login: kurz der Lade-Screen, nicht die Login-Seite
                LoadingScreen(error: auth.isOffline ? String(localized: "Keine Verbindung. Wir versuchen es weiter …") : nil)
            } else {
                LoginView(auth: auth)
            }
        }
        .task(id: auth.playerId) {
            await inviteFlow.resumePendingInvite(ownPlayerId: auth.playerId)
        }
        .onOpenURL { url in
            Task {
                await inviteFlow.receive(url: url, ownPlayerId: auth.playerId)
            }
        }
        .alert("Freundesanfrage", isPresented: Binding(
            get: { inviteFlow.alertMessage != nil },
            set: { if !$0 { inviteFlow.clearAlert() } }
        )) {
            Button("OK", role: .cancel) {}
        } message: {
            Text(inviteFlow.alertMessage ?? "")
        }
    }
}

#Preview {
    ContentView()
}
