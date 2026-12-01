package app.pol.data

import org.junit.Assert.assertEquals
import org.junit.Test

class CallHistoryTest {
    // CallLog.Calls type values, as literals so the test needs no Android stub:
    // INCOMING=1, OUTGOING=2, MISSED=3, VOICEMAIL=4, REJECTED=5, BLOCKED=6, ANSWERED_EXTERNALLY=7.

    @Test fun directionsFollowTheCallLogTypes() {
        assertEquals(CallDirection.INCOMING, callDirection(1))
        assertEquals(CallDirection.OUTGOING, callDirection(2))
        assertEquals(CallDirection.MISSED, callDirection(3))
        assertEquals(CallDirection.INCOMING, callDirection(7))   // answered on another device
    }

    @Test fun rejectedCountsAsMissed() {
        assertEquals(CallDirection.MISSED, callDirection(5))
    }

    @Test fun anythingElseIsOther() {
        assertEquals(CallDirection.OTHER, callDirection(4))      // voicemail
        assertEquals(CallDirection.OTHER, callDirection(6))      // blocked
        assertEquals(CallDirection.OTHER, callDirection(0))
        assertEquals(CallDirection.OTHER, callDirection(99))
    }

    @Test fun durationsUnderAnHourAreMinutesAndSeconds() {
        assertEquals("0:00", formatCallDuration(0))
        assertEquals("0:05", formatCallDuration(5))
        assertEquals("0:45", formatCallDuration(45))
        assertEquals("1:05", formatCallDuration(65))
        assertEquals("10:00", formatCallDuration(600))
        assertEquals("59:59", formatCallDuration(3599))
    }

    @Test fun durationsOverAnHourGainAnHourPart() {
        assertEquals("1:00:00", formatCallDuration(3600))
        assertEquals("1:01:01", formatCallDuration(3661))
        assertEquals("12:00:00", formatCallDuration(43200))
    }

    @Test fun negativeDurationsClampToZero() {
        assertEquals("0:00", formatCallDuration(-30))
    }
}
