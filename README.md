<p align="center">
  <img src="docs/images/banddroid-icon.svg" width="120" height="120" alt="BandDroid icon">
</p>

<h1 align="center">BandDroid</h1>

<p align="center">
  Meta Neural Band gestures on Android, with extra features on top.
</p>

<p align="center">
  <a href="https://github.com/qualiaware/BandDroid/releases/latest">Download</a> ·
  <a href="#how-banddroid-differs-from-air-gestures">What's different</a> ·
  <a href="CHANGELOG-BANDDROID.md">Changelog</a>
</p>

<p align="center"><img src="docs/images/banddroid.webp" alt="BandDroid: Home, Arcade and Gestures screens next to the Neural Band" width="720"></p>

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

## Why a fork

Air Gestures is excellent, and its last release (0.9.31) came out on October 30, 2026. I wanted
things it doesn't do yet: a mouse driven by the band, a buzz per app, a battery saver, dark mode,
gestures for the lock screen. Rather than wait or ask for all of it, BandDroid builds them on top
of Air Gestures, follows its releases, and offers back whatever makes sense upstream.

## How BandDroid differs from Air Gestures

This list is kept up to date with every change. Version by version: [CHANGELOG-BANDDROID.md](CHANGELOG-BANDDROID.md).

<p align="center"><img src="docs/images/fork-adds.webp" alt="What BandDroid adds to Air Gestures" width="720"></p>

**Mouse**

<p align="center"><img src="docs/images/air-mouse.webp" alt="Air mouse: the Mouse and Mouse mode screens" width="640"></p>

- **Air mouse**: a gesture (the *Mouse on or off* action) shows a cursor over every app, moved
  by your forearm (Band Lab's pointer, from kinesis). Speed and steadiness in Settings.
- **Mouse mode gestures** (Gestures › Mouse mode): while the mouse is on, each gesture is a
  mouse action (click, double click, long press, scroll at the cursor), any other action, As
  usual or Nothing. Pinch dials, drags and Draw are off meanwhile.
- **Index pinch as Touch** (default): like a finger on the screen, pinch to click, pinch and move
  to scroll or drag, hold still to select. Or Gestures, for the Mouse mode layer's actions.
- **Middle hold** (option): clutch (the cursor stays put while you move your arm) or scroll with
  the arm.
- Band ticks on clicks and a bump at the screen's edges.

**Gestures**
- **Thumb double tap**, Meta's Meta AI gesture, as a gesture to map.
- **Double tap wait**: Air Gestures waited 0.4 s for a double tap, so a slightly slow one also
  ran the single tap's action. Quick, Normal (0.5 s, default) or Relaxed.
- **Phone locked profile**: add "Phone locked" to a profile like an app; its gestures apply on
  the lock screen. New actions **Wake the screen** (like double-tap to wake) and **Lock the
  screen**.
- **Voice assistant** that can call up the Gemini overlay, not only the Google app: several
  methods to try in Settings.
- **Scrolling**: thumb swipes as a Page (as before), a Step or a Flick, and **Scroll (follows
  you)** for pinch dials and sliders, which keeps a finger on the screen so the page moves with
  your hand.

**Buzzes**
- A buzz **per app**: built-in patterns, Same as phone (the vibration the app's notification asks
  the phone for), Off, or **your own**, tapped out on a pad.
- **Calls** buzz until you answer.

**Battery**
- **Battery saver**: with the controls off by gesture, the band stops sending motion and is
  polled less; the on/off gesture still works.
- **Band battery use**: drain per hour with the controls on, off with the saver, and off without.
- **Rest while charging**: on the charger the controls go off and the band goes quiet; lifted, it
  all comes back within about 20 s.

**Notifications**
- Each of the app's own notifications (low battery, charged, charge reminder, controls left off,
  new version) can be switched off in Settings. The charge reminder and the controls-left-off
  nudge are off by default.

**Bands**
- **Profiles follow the wrist**, not the band: whichever band is on your right wrist uses the
  right wrist's profiles.
- **Two bands as a spare**: both on the same wrist (one wears while the other charges and
  rests), or one on each wrist as in Air Gestures.
