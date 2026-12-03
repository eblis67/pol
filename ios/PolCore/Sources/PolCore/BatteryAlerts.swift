import Foundation

/// Hub battery alerts (panel feature `batteryAlerts`, 1.4): this iPhone is told when the Android
/// phone's battery runs low and when it finishes charging. The judgement is pure and lives here:
/// the app feeds every `status` sample in and posts a notification for each event that comes out.
///
/// An event fires once per crossing. The low alert re-arms only once the level has climbed
/// back above the threshold plus a small hysteresis, so a battery hovering at the line does
/// not repeat the alert. The state is the app's to persist between samples (and across
/// launches, so a relaunch does not re-fire an alert the user already saw).
public enum BatteryAlertPolicy {
    public struct Settings: Codable, Equatable, Sendable {
        /// Percent at or below which the battery counts as low.
        public var lowThreshold: Int
        /// Also announce a full charge.
        public var announceFull: Bool

        public init(lowThreshold: Int = 20, announceFull: Bool = true) {
            self.lowThreshold = min(50, max(5, lowThreshold))
            self.announceFull = announceFull
        }

        public static let `default` = Settings()
    }

    public struct Sample: Codable, Equatable, Sendable {
        public var level: Int
        public var charging: Bool

        public init(level: Int, charging: Bool) {
            self.level = min(100, max(0, level))
            self.charging = charging
        }
    }

    public enum Event: Equatable, Sendable {
        case low, full
    }

    /// What the app keeps between samples.
    public struct State: Codable, Equatable, Sendable {
        /// The previous sample (nil before the first).
        public var last: Sample?
        /// The low alert may fire (it may not while the battery is still at/below the line).
        public var lowArmed: Bool

        public init(last: Sample? = nil, lowArmed: Bool = true) {
            self.last = last
            self.lowArmed = lowArmed
        }
    }

    /// Feed one sample; returns the events it raises and the state to keep. `initial` marks the
    /// first sample after the feature was switched on: an already-low battery is announced once
    /// (its crossing happened while nobody watched), a battery that is already full is not (it
    /// did not finish charging just now).
    public static func evaluate(_ state: State, _ now: Sample, settings: Settings, initial: Bool = false)
        -> (events: [Event], state: State)
    {
        var s = state
        var events: [Event] = []

        if now.level > settings.lowThreshold + 5 {
            s.lowArmed = true
        } else if s.lowArmed, now.level <= settings.lowThreshold,
                  initial || (s.last.map { $0.level > settings.lowThreshold } ?? false) {
            events.append(.low)
            s.lowArmed = false
        }

        if settings.announceFull, now.charging, now.level >= 100, let prev = s.last, prev.level < 100 {
            events.append(.full)
        }

        s.last = now
        return (events, s)
    }
}
