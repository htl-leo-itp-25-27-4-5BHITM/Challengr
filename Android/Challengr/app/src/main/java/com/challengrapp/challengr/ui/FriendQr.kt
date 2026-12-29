package com.challengrapp.challengr.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.challengrapp.challengr.R
import com.challengrapp.challengr.battle.GameText
import com.challengrapp.challengr.logic.FriendInvite
import com.challengrapp.challengr.ui.theme.ChallengrYellow
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/** Eigener QR-Code zum Vorzeigen (wie iOS `FriendInviteQRView`). */
@Composable
fun FriendQrScreen(ownId: String, onClose: () -> Unit) {
    val code = remember(ownId) {
        val matrix = FriendInvite.matrix(ownId)
        val pixels = IntArray(matrix.width * matrix.height) { i ->
            if (matrix.get(i % matrix.width, i / matrix.width)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(pixels, matrix.width, matrix.height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    FullScreenPage(R.string.friend_qr_title, onClose) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
        ) {
            GameText(stringResource(R.string.friend_qr_text))
            val shape = RoundedCornerShape(20.dp)
            // Der weiße Rand muss bleiben, sonst lesen Kameras den Code schlecht
            Image(
                code, stringResource(R.string.friend_qr_image), filterQuality = FilterQuality.None,
                modifier = Modifier.widthIn(max = 300.dp).fillMaxWidth().aspectRatio(1f).background(Color.White, shape)
                    .border(4.dp, ChallengrYellow, shape).padding(30.dp),
            )
        }
    }
}

/**
 * Scanner von Google Play: öffnet seine eigene Seite, die App braucht keine Kamera-Erlaubnis. Abbrechen meldet nichts.
 * `lifecycle` ist der des Bildschirms, von dem aus gescannt wird.
 */
fun scanFriendCode(context: Context, lifecycle: Lifecycle, onCode: (String) -> Unit, onFailed: () -> Unit) {
    val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build()
    var opened = false
    val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) opened = true }
    lifecycle.addObserver(observer)
    GmsBarcodeScanning.getClient(context, options).startScan()
        .addOnSuccessListener { onCode(it.rawValue.orEmpty()) }
        .addOnFailureListener {
            // Die Zurück-Taste kommt als „interner Fehler“ an, nur das X des Scanners als Abbruch.
            // War der Scanner offen, hat ihn also jemand geschlossen.
            val code = (it as? MlKitException)?.errorCode
            val closed = code == MlKitException.CODE_SCANNER_CANCELLED || (code == MlKitException.INTERNAL && opened)
            if (!closed) onFailed()
        }
        .addOnCompleteListener { lifecycle.removeObserver(observer) }
}
