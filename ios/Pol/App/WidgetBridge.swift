import Foundation
import PolCore
import WidgetKit

/// The home-screen widget's app-side half (1.4): whenever the Live Activity would refresh,
/// the same state is written into the shared app group for the widget extension, and the
/// widget's timeline is reloaded when the facts actually changed. The widget never shows
/// demo data: in the demo (or unpaired) the shared state is cleared and the widget falls
/// back to its placeholder. While the link is down the last known facts stay, marked
/// not-linked, so the widget says "last seen" instead of pretending they are live.
@MainActor
enum WidgetBridge {
    static func refresh(from model: AppModel) {
        guard model.isPaired, !model.demoActive else {
            if PolShared.readWidgetState() != nil {
                PolShared.clearWidgetState()
                WidgetCenter.shared.reloadTimelines(ofKind: "PolWidget")
            }
            return
        }
        let next: PhoneLiveState
        if model.linkState.isConnected, let status = model.status {
            let call = PhoneLiveState.pickCall(from: Array(model.activeCalls.values))
            next = PhoneLiveState.make(status: status, deviceName: model.peerName, linked: true,
                                       call: call,
                                       callLabel: call.map { model.displayName($0.num) },
                                       peerOffsetMs: model.link.peerClockOffsetMs)
        } else if let old = PolShared.readWidgetState() {
            next = old.state.withLinked(false).withCall(nil)
        } else {
            return   // nothing known yet: the widget keeps its placeholder
        }
        let changed = PolShared.readWidgetState()?.state != next
        PolShared.writeWidgetState(HubWidgetState(state: next, updatedAt: Date()))
        if changed { WidgetCenter.shared.reloadTimelines(ofKind: "PolWidget") }
    }
}
