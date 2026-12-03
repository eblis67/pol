import XCTest
@testable import PolCore

/// The night rule's window (panel feature `nightRule`): 23:00–07:00 by default, wrapping
/// midnight; a Favourite always rings.
final class NightRuleTests: XCTestCase {
    private let night = NightRule.Settings()   // 23:00 → 07:00

    func testOvernightWindow() {
        let cases: [(Int, Bool)] = [
            (22 * 60 + 59, false), (23 * 60, true), (23 * 60 + 30, true),
            (0, true), (3 * 60, true), (6 * 60 + 59, true),
            (7 * 60, false), (12 * 60, false), (18 * 60, false),
        ]
        for (m, want) in cases {
            XCTAssertEqual(NightRule.isActive(minutesOfDay: m, settings: night), want, "minute \(m)")
        }
    }

    func testSameDayWindow() {
        let day = NightRule.Settings(startMinutes: 9 * 60, endMinutes: 17 * 60)
        XCTAssertFalse(NightRule.isActive(minutesOfDay: 8 * 60 + 59, settings: day))
        XCTAssertTrue(NightRule.isActive(minutesOfDay: 9 * 60, settings: day))
        XCTAssertTrue(NightRule.isActive(minutesOfDay: 16 * 60 + 59, settings: day))
        XCTAssertFalse(NightRule.isActive(minutesOfDay: 17 * 60, settings: day))
    }

    func testEmptyWindowNeverActive() {
        let empty = NightRule.Settings(startMinutes: 7 * 60, endMinutes: 7 * 60)
        for m in [0, 7 * 60, 12 * 60, 23 * 60] {
            XCTAssertFalse(NightRule.isActive(minutesOfDay: m, settings: empty), "minute \(m)")
        }
    }

    func testMinutesWrap() {
        XCTAssertTrue(NightRule.isActive(minutesOfDay: 1440 + 60, settings: night))
        XCTAssertTrue(NightRule.isActive(minutesOfDay: -60, settings: night))   // 23:00 of the day before
    }

    func testSilencesOnlyNonFavouritesInside() {
        var cal = Calendar(identifier: .gregorian)
        cal.timeZone = TimeZone(secondsFromGMT: 0)!
        let at2300 = Date(timeIntervalSince1970: 0)   // 1970-01-01 00:00 UTC — inside 23:00–07:00
        XCTAssertTrue(NightRule.silences(isFavourite: false, at: at2300, settings: night, calendar: cal))
        XCTAssertFalse(NightRule.silences(isFavourite: true, at: at2300, settings: night, calendar: cal))
        let noon = Date(timeIntervalSince1970: 12 * 3600)
        XCTAssertFalse(NightRule.silences(isFavourite: false, at: noon, settings: night, calendar: cal))
    }

    func testDefaultsAre23To07() {
        XCTAssertEqual(NightRule.Settings.default.startMinutes, 23 * 60)
        XCTAssertEqual(NightRule.Settings.default.endMinutes, 7 * 60)
    }
}
