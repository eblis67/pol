package app.pol.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DialFreshnessTest {
    private val now = 1_700_000_000_000L

    @Test fun freshWhenJustSent() {
        assertTrue(DialFreshness.fresh(now, now))
        assertTrue(DialFreshness.fresh(now - 29_000, now))
    }

    @Test fun staleWhenMinutesLate() {
        // The 2026-12-08 failure: a dial placed itself up to ~5 minutes after the user gave up.
        assertFalse(DialFreshness.fresh(now - 31_000, now))
        assertFalse(DialFreshness.fresh(now - 300_000, now))
    }

    @Test fun unstampedDialIsPlacedAsBefore() {
        // Older clients do not stamp their dials: the hub cannot judge their age.
        assertTrue(DialFreshness.fresh(0, now))
    }

    @Test fun nearFutureStampIsPlaced() {
        // The two phones' clocks differ by a second or two; a stamp slightly ahead is not stale.
        assertTrue(DialFreshness.fresh(now + 2_000, now))
    }
}
