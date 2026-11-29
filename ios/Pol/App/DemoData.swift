#if DEBUG
import AVFoundation
import Foundation
@_spi(PolApp) import PolCore

/// Debug builds only: `-PolDemo` fills the UI with made-up data and `-PolDemoCall` opens the call
/// screen, so the interface can be checked in the Simulator (which has no Bluetooth).
extension AppModel {
    func loadDemoIfRequested() {
        let args = ProcessInfo.processInfo.arguments
        guard args.contains("-PolDemo") || args.contains("-PolDemoCall") else { return }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        // The sample phone itself lives in PolCore (`DemoSample`), shared with the
        // user-facing demo mode; what follows is only this debug tool's staging extras.
        seedDemo(DemoSample.make(now: now))
        // -PolDemoMessages opens the Messages tab, -PolDemoThread the first conversation,
        // -PolDemoNotify posts a sample SMS notification.
        DispatchQueue.main.asyncAfter(deadline: .now() + 1) {   // after the root view has picked its first tab
            if args.contains("-PolDemoRich") { Router.shared.open(thread: 5) }
            else if args.contains("-PolDemoThread") { Router.shared.open(thread: 1) }
            else if args.contains("-PolDemoMessages") { Router.shared.tab = .messages }
            else if args.contains("-PolDemoContacts") { Router.shared.tab = .contacts }
            else if args.contains("-PolDemoKeypad") { Router.shared.tab = .keypad }
            else if args.contains("-PolDemoRecents") { Router.shared.tab = .recents }
            else if args.contains("-PolDemoPair") || args.contains("-PolDemoPairManual") || args.contains("-PolDemoPhoneTools") || args.contains("-PolDemoReport") { Router.shared.tab = .link }
        }
        // -PolDemoReport opens Link › Send a problem report; the log lines hold numbers and addresses to show them removed.
        if args.contains("-PolDemoReport") {
            for line in ["session up over l2cap", "call from +15550101 ended (peer 00:11:22:33:44:55)", "proxy 192.168.44.1:8118",
                         "call audio: link round trip 118 ms, playout delay 46 ms (target 65, arrival spread asks 44), concealed 12 ms, underruns 0, drained 40 ms (speech 0 ms), added 20 ms, lost 0 of 959 frames, arrival jitter 3.1 ms, worst gap 87 ms, drift -12 ppm, io 5.3 ms, out latency 4.2 ms",
                         "disconnected: The connection has timed out unexpectedly.", "session up over l2cap"] {
                LinkJournal.shared.add(line)
            }
            AppEvents.shared.add("link state: connected over l2cap")
        }
        // -PolDemoOpen <url> opens a link as if another app had (tel:, tether://dial?number=…); with
        // -PolDemoOpenCancel the question is cancelled after 3 s, which leaves the number in the Keypad.
        if let i = args.firstIndex(of: "-PolDemoOpen"), i + 1 < args.count, let url = URL(string: args[i + 1]) {
            DispatchQueue.main.asyncAfter(deadline: .now() + 1.5) {
                Router.shared.open(url: url)
                if args.contains("-PolDemoOpenCancel") {
                    DispatchQueue.main.asyncAfter(deadline: .now() + 3) {
                        Router.shared.keypadNumber = Router.shared.dialRequest?.number
                        Router.shared.dialRequest = nil
                    }
                }
            }
        }
        if args.contains("-PolDemoNotify") {
            DispatchQueue.main.asyncAfter(deadline: .now() + 3) {
                Notifications.shared.showSms(Sms(id: 9001, thread: 1, addr: "+15550101", body: "Running five minutes late, order for me?",
                                                 date: now, box: 1, read: false, sub: 3), from: "Sara Ahmadi")
                Notifications.shared.showSms(Sms(id: 9002, thread: 4, addr: "7000", body: "Your verification code is 482913",
                                                 date: now, box: 1, read: false, sub: 3), from: "Bank")
            }
        }
        if args.contains("-PolDemoPhoneTools") {
            ussdResult = UssdResult(ok: true, text: "Your balance is 12.40. Valid until 30 Dec.", err: nil)
        }
        if args.contains("-PolDemoCall") {
            let dialing = args.contains("-PolDemoDialing")
            callScreen = CallScreen(uuid: UUID(), number: "+15550101", name: "Sara Ahmadi", state: dialing ? "dialing" : "active",
                                    incoming: !dialing, connectedAt: dialing ? nil : Date().addingTimeInterval(-42), sub: 3)
            showCallScreen = !args.contains("-PolDemoBanner")
            if args.contains("-PolDemoRoutes") {   // the audio menu with a headset and a car (no Bluetooth in the simulator)
                callScreen?.routes = AudioRoutes.options(inputs: [
                    RoutePort(type: "BluetoothHFP", uid: "00:11:22:33:44:55-tsco", name: "Headset"),
                    RoutePort(type: "CarAudio", uid: "00:11:22:33:44:66-car", name: "Car")])
                callScreen?.route = .bluetooth
                callScreen?.selectedRoute = "00:11:22:33:44:55-tsco"
            }
        }
    }
}
#endif

#if DEBUG
/// Debug launch options for on-device tests (never in release builds):
///   -PolPairCode tether1:…  pair at launch (unless already paired with that phone)
///   -PolAutoAnswer          answer ringing calls after a second (test calls from the Android phone's fake line)
///   -PolEcho                send received call audio straight back instead of the mic (round-trip timing)
extension AppModel {
    func applyDebugLaunchOptions() {
        let args = ProcessInfo.processInfo.arguments
        if let i = args.firstIndex(of: "-PolPairCode"), i + 1 < args.count, let code = PairingCode.parse(args[i + 1]),
           identity.peerKey != code.peripheralKey {
            pair(code)
        }
    }

    func debugAutoAnswer(_ c: CallInfo) {
        let args = ProcessInfo.processInfo.arguments
        // -PolAutoHangup N: an active call is ended from this iPhone after N seconds (tests without a tap).
        if c.state == "active", let i = args.firstIndex(of: "-PolAutoHangup"), i + 1 < args.count, let n = Double(args[i + 1]),
           !autoHangupArmed.contains(c.cid) {
            autoHangupArmed.insert(c.cid)
            Task { @MainActor in
                try? await Task.sleep(for: .seconds(n))
                self.calls.end(cid: c.cid)
            }
        }
        guard args.contains("-PolAutoAnswer"), c.state == "ringing", c.isIncoming else { return }
        Task { @MainActor in
            try? await Task.sleep(for: .seconds(1))
            self.calls.answer(cid: c.cid)
        }
    }
}
#endif


#if DEBUG
extension AppModel {
    /// -PolAudioTest: runs the call-audio start path (session, engine, voice processing) without a call, twice.
    func debugAudioTest() {
        guard ProcessInfo.processInfo.arguments.contains("-PolAudioTest") else { return }
        Task { @MainActor in
            for round in 1...2 {
                try? await Task.sleep(for: .seconds(3))
                NSLog("[audiotest] round %d", round)
                CallAudio.configureSession()
                try? AVAudioSession.sharedInstance().setActive(true)
                audio.configure(AudioStart(codec: "opus", rate: 16000, ms: 20, up: true, bitrate: 32000))
                audio.sessionActivated()
                try? await Task.sleep(for: .seconds(3))
                audio.stop()
                try? AVAudioSession.sharedInstance().setActive(false)
            }
        }
    }
}
#endif
