# BandDroid changelog

BandDroid's own changes. Everything from Air Gestures is in [CHANGELOG.md](CHANGELOG.md).

## 0.12.0

- **Gesture Lab** (Gestures › Gesture Lab), the first step toward new gestures such as snaps or a
  closed fist: the band's raw muscle readings (sEMG, 8 channels at 2048 samples a second), live.
  - Readings on or off. They stay on until switched off and come back after a reconnect, unless
    the link dropped right after turning them on. The battery saver stays off while they run.
  - A bar per channel, the samples per second actually arriving, and frames missed.
  - Record up to 2 minutes, drop labelled marks while recording, and save it as CSV: every
    sample, the gyro, and the gestures the band named, on the band's clock.
  - Band battery since readings went on, and the drain per hour after 10 minutes.
  - Every gesture name the band sends, with a count, including names BandDroid doesn't know.

## 0.11.1

- Updates: the APK attached to a release can have any name (such as BandDroid-0.11.1.apk). The
  update notification and the Update buttons download the release's own APK instead of a fixed
  banddroid.apk.

## 0.11.0

- **A new look**, "Fringe Glass": a near-black page, glass cards, Geist type, and a red and blue
  fringe on whatever is selected. Light mode has a matching look. Pictures rendered from a 3D
  model of the Neural Band, in black or sand, replace the band video; a band that's on turns
  slowly on Home.
- **Four tabs**: Home, Gestures, Arcade and Settings, in a bar at the bottom.
- **Home**: the band's battery, big, beside its render (two bands: both). Tap the band for its
  sheet: Test buzz, connect, battery, hand seen, last gesture, wrist, its profiles with two bands,
  Bands and Band firmware. Under it the Controls switch, the profile in force (tap it to switch
  profile) with all its gestures at a glance (a row per finger, each gesture's action as an icon,
  band controls marked), Setup while steps are left, a new version when there is one, Practice
  and Activity.
- **Gestures**: the profiles as chips, and the chosen one's gestures, dials, drags and drawings
  right there. Problems show as one amber line each. Everything that works in every profile is
  underneath: Band controls, Drawings, Sequences, Handwriting, Home devices, During calls, Mouse
  mode. A profile's apps, Phone locked, Send everything to automation and Delete are in Profile
  settings.
- **Settings** is a short list: Bands, Setup, Battery, Band firmware; Taps and swipes, Mouse,
  Buzzes, Voice assistant; Notifications, Look, Back up and restore, About. Light, dark or
  following the phone is chosen in Look (the sun/moon switch is gone).
- **About** says where BandDroid comes from: Air Gestures by 896kb, with links to it, to the
  credits, and to what this fork changes on GitHub. Ko-fi for both, 896kb's and qualiaware's.
- Moved: Back up and restore out of Setup; Band vibration and Notifications buzzing into Buzzes;
  Personal words into Handwriting; Licenses into About; Your bands is now Bands, with Test buzz per
  band and "Wear them: Take turns / One each wrist" for two bands.
- Pickers and confirmations open as bottom sheets.
- **Bands can be named**: tap the name in the band sheet, or the pencil in Bands. The name
  follows the band.
- **Controls on/off is on the middle double tap** on a new install; Mute and End call (during
  calls) move to the middle hold. An existing install keeps its own gestures.
- Thumb, Index and Middle headings show a small hand with that finger lit.
- Activity shows newest first, in a box that scrolls on its own.
- Home doesn't redraw under a finger, so a scroll that starts on a card isn't cut off.

## 0.10.0

- **Arcade** (Home › Arcade): two-player games for one or two bands, in landscape and kept
  going through a fold or unfold. Players are set in the Arcade: each a band, the touch screen or
  the computer, with **Test buzz** to tell the bands apart.
- While a game is open it has the bands: gestures run nothing, the forearm and each pinch go to
  the game, and notifications don't buzz. Closing it gives the bands back to their profiles.
- Games: **Paddle Duel**, **Hoop Shot**, **Quickdraw** (gunslingers at sundown), **Pop Rush**,
  **Beat Lanes** (rhythm), **Drone Siege** (for a high score: turn your arm to move, pinch to
  fire, the band ticks as a bomb falls toward you; the five best scores are kept), **Lockpick**
  (pinch and push the pick to a pin, let go, pinch and lift until the band clicks at the shear
  line; four pins) and **Hot Fuse** (throw the bomb back before it blows; its ticking speeds up
  on your band, and the other player feels it faintly; hold it longer than 2.5 seconds and it
  burns you, which counts as a blast).
- **Each game asks how to play** when it's opened, offering the ways it allows: **Just me**
  (Hoop Shot, Pop Rush, Beat Lanes, Drone Siege, Lockpick), **Vs computer** at Easy, Medium or
  Hard, or **Two players**. If player 2's band isn't connected, it offers to connect it, play
  on the touch screen, or add a band.
- The lobby shows the games as a gallery of tiles, each one playing itself.
- **Pause** in every game: the button at the top, or a thumb double tap on a band. Resume,
  Restart or Exit; on a band, pinch resumes and a middle pinch exits.
- **Arcade settings** (for the games only): move with the forearm or a step per thumb swipe,
  each with its own speed; up on screen as raising the arm or tipping it forward; buzz strength;
  sound volume (30% by default, music included). Buzzes are stronger by default, Hoop Shot's
  sweet spot most of all.
- Sound effects, made in the app (no recordings).

## 0.9.0

- **Notifications** (Settings): switch each of the app's own notifications on or off: low
  battery, charged, the 9 PM charge reminder, controls left off, and new version. The charge
  reminder and controls-left-off nudge are now off by default. Switching one off also clears
  what it already posted. The connection notification stays, as Android requires it.

