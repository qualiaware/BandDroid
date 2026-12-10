# BandDroid changelog

BandDroid's own changes. Everything from Air Gestures is in [CHANGELOG.md](CHANGELOG.md).

## 0.1.0 (unreleased)

- BandDroid: forked from Air Gestures 0.9.31 (`2bc05c3`), with its own app ID
  (`cc.qualia.banddroid`) so it installs beside Air Gestures.
- Update checks use BandDroid's GitHub releases instead of GitLab and the 896 Store.
- App icons: Nebula Buddy (default) and Band Buddy, with themed-icon layers; pick one in
  Setup › App icon.
- Dark mode: follows the phone's dark theme, system bars and dialogs too.
- Battery saver (Setup, on by default): while the controls are off, the band stops sending
  motion and is checked on less often. Gestures keep coming, so the on/off gesture works.
- Band battery use in Setup: drain per hour with the controls on, off with the saver, and off
  without it, from a log of the band's level.
- One app: every build is BandDroid (`cc.qualia.banddroid`) signed with the release key, no
  separate "(dev)" app.
- The launcher icon always opens Home, not the last screen used.
- Backups and exported keys are named banddroid-settings.json and banddroid-band.json.
