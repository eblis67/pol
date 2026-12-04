import Foundation
import PolCore
import UserNotifications

/// The far-away alert (the `farAwayAlert` part of the `locate` panel feature, 1.4). When the link to the Android phone
/// drops unexpectedly, one notification is scheduled a few minutes out; if the link returns
/// first it is cancelled, so the link's own brief rebuilds never reach the user. It fires only
/// if the link is still down when the grace runs out — which is also why it cannot tell
/// "left the phone behind" from "the phone was switched off at home": the wording says *may*.
enum FarAwayAlert {
    static let requestId = "far-away"

    static func schedule(afterMinutes minutes: Int, device: String) {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [requestId])
        let content = UNMutableNotificationContent()
        content.title = String(localized: "Pol lost touch with the Android phone")
        content.body = String(localized: "The link to \(device) has been down for a while. You may be leaving it behind.")
        content.sound = .default
        let trigger = UNTimeIntervalNotificationTrigger(
            timeInterval: TimeInterval(FarAwayPolicy.clampedGrace(minutes) * 60), repeats: false)
        center.add(UNNotificationRequest(identifier: requestId, content: content, trigger: trigger))
    }

    static func cancel() {
        UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: [requestId])
    }
}
