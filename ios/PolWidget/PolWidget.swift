import PolCore
import SwiftUI
import WidgetKit

/// Pol's home-screen widget (1.4): the Android phone's battery, its SIMs and the link state,
/// read from the shared app group the app writes on every change (see `WidgetBridge` in the
/// app and `PolShared` in PolCore). The widget fetches nothing itself. With no shared state —
/// never paired, the demo, or a build signed without the app group — it shows a placeholder
/// instead of invented facts.
@main
struct PolWidgetBundle: WidgetBundle {
    var body: some Widget {
        PolWidget()
    }
}

struct PolWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "PolWidget", provider: Provider()) { entry in
            PolWidgetView(entry: entry)
        }
        .configurationDisplayName("Pol")
        .description("Your Android phone: battery, SIMs and the link.")
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

struct Entry: TimelineEntry {
    var date: Date
    var state: HubWidgetState?
}

struct Provider: TimelineProvider {
    func placeholder(in context: Context) -> Entry {
        Entry(date: Date(), state: nil)
    }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        completion(Entry(date: Date(), state: PolShared.readWidgetState()))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        let now = Date()
        let current = Entry(date: now, state: PolShared.readWidgetState())
        // The app reloads this timeline whenever the facts change; the half-hour refresh is
        // only so a stale "last seen" does not sit there forever.
        let next = Calendar.current.date(byAdding: .minute, value: 30, to: now) ?? now.addingTimeInterval(1800)
        completion(Timeline(entries: [current], policy: .after(next)))
    }
}

struct PolWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: Entry

    var body: some View {
        Group {
            if let s = entry.state {
                content(s)
            } else {
                placeholder
            }
        }
        .widgetBackground()
    }

    private var placeholder: some View {
        VStack(alignment: .leading, spacing: 6) {
            Image(systemName: "iphone.and.arrow.forward")
                .font(.title3)
                .foregroundStyle(.secondary)
            Text("Open Pol to pair your Android phone")
                .font(.footnote)
                .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .padding(4)
    }

    @ViewBuilder private func content(_ s: HubWidgetState) -> some View {
        let st = s.state
        if family == .systemMedium {
            HStack(alignment: .top, spacing: 14) {
                facts(st, updated: s.updatedAt)
                    .frame(maxWidth: .infinity, alignment: .leading)
                VStack(alignment: .leading, spacing: 8) {
                    ForEach(st.sims, id: \.slot) { sim in
                        simRow(sim)
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(4)
        } else {
            facts(st, updated: s.updatedAt)
                .padding(4)
        }
    }

    /// Device, battery and link state; the small size adds the featured SIM's line.
    private func facts(_ st: PhoneLiveState, updated: Date) -> some View {
        VStack(alignment: .leading, spacing: 5) {
            HStack(spacing: 5) {
                Circle()
                    .fill(st.linked ? Color.green : Color.secondary)
                    .frame(width: 8, height: 8)
                Text(st.device)
                    .font(.subheadline.weight(.semibold))
                    .lineLimit(1)
            }
            HStack(spacing: 4) {
                Text("\(st.battery)%")
                    .font(.title2.weight(.bold))
                    .monospacedDigit()
                if st.charging {
                    Image(systemName: "bolt.fill")
                        .font(.footnote)
                        .foregroundStyle(.yellow)
                }
                Text(st.linked ? "Linked" : "Not linked")
                    .font(.caption)
                    .foregroundStyle(.secondary)
            }
            // A thin battery gauge, red at the level the owner would want to know about.
            GeometryReader { geo in
                ZStack(alignment: .leading) {
                    Capsule().fill(Color.secondary.opacity(0.25))
                    Capsule()
                        .fill(st.battery <= 20 ? Color.red : Color.green)
                        .frame(width: geo.size.width * CGFloat(st.battery) / 100)
                }
            }
            .frame(height: 5)
            if family == .systemSmall, let sim = st.featuredSim {
                simRow(sim)
            }
            Group {
                if st.linked {
                    Text("Updated \(Self.time(updated))")
                } else {
                    Text("Last seen \(Self.time(updated))")
                }
            }
            .font(.caption2)
            .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
    }

    private func simRow(_ sim: PhoneLiveState.Sim) -> some View {
        HStack(spacing: 5) {
            SignalBars(level: sim.signal, live: sim.hasService)
            Text(sim.carrier.isEmpty ? sim.name : sim.carrier)
                .font(.caption.weight(.medium))
                .lineLimit(1)
            if let net = sim.net, sim.hasService {
                Text(net)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            if !sim.hasService {
                Text("No service")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
        }
    }

    private static func time(_ d: Date) -> String {
        let f = DateFormatter()
        f.timeStyle = .short
        f.dateStyle = .none
        return f.string(from: d)
    }
}

private extension View {
    /// The entry view's background, in the form each iOS requires. From iOS 17 a
    /// home-screen widget that has not adopted the container-background API is not
    /// rendered at all — the system shows a "Please adopt containerBackground API"
    /// placeholder in its place (that is how 1.4.0's widget appeared) — so the system
    /// background is provided through it, for the facts and the placeholder alike;
    /// iOS 16 takes the same colour through the ordinary background modifier.
    @ViewBuilder func widgetBackground() -> some View {
        if #available(iOS 17.0, *) {
            containerBackground(for: .widget) {
                Color(.systemBackground)
            }
        } else {
            background(Color(.systemBackground))
        }
    }
}

/// The four signal bars (the Live Activity's are its own; this is the widget's copy).
private struct SignalBars: View {
    let level: Int
    let live: Bool

    var body: some View {
        HStack(alignment: .bottom, spacing: 1.5) {
            ForEach(0..<4, id: \.self) { i in
                RoundedRectangle(cornerRadius: 1)
                    .fill(live && i < level ? Color.primary : Color.secondary.opacity(0.35))
                    .frame(width: 3, height: 4 + CGFloat(i) * 2.2)
            }
        }
    }
}
