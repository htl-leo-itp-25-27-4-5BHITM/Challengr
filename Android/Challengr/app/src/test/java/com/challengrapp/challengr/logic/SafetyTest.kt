package com.challengrapp.challengr.logic

import com.challengrapp.challengr.net.ReportReason
import com.challengrapp.challengr.net.SafetyApi
import org.junit.Assert.assertEquals
import org.junit.Test

class SafetyTest {
    @Test
    fun reasonsMatchTheServer() {
        assertEquals(
            listOf("BELEIDIGUNG", "UNPASSENDER_NAME", "BELAESTIGUNG", "BETRUG", "SONSTIGES"),
            ReportReason.entries.map { it.name },
        )
    }

    @Test
    fun commentIsTrimmedAndOptional() {
        assertEquals("""{"reason":"BETRUG"}""", SafetyApi.reportBody(ReportReason.BETRUG, "  \n "))
        assertEquals("""{"reason":"SONSTIGES","comment":"sagt \"x\""}""", SafetyApi.reportBody(ReportReason.SONSTIGES, " sagt \"x\" "))
    }

    @Test
    fun commentIsCutToTheServerLimit() {
        assertEquals("""{"reason":"BETRUG","comment":"${"a".repeat(500)}"}""", SafetyApi.reportBody(ReportReason.BETRUG, "a".repeat(600)))
    }
}
