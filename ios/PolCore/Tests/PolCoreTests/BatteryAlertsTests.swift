import XCTest
@testable import PolCore

/// The battery-alert judgement (panel feature `batteryAlerts`): once per crossing, re-armed
/// only across the line, quiet about a charge that was already full.
final class BatteryAlertsTests: XCTestCase {
    private let settings = BatteryAlertPolicy.Settings(lowThreshold: 20, announceFull: true)

    private func feed(_ levels: [(Int, Bool)], initial: Bool = false)
        -> (events: [BatteryAlertPolicy.Event], state: BatteryAlertPolicy.State)
    {
        var state = BatteryAlertPolicy.State()
        var events: [BatteryAlertPolicy.Event] = []
        for (i, s) in levels.enumerated() {
            let r = BatteryAlertPolicy.evaluate(state, .init(level: s.0, charging: s.1),
                                                settings: settings, initial: initial && i == 0)
            events += r.events
            state = r.state
        }
        return (events, state)
    }

    func testLowFiresOnceOnCrossing() {
        let r = feed([(50, false), (21, false), (20, false), (19, false), (12, false)])
        XCTAssertEqual(r.events, [.low])
    }

    func testHoveringAtTheThresholdDoesNotRepeat() {
        // 20 → 21 → 20 → 21 → 19: one crossing, then a hover around the line. The re-arm
        // hysteresis (threshold + 5) keeps it to the single alert.
        let r = feed([(25, false), (20, false), (21, false), (20, false), (21, false), (19, false)])
        XCTAssertEqual(r.events, [.low])
    }

    func testARealRechargeRearms() {
        // Alert at 20, charged well past the line, drained back to it: a second alert.
        let r = feed([(30, false), (20, false), (60, true), (25, false), (20, false)])
        XCTAssertEqual(r.events, [.low, .low])
    }

    func testReArmsOnlyAboveTheThreshold() {
        // Down to the line, back to exactly the line (not above): no second alert.
        let r = feed([(30, false), (20, false), (20, true), (18, true)])
        XCTAssertEqual(r.events, [.low])
    }

    func testFullFiresOnceWhenChargingReaches100() {
        let r = feed([(90, true), (99, true), (100, true), (100, true)])
        XCTAssertEqual(r.events, [.full])
    }

    func testFullNeedsCharging() {
        let r = feed([(99, false), (100, false)])
        XCTAssertEqual(r.events, [])
    }

    func testFullOffInSettings() {
        let off = BatteryAlertPolicy.Settings(lowThreshold: 20, announceFull: false)
        let first = BatteryAlertPolicy.evaluate(.init(), .init(level: 99, charging: true), settings: off)
        let r = BatteryAlertPolicy.evaluate(first.state, .init(level: 100, charging: true), settings: off)
        XCTAssertEqual(r.events, [])
    }

    func testInitialLowAnnouncedOnce() {
        let r = feed([(15, false), (14, false)], initial: true)
        XCTAssertEqual(r.events, [.low], "turning the feature on over an already-low battery says so, once")
    }

    func testInitialFullNotAnnounced() {
        let r = feed([(100, true)], initial: true)
        XCTAssertEqual(r.events, [], "a battery that was already full did not just finish charging")
    }

    func testNoInitialNoFireWithoutCrossing() {
        // State lost (first sample ever, not the feature's first): a low battery is not news yet.
        let r = feed([(15, false)])
        XCTAssertEqual(r.events, [])
    }

    func testThresholdIsClamped() {
        XCTAssertEqual(BatteryAlertPolicy.Settings(lowThreshold: 1).lowThreshold, 5)
        XCTAssertEqual(BatteryAlertPolicy.Settings(lowThreshold: 90).lowThreshold, 50)
        XCTAssertEqual(BatteryAlertPolicy.Settings().lowThreshold, 20)
    }
}
