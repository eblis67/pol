import XCTest
@testable import PolCore

/// The update check's judgement (1.4.2): version parsing, comparison and the daily gate.
/// Mirrors the Kotlin UpdateCheckTest in android/core — both sides must agree.
final class UpdateCheckTests: XCTestCase {

    func testParsesPlainAndTaggedVersions() {
        XCTAssertEqual(UpdateCheck.parse("1.4.2"), [1, 4, 2])
        XCTAssertEqual(UpdateCheck.parse("v1.4.2"), [1, 4, 2])
        XCTAssertEqual(UpdateCheck.parse(" 1.10.0 "), [1, 10, 0])
        XCTAssertEqual(UpdateCheck.parse("2"), [2])
    }

    func testRejectsTextThatIsNotAVersion() {
        XCTAssertNil(UpdateCheck.parse(""))
        XCTAssertNil(UpdateCheck.parse("v"))
        XCTAssertNil(UpdateCheck.parse("1..2"))
        XCTAssertNil(UpdateCheck.parse("1.4.x"))
        XCTAssertNil(UpdateCheck.parse("1.4.2-rc.1"))
        XCTAssertNil(UpdateCheck.parse("latest"))
    }

    func testComparesNumericallyNotLexically() {
        XCTAssertTrue(UpdateCheck.isNewer("1.10.0", than: "1.9.9"))
        XCTAssertTrue(UpdateCheck.isNewer("1.4.10", than: "1.4.9"))
        XCTAssertTrue(UpdateCheck.isNewer("2.0.0", than: "1.99.99"))
        XCTAssertFalse(UpdateCheck.isNewer("1.9.9", than: "1.10.0"))
    }

    func testEqualOrOlderIsNotNewer() {
        XCTAssertFalse(UpdateCheck.isNewer("1.4.2", than: "1.4.2"))
        XCTAssertFalse(UpdateCheck.isNewer("v1.4.2", than: "1.4.2"))
        XCTAssertFalse(UpdateCheck.isNewer("1.4.1", than: "1.4.2"))
        XCTAssertTrue(UpdateCheck.isNewer("1.4.2", than: "1.4"))   // a missing part counts as 0
        XCTAssertFalse(UpdateCheck.isNewer("1.4", than: "1.4.0"))
    }

    func testUnreadableInputIsNeverNewer() {
        XCTAssertFalse(UpdateCheck.isNewer("soon", than: "1.4.2"))
        XCTAssertFalse(UpdateCheck.isNewer("1.5.0", than: "?"))
    }

    func testACheckIsDueOnceADay() {
        let now = Date(timeIntervalSince1970: 1_700_000_000)
        XCTAssertTrue(UpdateCheck.shouldCheck(now: now, lastCheck: nil))
        XCTAssertFalse(UpdateCheck.shouldCheck(now: now, lastCheck: now.addingTimeInterval(-60)))
        XCTAssertFalse(UpdateCheck.shouldCheck(now: now, lastCheck: now.addingTimeInterval(-UpdateCheck.day + 1)))
        XCTAssertTrue(UpdateCheck.shouldCheck(now: now, lastCheck: now.addingTimeInterval(-UpdateCheck.day)))
        XCTAssertTrue(UpdateCheck.shouldCheck(now: now, lastCheck: now.addingTimeInterval(-2 * UpdateCheck.day)))
    }

    func testStateOffersOnlyANewerFoundVersion() {
        var s = UpdateCheck.State()
        XCTAssertNil(s.availableUpdate(current: "1.4.2"))
        s.latestVersion = "1.4.3"
        s.releaseURL = "https://example.invalid/r"
        s.outcome = .updateAvailable
        XCTAssertEqual(s.availableUpdate(current: "1.4.2")?.version, "1.4.3")
        XCTAssertNil(s.availableUpdate(current: "1.4.3"))   // already there: nothing on offer
        s.outcome = .upToDate
        XCTAssertNil(s.availableUpdate(current: "1.4.2"))   // a later check found nothing newer
    }
}
