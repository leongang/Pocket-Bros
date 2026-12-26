# Pocket Bros

Play **Battle Brothers** right on your Android phone — no PC streaming, no cloud lag.

Pocket Bros is a lightweight, RimDroid-style Android launcher built and tested on the **Samsung Galaxy S26 Ultra**. It runs the real PC version of Battle Brothers locally on your phone with smooth hardware-accelerated graphics, working game audio, touch and S-Pen controls, save importing, and mod support.

## Download & Install

Grab the latest release from [**GitHub Releases**](https://github.com/leongang/Pocket-Bros/releases/latest):

- **Phone install (recommended):** `pocketbros-release-0.1.0.apk` — download and install directly on your Android phone.
- **PC helper bundle:** `pocketbros-v0.1.0.zip` — includes the APK along with optional Windows PowerShell scripts (`tools/deploy.ps1` and `tools/pull-logs.ps1`) for pushing your game files, saves, or runtime packs over ADB.

> **Note on sideloading:** Pocket Bros is currently unsigned/debug-signed and targets Android API 28 so it can run the Wine compatibility layer inside app storage. Android or Google Play Protect may ask you to allow installing from unknown sources.

## What You Need

- An **ARM64 Android phone** (built and verified on **Samsung Galaxy S26 Ultra**, Snapdragon 8 Elite Gen 5 / Adreno 840, Android 17).
- Your **own legitimate, DRM-free copy of Battle Brothers** (for example, from GOG). **No game files are included** with Pocket Bros.
- An internet connection on first launch to download the runtime packs (or you can pre-stage them from Windows with `tools/deploy.ps1 -PushRuntime`).

## Quick Start

1. **Install Pocket Bros** using `pocketbros-release-0.1.0.apk` on your phone.
2. **Download the runtime** — open Pocket Bros and tap **Install Runtime**. This fetches the pinned Wine/Proton, FEXCore, Mesa Zink, Vulkan wrapper, ALSA audio, and Turnip driver packs automatically.
3. **Add Battle Brothers** — import your DRM-free Battle Brothers folder or ZIP directly inside the app (or from Windows, run `.\tools\deploy.ps1 -PushGame`, which defaults to `C:\GOG Games\Battle Brothers` when present).
4. **Tap Play Battle Brothers** — lead your mercenary company on the go!

## Touch & S-Pen Controls

You can play comfortably with fingers alone or with a Samsung **S-Pen** for mouse-like precision:

| Action | Result |
| --- | --- |
| Tap | Left click |
| Long-press (progress ring) or 2-finger tap | Right click (move / attack / equip) |
| 1-finger drag | Pan the camera (WASD, auto-releases on idle) — or move cursor when **Inspect** mode is on |
| 2-finger pinch | Zoom in / out |
| S-Pen hover | Instant cursor move (tooltips & hit chances) |
| S-Pen tap / barrel button | Left click / Right click |
| On-screen HUD | Editable drag-and-snap buttons (`Esc`, `HUD`, `Inspect`, `KB`, `Pause`, `1x`, `2x`, `I`, `1–5`, `+`/`-`, `Alt`, `RMB`, `Wait`, `End Turn`) |

## Mods & Saves

- **Mods:** Toggle mods inside your `data/` folder without touching or overwriting the original files. An optional Mobile UI mod (`data_pocketbros.dat`) is supported.
- **Saves:** Import and export saves as ZIP archives right from the app, or share them through `Documents/Battle Brothers`. You can also push PC saves over USB using `.\tools\deploy.ps1 -PushSaves`.

## What Works Today

Verified on **Samsung Galaxy S26 Ultra (`SM-S948B`, Android 17)**:
- **Graphics:** Smooth hardware-accelerated OpenGL 3.3 (via Mesa Zink + AdrenoTools + Turnip 840) — **~390 FPS** on the main menu.
- **Audio:** Full low-latency 48 kHz game audio via direct ALSA-Oboe / AAudio output.
- **Controls:** Full touch gestures, S-Pen hover/barrel-button support, haptic feedback, and a customizable HUD overlay.

<details>
<summary><strong>How It Works (Technical Details)</strong></summary>

```text
Pocket Bros (Android App, arm64-v8a)
├── UI & Controls     MainActivity, GameActivity, ControlsEditorActivity, ModsActivity, SettingsActivity, LogsActivity
├── Input             BattleBrothersTouchHandler + InputControlsView + Haptics (Touch + S-Pen)
├── Display Server    In-process X11 server (BigReq, MIT-SHM, GLX 1.4, DRI3 1.2, Present 1.2, Sync)
├── Renderer          OpenGL ES 2.0/3.0 compositor with zero-copy AHardwareBuffer scanout
├── Guest Runtime     Bionic Proton 11.0-3 ARM64EC + FEXCore 2611 WoW64 (32-bit x86 -> ARM64)
├── Graphics Stack    Mesa Zink 24.3 -> libvulkan_wrapper.so -> AdrenoTools -> Turnip 840 / Turnip v27 / System Vulkan
└── Audio Stack       winealsa.drv -> ALSA-Oboe plugin (android_alsa.conf) -> Android AAudio (MMAP)
```

**Android 17 & packaging notes:**
- `WINEDLLOVERRIDES` includes `nsiproxy.sys=d` to bypass a startup hang in Wine's `nsiproxy.sys` (`ifinfo_enumerate_all()`) caused by `NETLINK_ROUTE` bind denial (`errno 13`) under Android 17 SELinux.
- `libpocketbros.so` is compiled with `-Wl,-z,max-page-size=16384` for 16 KB page-size compatibility.
- `targetSdk` is set to `28` so Bionic Wine binaries can execute directly from app-private `files/imagefs/` without W^X exec denials.

</details>

<details>
<summary><strong>Building from Source</strong></summary>

Requirements:
- **JDK 21** (automatically detected by `gradlew.bat` if `%USERPROFILE%\.jdks\jbr-21.0.13.1` exists)
- **Android SDK** (`compileSdk 36`) and **NDK `27.0.12077973`**

Run unit tests and build the debug or release APK:

```powershell
# Debug build
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon

# Release build (signed with the debug keystore)
.\gradlew.bat testDebugUnitTest assembleRelease --no-daemon
```

APKs are written to `app/build/outputs/apk/<buildType>/pocketbros-<buildType>-0.1.0.apk`.

To build and install directly to a connected phone via ADB:

```powershell
.\tools\deploy.ps1
```

Optional flags: `-SkipBuild`, `-PushGame`, `-PushSaves`, `-PushRuntime`, `-GamePath <path>`, `-SavesPath <path>`.

</details>

## License & Attributions

Released under the [MIT License](LICENSE).

Pocket Bros builds on open-source work from:
- [Winlator](https://github.com/coffincolors/winlator) (`cmod_bionic` X11/SysV SHM/GLRenderer engine, MIT)
- [Winlator-Ludashi](https://github.com/StevenMXZ/Winlator-Ludashi) (GLX extension, Mesa Zink, Vulkan Wrapper, ALSA-Oboe, and prefix assets)
- [GameNative](https://github.com/GameNative) (`proton-wine` ARM64EC, `FEXCore`, and `mesa-turnip` releases)
- [RimDroid](https://github.com/RimDroid) (launcher UX inspiration and bundled Adreno 840 Turnip driver)

*Battle Brothers is a trademark of Overhype Studios. Pocket Bros is an independent compatibility launcher and is not affiliated with or endorsed by Overhype Studios.*
