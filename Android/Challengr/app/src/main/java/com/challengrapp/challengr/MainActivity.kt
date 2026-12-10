package com.challengrapp.challengr

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.ui.ChallengrApp
import com.challengrapp.challengr.ui.theme.ChallengrTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AuthManager.init(this)
        enableEdgeToEdge()
        setContent {
            ChallengrTheme {
                ChallengrApp()
            }
        }
    }
}
