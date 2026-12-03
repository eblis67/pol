package app.pol.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The update check's judgement (1.4.2): version parsing, comparison and the daily gate. */
class UpdateCheckTest {

    @Test fun parsesPlainAndTaggedVersions() {
        assertEquals(listOf(1, 4, 2), UpdateCheck.parse("1.4.2"))
        assertEquals(listOf(1, 4, 2), UpdateCheck.parse("v1.4.2"))
        assertEquals(listOf(1, 10, 0), UpdateCheck.parse(" 1.10.0 "))
        assertEquals(listOf(2), UpdateCheck.parse("2"))
    }

    @Test fun rejectsTextThatIsNotAVersion() {
        assertNull(UpdateCheck.parse(""))
        assertNull(UpdateCheck.parse("v"))
        assertNull(UpdateCheck.parse("1..2"))
        assertNull(UpdateCheck.parse("1.4.x"))
        assertNull(UpdateCheck.parse("1.4.2-rc.1"))
        assertNull(UpdateCheck.parse("latest"))
    }

    @Test fun comparesNumericallyNotLexically() {
        assertTrue(UpdateCheck.isNewer("1.10.0", "1.9.9"))
        assertTrue(UpdateCheck.isNewer("1.4.10", "1.4.9"))
        assertTrue(UpdateCheck.isNewer("2.0.0", "1.99.99"))
        assertFalse(UpdateCheck.isNewer("1.9.9", "1.10.0"))
    }

    @Test fun equalOrOlderIsNotNewer() {
        assertFalse(UpdateCheck.isNewer("1.4.2", "1.4.2"))
        assertFalse(UpdateCheck.isNewer("v1.4.2", "1.4.2"))
        assertFalse(UpdateCheck.isNewer("1.4.1", "1.4.2"))
        assertTrue(UpdateCheck.isNewer("1.4.2", "1.4"))   // a missing part counts as 0
        assertFalse(UpdateCheck.isNewer("1.4", "1.4.0"))
    }

    @Test fun unreadableInputIsNeverNewer() {
        assertFalse(UpdateCheck.isNewer("soon", "1.4.2"))
        assertFalse(UpdateCheck.isNewer("1.5.0", "?"))
    }

    @Test fun aCheckIsDueOnceADay() {
        val now = 1_700_000_000_000L
        assertTrue(UpdateCheck.shouldCheck(now, null))
        assertFalse(UpdateCheck.shouldCheck(now, now - 60_000))
        assertFalse(UpdateCheck.shouldCheck(now, now - UpdateCheck.DAY_MS + 1))
        assertTrue(UpdateCheck.shouldCheck(now, now - UpdateCheck.DAY_MS))
        assertTrue(UpdateCheck.shouldCheck(now, now - 2 * UpdateCheck.DAY_MS))
        assertFalse(UpdateCheck.shouldCheck(now, now + 60_000))   // clock moved back: not due
    }
}
