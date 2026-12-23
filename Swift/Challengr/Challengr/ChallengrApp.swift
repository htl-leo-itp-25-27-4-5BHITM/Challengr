//
//  ChallengrApp.swift
//  Challengr
//
//  Created by Julian Richter on 15.10.25.
//

import SwiftUI


@main
struct ChallengrApp: App {
    @Environment(\.scenePhase) private var scenePhase
    /// Push-Token von iOS
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
                .gameTypeLimit()
        }
        .onChange(of: scenePhase) { _, phase in
            // Hintergrundmusik nur, solange die App im Vordergrund ist
            SoundManager.shared.setAppActive(phase == .active)
        }
    }
}
