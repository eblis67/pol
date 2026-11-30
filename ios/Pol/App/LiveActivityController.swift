import ActivityKit
import Foundation
import PolCore

/// The Live Activity's app-side half (docs/LIVE-ACTIVITY.md): `LiveActivityPolicy` in PolCore
/// decides what should be on the Lock Screen, this executes it against ActivityKit. Safe to call on
/// any iOS version — Live Activities begin at 16.1, and before that everything here is a no-op.
@MainActor
final class LiveActivityController {
    /// Whether the activity may run is the control panel's `liveActivity` switch (§5.4, off by
    /// default): the driver reads it from the model on every refresh, so flipping the switch on any
    /// phone starts or ends the activity here.

    /// Re-decide from the model's current state. Called whenever an input changes: the link, a new
    /// status, a call, entering or leaving the demo, the switch itself.
    func refresh(from model: AppModel) {
        guard #available(iOS 16.1, *) else { return }
        LiveActivityDriver.shared.refresh(from: model)
    }

    /// End every running activity at once (the pairing changed: whatever is on the Lock Screen
    /// belongs to the previous phone — including any a previous process left behind).
    func endNow() {
        guard #available(iOS 16.1, *) else { return }
        LiveActivityDriver.shared.endNow()
    }
}

@available(iOS 16.1, *)
@MainActor
private final class LiveActivityDriver {
    static let shared = LiveActivityDriver()

    private var activity: Activity<PhoneActivityAttributes>?
    /// The state last pushed (or adopted from a previous process): the policy's `current`.
    private var current: PhoneLiveState?

    func refresh(from model: AppModel) {
        reconcileActivities()
        let next: PhoneLiveState?
        if model.linkState.isConnected, !model.demoActive, let status = model.status {
            let call = PhoneLiveState.pickCall(from: Array(model.activeCalls.values))
            next = PhoneLiveState.make(status: status, deviceName: model.peerName, linked: true,
                                       call: call,
                                       callLabel: call.map { model.displayName($0.num) },
                                       peerOffsetMs: model.link.peerClockOffsetMs)
        } else {
            next = nil
        }
        switch LiveActivityPolicy.decide(enabled: model.features.isOn(Feature.liveActivity), paired: model.isPaired,
                                         demo: model.demoActive, connected: model.linkState.isConnected,
                                         current: current, next: next) {
        case .none:
            break
        case .start(let state):
            start(state)
        case .update(let state):
            update(state)
        case .end(let final, let immediate):
            end(final: final, immediate: immediate)
        }
    }

    /// End every live activity, tracked or not: the pairing changed, so whatever is on the Lock
    /// Screen belongs to the previous phone. (Before 1.0.5 this ended only the instance this
    /// process happened to track, and an activity left by a previous process survived unpairing —
    /// and even the panel switch being turned off.)
    func endNow() {
        let live = Self.liveActivities()
        activity = nil
        current = nil
        for a in live {
            Task { await end(a, final: nil, dismissalPolicy: .immediate) }
        }
    }

    /// Every activity of ours that can still be updated (not ended, not dismissed).
    private static func liveActivities() -> [Activity<PhoneActivityAttributes>] {
        Activity<PhoneActivityAttributes>.activities
            .filter { $0.activityState != .ended && $0.activityState != .dismissed }
    }

    /// One activity per paired phone. A previous process may have left one running (iOS
    /// relaunches the app for Bluetooth events): adopt it instead of starting a second one. A
    /// link flap can also have minted a fresh activity next to the previous one's final state:
    /// any live activity beyond the adopted one is a leftover — end it at once, so the Lock
    /// Screen never stacks a stale snapshot next to the live one. An adopted activity that has
    /// since ended is dropped.
    private func reconcileActivities() {
        let live = Self.liveActivities()
        if let activity, !live.contains(where: { $0.id == activity.id }) {
            self.activity = nil
            current = nil
        }
        if activity == nil, let survivor = live.first {
            activity = survivor
            current = state(of: survivor)
        }
        for extra in live where extra.id != activity?.id {
            Task { await end(extra, final: nil, dismissalPolicy: .immediate) }
        }
    }

    private func start(_ state: PhoneLiveState) {
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        do {
            activity = try request(state)
            current = state
        } catch {
            // Live Activities off for this app in iOS Settings, or the system refused: stay quiet —
            // the next status change retries, and nothing in the app depends on this.
            NSLog("[live] start failed: %@", "\(error)")
        }
    }

    private func update(_ state: PhoneLiveState) {
        guard let activity else { return }
        current = state
        Task { await update(activity, with: state) }
    }

    private func end(final: PhoneLiveState?, immediate: Bool) {
        // Whatever else is live goes at once, with no final state: an end decision (the switch
        // off, unpairing, the demo, the link down) must clear the Lock Screen, not leave a
        // leftover activity next to this one's final state.
        let others = Self.liveActivities().filter { $0.id != activity?.id }
        for a in others {
            Task { await end(a, final: nil, dismissalPolicy: .immediate) }
        }
        guard let activity else { current = nil; return }
        self.activity = nil
        current = nil
        let policy: ActivityUIDismissalPolicy = immediate ? .immediate : .after(Date().addingTimeInterval(5 * 60))
        Task { await end(activity, final: final, dismissalPolicy: policy) }
    }

    // MARK: ActivityKit, 16.1 and 16.2 shapes

    /// Silence marks the activity stale: if this app dies and the phone later dies too, the Lock
    /// Screen must not show old facts as fresh. An hour for the phone facts (they age slowly) —
    /// but only five minutes while a call is featured: a call line that no update has confirmed
    /// for five minutes is not trustworthy, and the widget drops it once stale (2026-11-30: a
    /// finished call posed as "Calling…" for far longer). Any real change refreshes it first.
    private func staleDate(for state: PhoneLiveState) -> Date {
        Date().addingTimeInterval(state.call != nil ? 5 * 60 : 60 * 60)
    }

    private func state(of activity: Activity<PhoneActivityAttributes>) -> PhoneLiveState {
        if #available(iOS 16.2, *) { return activity.content.state }
        return activity.contentState
    }

    private func request(_ state: PhoneLiveState) throws -> Activity<PhoneActivityAttributes> {
        if #available(iOS 16.2, *) {
            return try Activity.request(attributes: PhoneActivityAttributes(),
                                        content: ActivityContent(state: state, staleDate: staleDate(for: state)),
                                        pushType: nil)
        }
        return try Activity.request(attributes: PhoneActivityAttributes(), contentState: state, pushType: nil)
    }

    private func update(_ activity: Activity<PhoneActivityAttributes>, with state: PhoneLiveState) async {
        if #available(iOS 16.2, *) {
            await activity.update(ActivityContent(state: state, staleDate: staleDate(for: state)))
        } else {
            await activity.update(using: state)
        }
    }

    private func end(_ activity: Activity<PhoneActivityAttributes>, final: PhoneLiveState?,
                     dismissalPolicy: ActivityUIDismissalPolicy) async {
        if #available(iOS 16.2, *) {
            await activity.end(final.map { ActivityContent(state: $0, staleDate: nil) },
                               dismissalPolicy: dismissalPolicy)
        } else {
            await activity.end(using: final, dismissalPolicy: dismissalPolicy)
        }
    }
}
