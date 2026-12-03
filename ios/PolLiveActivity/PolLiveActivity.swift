import ActivityKit
import SwiftUI
import PolCore
import WidgetKit

/// The Live Activity's UI (docs/LIVE-ACTIVITY.md): everything the Lock Screen and the Dynamic
/// Island show of the Android phone. The app starts, updates and ends the activity
/// (`LiveActivityController`); this extension only renders `PhoneLiveState`, which both sides take
/// from PolCore so the type can never drift.
@main
struct PolLiveActivityBundle: WidgetBundle {
    var body: some Widget {
        PhoneLiveActivity()
    }
}

/// Whether the system has marked the activity stale. `ActivityViewContext.isStale` needs
/// iOS 16.2 in an app extension and this extension still supports 16.1 — where no stale date
/// exists either (it arrived with 16.2's `ActivityContent`), so "never stale" is honest there.
private func activityIsStale(_ context: ActivityViewContext<PhoneActivityAttributes>) -> Bool {
    if #available(iOS 16.2, *) { return context.isStale }
    return false
}

struct PhoneLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: PhoneActivityAttributes.self) { context in
            LockScreenView(state: context.state, stale: activityIsStale(context))
        } dynamicIsland: { context in
            DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(context.state.device).font(.headline).lineLimit(1)
                        // Every SIM, not just the featured one: during a call the bottom region
                        // carries the call line instead of the SIM list, so this is the only
                        // place the expanded island can show both (before 1.2.3 it showed one).
                        ForEach(context.state.sims, id: \.slot) { sim in SimLine(sim: sim) }
                    }
                }
                DynamicIslandExpandedRegion(.trailing) {
                    BatteryView(state: context.state).font(.headline)
                }
                DynamicIslandExpandedRegion(.bottom) {
                    ExpandedBottom(state: context.state, stale: activityIsStale(context))
                }
            } compactLeading: {
                HStack(spacing: 2) {
                    // Two SIMs side by side fill the region on their own, so the antenna icon
                    // steps aside for them; it stays beside a single SIM, and returns (slashed)
                    // while the link is down, where CompactSims falls back to the featured SIM.
                    if context.state.sims.count <= 1 || !context.state.linked {
                        Image(systemName: context.state.linked ? "antenna.radiowaves.left.and.right" : "antenna.radiowaves.left.and.right.slash")
                    }
                    CompactSims(state: context.state)
                }
            } compactTrailing: {
                BatteryView(state: context.state)
            } minimal: {
                Image(systemName: batteryIcon(context.state))
            }
            .keylineTint(.teal)
        }
    }
}

/// The SIMs in the compact island. Two SIMs sit side by side in ONE row — bars and network
/// label each — as the owner asked («کنار هم باشن، نه روی هم»): 1.2.3 stacked them, a row
/// each; 1.2.4 put them beside each other with their labels, and he found the pill
/// stretched («نوار ابزار کشیده شده»); 1.2.5 dropped the labels to narrow it, and he asked
/// for the labels back («نوشته های lte یا ۳g یا ۴g هم باشه») — so 1.2.6 restores them,
/// keeping 1.2.5's tightened outer spacing; the width is the price and he has accepted
/// it. The label is the SIM's own network exactly as the hub reports it live — 5G, LTE,
/// LTE+, 3G, … — never a fixed string: his screenshots showed LTE twice only because both
/// SIMs were on LTE at the time. The row is kept tight, as the compact region is narrow:
/// no SIM name, no carrier, no separate antenna icon, and a network label shrinks before
/// it could clip. A SIM out of service shows its empty bars rather than vanish, so the
/// island always says how many SIMs the phone carries — before 1.2.3 the compact island
/// featured only the default SIM and the second was invisible here, which is what the
/// owner reported («یه آنتن نشون میده دوتا نیست»). Part of the gap between the SIMs and
/// the battery is the system's, not ours: the camera housing sits between the compact
/// island's two regions and iOS sets the pill's minimum width. While the link is down
/// the island falls back to the featured SIM beside the slashed antenna icon, as before:
/// the final state's facts are stale anyway, and the Lock Screen card carries them in
/// full.
private struct CompactSims: View {
    let state: PhoneLiveState

    var body: some View {
        if state.sims.count > 1, state.linked {
            HStack(spacing: 5) {
                ForEach(state.sims, id: \.slot) { sim in
                    HStack(spacing: 2) {
                        SignalBars(level: sim.hasService ? sim.signal : 0)
                        if sim.hasService, let net = sim.net {
                            Text(net).font(.caption2.weight(.semibold)).lineLimit(1).minimumScaleFactor(0.7)
                        }
                    }
                }
            }
        } else if let sim = state.featuredSim, sim.hasService {
            HStack(spacing: 3) {
                SignalBars(level: sim.signal)
                if let net = sim.net { Text(net).font(.caption2.weight(.semibold)) }
            }
        }
    }
}

// MARK: Lock Screen

