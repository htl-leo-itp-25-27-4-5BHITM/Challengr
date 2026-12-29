package com.challengrapp.challengr

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.battle.MotionSensors
import com.challengrapp.challengr.logic.DeviceAbilities
import com.challengrapp.challengr.logic.SkyCycle
import com.challengrapp.challengr.net.GameSocket
import com.challengrapp.challengr.push.Push
import com.challengrapp.challengr.sound.Sounds
import com.challengrapp.challengr.ui.ChallengrApp
import com.challengrapp.challengr.ui.theme.ChallengrTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DeviceAbilities.hasCompass = MotionSensors.hasCompass(this)
        AuthManager.init(this)
        GameSocket.init(this)
        Sounds.init(this)
        Push.init(this)
        // Nicht nach Drehen oder erneutem Öffnen aus der App-Übersicht: Der alte Tipp ist erledigt
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) Push.onTapped(intent)
        loginAsTestPlayer(intent)
        enableEdgeToEdge()
        setContent {
            ChallengrTheme {
                ChallengrApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        Sounds.setAppActive(true)
        Push.setAppVisible(true)
    }

    override fun onStop() {
        Sounds.setAppActive(false)
        Push.setAppVisible(false)
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        Push.onTapped(intent)
        loginAsTestPlayer(intent)
    }

    /** Nur Debug: `adb shell am start -n com.challengrapp.challengr/.MainActivity --es testspieler audit-1 --es testname Basti` */
    private fun loginAsTestPlayer(intent: Intent) {
        if (!BuildConfig.DEBUG) return
        SkyCycle.fixedNight = intent.getStringExtra("nacht")?.toDoubleOrNull() // z. B. `--es nacht 1`
        val id = intent.getStringExtra("testspieler") ?: return
        AuthManager.useTestPlayer(id, intent.getStringExtra("testname") ?: id, intent.getStringExtra("testport")?.toIntOrNull() ?: 8080)
    }
}
