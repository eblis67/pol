import Foundation

/// Per-SIM ringtones (panel feature `simRingtones`, 1.4). What iOS actually permits: CallKit
/// plays ONE sound for an app's incoming calls — the `ringtoneSound` of the provider
/// configuration, naming a sound file inside the app bundle. There is no per-call ringtone
/// API, and an app cannot use the ringtones of the user's own library. Pol therefore points
/// the configuration at the arriving call's SIM tone just before reporting that call, and
/// back to the default (no file: the user's own iPhone ringtone) for calls on other SIMs.
///
/// The catalogue is data only; the sound files live in the app bundle, and the settings UI
/// names the tones for display.
public enum SimRingtones {
    public struct Tone: Equatable, Sendable, Identifiable {
        /// Stable id, stored in the owner's picks.
        public var id: String
        /// The bundle file CallKit is pointed at; nil is the system default (the user's own ringtone).
        public var file: String?

        public init(id: String, file: String?) {
            self.id = id
            self.file = file
        }
    }

    public static let defaultTone = Tone(id: "default", file: nil)

    public static let catalogue: [Tone] = [
        defaultTone,
        Tone(id: "classic", file: "tone-classic.wav"),
        Tone(id: "chime", file: "tone-chime.wav"),
        Tone(id: "bells", file: "tone-bells.wav"),
        Tone(id: "digital", file: "tone-digital.wav"),
        Tone(id: "melody", file: "tone-melody.wav"),
    ]

    public static func tone(_ id: String?) -> Tone {
        catalogue.first { $0.id == id } ?? defaultTone
    }

    /// The file the provider configuration should name for a call arriving on `sub`, given the
    /// owner's picks (subscription id → tone id). Nil: leave CallKit on the system default.
    public static func file(forSub sub: Int?, picks: [Int: String]) -> String? {
        guard let sub, let id = picks[sub] else { return nil }
        return tone(id).file
    }
}
