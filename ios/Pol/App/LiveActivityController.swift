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
    /// Activities whose end has been sent but that have not been observed gone yet. An end
    /// still in flight must never be adopted back as the live one: a link flap could
    /// otherwise revive an activity on its way out, force a second one to start, and stack
    /// the two on the Lock Screen.
    private var endingIds: Set<String> = []
    /// A link-down end waiting out a possible flap (see `deferEnd`).
    private var pendingEnd: Task<Void, Never>?
    /// The activity this process itself showed the final "out of reach" state on. A
    /// final-state card adopted from a previous process is a leftover — nothing is waiting
    /// it out any more — and is cleaned up instead (see `dropStaleFinalState`).
    private var finalShownId: String?

    /// How long the "out of reach" card stays before it is really ended when the link stays
    /// down: long enough to absorb the link's own silence-check rebuilds and brief
    /// separations, which are normal for this link and must not churn the Lock Screen.
    private static let linkDownGrace: Duration = .seconds(120)

    func refresh(from model: AppModel) {
        reconcileActivities()
        dropStaleFinalState(linkUp: model.linkState.isConnected)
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
            // The policy's one lingering end is the link-down one; the driver makes it
            // flap-tolerant (see `deferEnd`). Every other end is immediate, as decided.
            if immediate { end(final: final, immediate: true) } else { deferEnd(final: final) }
        }
    }

    /// End every live activity, tracked or not: the pairing changed, so whatever is on the Lock
    /// Screen belongs to the previous phone. (Before 1.0.5 this ended only the instance this
    /// process happened to track, and an activity left by a previous process survived unpairing —
    /// and even the panel switch being turned off.)
    func endNow() {
        cancelPendingEnd()
        finalShownId = nil
        let live = Self.liveActivities()
        activity = nil
        current = nil
        for a in live { retire(a, final: nil) }
    }

    /// Every activity of ours that can still be updated (not ended, not dismissed).
    private static func liveActivities() -> [Activity<PhoneActivityAttributes>] {
        Activity<PhoneActivityAttributes>.activities
            .filter { $0.activityState != .ended && $0.activityState != .dismissed }
    }

    /// One activity per paired phone. A previous process may have left one running (iOS
    /// relaunches the app for Bluetooth events): adopt it instead of starting a second one —
    /// the live one (link up in its content) over a final-state leftover when both exist.
    /// Any live activity beyond the adopted one is a leftover — end it at once, so the Lock
    /// Screen never stacks a stale snapshot next to the live one. An activity whose end is
    /// already in flight is never adopted back. An adopted activity that has since ended is
    /// dropped.
    private func reconcileActivities() {
        // Ends observed gone are forgotten; ends still landing stay marked.
        endingIds.formIntersection(Set(Activity<PhoneActivityAttributes>.activities.map(\.id)))
        let live = Self.liveActivities().filter { !endingIds.contains($0.id) }
        if let tracked = activity, !live.contains(where: { $0.id == tracked.id }) {
            self.activity = nil
            current = nil
            if finalShownId == tracked.id { finalShownId = nil }
        }
        if activity == nil, let survivor = live.first(where: { state(of: $0).linked }) ?? live.first {
            activity = survivor
            current = state(of: survivor)
        }
        for extra in live where extra.id != activity?.id {
            retire(extra, final: nil)
        }
    }

    /// A final-state ("out of reach") card left behind by a previous process: the grace
    /// that was waiting it out died with that process, the policy leaves a down card alone
    /// while the link is down, and the card would otherwise sit on the Lock Screen until
    /// the link happens to return — end it at once. A final state this process showed is
    /// exempt: its grace period is still running (see `deferEnd`).
    private func dropStaleFinalState(linkUp: Bool) {
        guard !linkUp, let activity, finalShownId != activity.id,
              let state = current, !state.linked else { return }
        end(final: nil, immediate: true)
    }

    /// The link-down end, made flap-tolerant. The final state is shown on the SAME activity
    /// and the activity is ended only once the link has stayed down for the grace period;
    /// if the link returns first, the policy's update simply revives the same card. Before
    /// this, the activity was ended at once with a lingering dismissal — and when the link
    /// returned inside the linger (a few minutes), a fresh activity started next to the
    /// first one's "out of reach" final state: two cards for one phone (2026-12-01).
    private func deferEnd(final: PhoneLiveState?) {
        guard let final, let activity else { end(final: final, immediate: true); return }
        if current != final {
            current = final
            finalShownId = activity.id
            let a = activity
            Task { await updateFinal(a, with: final) }
        }
        guard pendingEnd == nil else { return }
        let id = activity.id
        pendingEnd = Task { [weak self] in
            try? await Task.sleep(for: Self.linkDownGrace)
            guard let self, !Task.isCancelled else { return }
            self.pendingEnd = nil
            // Still down, and still that same card showing the final state: end it for real.
            guard self.activity?.id == id, self.current?.linked == false else { return }
            self.end(final: nil, immediate: true)
        }
    }

    private func cancelPendingEnd() {
        pendingEnd?.cancel()
        pendingEnd = nil
    }

    /// Ends one activity and marks its end as in flight, so reconciliation never adopts it
    /// back while the end is still landing.
    private func retire(_ a: Activity<PhoneActivityAttributes>, final: PhoneLiveState?,
                        dismissalPolicy: ActivityUIDismissalPolicy = .immediate) {
        endingIds.insert(a.id)
        Task { await end(a, final: final, dismissalPolicy: dismissalPolicy) }
    }

    private func start(_ state: PhoneLiveState) {
        guard ActivityAuthorizationInfo().areActivitiesEnabled else { return }
        cancelPendingEnd()
        do {
            activity = try request(state)
            current = state
            finalShownId = nil
        } catch {
            // Live Activities off for this app in iOS Settings, or the system refused: stay quiet —
            // the next status change retries, and nothing in the app depends on this.
            NSLog("[live] start failed: %@", "\(error)")
        }
    }

    private func update(_ state: PhoneLiveState) {
        guard let activity else { return }
        // The link is back (or the facts simply moved on): any waiting link-down end is off,
        // and the same card carries the new state — never a second activity.
        cancelPendingEnd()
        finalShownId = nil
        current = state
        Task { await update(activity, with: state) }
    }

    private func end(final: PhoneLiveState?, immediate: Bool) {
        cancelPendingEnd()
        finalShownId = nil
        // Whatever else is live goes at once, with no final state: an end decision (the switch
        // off, unpairing, the demo, the link down for good) must clear the Lock Screen, not leave a
        // leftover activity next to this one's final state.
        let others = Self.liveActivities().filter { $0.id != activity?.id }
        for a in others { retire(a, final: nil) }
        guard let activity else { current = nil; return }
        self.activity = nil
        current = nil
        let policy: ActivityUIDismissalPolicy = immediate ? .immediate : .after(Date().addingTimeInterval(5 * 60))
        retire(activity, final: final, dismissalPolicy: policy)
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

    /// The final state shown while a link-down end waits out its grace: like an end's
    /// content, it carries no stale date — it is the last word until the link returns or
    /// the grace runs out, not a fact that ages.
    private func updateFinal(_ activity: Activity<PhoneActivityAttributes>, with state: PhoneLiveState) async {
        if #available(iOS 16.2, *) {
            await activity.update(ActivityContent(state: state, staleDate: nil))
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
