import Foundation
import Intents
import PolCore
import UIKit
import UserNotifications

/// Local notifications for new SMS: OTP codes get a Copy button, every message gets an inline Reply.
final class Notifications: NSObject, UNUserNotificationCenterDelegate {
    static let shared = Notifications()
    private let center = UNUserNotificationCenter.current()

    static let smsCategory = "SMS"
    static let otpCategory = "SMS_OTP"
    static let copyAction = "COPY_CODE"
    static let replyAction = "REPLY"
    /// The post-decline prompt's category (1.4): its buttons ARE the quick replies, so it is
    /// re-registered whenever the list (or its switch) changes. Action ids are `QR_<index>`.
    static let quickReplyCategory = "QUICK_REPLY"
    static let quickReplyPrefix = "QR_"
    /// The replies the prompt's buttons currently send (kept so registration can be rebuilt).
    private var quickReplyTexts: [String] = []
    /// True in the build variant signed with com.apple.developer.usernotifications.communication
    /// (tools/reinstall-ios.sh tries that first): iOS then shows the sender's picture large on the left with the
    /// app's icon as a small badge, like Messages. Without it iOS always puts the app icon on the left.
    static let communicationEntitled: Bool = {
        let v = Bundle.main.object(forInfoDictionaryKey: "PolCommunicationNotifications")
        return (v as? Bool) ?? ((v as? String)?.uppercased() == "YES")
    }()

    func setUp() {
        center.delegate = self
        registerCategories()
        // Simulator screenshots (-PolDemoQuiet) must not be covered by the permission alert.
        if ProcessInfo.processInfo.arguments.contains("-PolDemoQuiet") || AppModel.runningTests { return }
        center.requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
    }

    /// All categories, rebuilt whenever the quick replies change: `setNotificationCategories`
    /// replaces the whole set, so the SMS categories are re-registered alongside.
    private func registerCategories() {
        let reply = UNTextInputNotificationAction(identifier: Self.replyAction, title: String(localized: "Reply"),
                                                  options: [], textInputButtonTitle: String(localized: "Send"),
                                                  textInputPlaceholder: String(localized: "Message"))
        let copy = UNNotificationAction(identifier: Self.copyAction, title: String(localized: "Copy code"), options: [])
        var categories = [
            UNNotificationCategory(identifier: Self.smsCategory, actions: [reply], intentIdentifiers: []),
            UNNotificationCategory(identifier: Self.otpCategory, actions: [copy, reply], intentIdentifiers: []),
        ]
        if !quickReplyTexts.isEmpty {
            let actions = quickReplyTexts.prefix(QuickReplies.notificationCount).enumerated().map { i, text in
                UNNotificationAction(identifier: Self.quickReplyPrefix + String(i), title: text, options: [])
            }
            categories.append(UNNotificationCategory(identifier: Self.quickReplyCategory, actions: actions, intentIdentifiers: []))
        }
        center.setNotificationCategories(Set(categories))
    }

    /// The quick replies the post-decline prompt offers (empty: the prompt is not used).
    func refreshQuickReplyActions(_ replies: [String]) {
        guard replies != quickReplyTexts else { return }
        quickReplyTexts = replies
        registerCategories()
    }

    /// Shown as a communication notification, the way Messages does it: the sender's photo (or monogram)
    /// on the left, their name as the title, grouped per conversation.
    /// [otp] is the panel's one-time-code switch: while it is off, a code in the text is just text —
    /// no Copy button, no time-sensitive treatment (the caller passes the model's feature state).
    func showSms(_ m: Sms, from name: String, photo: String? = nil, sim: String? = nil, otp: Bool = true) {
        let content = UNMutableNotificationContent()
        content.title = name
        if let sim { content.subtitle = sim }   // which SIM it came in on (two SIMs only)
        content.sound = .default
        content.threadIdentifier = "sms-\(m.thread)"
        content.userInfo = ["thread": m.thread, "addr": m.addr, "sub": m.sub ?? -1]
        if otp, let code = OTPExtractor.extract(m.body) {
            content.categoryIdentifier = Self.otpCategory
            content.userInfo["code"] = code
            content.interruptionLevel = .timeSensitive
        } else {
            content.categoryIdentifier = Self.smsCategory
        }
        let plain = MessageText.plain(m.body)
        content.body = plain

        let image = INImage(imageData: AvatarImage.png(name: name, photo: photo))
        let sender = INPerson(personHandle: INPersonHandle(value: m.addr, type: .phoneNumber), nameComponents: nil,
                              displayName: name, image: image, contactIdentifier: nil, customIdentifier: m.addr)
        let intent = INSendMessageIntent(recipients: nil, outgoingMessageType: .outgoingMessageText, content: plain,
                                         speakableGroupName: nil, conversationIdentifier: "sms-\(m.thread)",
                                         serviceName: nil, sender: sender, attachments: nil)
        intent.setImage(image, forParameterNamed: \.sender)
        let interaction = INInteraction(intent: intent, response: nil)
        interaction.direction = .incoming
        interaction.donate(completion: nil)
        // Entitled build: a communication notification (sender's picture on the left, app icon as badge).
        // Otherwise iOS keeps the app icon on the left; then a real contact photo, clean, is shown as the
        // thumbnail on the right, and nothing when the sender has no photo.
        var final: UNNotificationContent = content
        if Self.communicationEntitled, let c = try? content.updating(from: intent) {
            final = c
        } else if let photo, let attachment = Self.photoAttachment(photo, key: "sms-\(m.id)") {
            content.attachments = [attachment]
        }
        center.add(UNNotificationRequest(identifier: "sms-\(m.id)", content: final, trigger: nil))
    }

