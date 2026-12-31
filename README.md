# MA Family for Android

[![Download APK for 64-bit ARM phones and Android TV](docs/download-arm64.svg)](https://github.com/DaFern/music-assistant-alarm-clock-android/releases/latest/download/MA-Family-arm64.apk)
[![Download APK for 32-bit ARM Android TV and phones](docs/download-armv7.svg)](https://github.com/DaFern/music-assistant-alarm-clock-android/releases/latest/download/MA-Family-armeabi-v7a.apk)

Use ARM64 for modern phones and 64-bit Android TV, or ARMv7 for a 32-bit Android
system (even on a 64-bit processor). Open the APK, install **MA Family**, and sign in to your
customised server. No GitHub account, ZIP extraction or official app is required.
If Android asks which app should finish browser sign-in, choose **MA Family**.
On TV, scan the QR code with your phone and confirm the matching number.

Unofficial fork of Music Assistant Mobile `android-v1.0.0` for the
[Family Guard server](https://github.com/DaFern/music-assistant-alarm-clock-server).
The `android` branch adds playback library labels, per-queue Family Guard, and recording
ratings to the native player and library. The server authorizes and stores all changes.

The package `io.music_assistant.client.ferny` can coexist with the official app.
If you installed a temporary-key test build, uninstall MA Family once before
installing the permanently signed release. This clears local settings and sign-in.

### Explicit content controls

- ⚪ **Grey E — Unmarked:** Select to manually mark a track as explicit.
- 🔴 **Red E — Explicit:** Family Guard blocks this track. If automatically detected,
  selecting it asks you to confirm that it's safe for everyone. If manually marked,
  selecting it removes the mark immediately.
- 🟢 **Green E — Marked as clean:** The track is allowed on all Family Guard players.
  Select again to restore automatic explicit content detection.

**Changes apply to that specific recording across all players, not just the current device.**

### Updating on Android TV and phones

Open **Settings → Updates** to see what's new or check manually. MA Family checks
GitHub Releases daily while in use. Choose **Allow installation** if prompted,
return to MA Family, then select **Download and install** and confirm in Android.
The app checks the APK's size, SHA-256, architecture, package, version and signing
certificate. Future in-place updates keep your sign-in and settings.

Maintainers: run **MA Family Android** on `android` with **Publish** selected
and supply release notes. Only published builds are offered in the app. Both ARM
packages use the same permanent signing identity. Keep the workflow's run counter
increasing: run `N` produces `-ferny.N` with Android version code `20 + N`.

## Upstream Music Assistant Mobile app

*Please note: this project is still under active development. The app is available on Google Play and in TestFlight.*

The (official) Music Assistant Mobile app is a cross-platform client application designed for Android and iOS. Developed using Kotlin Multiplatform (KMP) and Compose Multiplatform frameworks, this project aims to provide a unified codebase for seamless music management across mobile platforms.

## Features

*Disclaimer: This app is not intended to provide offline playback*

- All platforms:
  - managing MA players queues and playback;
  - managing dynamic and static groups (no static group creation);
  - local playback on device from MA library (Sendspin streaming protocol over WebRTC or WebSocket);
  - comprehensive Settings screen with section-based UI for server connection, authentication (Music Assistant username and password, long-lived token, or Home Assistant OAuth), and local player configuration;
  - deep links that open a page of the app or play a media item, see [Deep Links](docs/app-documentation/deep-links.md).
- Android-specific:
  - requires Android 9 or later; 
  - media service (background playback) and media notification in system area for quick access to players controls;
  - Android Auto support for the built-in player, plus voice playback ("Hey Google, play *X* on Music Assistant") in the car, and on the phone with the classic Google Assistant. Gemini refuses voice playback requests on the phone, and the app cannot change that. Full phrase reference, architecture notes and testing in [ANDROID-AUTO.md](docs/ANDROID-AUTO.md).
- iOS-specific:
  - requires iOS 18.5 or later; 
  - native audio playback via AudioQueue (CoreAudio) with support for FLAC, Opus, and PCM;
  - Lock Screen and Control Center integration (Now Playing info, play/pause/next/prev remote commands);
  - background audio playback with automatic resume after phone call or Siri interruptions;
  - WebRTC data channel transport for low-latency Sendspin streaming;
  - Apple CarPlay support for the built-in player, see [CarPlay](docs/app-documentation/carplay.md);
  - *known issue:* artwork may be missing in certain setups, for example peer-to-peer mesh VPN setups such as Tailscale. We're aware of this and looking into it, but we don't have an ETA on a fix yet.
    - Why: iOS App Transport Security (ATS) blocks image requests to insecure hosts, with an exception for local networks. On your LAN, artwork loads fine, but over Tailscale and similar VPNs the server appears to the phone as a remote host, so ATS kicks in and blocks the requests.

### Server compatibility

Releases of the Music Assistant Mobile App are intended to support the latest [Music Assistant Server](https://github.com/music-assistant/server) stable versions.

### Design goals

The goal of this app is to provide an iOS and Android native feeling experience for playing and controlling audio via Music Assistant on both Android/iOS phones and tablets. This means that as well as making it easy to navigate the MA library and sources, this shouldn't come at the expense of being able to quickly control players. Specifically, these actions should be available as quickly as possible when opening the app in pretty much any state:

- See what's playing on the app's current player
- Change the current player
- Play/pause current player
- Transfer playback to another player
- Group current player with another player
- Navigate to "global" (across all sources) search
- Return to home screen
- Skip to next track
- Start browsing library
- Open settings

The app's built-in Local player is designed to be a private player for a personal music experience. It plays music on your device, for you, while you're using it. This is different from the many other players Music Assistant supports, like speakers, that stay on and available all the time. The app's Local player isn't meant to be one of those, and by default you can't find it or control it from other apps.

Compatibility with Apple CarPlay and Android Auto is a core focus, ensuring you can enjoy your music easily and safely through your car’s infotainment system. These in-car experiences are dedicated exclusively to the local player; managing external players is out of scope.

In addition, there's some general design directions that are being observed:

- Optimize for searching/filtering/drilling-down to smaller lists of items over large list navigation
- Keep customization settings as close to the place they affect over maintaining a "centralized" or "global" set of customization settings

## Want to try it?

[Download the latest MA Family APK for Android (ARM64)](https://github.com/DaFern/music-assistant-alarm-clock-android/releases/latest/download/MA-Family-arm64.apk).

iOS users can join [TestFlight](https://testflight.apple.com/join/AkvSDf2z).

### Configuring and using the app

For information on configuring and using the Music Assistant Mobile app, see the [App Documentation](docs/app-documentation/index.md).

## Android Auto & Google Assistant

See [ANDROID-AUTO](docs/ANDROID-AUTO.md) for:

- enabling Android Auto with sideloaded debug/self-signed builds (Unknown sources flow);
- the library browsing layout on the head unit;
- the full list of supported Google Assistant voice phrases (in the car, and on the phone with the classic Google Assistant);
- shell-based testing of `MEDIA_PLAY_FROM_SEARCH` intents;
- known limitations.

---

[![A project from the Open Home Foundation](https://www.openhomefoundation.org/badges/ohf-project.png)](https://www.openhomefoundation.org/)
