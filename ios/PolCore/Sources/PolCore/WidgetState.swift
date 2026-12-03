import Foundation

/// The home-screen widget's data (1.4): the app writes its current `PhoneLiveState` — the same
/// value the Live Activity renders — into the shared app group whenever that state changes;
/// the widget extension reads it. Plain Codable, plus when it was written (the widget says
/// "last seen" instead of pretending an old state is live).
public struct HubWidgetState: Codable, Equatable, Sendable {
    public var state: PhoneLiveState
    public var updatedAt: Date

    public init(state: PhoneLiveState, updatedAt: Date) {
        self.state = state
        self.updatedAt = updatedAt
    }
}

/// The app-group store the app and its widget extension share.
public enum PolShared {
    /// The app group both sides name. Sideload signing rewrites group ids to the signing
    /// team's own; this string is the one place that names it.
    public static let appGroup = "group.app.pol.ios"
    public static let widgetStateKey = "widgetState"

    /// The shared defaults, or nil where this build carries no app-group entitlement (the
    /// no-entitlements fallback build): the widget then has nothing to read and the app
    /// simply skips writing.
    public static var defaults: UserDefaults? { UserDefaults(suiteName: appGroup) }

    public static func writeWidgetState(_ s: HubWidgetState) {
        guard let d = defaults, let data = try? JSONEncoder().encode(s) else { return }
        d.set(data, forKey: widgetStateKey)
    }

    public static func readWidgetState() -> HubWidgetState? {
        guard let d = defaults, let data = d.data(forKey: widgetStateKey) else { return nil }
        return try? JSONDecoder().decode(HubWidgetState.self, from: data)
    }

    public static func clearWidgetState() {
        defaults?.removeObject(forKey: widgetStateKey)
    }
}