    /// The sender's own photo as a notification thumbnail file (iOS moves the file into its store).
    static func photoAttachment(_ photo: String, key: String) -> UNNotificationAttachment? {
        guard let data = Data(base64Encoded: photo), UIImage(data: data) != nil else { return nil }
        let png = AvatarImage.png(name: "", photo: photo, side: 180)
        let dir = FileManager.default.temporaryDirectory.appendingPathComponent("notif", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let url = dir.appendingPathComponent("\(key)-\(UUID().uuidString).png")
        guard (try? png.write(to: url)) != nil else { return nil }
        return try? UNNotificationAttachment(identifier: "photo", url: url,
                                             options: [UNNotificationAttachmentOptionsTypeHintKey: "public.png"])
    }

    /// "Missed Call" from a name or number, with the SIM (two SIMs only), as Phone shows it.
    func showMissedCall(_ c: CallEntry, from name: String, sim: String?) {
        let content = UNMutableNotificationContent()
        content.title = String(localized: "Missed Call")
        content.body = [name, sim].compactMap { $0 }.joined(separator: " · ")
        content.sound = .default
        content.threadIdentifier = "missed-calls"
        center.add(UNNotificationRequest(identifier: "missed-\(c.id)", content: content, trigger: nil))
    }

    /// The same missed call, but silent: the night rule silenced its ring, so its missed-call
    /// note must not make the sound the rule exists to spare (1.4).
    func showMissedCallSilent(_ c: CallEntry, from name: String, sim: String?) {
        let content = UNMutableNotificationContent()
        content.title = String(localized: "Missed Call")
        content.body = [name, sim].compactMap { $0 }.joined(separator: " · ")
        content.interruptionLevel = .passive
        content.threadIdentifier = "missed-calls"
        center.add(UNNotificationRequest(identifier: "missed-\(c.id)", content: content, trigger: nil))
    }

    /// A call the night rule kept from ringing (1.4): noted quietly, without sound or banner
    /// urgency — it is still ringing on the Android phone and can be answered there.
    func showSilencedCall(from name: String, sim: String?) {
        let content = UNMutableNotificationContent()
        content.title = name
        content.body = [String(localized: "Silenced by the night rule"), sim].compactMap { $0 }.joined(separator: " · ")
        content.interruptionLevel = .passive
        content.threadIdentifier = "missed-calls"
        center.add(UNNotificationRequest(identifier: "silenced-\(UUID().uuidString)", content: content, trigger: nil))
    }

    /// Hub battery alerts (1.4): the Android phone's battery, watched from its status stream.
    func showBatteryLow(level: Int, device: String) {
        let content = UNMutableNotificationContent()
        content.title = String(localized: "The Android phone's battery is low")
        content.body = String(localized: "\(device) is at \(level)%.")
        content.sound = .default
        center.add(UNNotificationRequest(identifier: "battery-low", content: content, trigger: nil))
    }

    func showBatteryFull(device: String) {
        let content = UNMutableNotificationContent()
        content.title = String(localized: "The Android phone is fully charged")
        content.body = String(localized: "\(device) reached 100%.")
        content.sound = .default
        center.add(UNNotificationRequest(identifier: "battery-full", content: content, trigger: nil))
    }

    /// After a call is declined on this iPhone (1.4): offer the quick replies as buttons.
    /// Tapping one texts the caller from this iPhone's normal send path (the call is already
    /// declined; the in-call Message button is the one that goes through `call.respond`).
    func showQuickReplyPrompt(num: String, name: String, sub: Int?, replies: [String]) {
        guard !replies.isEmpty, !num.isEmpty else { return }
        let content = UNMutableNotificationContent()
        content.title = name
        content.body = String(localized: "Reply with a text?")
        content.categoryIdentifier = Self.quickReplyCategory
        content.userInfo = ["addr": num, "sub": sub ?? -1,
                            "texts": Array(replies.prefix(QuickReplies.notificationCount))]
        center.add(UNNotificationRequest(identifier: "quickreply-\(num)", content: content, trigger: nil))
    }

    /// Removes delivered notifications of a conversation (it was read on another device).
    func clearSms(thread: Int64) {
        center.getDeliveredNotifications { [center] list in
            let ids = list.filter { $0.request.content.threadIdentifier == "sms-\(thread)" }.map { $0.request.identifier }
            if !ids.isEmpty { center.removeDeliveredNotifications(withIdentifiers: ids) }
        }
    }

    /// Removes delivered notifications of deleted messages.
    func clearSms(ids: [Int64]) {
        center.removeDeliveredNotifications(withIdentifiers: ids.map { "sms-\($0)" })
    }

    func updateBadge(_ n: Int) {
        center.setBadgeCount(n)
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, willPresent notification: UNNotification,
                                withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void) {
        completionHandler([.banner, .sound, .list])
    }

    func userNotificationCenter(_ center: UNUserNotificationCenter, didReceive response: UNNotificationResponse,
                                withCompletionHandler completionHandler: @escaping () -> Void) {
        let info = response.notification.request.content.userInfo
        switch response.actionIdentifier {
        case let action where action.hasPrefix(Self.quickReplyPrefix):
            let i = Int(action.dropFirst(Self.quickReplyPrefix.count)) ?? -1
            if let texts = info["texts"] as? [String], texts.indices.contains(i), let addr = info["addr"] as? String {
                let sub = (info["sub"] as? Int).flatMap { $0 >= 0 ? $0 : nil }
                let text = texts[i]
                Task { @MainActor in
                    AppModel.shared.sendSms(to: addr, body: text, sub: sub)
                    AppModel.shared.persistNow()
                    completionHandler()
                }
                return
            }
        case Self.copyAction:
            UIPasteboard.general.string = info["code"] as? String
        case Self.replyAction:
            if let text = (response as? UNTextInputNotificationResponse)?.userText, let addr = info["addr"] as? String {
                let sub = (info["sub"] as? Int).flatMap { $0 >= 0 ? $0 : nil }
                Task { @MainActor in
                    AppModel.shared.sendSms(to: addr, body: text, sub: sub)
                    // Replying means it was read (as in Messages).
                    if let thread = info["thread"] as? Int64 { AppModel.shared.markRead(thread: thread) }
                    // On disk before iOS may suspend us: the outbox survives even if the app is then killed.
                    AppModel.shared.persistNow()
                    completionHandler()
                }
                return
            }
        case UNNotificationDefaultActionIdentifier:
            if let thread = info["thread"] as? Int64 {
                Task { @MainActor in Router.shared.open(thread: thread) }
            }
        default:
            break
        }
        completionHandler()
    }
}

/// Contact photo or an iOS-style grey monogram, as PNG data for notifications.
enum AvatarImage {
    static func initials(_ name: String) -> String? {
        let letters = name.split(separator: " ").prefix(2).compactMap { $0.first }.filter { $0.isLetter }
        return letters.isEmpty ? nil : String(letters).uppercased()
    }

