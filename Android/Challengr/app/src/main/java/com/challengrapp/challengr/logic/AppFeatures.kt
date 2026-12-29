package com.challengrapp.challengr.logic

/**
 * Was dieser Build kann. Der Server bekommt die Liste mit jeder Anfrage (Header `X-App-Features`) und schickt
 * Neues später nur an Apps, die es kennen. Jede fertige Challenge und jeden Modus hier ergänzen, mit denselben
 * Namen wie `AppFeatures.swift` auf iOS.
 */
object AppFeatures {
    val all: List<String>
        get() = listOf("quiz", "sprint", "loudness", "shake", "reaction", "timing") +
            if (DeviceAbilities.hasCompass) listOf("compass", "country") else emptyList()

    val header: String get() = all.joinToString(",")
}
