import XCTest
@testable import PolCore

/// The far-away alert's trigger (the `farAwayAlert` part of the `locate` panel feature): only a
/// real, unasked-for drop of a link that was up may schedule it.
final class FarAwayTests: XCTestCase {
    func testTriggerTruthTable() {
        XCTAssertTrue(FarAwayPolicy.shouldScheduleOnDrop(featureOn: true, wasConnected: true, paired: true, intentional: false))
        XCTAssertFalse(FarAwayPolicy.shouldScheduleOnDrop(featureOn: false, wasConnected: true, paired: true, intentional: false),
                       "the switch is off")
        XCTAssertFalse(FarAwayPolicy.shouldScheduleOnDrop(featureOn: true, wasConnected: false, paired: true, intentional: false),
                       "the link was never up: nothing was left behind")
        XCTAssertFalse(FarAwayPolicy.shouldScheduleOnDrop(featureOn: true, wasConnected: true, paired: false, intentional: false),
                       "unpaired: no phone to leave behind")
        XCTAssertFalse(FarAwayPolicy.shouldScheduleOnDrop(featureOn: true, wasConnected: true, paired: true, intentional: true),
                       "the app itself dropped the link (unpairing)")
    }

    func testGraceIsClamped() {
        XCTAssertEqual(FarAwayPolicy.clampedGrace(0), 1)
        XCTAssertEqual(FarAwayPolicy.clampedGrace(3), 3)
        XCTAssertEqual(FarAwayPolicy.clampedGrace(90), 30)
        XCTAssertEqual(FarAwayPolicy.defaultGraceMinutes, 3)
    }
}
