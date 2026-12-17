# KPM Manager

Minimal Android app (Jetpack Compose + Miuix UI) for patching boot images with [KernelPatch](https://github.com/bmax121/KernelPatch) and managing KernelPatch Modules (KPM).

- **Supported ABI**: `arm64-v8a`

## Features

### Home & System Info
- Live KernelPatch status, version, build time, and loaded KPM count.
- Device details: model, kernel version, Android version, ABI, A/B partition support, and build fingerprint.
- SuperKey management with Android Keystore AES-GCM encrypted persistence.
- Reboot menu (Normal, Recovery, Bootloader, Download).

### KernelPatch Boot Image Patcher
- **Select and patch a `boot.img`**: Pick a `boot.img` and `kpimg` manually, configure a SuperKey, optionally embed `.kpm` modules, and save the patched image to `Downloads`.
- **Direct patch and install (Root)**: Extract the active `boot.img` via root, patch it with the selected `kpimg`, and flash it directly.
- **Install to inactive slot (After OTA)**: On A/B devices, extract and patch the inactive slot `boot.img`, flash it, and switch the active boot slot.

### KPModule (KPM) Management
- List loaded and embedded KPM modules with search and pull-to-refresh.
- Load `.kpm` modules dynamically and unload non-embedded modules.
- Send control parameters to loaded modules and inspect output messages.
- Routes KernelPatch supercalls through a `uid=0` `libsu` `RootService`.

## Requirements
- `arm64-v8a` Android device running Android 8.0+.
- **Manual `boot.img` patching**: No root required; requires a `boot.img` and a `kpimg` file.
- **KPM management & direct flashing**: Requires root access (`su`) and a KernelPatch-enabled kernel with your SuperKey.

## Build

Requires **JDK 21**, Android SDK, and NDK (see [`build.gradle.kts`](build.gradle.kts)). `kptools-android` is downloaded automatically during `preBuild`.

```bash
# Windows
.\gradlew.bat assembleDebug
.\gradlew.bat assembleRelease

# Linux / macOS
./gradlew assembleDebug
./gradlew assembleRelease
```

## License

This project is based on [APatch](https://github.com/bmax121/APatch) and is licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE) for details.