## 0.8.1

- Home: Profiles on this wrist and Your bands no longer draw over each other; Your bands sits
  underneath and shows how many bands are connected.

## 0.8.0

- **Profiles follow the wrist**, not the band. Your choices so far carry over, and each wrist
  takes them from the first band you wear on it.
- **Two bands as a spare** for one wrist (sharing its profiles), or one on each wrist. Asked when
  you add a second band; changeable under Your bands.
- **Your bands** (Setup, and Home once you have more than one): the bands in use, connected,
  not nearby with when last seen, resting on the charger or off, with wrist, battery and a
  connect switch; and the bands used before, with **Use** to bring one back or swap it in for a
  band in use, no new claim needed. Forgetting a band keeps it there.
- Two bands on the same wrist go by their own names (Band 4F2A) instead of Band 1 and Band 2.

## 0.7.1

- **Rest while charging** (Settings › Battery, on by default): on the charger the controls go
  off and the band goes quiet; lifted, everything comes back as it was within about 20 s. Not
  during firmware updates.
- Mouse: the index pinch options are now **Touch** (new default: pinch to click, pinch and move
  to scroll or drag, hold still to select) and **Gestures**.

## 0.7.0, the first release

Based on Air Gestures 0.9.31. Everything BandDroid adds or changes:

- **Air mouse**: a cursor over every app, moved by your forearm, turned on and off by a gesture
  (the Mouse on or off action). Its own gesture layer while it's on (Gestures › Mouse mode):
  click, double click, long press and scroll at the cursor, or As usual or Nothing per gesture.
  Options: the index pinch as a real mouse button (hold to select or drag), middle hold as
  clutch or arm scroll, speed, steadiness, band ticks. Draw, pinch dials and drags are off while
  it's on.
- **Thumb double tap** as a gesture.
- **Double tap wait**: a slightly slow double tap no longer also runs the single tap (0.5 s by
  default instead of 0.4 s; Quick, Normal, Relaxed).
- **Phone locked profile**, and **Wake the screen** and **Lock the screen** actions.
- **Voice assistant** methods to bring up Gemini's overlay (Settings › Voice assistant, with Try).
- **Scrolling**: thumb swipes as Page, Step or Flick; **Scroll (follows you)** for pinch dials
  and sliders.
- **Buzzes**: per app (built-in, Same as phone, Off, your own tapped-out patterns), and calls that
  buzz until answered.
- **Battery saver** with the controls off, and **Band battery use** per mode.
- **Dark mode** with a sun/moon switch, BandDroid's own **Settings** screen, **app icons**
  (Nebula Buddy, Band Buddy), band colour on Home.
- Its own app ID and update source (GitHub Releases), so it installs beside Air Gestures.
  Backups and keys move across: Air Gestures' Setup › Back up settings / Export, then
  BandDroid's Restore settings / Import.

## Test builds before 0.7.0

### 0.6.2 (unreleased)

- Fix: Gestures › Mouse mode crashed (its screen wasn't in the manifest).

### 0.6.1

- Settings: BandDroid's own options moved out of Setup to their own screen (the sliders icon
  top right on Home), each with a short line and its choices under it: Buzzes, Double tap
  wait, Thumb swipes, Battery saver, Band battery use, App icon, Band colour. Setup is back
  to setting up.
- Shorter notes on the Buzzes and Mouse mode screens.

### 0.6.0

- Thumb swipe scrolling (Setup): Page (as before), Step (a short slow nudge that stops where
  it ends) or Flick (a quick flick that keeps going), for the swipe actions and the mouse's
  scroll. The band reports a swipe and its direction, not how far the thumb moved.
- Scroll (follows you): a new choice for pinch dials and drag sliders. The finger stays on the
  screen between steps, so the content follows the turn or the hand, and lifts slowly when
  you stop.

### 0.5.0

- Mouse mode layer (Gestures › Mouse mode): what each gesture does while the mouse is on, in
  every profile: Click, Double click, Long press, Scroll (at the cursor), any other action, As
  usual or Nothing. While it's on, its gestures beat the band controls (Draw on index hold no
  longer opens handwriting), and pinch dials and drags are off.
- Double tap wait (Setup): Quick 0.4 s, Normal 0.5 s (new default), Relaxed 0.65 s. Air
  Gestures waited 0.4 s, so a slightly slow double tap also ran the single tap's action.

### 0.4.0

- Air mouse: the "Mouse on or off" action shows a cursor over every app, moved by the forearm
  (Band Lab's pointer, from kinesis). Index tap clicks, index double tap double-clicks, index
  hold long-presses, middle tap is Back, middle double tap Home, thumb swipes scroll. Needs
  screen gestures on; it turns off with the screen or the controls.
- Thumb double tap: a new gesture to map, Meta's Meta AI gesture. Also caught when the band
  sends it as its "ia" (assistant) action.

### 0.3.0

- Phone locked: add it to a profile like an app (profile › Phone locked), and that profile's
  gestures apply while the phone is locked; unlocking goes back to the app in front.
- New actions: Wake the screen (like double-tap to wake, to the lock screen) and Lock the
  screen (needs screen gestures on).

### 0.2.0

- Buzzes (Setup › Buzzes): what the band plays per app (One buzz, Two buzzes, Three quick,
  Long, Heartbeat, Soft tap, Ring, your own, Off, or Same as phone) and while a call rings
  (repeated until it's answered or stops, 90 s at most). Same as phone is the default.
- Your own buzzes: tap the rhythm on a pad, set the strength, try it on the band, save.
- A sun/moon switch top right on Home: light or dark for BandDroid alone; hold it to follow
  the phone again.
- Band colour (Setup): the band on Home in black or sand.

### 0.1.0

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
