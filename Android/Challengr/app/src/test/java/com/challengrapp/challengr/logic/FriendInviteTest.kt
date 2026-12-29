package com.challengrapp.challengr.logic

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FriendInviteTest {
    private val id = "3f0c9a52-8d1e-4b77-9c55-0a1b2c3d4e5f"

    @Test
    fun `Code laesst sich wieder lesen`() {
        val matrix = FriendInvite.matrix(id)
        val scale = 8
        val margin = 4
        val size = (matrix.width + 2 * margin) * scale
        val pixels = IntArray(size * size) { i ->
            val x = i % size / scale - margin
            val y = i / size / scale - margin
            val black = x in 0 until matrix.width && y in 0 until matrix.height && matrix.get(x, y)
            if (black) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        val image = BinaryBitmap(HybridBinarizer(RGBLuminanceSource(size, size, pixels)))
        val text = QRCodeReader().decode(image, mapOf(DecodeHintType.TRY_HARDER to true)).text
        assertEquals("challengr://friend-invite?from=$id", text)
        assertEquals(id, FriendInvite.parse(text))
    }

    @Test
    fun `fremde und kaputte Codes zaehlen nicht`() {
        for (raw in listOf(
            "", "hallo welt", "https://example.com/?from=$id", "challengr://friend-invite", "challengr://friend-invite?from=",
            "challengr://friend-invite?from=../admin", "challengr://friend-invite?from=a%2Fb", "challengr://anderes?from=$id",
        )) assertNull(raw, FriendInvite.parse(raw))
        assertEquals(id, FriendInvite.parse(" CHALLENGR://friend-invite?x=1&from=$id\n"))
    }
}
