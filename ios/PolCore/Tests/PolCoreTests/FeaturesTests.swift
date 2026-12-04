import XCTest
@testable import PolCore

/// The control panel's shared state (protocol §5.4): defaults, flipping, adopting. Mirrors the Kotlin
/// FeaturesTest in android/core — both sides must agree on the merge rules or the panels diverge.
final class FeaturesTests: XCTestCase {

    func testEverythingIsOffByDefault() {
        let s = FeatureSettings.default
        XCTAssertEqual(s.rev, 0)
        for id in Feature.all { XCTAssertFalse(s.isOn(id), "\(id) must start off") }
    }

    func testFlippingMovesTheRevisionAndKeepsTheRest() {
        let s = FeatureSettings.default.with(Feature.internet, true).with(Feature.find, true).with(Feature.internet, false)
        XCTAssertFalse(s.isOn(Feature.internet)); XCTAssertTrue(s.isOn(Feature.find)); XCTAssertFalse(s.isOn(Feature.ussd))
        XCTAssertEqual(s.rev, 3)
    }

    func testANewerRevisionWinsWhole() {
        let mine = FeatureSettings.default.with(Feature.internet, true)                       // rev 1
        let theirs = FeatureSettings.default.with(Feature.ussd, true).with(Feature.find, true) // rev 2
        XCTAssertEqual(mine.adopt(theirs), theirs)
    }

    func testAnOlderRevisionLoses() {
        let mine = FeatureSettings.default.with(Feature.ussd, true).with(Feature.find, true)   // rev 2
        let theirs = FeatureSettings.default.with(Feature.internet, true)                      // rev 1
        XCTAssertEqual(mine.adopt(theirs), mine)
        XCTAssertEqual(mine.adopt(theirs, changedId: Feature.internet), mine)
    }

    func testTwoPhonesFlippingDifferentSwitchesAtOnceKeepBothFlips() {
        let base = FeatureSettings.default.with(Feature.ringer, true)                          // rev 1, shared
        let mine = base.with(Feature.internet, true)                                           // rev 2
        let theirs = base.with(Feature.find, true)                                             // also rev 2
        let merged = mine.adopt(theirs, changedId: Feature.find)
        XCTAssertTrue(merged.isOn(Feature.internet)); XCTAssertTrue(merged.isOn(Feature.find)); XCTAssertTrue(merged.isOn(Feature.ringer))
        XCTAssertTrue(merged.rev > mine.rev && merged.rev > theirs.rev)
        XCTAssertEqual(theirs.adopt(merged), merged)
    }

    func testBodyRoundTripsIncludingUnknownIds() throws {
        let s = FeatureSettings(values: [Feature.internet: true, "futureFeature": true, Feature.demo: false], rev: 7)
        let data = try JSONEncoder().encode(s.body)
        let back = FeatureSettings(try JSONDecoder().decode(FeaturesBody.self, from: data))
        XCTAssertEqual(back, s)
        XCTAssertTrue(back.isOn("futureFeature"), "an unknown id survives the round trip")
    }

    func testTheCatalogueCoversTheSpec() {
        XCTAssertTrue(Feature.available.isSuperset(of: [Feature.internet, Feature.ussd, Feature.locate, Feature.ringer]))
        XCTAssertTrue(Set(Feature.all).isSuperset(of: Feature.available))
        XCTAssertTrue(Set(Feature.all).isSuperset(of: [Feature.files, Feature.liveActivity, Feature.demo]))
        // Since 1.4.6 the panel has one combined switch where find and far-away used to sit apart.
        XCTAssertFalse(Feature.all.contains(Feature.find)); XCTAssertFalse(Feature.all.contains(Feature.farAwayAlert))
        XCTAssertEqual(Feature.all.count, Set(Feature.all).count, "no duplicates in the panel order")
    }

    func testAPreMergeStateReadsWithTheCombinedSwitchSetFromItsParts() throws {
        func state(_ json: String) throws -> FeatureSettings {
            FeatureSettings(try JSONDecoder().decode(FeaturesBody.self, from: Data(json.utf8)))
        }
        // A pre-merge phone's stored state: no locate key, one of the parts on.
        let findOn = try state(#"{"features":{"find":true},"rev":5}"#)
        XCTAssertTrue(findOn.isOn(Feature.locate)); XCTAssertTrue(findOn.isFindActive()); XCTAssertFalse(findOn.isFarAwayActive())
        XCTAssertEqual(findOn.rev, 5) // reading a state in is not a change: the revision does not move
        let farOn = try state(#"{"features":{"farAwayAlert":true},"rev":2}"#)
        XCTAssertTrue(farOn.isOn(Feature.locate)); XCTAssertTrue(farOn.isFarAwayActive()); XCTAssertFalse(farOn.isFindActive())
        // Both parts off or never touched: the combined switch stays off.
        XCTAssertFalse(try state(#"{"features":{"find":false},"rev":1}"#).isOn(Feature.locate))
        XCTAssertFalse(try state(#"{"features":{},"rev":0}"#).isOn(Feature.locate))
        // A state that names the switch is taken as it stands: a deliberate off is not undone.
        let off = try state(#"{"features":{"locate":false,"find":true},"rev":9}"#)
        XCTAssertFalse(off.isOn(Feature.locate)); XCTAssertFalse(off.isFindActive())
    }

    func testTurningTheCombinedSwitchOnBringsBothPartsUnlessTheyHaveChoices() {
        let fresh = FeatureSettings.default.panelFlip(Feature.locate, true)
        XCTAssertTrue(fresh.isOn(Feature.locate)); XCTAssertTrue(fresh.isFindActive()); XCTAssertTrue(fresh.isFarAwayActive())
        XCTAssertEqual(fresh.rev, 1)
        // A part the owner switched off inside is remembered, not overridden by the master switch.
        let chosen = FeatureSettings.default.panelFlip(Feature.locate, true).panelFlip(Feature.find, false)
        let backOn = chosen.panelFlip(Feature.locate, false).panelFlip(Feature.locate, true)
        XCTAssertTrue(backOn.isOn(Feature.locate)); XCTAssertFalse(backOn.isFindActive()); XCTAssertTrue(backOn.isFarAwayActive())
        // Any other switch flips exactly like `with`.
        XCTAssertEqual(FeatureSettings.default.with(Feature.internet, true),
                       FeatureSettings.default.panelFlip(Feature.internet, true))
    }
}
