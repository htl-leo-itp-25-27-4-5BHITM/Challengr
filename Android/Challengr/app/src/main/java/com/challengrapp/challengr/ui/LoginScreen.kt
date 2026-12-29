package com.challengrapp.challengr.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.challengrapp.challengr.R
import com.challengrapp.challengr.auth.AuthManager
import com.challengrapp.challengr.auth.AuthPhase
import com.challengrapp.challengr.auth.AuthState
import com.challengrapp.challengr.ui.theme.ChallengrDark
import com.challengrapp.challengr.ui.theme.ChallengrGradient
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import kotlinx.coroutines.launch
import net.openid.appauth.AuthorizationService

@Composable
fun LoginScreen(auth: AuthState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val service = remember { AuthorizationService(context) }
    DisposableEffect(service) { onDispose { service.dispose() } }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        scope.launch { AuthManager.handleLoginResult(service, result.data) }
    }

    Column(
        Modifier.fillMaxSize().background(ChallengrGradient).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.app_logo), contentDescription = null, modifier = Modifier.size(160.dp))
        Spacer(Modifier.height(16.dp))
        Text("Challengr", fontSize = 40.sp, fontWeight = FontWeight.Black, color = Color.White)
        Text(stringResource(R.string.login_tagline), color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center)
        Spacer(Modifier.height(48.dp))
        if (auth.phase == AuthPhase.LOGGING_IN) {
            CircularProgressIndicator(color = ChallengrYellow)
        } else {
            Button(
                onClick = { launcher.launch(AuthManager.loginIntent(service)) },
                colors = ButtonDefaults.buttonColors(containerColor = ChallengrYellow, contentColor = ChallengrDark),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().height(56.dp),
            ) {
                Text(stringResource(R.string.login_button), fontWeight = FontWeight.Black, fontSize = 18.sp)
            }
        }
        auth.error?.let {
            Spacer(Modifier.height(16.dp))
            Text(it, color = Color.White, textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun LoadingScreen(offline: Boolean) {
    Box(Modifier.fillMaxSize().background(ChallengrGradient), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.app_logo), contentDescription = null, modifier = Modifier.size(140.dp))
            Spacer(Modifier.height(24.dp))
            CircularProgressIndicator(color = ChallengrYellow)
            if (offline) Text(
                stringResource(R.string.start_offline), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(24.dp),
            )
        }
    }
}
