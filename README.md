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

## The three apps

**The hub** (`Pol-<version>.apk`, app id `app.pol.android`) runs on the
Android phone that holds the SIM cards. It places and receives the real
calls and texts on its SIMs — it is that phone's own dialler and, when you
make it the default, its SMS app too — and serves the clients over the
link.

**The iPhone client** (`Pol-<version>-unsigned.ipa`, app id `app.pol.ios`)
is the client described above: calls, texts, contacts and call history
from the hub, with the hub's status on the lock screen as a Live Activity.

**The Android client** (`Pol-Client-<version>.apk`, app id
`app.pol.client`) runs on a second Android phone or tablet (Android 10 or
later) and does the same job as the iPhone app. It pairs with the hub by
scanning the QR code the hub shows — the same handshake, keys and
encrypted Bluetooth link — and then shows the hub's calls, texts,
contacts and call history: answer and place calls with audio both ways
(in its own call screen, or through the phone's own Phone app), read and
send texts from either SIM, browse contacts and recents, and run carrier
(USSD) codes. It also gets notifications for new texts and missed calls,
and its Link screen shows the hub's battery and signal and carries the
same remote switches (hotspot, mobile data, airplane mode and more). The
hub accepts the iPhone and the Android client at the same time, so both
can stay paired and you pick up the call on either. Like the iPhone app,
it has no MMS, RCS or group messages. Full details:
[docs/ANDROID-CLIENT.md](docs/ANDROID-CLIENT.md).

Step by step: [Install guide](docs/INSTALL.md) ·
[راهنمای فارسی](docs/fa/README.md)

## Screenshots

### Android — the phone with the SIMs (hub)

<table>
<tr>
<td align="center"><img src="docs/screenshots/android-home-full.jpg" width="270" alt="Pol hub home: connection, SMS, Calls and Contacts cards"><br><sub>Pol hub home: connection, SMS, Calls and Contacts cards</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/android-control-panel.jpg" width="270" alt="Hub control panel in Persian, Demo first"><br><sub>Hub control panel in Persian, Demo first</sub></td>
<td align="center"><img src="docs/screenshots/android-setup-checklist.jpg" width="270" alt="Hub setup checklist, all steps done"><br><sub>Hub setup checklist, all steps done</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/android-call-audio.jpg" width="270" alt="Hub call-audio settings"><br><sub>Hub call-audio settings</sub></td>
<td></td>
</tr>
</table>

### iPhone — the client

<table>
<tr>
<td align="center"><img src="docs/screenshots/ios-lock-screen-live-activity.jpg" width="270" alt="Pol Live Activity on the iPhone lock screen: the Android phone's carriers and battery"><br><sub>Pol Live Activity on the iPhone lock screen: the Android phone's carriers and battery</sub></td>
<td align="center"><img src="docs/screenshots/ios-control-panel.jpg" width="270" alt="Control panel on iPhone, Demo first, all switches off"><br><sub>Control panel on iPhone, Demo first, all switches off</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/ios-control-panel-demo.jpg" width="270" alt="Control panel on iPhone with Demo on"><br><sub>Control panel on iPhone with Demo on</sub></td>
<td align="center"><img src="docs/screenshots/ios-contacts-demo.jpg" width="270" alt="Contacts on iPhone (demo mode)"><br><sub>Contacts on iPhone (demo mode)</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/ios-recents-demo.jpg" width="270" alt="Recents / call history on iPhone (demo mode)"><br><sub>Recents / call history on iPhone (demo mode)</sub></td>
<td align="center"><img src="docs/screenshots/ios-messages-demo.jpg" width="270" alt="Messages on iPhone (demo mode)"><br><sub>Messages on iPhone (demo mode)</sub></td>
</tr>
<tr>
<td align="center"><img src="docs/screenshots/ios-keypad-demo.jpg" width="270" alt="Keypad on iPhone with SIM picker (demo mode)"><br><sub>Keypad on iPhone with SIM picker (demo mode)</sub></td>
<td align="center"><img src="docs/screenshots/ios-home-screen.jpg" width="270" alt="Pol on the iPhone home screen"><br><sub>Pol on the iPhone home screen</sub></td>
</tr>
</table>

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