private struct LockScreenView: View {
    let state: PhoneLiveState
    /// Past the stale date the app has not confirmed this state for a while: the phone facts may
    /// merely be old, but a call line must not pose as live — it is dropped (the app gives a
    /// state featuring a call a stale date of minutes for exactly this).
    let stale: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack(spacing: 8) {
                Image(systemName: state.linked ? "antenna.radiowaves.left.and.right" : "antenna.radiowaves.left.and.right.slash")
                    .foregroundStyle(state.linked ? .teal : .secondary)
                Text(state.device).font(.headline).lineLimit(1)
                Spacer(minLength: 8)
                BatteryView(state: state)
            }
            if !state.linked {
                Text("Out of reach").font(.subheadline).foregroundStyle(.orange)
            }
            ForEach(state.sims, id: \.slot) { sim in
                HStack(spacing: 6) {
                    if state.sims.count > 1 {
                        Text(sim.name.isEmpty ? "SIM \(sim.slot + 1)" : sim.name)
                            .font(.subheadline.weight(.semibold)).lineLimit(1)
                    }
                    SimLine(sim: sim)
                    Spacer(minLength: 4)
                    Text(sim.carrier).font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
                }
            }
            if let call = state.call, !stale {
                Divider()
                CallLine(call: call)
            }
        }
        .padding(14)
    }
}

// MARK: Dynamic Island expanded bottom

private struct ExpandedBottom: View {
    let state: PhoneLiveState
    /// As on the Lock Screen: once stale, the call line is dropped, not shown as live.
    let stale: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            if let call = state.call, !stale {
                CallLine(call: call)
            } else if !state.linked {
                Text("Out of reach").font(.subheadline).foregroundStyle(.orange)
            } else {
                ForEach(state.sims, id: \.slot) { sim in
                    HStack(spacing: 6) {
                        if state.sims.count > 1 {
                            Text(sim.name.isEmpty ? "SIM \(sim.slot + 1)" : sim.name)
                                .font(.caption.weight(.semibold)).lineLimit(1)
                        }
                        SimLine(sim: sim)
                        Spacer(minLength: 4)
                        Text(sim.carrier).font(.caption).foregroundStyle(.secondary).lineLimit(1)
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: pieces

/// One call in the activity: who it is with, what state it is in, and the running timer once
/// connected. CallKit owns the call's own Lock Screen UI; this is the glanceable line inside ours.
private struct CallLine: View {
    let call: PhoneLiveState.Call

    var body: some View {
        HStack(spacing: 6) {
            Image(systemName: call.incoming ? "phone.arrow.down.left" : "phone.arrow.up.right")
                .foregroundStyle(.green)
            Text(call.label).font(.subheadline.weight(.semibold)).lineLimit(1)
            Spacer(minLength: 4)
            if call.elsewhere {
                Text("On the Android phone").font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
            } else if call.held {
                Text("On hold").font(.subheadline).foregroundStyle(.secondary)
            } else if call.connected, let since = call.since {
                Text(timerInterval: since...Date(timeIntervalSinceNow: 12 * 3600), countsDown: false)
                    .font(.subheadline.monospacedDigit())
                    .frame(maxWidth: 64, alignment: .trailing)
            } else {
                Text(call.incoming ? "Ringing…" : "Calling…").font(.subheadline).foregroundStyle(.secondary)
            }
        }
    }
}

/// Bars, network label and roaming for one SIM — or "No service" / "SOS".
private struct SimLine: View {
    let sim: PhoneLiveState.Sim

    var body: some View {
        HStack(spacing: 3) {
            if sim.hasService {
                SignalBars(level: sim.signal)
                if let net = sim.net { Text(net).font(.caption.weight(.semibold)) }
                if sim.roaming { Text("R").font(.caption.weight(.bold)).foregroundStyle(.orange) }
            } else {
                Text(sim.service == "emergency" ? "SOS" : String(localized: "No service"))
                    .font(.caption).foregroundStyle(.secondary)
            }
        }
        .accessibilityElement(children: .combine)
    }
}

private struct SignalBars: View {
    let level: Int
    var body: some View {
        HStack(alignment: .bottom, spacing: 1) {
            ForEach(0..<4, id: \.self) { i in
                RoundedRectangle(cornerRadius: 1)
                    .fill(i < level ? Color.primary : Color.secondary.opacity(0.3))
                    .frame(width: 3, height: CGFloat(4 + i * 2))
            }
        }
        .accessibilityLabel(Text("Signal \(level) of 4"))
    }
}

private struct BatteryView: View {
    let state: PhoneLiveState

    var body: some View {
        HStack(spacing: 3) {
            Image(systemName: batteryIcon(state))
            Text("\(state.battery)%").font(.caption.weight(.semibold).monospacedDigit())
        }
        .foregroundStyle(state.battery <= 15 && !state.charging ? .red : .primary)
    }
}

private func batteryIcon(_ state: PhoneLiveState) -> String {
    if state.charging { return "battery.100.bolt" }
    switch state.battery {
    case ..<13: return "battery.0"
    case ..<38: return "battery.25"
    case ..<63: return "battery.50"
    case ..<88: return "battery.75"
    default: return "battery.100"
    }
}
