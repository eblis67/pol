package app.pol.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The backlog gate: only a text that landed after the baseline snapshot AND carries a
 * timestamp close to now may notify. History loads and replays must stay silent.
 */
class SmsNotifyGateTest {
    private val now = 1_700_000_000_000L
    private val baseline = 500L   // the store held ids up to 500 when the service (re)started

    @Test fun freshTextAfterBaselineNotifies() {
        assertTrue(SmsNotifyGate.mayNotify(501, now - 30_000, baseline, now))
    }

    @Test fun backlogRowAtOrBelowBaselineStaysSilent() {
        // A from-zero catch-up row: recent-looking or not, its id predates the snapshot.
        assertFalse(SmsNotifyGate.mayNotify(500, now - 30_000, baseline, now))
        assertFalse(SmsNotifyGate.mayNotify(120, now - 30_000, baseline, now))
    }

    @Test fun replayedRowWithOldTimestampStaysSilent() {
        // A row re-emitted after the snapshot (watermark replay) whose own date is old.
        assertFalse(SmsNotifyGate.mayNotify(900, now - SmsNotifyGate.WINDOW_MS - 1, baseline, now))
    }

    @Test fun windowEdgeIsInclusive() {
        assertTrue(SmsNotifyGate.mayNotify(900, now - SmsNotifyGate.WINDOW_MS, baseline, now))
    }

    @Test fun futureTimestampStillNotifies() {
        // Carrier clocks can run ahead of the phone; a future date is not backlog.
        assertTrue(SmsNotifyGate.mayNotify(900, now + 120_000, baseline, now))
    }

    @Test fun bothGuardsMustPass() {
        // New id but ancient date: silent. Fresh date but pre-baseline id: silent.
        assertFalse(SmsNotifyGate.mayNotify(900, now - 86_400_000, baseline, now))
        assertFalse(SmsNotifyGate.mayNotify(42, now, baseline, now))
    }
}
