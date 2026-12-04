import AVFoundation
import Perception
import SwiftUI
@_spi(PolApp) import PolCore

/// Settings pages for the features that have settings, each opened from a settings row
/// directly under its own switch in the control panel (1.4.6). The 1.4 features' settings
/// are kept on this iPhone only — the switches are all that travels to the Android phone
/// (§5.4); the call-audio methods are the exception, they are the Android phone's own picks.
/// Each page says plainly what its feature can and cannot do on iOS; the wording is part of
/// the feature.

struct BatterySettingsView: View {
    @Environment(\.appModel) private var model

    var body: some View { WithPerceptionTracking { bodyContent } }

    private var bodyContent: some View {
        Form {
            Section {
                Stepper(value: Binding(get: { model.batterySettings.lowThreshold },
                                       set: { model.batterySettings.lowThreshold = $0; model.saveFeatureSettings() }),
                        in: 5...50, step: 5) {
                    LabeledContent("Low battery warning", value: "\(model.batterySettings.lowThreshold)%")
                }
                Toggle("Full-charge note", isOn: Binding(get: { model.batterySettings.announceFull },
                                                         set: { model.batterySettings.announceFull = $0; model.saveFeatureSettings() }))
            } footer: {
                Text("Pol watches the Android phone's battery in the updates it already sends, and notes it here when it crosses the line — once per crossing, and again only after it has charged back up.")
            }
        }
        .navigationTitle("Battery alerts")
    }
}

/// The combined find / left-behind feature's page (1.4.6): the panel carries one switch for the
/// two, and this is where each part is chosen. The parts are panel switches in their own right —
/// they travel with the map (§5.4), so a choice made here applies on the Android phone too. The
/// wait below stays this iPhone's alone, as it was for the far-away alert before the merge.
struct LocateSettingsView: View {
    @Environment(\.appModel) private var model

    var body: some View { WithPerceptionTracking { bodyContent } }

    private var bodyContent: some View {
        Form {
            Section {
                Toggle("Find my phone", isOn: Binding(get: { model.features.isOn(Feature.find) },
                                                      set: { model.setFeature(Feature.find, $0) }))
            } footer: {
                Text("The Find phone switch in the Link tab rings the Android phone loudly, so you can hear where it is.")
            }
            Section {
                Toggle("Far-away alert", isOn: Binding(get: { model.features.isOn(Feature.farAwayAlert) },
                                                       set: { model.setFeature(Feature.farAwayAlert, $0) }))
                if model.features.isOn(Feature.farAwayAlert) {
                    Stepper(value: Binding(get: { model.farAwayGraceMinutes },
                                           set: { model.farAwayGraceMinutes = $0; model.saveFeatureSettings() }),
                            in: FarAwayPolicy.graceRange, step: 1) {
                        LabeledContent("Wait before warning", value: String(localized: "\(model.farAwayGraceMinutes) min"))
                    }
                }
            } footer: {
                Text("If the link to the Android phone drops and stays down this long, Pol notes it here once — reconnecting sooner cancels the note. Pol cannot tell leaving the phone behind from the phone being switched off at home, so the note only says you may be leaving it behind.")
            }
        }
        .navigationTitle("Find & left-behind alerts")
    }
}

struct NightSettingsView: View {
    @Environment(\.appModel) private var model

    var body: some View { WithPerceptionTracking { bodyContent } }

    private func date(forMinutes m: Int) -> Date {
        Calendar.current.date(bySettingHour: m / 60, minute: m % 60, second: 0, of: Date()) ?? Date()
    }

    private func minutes(of d: Date) -> Int {
        let c = Calendar.current.dateComponents([.hour, .minute], from: d)
        return (c.hour ?? 0) * 60 + (c.minute ?? 0)
    }

