import Foundation
import UserNotifications

/// Day-6 renewal reminder (panel feature `renewal`, 1.1). This install is signed with a free Apple
/// account: when the provisioning profile expires (Signing.expiry, seven days after the install was
/// signed) the app stops opening at all. While the switch is on, a local notification is kept
/// scheduled for the day before expiry — scheduled ahead of time, because on the last day the app
/// may no longer open to remind anyone. Refreshing the install moves the expiry, and the next launch
/// re-schedules against the new date. Local only, like everything in Pol.
enum RenewalReminder {
    static let requestId = "renewal-day6"

    static func refresh(enabled: Bool) {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [requestId])
        guard enabled, let expiry = Signing.expiry else { return }
        let fire = expiry.addingTimeInterval(-24 * 3600)
        guard fire > Date() else { return }
        let content = UNMutableNotificationContent()
        content.title = String(localized: "Pol expires tomorrow")
        content.body = String(localized: "Refresh Pol from a computer today: tomorrow the free signature runs out and the app will no longer open.")
        content.sound = .default
        let comps = Calendar.current.dateComponents([.year, .month, .day, .hour, .minute], from: fire)
        center.add(UNNotificationRequest(identifier: requestId, content: content,
                                         trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)))
    }
}
