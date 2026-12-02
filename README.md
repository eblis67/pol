# Pol (پل)

Your Android phone's calls, texts, contacts and call history on your iPhone —
over an end-to-end encrypted Bluetooth link between the two phones. No server,
no account, no licence: everything stays on your own devices.

**Pol** is the bridge (پل): the Android phone that holds your SIM cards runs
the Pol app; your iPhone (or a second Android phone) runs the client and makes
calls, sends and reads texts, and sees contacts and call history as if the
SIMs were in it.

- **Android phone (the one with the SIMs):** `Pol-<version>.apk`
- **iPhone:** `Pol-<version>-unsigned.ipa` — sideload it with your own Apple ID
  (a free account signs it for 7 days; refresh it before then, your pairing
  and data are kept).
- **Second Android phone instead of an iPhone:** `Pol-Client-<version>.apk`

Every extra feature lives behind its own switch in the in-app **control
panel**, and every switch is **off until you turn it on**: internet sharing,
carrier codes (USSD), find my phone, ringer mode, Wi-Fi file transfer, the
iPhone Live Activity, demo mode and call-audio choices. Bridged calls, texts
and contacts are the always-on base.

Step by step: [Install guide](docs/INSTALL.md) ·
[راهنمای فارسی](docs/fa/README.md)

## Screenshots

### Android — the phone with the SIMs (hub)

<img src="docs/screenshots/android-home-full.jpg" width="270" alt="Pol hub home: connection, SMS, Calls and Contacts cards">
<img src="docs/screenshots/android-home.png" width="270" alt="Pol hub home, upper part">
<img src="docs/screenshots/android-home-full-2.jpg" width="270" alt="Pol hub home, all cards">

<img src="docs/screenshots/android-control-panel.jpg" width="270" alt="Hub control panel in Persian, Demo first">
<img src="docs/screenshots/android-setup-checklist.jpg" width="270" alt="Hub setup checklist, all steps done">
<img src="docs/screenshots/android-call-audio.jpg" width="270" alt="Hub call-audio settings">

### iPhone — the client

<img src="docs/screenshots/ios-lock-screen-live-activity.jpg" width="270" alt="Pol Live Activity on the iPhone lock screen: the Android phone's carriers and battery">
<img src="docs/screenshots/ios-control-panel.jpg" width="270" alt="Control panel on iPhone, Demo first, all switches off">
<img src="docs/screenshots/ios-control-panel-demo.jpg" width="270" alt="Control panel on iPhone with Demo on">

<img src="docs/screenshots/ios-contacts-demo.jpg" width="270" alt="Contacts on iPhone (demo mode)">
<img src="docs/screenshots/ios-recents-demo.jpg" width="270" alt="Recents / call history on iPhone (demo mode)">
<img src="docs/screenshots/ios-messages-demo.jpg" width="270" alt="Messages on iPhone (demo mode)">

<img src="docs/screenshots/ios-keypad-demo.jpg" width="270" alt="Keypad on iPhone with SIM picker (demo mode)">

## Version 1.0.0

The first release under the Pol name: a fresh identity (new app ids, new
icon) over the same proven base — install it fresh once and pair the phones
again; from then on, updates install in place as usual.

## Building

From source: check out a release tag and follow [docs/BUILD.md](docs/BUILD.md).
The protocol between the phones is specified in
[protocol/PROTOCOL.md](protocol/PROTOCOL.md).

## Licence

MIT — see [LICENSE](LICENSE).