    static func png(name: String, photo: String?, side: CGFloat = 120) -> Data {
        let size = CGSize(width: side, height: side)
        let image = UIGraphicsImageRenderer(size: size).image { ctx in
            let rect = CGRect(origin: .zero, size: size)
            UIBezierPath(ovalIn: rect).addClip()
            if let photo, let data = Data(base64Encoded: photo), let img = UIImage(data: data) {
                let scale = max(side / img.size.width, side / img.size.height)
                let w = img.size.width * scale, h = img.size.height * scale
                img.draw(in: CGRect(x: (side - w) / 2, y: (side - h) / 2, width: w, height: h))
                return
            }
            let colors = [UIColor(red: 0.65, green: 0.67, blue: 0.72, alpha: 1).cgColor,   // theme: ok, Apple's contact-avatar grey
                          UIColor(red: 0.52, green: 0.54, blue: 0.58, alpha: 1).cgColor] as CFArray   // theme: ok, Apple's contact-avatar grey
            if let g = CGGradient(colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colors, locations: [0, 1]) {
                ctx.cgContext.drawLinearGradient(g, start: .zero, end: CGPoint(x: 0, y: side), options: [])
            }
            if let text = initials(name) {
                let attrs: [NSAttributedString.Key: Any] = [
                    .font: UIFont.systemFont(ofSize: side * 0.42, weight: .medium), .foregroundColor: UIColor.white]
                let t = text as NSString
                let ts = t.size(withAttributes: attrs)
                t.draw(at: CGPoint(x: (side - ts.width) / 2, y: (side - ts.height) / 2), withAttributes: attrs)
            } else if let symbol = UIImage(systemName: "person.fill")?.withTintColor(.white, renderingMode: .alwaysOriginal) {
                let d = side * 0.56
                symbol.draw(in: CGRect(x: (side - d) / 2, y: (side - d) / 2, width: d, height: d))
            }
        }
        return image.pngData() ?? Data()
    }
}
