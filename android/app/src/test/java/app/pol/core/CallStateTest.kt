package app.pol.core

import app.pol.telecom.LineMark
import app.pol.telecom.chooseCall
import app.pol.telecom.reattachCid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallStateTest {
    @Test fun endTargetsItsOwnCall() {
        assertEquals("A", chooseCall("a", mapOf("a" to "A", "b" to "B"), emptySet()))
    }

    @Test fun lateEndForAnEndedCallNeverHitsTheNextCall() {
        // Call "a" ended here; a new call "b" is ringing; a late / re-sent end for "a" arrives.
        assertNull(chooseCall("a", mapOf("b" to "B"), setOf("a")))
    }

    @Test fun unknownIdAfterARestartFallsBackToTheOnlyCall() {
        assertEquals("B", chooseCall("x", mapOf("b" to "B"), emptySet()))
        assertNull(chooseCall("x", mapOf("b" to "B", "c" to "C"), emptySet()))   // ambiguous: touch nothing
        assertNull(chooseCall("x", emptyMap<String, String>(), emptySet()))
    }

    // ------------------------------------------------------------------ re-attachment (reattachCid)

    private fun line(cid: String, num: String = "09120000000", acct: String? = "sim1", live: Boolean = false, removedAt: Long = 0) =
        LineMark(cid, num, acct, live, removedAt)

    @Test fun aNewLineKeepsItsDerivedId() {
        assertNull(reattachCid("new1", "09120000000", "sim1", emptyList(), 100_000))
        assertNull(reattachCid("new1", "09129999999", "sim1", listOf(line("old1")), 100_000))   // another number
        assertNull(reattachCid("new1", "09120000000", "sim2", listOf(line("old1")), 100_000))   // another SIM account
        assertNull(reattachCid("new1", "", "sim1", listOf(line("old1", num = "")), 100_000))     // no number: never guess
    }

    @Test fun aLineStillLiveUnderAnotherObjectKeepsItsId() {
        // The record was swapped for a new object (which derives another id); the line never went away.
        assertEquals("old1", reattachCid("new1", "09120000000", "sim1", listOf(line("old1", live = true)), 100_000))
    }

    @Test fun theSameRecordRecreatedKeepsItsId() {
        assertEquals("old1", reattachCid("old1", "09120000000", "sim1", listOf(line("old1", removedAt = 1_000)), 500_000))
    }

    @Test fun aLineLostAMomentAgoIsReattached() {
        // The 2026-11-30 incident: the record vanished while the call was up and came back ~40 s
        // later with fresh details (a new derived id). Inside the window it is the same call.
        assertEquals("b9450d47", reattachCid("819206e0", "09120000000", "sim1",
            listOf(line("b9450d47", removedAt = 60_000)), 100_000))
        // Long gone is a new call, even to the same number on the same SIM.
        assertNull(reattachCid("819206e0", "09120000000", "sim1",
            listOf(line("b9450d47", removedAt = 60_000)), 60_000 + 120_001))
    }
}
