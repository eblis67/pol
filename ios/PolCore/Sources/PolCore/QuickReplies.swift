import Foundation

/// Quick replies (panel feature `quickReplies`, 1.4): ready-made texts offered when declining
/// a call. The chosen text is sent by the Android phone as an SMS to the caller, from the SIM
/// the call arrived on (`call.respond`). The list is the owner's, edited on the iPhone; the
/// defaults are his words.
public enum QuickReplies {
    public static let defaults: [String] = [
        "الان خودم زنگ می‌زنم",
        "در جلسه‌ام، بعداً تماس می‌گیرم",
        "لطفاً پیامک بدید",
    ]

    /// The most replies the list holds, and the longest one reply (a text, not a letter).
    public static let maxCount = 8
    public static let maxLength = 140

    /// How many of the replies a notification can offer as buttons (iOS shows a handful of
    /// actions; the in-app list is always whole).
    public static let notificationCount = 3

    /// The list as it may be kept: trimmed, empties and duplicates dropped, length-capped.
    public static func sanitized(_ list: [String]) -> [String] {
        var out: [String] = []
        for raw in list {
            let t = raw.trimmingCharacters(in: .whitespacesAndNewlines)
            if t.isEmpty || out.contains(t) { continue }
            out.append(String(t.prefix(maxLength)))
            if out.count == maxCount { break }
        }
        return out
    }

    /// The stored list, or the defaults when nothing usable is stored.
    public static func effective(_ stored: [String]?) -> [String] {
        let s = sanitized(stored ?? [])
        return s.isEmpty ? defaults : s
    }
}
