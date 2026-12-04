import Foundation

/// The far-away alert (the `farAwayAlert` part of the combined `locate` panel feature; its own
/// panel switch in 1.4, a part of it since 1.4.6): if this iPhone unexpectedly loses
/// the Android phone, one notification says so — the owner may be walking away from the phone
/// that carries his SIMs. The mechanism is deliberately conservative:
///
/// - Only a drop of a link that was up counts, and only while still paired.
/// - A drop the app itself asked for (unpairing) never counts.
/// - The notification is scheduled `grace` minutes ahead and cancelled if the link returns,
///   so the brief separations this link has on its own (its silence-check rebuilds, a room's
///   worth of Bluetooth shadow) stay silent.
///
/// What it cannot tell apart, by design: the Android phone being switched off at home looks
/// exactly like leaving it behind. The notification's wording says "may", and the switch is
/// off until the owner turns it on.
public enum FarAwayPolicy {
    public static let defaultGraceMinutes = 3
    public static let graceRange = 1...30

    /// May this drop schedule the alert?
    public static func shouldScheduleOnDrop(featureOn: Bool, wasConnected: Bool, paired: Bool, intentional: Bool) -> Bool {
        featureOn && wasConnected && paired && !intentional
    }

    public static func clampedGrace(_ minutes: Int) -> Int {
        min(graceRange.upperBound, max(graceRange.lowerBound, minutes))
    }
}
