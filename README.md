# Pocket Bros

A focused, RimDroid-style Android launcher and compatibility runtime for running **Battle Brothers** natively on ARM64 Android devices — built and verified on the **Samsung Galaxy S26 Ultra** (`SM-S948B`, Snapdragon 8 Elite Gen 5 / Adreno 840, Android 17).

## Status

Verified on **Samsung Galaxy S26 Ultra (`SM-S948B`, Android 17)**:
- **Graphics**: Hardware-accelerated **OpenGL 3.3 (Compatibility Profile)** via Mesa Zink + AdrenoTools + Turnip 840 (**~390 FPS** on the main menu) with zero-copy `AHardwareBuffer` presentation.
- **Audio**: Live **48 kHz low-latency MMAP AAudio (`USAGE_GAME`)** output via the direct in-process ALSA-Oboe plugin (`android_alsa.conf`).
- **Input**: Full touch + Samsung **S-Pen** support (hover tooltips, barrel-button right click, drag-to-pan, pinch-to-zoom, long-press right-click ring, editable HUD overlay).
- **Mods & Saves**: Non-destructive `data/` mod toggles, optional Mobile UI mod (`data_pocketbros.dat`), ZIP save import/export, and shared `Documents/Battle Brothers` symlink.

## Architecture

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

### Android 17 Notes
- `WINEDLLOVERRIDES` includes `nsiproxy.sys=d` to bypass a startup hang in Wine's `nsiproxy.sys` (`ifinfo_enumerate_all()`) caused by `NETLINK_ROUTE` bind denial (`errno 13`) under Android 17 SELinux.
- `libpocketbros.so` is compiled with `-Wl,-z,max-page-size=16384` for 16 KB page-size compatibility.
- `targetSdk` is set to `28` so Bionic Wine binaries can execute directly from app-private `files/imagefs/` without W^X exec denials.

## Quickstart

You must supply your **own legitimate, DRM-free copy of Battle Brothers** (e.g., from GOG). No game files are included in this repository.

1. Build & install Pocket Bros (see below) or run:
   ```powershell
   .\tools\deploy.ps1
   ```
2. Tap **Install Runtime** inside Pocket Bros to fetch the pinned Bionic Wine ARM64EC, FEXCore, Mesa Zink, Vulkan Wrapper, ALSA-Oboe, and Turnip v27 packs (or pre-stage them via `.\tools\deploy.ps1 -PushRuntime`).
3. Import your Battle Brothers game folder or ZIP in the app (or run `.\tools\deploy.ps1 -PushGame`, which defaults to `C:\GOG Games\Battle Brothers` when present).
4. Tap **Play Battle Brothers**.

## Touch & S-Pen Controls

| Action | Result |
| --- | --- |
| Tap | Left click |
| Long-press (with progress ring) or 2-finger tap | Right click (move / attack / equip) |
| 1-finger drag | Camera pan (WASD, auto-releases on idle) — or cursor move when **Inspect** mode is toggled on |
| 2-finger pinch | Mouse wheel zoom |
| S-Pen hover | Instant cursor move (tooltips & hit chances) |
| S-Pen tap / barrel-button tap | Left click / Right click |
| On-screen HUD | Editable drag-and-snap buttons (`Esc`, `HUD`, `Inspect`, `KB`, `Pause`, `1x`, `2x`, `I`, `1–5`, `+`/`-`, `Alt`, `RMB`, `Wait`, `End Turn`) |

## Building from Source

Requirements:
- JDK 21 (configured automatically via `gradlew.bat` if `%USERPROFILE%\.jdks\jbr-21.0.13.1` exists)
- Android SDK (`compileSdk 36`) and NDK `27.0.12077973`

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon
```

The debug APK is written to `app/build/outputs/apk/debug/pocketbros-debug-0.1.0.apk`.

## License & Attributions

Released under the [MIT License](LICENSE).

Pocket Bros builds on open-source work from:
- [Winlator](https://github.com/coffincolors/winlator) (`cmod_bionic` X11/SysV SHM/GLRenderer engine, MIT)
- [Winlator-Ludashi](https://github.com/StevenMXZ/Winlator-Ludashi) (GLX extension, Mesa Zink, Vulkan Wrapper, ALSA-Oboe, and prefix assets)
- [GameNative](https://github.com/GameNative) (`proton-wine` ARM64EC, `FEXCore`, and `mesa-turnip` releases)
- [RimDroid](https://github.com/RimDroid) (launcher UX inspiration and bundled Adreno 840 Turnip driver)

*Battle Brothers is a trademark of Overhype Studios. This project is an independent compatibility launcher and is not affiliated with or endorsed by Overhype Studios.*
