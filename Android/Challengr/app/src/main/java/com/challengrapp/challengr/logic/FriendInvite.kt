package com.challengrapp.challengr.logic

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import java.net.URI
import java.net.URISyntaxException

/** Einladung per QR-Code: `challengr://friend-invite?from=<playerId>`, gleiches Format wie iOS `FriendInvitePayload`. */
object FriendInvite {
    private const val PREFIX = "challengr://friend-invite?from="
    /** Ein Code kann von irgendwem stammen und die ID landet in einer Adresse, deshalb nur diese Zeichen. */
    private val ID = Regex("[A-Za-z0-9_-]{1,128}")

    fun payload(playerId: String) = PREFIX + playerId

    /** Spieler-ID aus einem gescannten Code; `null`, wenn es keine Einladung ist. */
    fun parse(raw: String): String? {
        val uri = try {
            URI(raw.trim())
        } catch (_: URISyntaxException) {
            return null
        }
        if (!uri.scheme.equals("challengr", ignoreCase = true) || !uri.host.equals("friend-invite", ignoreCase = true)) return null
        return uri.query.orEmpty().split('&').firstNotNullOfOrNull { it.removePrefix("from=").takeIf { id -> id != it } }?.takeIf(ID::matches)
    }

    /** Ein Punkt pro Feld, ohne Rand (den weißen Rand macht die Anzeige). */
    fun matrix(playerId: String): BitMatrix =
        QRCodeWriter().encode(payload(playerId), BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.ERROR_CORRECTION to "M"))
}