    private var bodyContent: some View {
        Form {
            Section {
                DatePicker("From", selection: Binding(get: { date(forMinutes: model.nightSettings.startMinutes) },
                                                      set: { model.nightSettings.startMinutes = minutes(of: $0); model.saveFeatureSettings() }),
                           displayedComponents: .hourAndMinute)
                DatePicker("To", selection: Binding(get: { date(forMinutes: model.nightSettings.endMinutes) },
                                                    set: { model.nightSettings.endMinutes = minutes(of: $0); model.saveFeatureSettings() }),
                           displayedComponents: .hourAndMinute)
            } footer: {
                Text("Between these times, calls from anyone who is not a Favourite do not ring on this iPhone. They keep ringing on the Android phone, a quiet note is posted here, and if they go unanswered they appear in Recents as missed. Favourites ring as always. iOS gives an app no way to ring a call quietly, so Pol does not show these calls to the call screen at all — which also means they cannot be answered from this iPhone, only on the Android phone or by calling back.")
            }
        }
        .navigationTitle("Night rule")
    }
}

struct SimRingtonesView: View {
    @Environment(\.appModel) private var model
    @State private var player: AVAudioPlayer?

    var body: some View { WithPerceptionTracking { bodyContent } }

    private func toneName(_ id: String) -> LocalizedStringKey {
        switch id {
        case "classic": return "Classic"
        case "chime": return "Chime"
        case "bells": return "Bells"
        case "digital": return "Digital"
        case "melody": return "Melody"
        default: return "Default"
        }
    }

    private var bodyContent: some View {
        Form {
            if let sims = model.status?.sims, !sims.isEmpty {
                ForEach(sims) { sim in
                    Section {
                        Picker(selection: Binding(get: { model.simTonePicks[sim.sub] ?? SimRingtones.defaultTone.id },
                                                  set: { v in
                                                      if v == SimRingtones.defaultTone.id { model.simTonePicks[sim.sub] = nil }
                                                      else { model.simTonePicks[sim.sub] = v }
                                                      model.saveFeatureSettings()
                                                  })) {
                            ForEach(SimRingtones.catalogue) { tone in
                                Text(toneName(tone.id)).tag(tone.id)
                            }
                        } label: {
                            Label(model.simName(sim.sub) ?? (sim.carrier.isEmpty ? sim.name : sim.carrier),
                                  systemImage: "simcard")
                        }
                        if let file = SimRingtones.file(forSub: sim.sub, picks: model.simTonePicks) {
                            Button { preview(file) } label: { Label("Listen", systemImage: "play.circle") }
                        }
                    }
                }
            } else {
                Section {
                    Text("Link the phones to see the SIMs.")
                }
            }
            Section {
            } footer: {
                Text("iOS lets an app name one ringtone for all its calls, so Pol points it at the arriving call's SIM tone just before that call rings. The tones are Pol's own — iOS does not let an app use your own ringtone library. “Default” is your iPhone's own ringtone. If two calls ring at the same time, the last one's tone is the one that plays.")
            }
        }
        .navigationTitle("SIM ringtones")
    }

    private func preview(_ file: String) {
        let name = (file as NSString).deletingPathExtension
        guard let url = Bundle.main.url(forResource: name, withExtension: "wav", subdirectory: "Tones")
            ?? Bundle.main.url(forResource: name, withExtension: "wav") else { return }
        player = try? AVAudioPlayer(contentsOf: url)
        player?.play()
    }
}

struct QuickRepliesView: View {
    @Environment(\.appModel) private var model
    @State private var draft = ""

    var body: some View { WithPerceptionTracking { bodyContent } }

