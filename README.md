# WatchMate

**WatchMate** is a standalone Android app for hosting synchronized Netflix watch parties with friends — no desktop browser or Chrome extensions required. Create a private room, watch together in real time, talk face-to-face over a floating video call overlay, and react live without leaving the movie.

---

## Features

- **Real-Time Playback Sync** — Play, pause, and seek stay synchronized across everyone in the room automatically with 1.5-second drift correction.
- **Private 6-Digit Watch Rooms** — Start a private room in one tap and share your 6-digit room code or `watchmate://join/<ROOM_CODE>` invite link.
- **Built-In Widevine DRM Player** — Stream Netflix directly inside the app with desktop playback support and external-app redirect protection.
- **Floating Video Call Overlay** — Draggable, snap-to-corner video call window with minimize-to-pill, mute mic, toggle camera, and flip camera controls.
- **Adaptive Tablet Split View & PiP** — Enjoy a 70/30 side-by-side cinema + social layout on tablets and foldables, plus system Picture-in-Picture support.
- **Live Chat & Floating Reactions** — Open the translucent slide-in chat drawer without pausing playback, or send floating emoji reactions (`😂`, `😱`, `❤️`, `🔥`, `😭`, `👏`) across the screen.
- **Flexible Host Controls** — Host controls playback by default, with a live toggle to let everyone in the room play, pause, or seek.
- **Dark Cinema OLED Design** — Built with Jetpack Compose and Material 3 in an OLED-dark cinema palette for comfortable night viewing.

---

## Download & Install (Android)

You can install WatchMate directly on your Android phone or tablet from **GitHub Releases**:

1. Open this repository on your Android device and tap **Releases** (or go to the `latest-debug-apk` release).
2. Under **Assets**, tap **`WatchMate-debug.apk`** to download it.
3. Open the downloaded `.apk` file from your notifications or **Files / Downloads** folder.
4. If Android prompts you, tap **Settings** and enable **Allow from this source** (Install unknown apps) for your browser or file manager.
5. Tap **Install**, then tap **Open** once installation finishes.

---

## How to Use WatchMate

1. **Sign In with Google**
   - Launch WatchMate and sign in with your Google account to sync rooms, chat messages, and playback state.
2. **Create or Join a Room**
   - **Host:** Tap **Create Room** to generate a private 6-digit room code and share it with friends.
   - **Guest:** Enter the 6-digit room code (or open a shared invite link) and tap **Join Room**.
3. **Sign In to Netflix**
   - Inside the watch room, sign in with your own Netflix account in the built-in player and pick the movie or show you want to watch together.
   - Make sure everyone opens the same title — WatchMate automatically syncs play, pause, and timestamps.
4. **Watch Together**
   - **Playback Control:** By default, the host controls playback. Hosts can toggle **"Allow Everyone to Control"** anytime from the room controls.
   - **Video Call:** Tap the camera/video button to join the live call overlay. Drag the overlay to any corner or minimize it into a compact pill.
   - **Chat & Reactions:** Tap the chat button to open the translucent chat panel or tap an emoji to send a live floating reaction.

---

## Requirements & Permissions

- **Android Version:** Android 7.0 (API 24) or higher
- **Accounts:** A Google account (for WatchMate rooms) and an active Netflix account (each participant signs into their own Netflix account)
- **Permissions:**
  - **Internet & Network State** — Required for streaming, room sync, and live chat.
  - **Camera & Microphone** *(Optional, requested when joining a video call)* — Required for live video and voice chat.

---

## Automated APK Builds & Video Call Setup (For Maintainers)

This repository includes a GitHub Actions workflow (`.github/workflows/build-apk.yml`) that automatically builds `WatchMate-debug.apk`, saves it as a workflow artifact, and publishes it to the `latest-debug-apk` GitHub Release on every push to `main`/`master` or manual workflow run.

### Enabling Multi-User Video Calling (Agora RTC)

WatchMate uses **Agora RTC** for multi-user video calling (and automatically falls back to a local camera preview when Agora credentials are not configured). To enable live multi-user video calls in GitHub Actions builds:

1. Create a free project in the Agora Console and copy your **App ID**.
2. In your GitHub repository, go to **Settings → Secrets and variables → Actions → New repository secret**.
3. Add the following repository secret(s):
   - `AGORA_APP_ID` — Your Agora App ID *(required for multi-user video calls)*
   - `AGORA_TEMP_TOKEN` — Optional temporary token if your Agora project enforces token authentication
4. Re-run the **Build and Publish Debug APK** workflow from the **Actions** tab to publish an updated APK.

---

## Troubleshooting

- **Can't install the APK?** Make sure **Install unknown apps** is enabled for your browser or file manager in Android Settings.
- **Video call shows only your own camera?** Add your `AGORA_APP_ID` secret in GitHub Actions and rebuild the APK, or grant Camera & Microphone permissions when prompted.
- **Playback slightly out of sync?** WatchMate automatically corrects drift greater than 1.5 seconds. Ensure all participants have the same Netflix episode/movie open and a stable internet connection.

---

## Disclaimer

WatchMate is an independent project and is not affiliated with, endorsed by, or sponsored by Netflix. Each participant must use their own valid Netflix subscription to stream content.