- **Bands** (Settings, or the band sheet on Home): each band in use, connected, not nearby (and when it was last
  seen), resting on the charger or switched off, with its wrist, battery, Test buzz and a
  connect switch; and **other bands** used before, to bring back (or swap in) without a new claim.

**Gesture Lab** (in progress)
- The band's **raw muscle readings** (sEMG, 8 channels, 2048 Hz), live, with what actually
  arrives and what's missed, band battery use while they run, and every gesture name the band
  sends, known or not.
- **Recordings** saved as CSV (samples, gyro, the band's gestures and your own marks), for working
  out new gestures. Recording and matching your own gestures, sharing them as files, and building
  the good ones into the app come next.

**Arcade** (its own tab; experimental, still changing)

<p align="center"><img src="docs/images/arcade.webp" alt="The eight Arcade games" width="640"></p>

- **Two-player games for the bands**, landscape, sized for any screen and kept running through a
  fold or unfold. Each player is a band, the touch screen or the computer.
- While a game is open it has the bands: gestures run nothing, the forearm and every pinch go to
  the game, and notifications don't buzz.
- **Paddle Duel** (tilt to block, pinch to smash; the band ticks faster as the ball comes),
  **Hoop Shot** (hold a pinch, let go on the strong buzz), **Quickdraw** (first pinch after the
  buzz; with both players on bands the screen stays dark), **Pop Rush** (aim with the arm, pinch
  to pop) and **Beat Lanes** (a rhythm game with thumb swipes and pinches, the beat on the band,
  each player's timing learned as they play), **Drone Siege** for a high score (turn the arm
  to move, pinch to fire, ticks as a bomb falls toward you), **Lockpick** (push to a pin, lift until
  it clicks) and **Hot Fuse** (pass the bomb back before it blows, or before it's too hot to hold).
  Each game asks how to play when it opens: alone (where it allows), against the computer, or
  two players, with a prompt to connect player 2's band.
- A pause menu in every game (button, or a thumb double tap), a gallery lobby where each game
  plays itself, and Arcade-only settings: forearm or thumb-swipe movement with their own speeds,
  up as raise or tip forward, buzz strength, sound effects (synthesised in the app).
- **1 player** against the computer (Easy, Normal, Hard) or **2 players**.

**Look and app**
- **Its own look** ("Fringe Glass"): a near-black page, glass cards, Geist type, a red and blue
  fringe on what's selected, and renders of the actual Neural Band. Light mode too.
- **Four tabs** (Home, Gestures, Arcade, Settings) instead of one long Home page. Home shows the
  battery beside the band, a band sheet (tap the band), the Controls switch, the profile in force
  with its first gestures, and Setup or a new version only while there's something to do.
  Gestures shows the profiles as chips with the chosen one's gestures on the same page.
- BandDroid's own **Settings**: Bands, Setup, Battery, Band firmware, Taps and swipes, Mouse,
  Buzzes, Voice assistant, Notifications, Look (dark, light or the phone's), Back up and restore,
  About.
- **About** credits Air Gestures as the original, links to what BandDroid changes, and has Ko-fi
  for both 896kb and qualiaware.
- **Icons**: Nebula Buddy or Band Buddy. The band on Home in black or sand.
- **One app ID** (`cc.qualia.banddroid`), installs beside Air Gestures; updates from GitHub
  Releases instead of the 896 Store. The launcher icon always opens Home.

Everything else is Air Gestures: profiles per app, screen taps and swipes, the dial, sequences,
automation broadcasts, handwriting, firmware updates, two bands.

**Planned**: haptic time (a gesture buzzes out the time); the air mouse on the Xreal Aura.

## Install

Get the APK (`BandDroid-<version>.apk`) from [Releases](https://github.com/qualiaware/BandDroid/releases/latest).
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

## Versioning

Versions stay below 1.0 until the project is declared stable. Small changes and fixes bump the
patch (0.8.0 → 0.8.1); new features or larger changes bump the minor (0.8.x → 0.9.0, then
0.10.0). Each release is listed in [CHANGELOG-BANDDROID.md](CHANGELOG-BANDDROID.md).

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