    private var bodyContent: some View {
        Form {
            Section {
                ForEach(model.quickReplyTexts, id: \.self) { text in
                    Text(text)
                }
                .onDelete { idx in
                    model.quickReplyTexts.remove(atOffsets: idx)
                    model.saveFeatureSettings()
                }
            } footer: {
                Text("Offered when you decline a call: a Message button in the call screen, and buttons on a note after declining from the lock screen. The Android phone sends the chosen text to the caller from the SIM the call arrived on.")
            }
            Section {
                TextField("New reply", text: $draft)
                Button("Add") {
                    let t = draft.trimmingCharacters(in: .whitespacesAndNewlines)
                    guard !t.isEmpty, model.quickReplyTexts.count < QuickReplies.maxCount else { return }
                    model.quickReplyTexts.append(t)
                    draft = ""
                    model.saveFeatureSettings()
                }
                .disabled(draft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            }
        }
        .keyboardDoneButton()
        .navigationTitle("Quick replies")
    }
}

/// The call-audio methods (docs/CALL-AUDIO.md): whether call sound is carried by this iPhone
/// or stays on the Android phone itself, and the named method for each direction. These
/// pickers used to sit in the Link tab's Call audio section; as settings they live under the
/// feature's switch now (1.4.6). The post-call feedback questions stay on the Link tab —
/// they belong to the call that just ended, not to this page.
struct CallAudioSettingsView: View {
    @Environment(\.appModel) private var model

    var body: some View { WithPerceptionTracking { bodyContent } }

    private var bodyContent: some View {
        Form {
            if let helper = model.status?.helper, helper.methods != nil {
                Section {
                    Picker("Call audio on", selection: Binding(get: { helper.fallback == true }, set: { model.setAudioFallback($0) })) {
                        Text("This iPhone").tag(false)
                        Text("The Android phone itself").tag(true)
                    }
                    .disabled(!model.linkState.isConnected)
                    if helper.fallback == true {
                        Text("You answer, place and end calls here, but you hear and speak on the Android phone itself. Use this when no call-audio method works.")
                            .font(.footnote).foregroundStyle(.orange)
                    } else {
                        Picker("Your voice method", selection: Binding(get: { AudioMethodOptions.selection(helper, dir: "inject") }, set: { model.setAudioMethod(dir: "inject", $0) })) {
                            ForEach(AudioMethodOptions.options(helper, dir: "inject"), id: \.self) { id in
                                Text(id == "auto" ? String(localized: "Automatic") : id).tag(id)
                            }
                        }
                        .disabled(!model.linkState.isConnected)
                        Picker("Their voice method", selection: Binding(get: { AudioMethodOptions.selection(helper, dir: "capture") }, set: { model.setAudioMethod(dir: "capture", $0) })) {
                            ForEach(AudioMethodOptions.options(helper, dir: "capture"), id: \.self) { id in
                                Text(id == "auto" ? String(localized: "Automatic") : id).tag(id)
                            }
                        }
                        .disabled(!model.linkState.isConnected)
                    }
                } footer: {
                    Text("“Automatic” leaves the method choice to the Android phone.")
                }
            } else {
                Section {
                    Text("Link the phones to see the call-audio methods.")
                }
            }
        }
        .navigationTitle("Call-audio methods")
    }
}

struct UpdateSettingsView: View {
    @Environment(\.appModel) private var model

    var body: some View { WithPerceptionTracking { bodyContent } }

    private var bodyContent: some View {
        Form {
            if let upd = model.availableUpdate {
                Section {
                    if let url = upd.url {
                        Link(destination: url) {
                            Label("New version out: Pol \(upd.version)", systemImage: "arrow.down.circle")
                        }
                    } else {
                        Label("New version out: Pol \(upd.version)", systemImage: "arrow.down.circle")
                    }
                }
            }
            Section {
                Button {
                    model.checkForUpdate(manual: true)
                } label: {
                    Label("Check now", systemImage: "arrow.down.circle")
                }
                .disabled(model.updateChecking)
                if model.updateChecking {
                    HStack { ProgressView(); Text("Checking…") }
                } else if model.updateState.outcome == .upToDate {
                    Text("Up to date").foregroundStyle(.secondary)
                } else if model.updateState.outcome == .failed, model.updateState.lastWasManual {
                    Text("The check did not go through.").foregroundStyle(.secondary)
                }
            } footer: {
                Text("While this is on, Pol asks GitHub at most once a day whether a newer Pol is out, and only tells you here — it never downloads or installs anything. Getting the new version stays the usual way. This is the one thing Pol uses the internet for, and only while this switch is on.")
            }
        }
        .navigationTitle("Update check")
    }
}
