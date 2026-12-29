package com.challengrapp.challengr.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CharacterLoreTest {
    @Test
    fun `Rivalen gelten beidseitig, Skins zaehlen wie ihre Figur`() {
        GameCharacter.entries.forEach { a -> GameCharacter.entries.forEach { b -> assertEquals("$a/$b", a.isRival(b), b.isRival(a)) } }
        assertTrue(GameCharacter.SIR_BRECHT_BLITZ.isRival(GameCharacter.RAGNAR))
        assertTrue(GameCharacter.MERLO.isRival(GameCharacter.KAEPTN_REX_JAEGER))
        assertFalse(GameCharacter.KAI.isRival(GameCharacter.KAI))
        assertNull(GameCharacter.FROST.rival)
        assertFalse(GameCharacter.FROST.isRival(GameCharacter.GLITCH))
    }
}
