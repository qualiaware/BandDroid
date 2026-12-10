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

- [ ] **Dark mode**, following the system setting
- [ ] **Battery saver while controls are off**: with controls switched off by gesture (the band
      still connected), the band streams as little as possible
- [ ] **Haptics per notification**: a different buzz pattern for each app
- [ ] **Haptic time**: a gesture buzzes out the time (hours, then tens of minutes)
- [ ] **Air mouse**: a gesture turns on a cursor moved by your forearm, pinch to click.
      Ported from [Band Lab](https://github.com/qualiaware/BandLab)

Everything else is Air Gestures: profiles per app, screen taps and swipes, the dial, sequences,
automation broadcasts, handwriting, firmware updates, two bands.

## Install

Get `banddroid.apk` from [Releases](https://github.com/qualiaware/BandDroid/releases/latest).
Android 13+, arm64. BandDroid has its own app ID (`cc.qualia.banddroid`), so it installs next to
Air Gestures instead of replacing it. Don't run both connected to the same band at once.

Setup, claiming a band and every feature work as in Air Gestures. Its guide:
[docs/AIR-GESTURES-README.md](docs/AIR-GESTURES-README.md).

Automation broadcasts keep Air Gestures' action, `dev.kb896.airgestures.GESTURE`, so Tasker,
MacroDroid, Home Assistant and Hand Bridge setups keep working.

## Build

Android SDK 36 and NDK, JDK 21, Rust with the `aarch64-linux-android` target and `cargo-ndk`.

    git clone --recurse-submodules https://github.com/qualiaware/BandDroid
    ./build-rust.sh
    ./gradlew assembleDebug

GitHub Actions builds an APK on every push (under the run's artifacts). Pushing a tag `vX.Y.Z`
publishes a signed release, when the repository has the signing secrets `KEYSTORE_BASE64`,
`KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.

## Following upstream

    git remote add upstream https://gitlab.com/896kb/air-gestures-android.git
    git fetch upstream && git merge upstream/master

The Kotlin package stays `dev.kb896.airgestures` and BandDroid's changes stay small and labelled
`BandDroid:` in the code, so merges stay easy. Fixes that make sense for everyone go back to Air
Gestures as merge requests on GitLab.

## Credits and licences

- [Air Gestures for Android](https://gitlab.com/896kb/air-gestures-android) and
  [band-core](https://gitlab.com/896kb/band-core) by 896kb and contributors, MIT (`LICENSE`).
  Contributors include David Ljung Madison Stellar (firmware updates, handwriting, two bands)
  and iinsaane (band vibration).
- [Kinesis](https://github.com/callbacked/kinesis) by callbacked, MIT (`LICENSE-kinesis`).
- Geist font (OFL-1.1), Lucide icons (ISC), FrequencyWords word data (CC BY-SA 4.0), Tatoeba
  pairs (CC BY 2.0 FR). See the `LICENSE-*` files and Setup › Licenses in the app.
- BandDroid changes: Copyright (c) 2026 Paul / Qualiaware, MIT.
