import Foundation

/// The night rule (panel feature `nightRule`, 1.4): during the window, incoming calls from
/// callers who are not Favourites do not ring on this iPhone. CallKit offers no way to ring a
/// reported call silently, so the app does not report such a call to CallKit at all: it keeps
/// ringing on the Android phone (where it can be answered), shows here as a silent
/// notification, and lands in Recents as a missed call. Favourites ring exactly as always.
///
/// The window arithmetic is pure and lives here (minutes into the day, so no timezone or
/// calendar edge cases leak in); the app supplies the favourite check.
public enum NightRule {
    public struct Settings: Codable, Equatable, Sendable {
        /// Minutes into the day the quiet window starts (default 23:00).
        public var startMinutes: Int
        /// Minutes into the day it ends (default 07:00; earlier than the start: it wraps midnight).
        public var endMinutes: Int

        public init(startMinutes: Int = 23 * 60, endMinutes: Int = 7 * 60) {
            self.startMinutes = min(1439, max(0, startMinutes))
            self.endMinutes = min(1439, max(0, endMinutes))
        }

        public static let `default` = Settings()
    }

    /// Is `minutesOfDay` inside the window? A window whose start equals its end is empty
    /// (never active), never the whole day.
    public static func isActive(minutesOfDay: Int, settings: Settings) -> Bool {
        let m = ((minutesOfDay % 1440) + 1440) % 1440
        let s = settings.startMinutes, e = settings.endMinutes
        if s == e { return false }
        if s < e { return m >= s && m < e }
        return m >= s || m < e
    }

    public static func isActive(at date: Date, settings: Settings, calendar: Calendar = .current) -> Bool {
        let c = calendar.dateComponents([.hour, .minute], from: date)
        return isActive(minutesOfDay: (c.hour ?? 0) * 60 + (c.minute ?? 0), settings: settings)
    }

    /// The whole rule for one incoming call: it is silenced only inside the window and only
    /// when the caller is not a Favourite.
    public static func silences(isFavourite: Bool, at date: Date, settings: Settings, calendar: Calendar = .current) -> Bool {
        !isFavourite && isActive(at: date, settings: settings, calendar: calendar)
    }
}
