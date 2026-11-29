# Changelog

## Unreleased

## 1.0.1 — 2026-11-29

- **Fix: the app closed at once on a fresh install** (it could not be opened
  at all on a phone whose language is Persian). The Persian app name still
  said "Phone"; it now says Pol in every language. The startup steps that
  only run on a fresh install (the setup guide's first check, applying the
  control-panel state when the link service starts, building the first
  screen) can no longer take the app down with them: a failure there is
  written to `Pol-crash.txt` in the Download folder and the app opens
  anyway, and any crash anywhere in the app is recorded in that file too —
  it is also attached to the problem report.

## 1.0.0 — 2026-11-29

- **Pol (پل) 1.0.0 — the first release under our own name.** The app is now
  called Pol on both phones, with a new bridge icon and new app ids
  (`app.pol.android`, `app.pol.client`, `app.pol.ios`). Because the identity
  is new, this one installs fresh: uninstall the old app, install Pol and
  pair the phones once more. Updates after this install in place as usual.
- Everything else is unchanged from the previous release: bridged calls,
  texts and contacts; the control panel whose switches are all off until you
  turn them on (internet sharing, carrier codes, find my phone, ringer mode,
  Wi-Fi file transfer, Live Activity, demo mode, call-audio choices); the
  automatic light/dark theme; read marks that stay in step between the
  phones; and the fixed signing key, so this build and every later one carry
  the same signature.
