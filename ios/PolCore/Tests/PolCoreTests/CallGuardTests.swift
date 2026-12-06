import XCTest
@testable import PolCore

final class CallGuardTests: XCTestCase {
    func testNewCallAfterAnEndedOneIsNeverBlocked() {
        var g = HangUpGuard()
        g.hungUp("aaaa1111", at: Date())
        XCTAssertEqual(g.check(cid: "bbbb2222", ended: false), .pass)     // the next call rings / dials normally
        XCTAssertEqual(g.check(cid: "bbbb2222", ended: true), .pass)
    }

    func testLateStatesForAHungUpCallAreDropped() {
        var g = HangUpGuard()
        let t = Date()
        g.hungUp("c1", at: t)
        XCTAssertEqual(g.check(cid: "c1", ended: false, now: t.addingTimeInterval(0.5)), .drop)
        XCTAssertEqual(g.check(cid: "c1", ended: false, now: t.addingTimeInterval(2.5)), .dropAndResend)
        XCTAssertEqual(g.check(cid: "c1", ended: false, now: t.addingTimeInterval(3)), .drop)   // re-armed
        XCTAssertEqual(g.check(cid: "c1", ended: true, now: t.addingTimeInterval(4)), .pass)
        XCTAssertFalse(g.contains("c1"))
        XCTAssertEqual(g.check(cid: "c1", ended: false, now: t.addingTimeInterval(5)), .pass)
    }

    func testLinkDropResetsEverything() {
        var g = HangUpGuard()
        g.hungUp("c1"); g.reset()
        XCTAssertEqual(g.check(cid: "c1", ended: false), .pass)
    }

    func testNeverGivesUpWhileTheCallIsStillLive() {
        // A hang-up lost to a dead link must keep being re-asked however long ago it was:
        // the real call (and its audio) is still running on the Android phone.
        var g = HangUpGuard()
        let t = Date()
        g.hungUp("c1", at: t)
        XCTAssertEqual(g.check(cid: "c1", ended: false, now: t.addingTimeInterval(45)), .dropAndResend)
        XCTAssertEqual(g.check(cid: "c1", ended: false, now: t.addingTimeInterval(600)), .dropAndResend)
        XCTAssertTrue(g.contains("c1"))
        g.forget("c1")   // a call list without it: over there too, stop guarding
        XCTAssertEqual(g.check(cid: "c1", ended: false, now: t.addingTimeInterval(601)), .pass)
    }

    func testCallListRightAfterTheHangUpDoesNotForgetIt() {
        // The Android phone answers an end with a call list at once, and its list already omits
        // the still-disconnecting call: that list must not disarm the guard — if the end silently
        // failed, the still-live call is re-announced later and must be dropped and re-asked,
        // not presented as a new call the owner has to end a second time.
        var g = HangUpGuard()
        let t = Date()
        g.hungUp("c1", number: "09120000000", at: t)
        g.forgetExcept([], now: t.addingTimeInterval(1))
        XCTAssertTrue(g.contains("c1"))
        XCTAssertTrue(g.matchesHungUpNumber("09120000000"))
        XCTAssertEqual(g.check(cid: "c1", ended: false, now: t.addingTimeInterval(3)), .dropAndResend)
        // Once the hang-up is older than the grace, a list without the call settles it. (A fresh
        // guard: the check above refreshed the first one's hang-up time, as a re-ask does.)
        var old = HangUpGuard()
        old.hungUp("c9", number: "09120000000", at: t)
        old.forgetExcept([], now: t.addingTimeInterval(HangUpGuard.forgetGrace + 1))
        XCTAssertFalse(old.contains("c9"))
        XCTAssertFalse(old.matchesHungUpNumber("09120000000"))
        // A call the list still reports live is kept however old the hang-up is.
        var g2 = HangUpGuard()
        g2.hungUp("c2", at: t)
        g2.forgetExcept(["c2"], now: t.addingTimeInterval(3600))
        XCTAssertTrue(g2.contains("c2"))
    }

    func testHungUpNumberMatchesTheSameCallUnderANewId() {
        var g = HangUpGuard()
        let t = Date()
        g.hungUp("old-id", number: "+98 912 345 6789", at: t)
        XCTAssertTrue(g.matchesHungUpNumber("09123456789"))
        XCTAssertTrue(g.matchesHungUpNumber("+989123456789"))
        XCTAssertFalse(g.matchesHungUpNumber("09120000000"))
        g.forget("old-id")
        XCTAssertFalse(g.matchesHungUpNumber("09123456789"))
    }
}
