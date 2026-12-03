import Foundation

/// The update check's judgement (panel feature `updateCheck`, 1.4.2): is the version GitHub
/// calls latest newer than this app's own, and is a check due? Pure, mirroring the Kotlin
/// `UpdateCheck` in android/core — the panels must not disagree about whether a version is out.
///
/// The check itself (one HTTPS read of the repo's latest published release) lives in the app;
/// this file only judges what it brought back, and holds the state the app keeps between
/// checks. Versions are the repo's own: dotted numbers ("1.4.2"), an optional leading "v"
/// (a tag's shape); a pre-release suffix or any other text is not a version it compares.
public enum UpdateCheck {
    /// How often an automatic check may run: at most once a day.
    public static let day: TimeInterval = 24 * 60 * 60

    /// A version's numeric parts ("v1.10.2" → [1, 10, 2]); nil when the text is not a version.
    public static func parse(_ text: String) -> [Int]? {
        var t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if t.hasPrefix("v") || t.hasPrefix("V") { t.removeFirst() }
        guard !t.isEmpty else { return nil }
        var parts: [Int] = []
        for piece in t.split(separator: ".", omittingEmptySubsequences: false) {
            guard !piece.isEmpty, piece.allSatisfy({ $0.isNumber }), let n = Int(piece) else { return nil }
            parts.append(n)
        }
        return parts
    }

    /// True when `latest` names a strictly newer version than `current`. Unreadable input is never newer.
    public static func isNewer(_ latest: String, than current: String) -> Bool {
        guard let l = parse(latest), let c = parse(current) else { return false }
        for i in 0..<max(l.count, c.count) {
            let a = i < l.count ? l[i] : 0
            let b = i < c.count ? c[i] : 0
            if a != b { return a > b }
        }
        return false
    }

    /// An automatic check is due when none has run yet, or the last one is at least a day old.
    public static func shouldCheck(now: Date, lastCheck: Date?, interval: TimeInterval = day) -> Bool {
        guard let lastCheck else { return true }
        return now.timeIntervalSince(lastCheck) >= interval
    }

    /// What a check concluded.
    public enum Outcome: String, Codable, Equatable, Sendable {
        case upToDate, updateAvailable, failed
    }

    /// What the app keeps between checks (its own settings storage, like the other 1.4 features).
    public struct State: Codable, Equatable, Sendable {
        /// When a check last ran (any outcome) — the daily gate reads this.
        public var lastCheck: Date?
        /// The newest version the last successful check found, as GitHub named it ("1.4.2").
        public var latestVersion: String?
        /// That version's release page, as GitHub gave it.
        public var releaseURL: String?
        /// What the last check concluded; nil before the first.
        public var outcome: Outcome?
        /// The last check was the owner's own tap — only then is a failure worth showing.
        public var lastWasManual: Bool

        public init(lastCheck: Date? = nil, latestVersion: String? = nil, releaseURL: String? = nil,
                    outcome: Outcome? = nil, lastWasManual: Bool = false) {
            self.lastCheck = lastCheck
            self.latestVersion = latestVersion
            self.releaseURL = releaseURL
            self.outcome = outcome
            self.lastWasManual = lastWasManual
        }

        /// The update on offer, when the last successful check found one newer than `current`.
        public func availableUpdate(current: String) -> (version: String, url: String?)? {
            guard outcome == .updateAvailable, let latestVersion,
                  UpdateCheck.isNewer(latestVersion, than: current) else { return nil }
            return (latestVersion, releaseURL)
        }
    }
}
