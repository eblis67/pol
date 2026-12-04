import XCTest
@testable import PolCore

/// Quick replies (panel feature `quickReplies`): the owner's defaults, and the list hygiene.
final class QuickRepliesTests: XCTestCase {
    func testDefaultsAreTheOwnersWords() {
        XCTAssertEqual(QuickReplies.defaults, ["الان خودم زنگ می‌زنم", "در جلسه‌ام، بعداً تماس می‌گیرم", "لطفاً پیامک بدید"])
        XCTAssertEqual(QuickReplies.effective(nil), QuickReplies.defaults)
        XCTAssertEqual(QuickReplies.effective([]), QuickReplies.defaults)
        XCTAssertEqual(QuickReplies.effective(["  ", ""]), QuickReplies.defaults)
    }

    func testSanitizedTrimsDedupesAndCaps() {
        let messy = ["  سلام  ", "", "سلام", "خداحافظ", "   "]
        XCTAssertEqual(QuickReplies.sanitized(messy), ["سلام", "خداحافظ"])
        let many = (0..<20).map { "reply \($0)" }
        XCTAssertEqual(QuickReplies.sanitized(many).count, QuickReplies.maxCount)
        let long = String(repeating: "a", count: 300)
        XCTAssertEqual(QuickReplies.sanitized([long]).first?.count, QuickReplies.maxLength)
    }

    func testEffectiveKeepsAStoredList() {
        XCTAssertEqual(QuickReplies.effective(["بعداً زنگ می‌زنم"]), ["بعداً زنگ می‌زنم"])
    }
}
