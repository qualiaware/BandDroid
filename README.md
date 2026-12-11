# BandDroid

Meta Neural Band gestures on Android, with extra features on top.

BandDroid is a fork of **[Air Gestures for Android](https://gitlab.com/896kb/air-gestures-android)**
by 896kb ([band.896.ro](https://band.896.ro/)). The band protocol, the app and almost everything
you'll use come from that project. BandDroid adds the features below and follows upstream
releases. If you want the original, get Air Gestures. It's great.

Independent and open source (MIT). **Not affiliated with Meta or with the Air Gestures project.**
The band protocol is reverse-engineered and can change with the band's firmware.

## Made with Claude

BandDroid is vibe coded: I describe what I want, mostly from my phone, and
[Claude](https://claude.ai) (Anthropic's AI) writes the code, builds it and pushes it here. I test
every build on my own band and phone, but I didn't write the code line by line, so read it before
you trust it with anything important. Commits Claude made carry a `Co-Authored-By: Claude` line.

The Air Gestures code BandDroid is built on is 896kb's and its contributors' work, not mine or
Claude's.

## What BandDroid adds

Planned, in rough order:

- [x] **Dark mode**, following the system setting
- [x] **Battery saver while controls are off**: with the controls switched off by gesture (the
      band still connected), the band stops streaming motion and is polled less; gestures keep
      coming, so the on/off gesture still works. Settings shows the band's drain per hour with the
      controls on, off with the saver, and off without it
- [x] **App icons**: Nebula Buddy (default) or Band Buddy, picked in Settings
- [x] **Buzzes**: a buzz for each app (built-in patterns, ones you tap out yourself, Off, or
      Same as phone: the vibration the app's notification asks the phone for), and a call buzz
      that repeats until you answer
- [x] **Light/dark switch** in the top right of Home (hold it to follow the phone again), and
      the band on Home in black or sand
- [x] **Phone locked profile**: gestures just for the lock screen, with Wake the screen and
      Lock the screen actions
- [ ] **Haptic time**: a gesture buzzes out the time (hours, then tens of minutes)
- [x] **Air mouse**: a gesture turns on a cursor moved by your forearm; tap to click, swipe to
      scroll. Ported from [Band Lab](https://github.com/qualiaware/BandLab)
- [x] **Thumb double tap** as a gesture you can map
- [x] **Mouse mode gestures**: their own layer while the mouse is on, each one a mouse action,
      As usual or Nothing
- [x] **Double tap wait**: a slower double tap no longer also runs the single tap
- [x] **Scrolling options**: thumb swipes as a page, a step or a flick, and a pinch dial or
      slider that scrolls along with your hand

Everything else is Air Gestures: profiles per app, screen taps and swipes, the dial, sequences,
automation broadcasts, handwriting, firmware updates, two bands.

## Install

Get `banddroid.apk` from [Releases](https://github.com/qualiaware/BandDroid/releases/latest).
Moving from Air Gestures: there, Setup › Export the key and Back up settings; here, Setup ›
Import and Restore settings.
Android 13+, arm64. BandDroid has its own app ID (`cc.qualia.banddroid`), so it installs next to
Air Gestures instead of replacing it. Don't run both connected to the same band at once.

Setup, claiming a band and every feature work as in Air Gestures. Its guide:
[docs/AIR-GESTURES-README.md](docs/AIR-GESTURES-README.md).

Automation broadcasts keep Air Gestures' action, `dev.kb896.airgestures.GESTURE`, so Tasker,
MacroDroid, Home Assistant and Hand Bridge setups keep working.

## Build

Android SDK 36 and NDK, JDK 21, Rust with the `aarch64-linux-android` target and `cargo-ndk`.

    git clone https://github.com/qualiaware/BandDroid
    ./build-rust.sh
    ./gradlew assembleDebug

Every APK is signed with BandDroid's one release key, so any build installs over any other.
Without the key in the environment, a local build is signed with your machine's debug key and
can't update an installed BandDroid.

    KEYSTORE_PATH=… KEYSTORE_PASSWORD=… KEY_ALIAS=banddroid KEY_PASSWORD=… ./gradlew assembleRelease

GitHub Actions builds a signed APK on every push (under the run's artifacts) and publishes a
release for a tag `vX.Y.Z`, once the repository has the secrets `KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`. Without them it only checks that it builds.

## Following upstream

    git remote add upstream https://gitlab.com/896kb/air-gestures-android.git
    git fetch upstream && git merge upstream/master

The Kotlin package stays `dev.kb896.airgestures` and BandDroid's changes stay small and labelled
`BandDroid:` in the code, so merges stay easy. Fixes that make sense for everyone go back to Air
Gestures as merge requests on GitLab.

## Credits and licences

- [Air Gestures for Android](https://gitlab.com/896kb/air-gestures-android) and
  [band-core](https://gitlab.com/896kb/band-core) by 896kb and contributors, MIT (`LICENSE`).
  `rust/band-core` is band-core `c94a5d4` copied in (not a submodule), with BandDroid's battery
  saver added to `session.rs`.
  Contributors include David Ljung Madison Stellar (firmware updates, handwriting, two bands)
  and iinsaane (band vibration).
- [Kinesis](https://github.com/callbacked/kinesis) by callbacked, MIT (`LICENSE-kinesis`).
- Geist font (OFL-1.1), Lucide icons (ISC), FrequencyWords word data (CC BY-SA 4.0), Tatoeba
  pairs (CC BY 2.0 FR). See the `LICENSE-*` files and Setup › Licenses in the app.
- BandDroid changes: Copyright (c) 2026 Paul / Qualiaware, MIT.
