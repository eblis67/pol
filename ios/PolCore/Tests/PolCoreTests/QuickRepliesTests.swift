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

/// The widget's shared value: a `PhoneLiveState` plus its writing time, as JSON.
final class WidgetStateTests: XCTestCase {
    func testRoundTrip() throws {
        let sim = PhoneLiveState.Sim(name: "Irancell", carrier: "Irancell", slot: 0, signal: 3,
                                     net: "LTE", service: "in", roaming: false, isDefault: true)
        let state = PhoneLiveState(device: "realme C51", battery: 42, charging: true,
                                   sims: [sim], linked: true, call: nil)
        let wrapped = HubWidgetState(state: state, updatedAt: Date(timeIntervalSince1970: 1_700_000_000))
        let data = try JSONEncoder().encode(wrapped)
        XCTAssertEqual(try JSONDecoder().decode(HubWidgetState.self, from: data), wrapped)
    }
}
