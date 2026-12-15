# Air Remote

An open-source Android spatial launcher and OLED-black phone trackpad for USB-C AR/XR smart glasses.

Turn any Android phone with USB-C DisplayPort Alt Mode into a dark, pocket-friendly trackpad while running full 16:9 Android apps directly on your smart glasses — complete with a liquid-glass spatial UI, customizable Home screen, Control Center, glass notifications, and 3DoF **Fixed** & **Follow** head tracking.

## Features

- **Universal Android & AR/XR Glasses Support**
  - Works with any USB-C DisplayPort Alt Mode glasses (USB auto-open configured for **RayNeo / TCL**, **XREAL / Nreal**, **VITURE**, **Rokid**, and **Lenovo Legion Glasses**).
  - Direct secondary-display launch on stock Android / Samsung / Pixel / OnePlus without Shizuku.
  - Automatic **Shizuku** virtual-display mode for devices that lock external displays to mirroring (e.g., Xiaomi HyperOS / MIUI) and for 3DoF spatial modes.
- **3DoF Spatial Modes (Fixed / Follow / Normal)**
  - **Normal (0DoF):** full-screen locked to the glasses.
  - **Fixed (3DoF):** anchored in 3D space with VSYNC-locked quaternion sampling, 18 ms motion-to-photon prediction, pinhole optical projection, and full roll stabilization.
  - **Follow (Smooth Stabilized):** XREAL One Pro-style vibration-dampened follow mode that absorbs bus/train/walking shakes while smoothly following deliberate head turns.
  - Hardware IMU + panel controls (brightness, 120 Hz, HDR, panel power) integrate with the RayNeo SDK when RayNeo glasses are attached; other glasses work seamlessly with software dimming/tinting and full trackpad/launcher control.
- **Pure OLED-Black Phone Trackpad**
  - Keeps your phone screen completely black (`#000000`) while watching to save battery and eliminate glare.
  - Modern angled pointer arrow locked directly inside the active app screen (moves, scales, and tilts with the app in 3DoF modes for pixel-exact clicks).
- **Device Setup & Customizable Home Screen**
  - Built-in setup screen when glasses are disconnected: live permission checklist (Accessibility, Overlay, Shizuku, Notifications), customizable Home screen apps (pick up to 5 installed apps), and **Mirror phone on exit** toggle.

## Gestures

| Gesture | Action |
|---|---|
| **One-finger drag** | Move pointer cursor |
| **One-finger tap** | Click |
| **One-finger hold + drag** | Drag & drop |
| **Two-finger tap** | Open / close **Control Center** |
| **Two-finger drag** | Scroll (vertical or horizontal) |
| **Two-finger hold (0.9 s)** | Return to **Home** |
| **Three-finger hold (0.45 s)** | **Recenter** 3DoF spatial screen |
| **Three-finger tap** | Lock / unlock trackpad |
| **Cursor to bottom-left** | Reveal proximity **Controls** button |

## Setup

1. Install the APK on your Android 11+ (API 30+) phone.
2. Open **Air Remote** without glasses plugged in to view the **Device Setup** checklist:
   - Enable **Accessibility Service** (required for cursor clicks and gestures).
   - Allow **Display Over Apps** (recommended).
   - *(Optional / required on HyperOS & for 3DoF)* Install and start **[Shizuku](https://shizuku.rikka.app/)**, then tap **Shizuku** in Device Setup to grant permission.
   - *(Optional)* Enable **Glass Notifications** to see incoming phone notifications on the glasses.
   - Tap **Customize Home Screen Apps** to choose up to 5 favorite apps.
3. Plug in your smart glasses via USB-C.

*(Optional — for MIUI/HyperOS devices that disable Accessibility Services on reboot)*:
```bash
adb shell pm grant com.elytraed.airremote android.permission.WRITE_SECURE_SETTINGS
```

## Building from Source

Requires **Android SDK 35** (`build-tools;35.0.0`, `platforms;android-35`) and **JDK 17+** (`javac`, `keytool`).

```bash
export ANDROID_HOME=/path/to/Android/Sdk
./build.sh
```

The signed APK is written to `AirRemote.apk`.

## Third-Party Attributions

- **Allo** typeface by Josh Puckett (SIL Open Font License 1.1 — see `app/assets/fonts/OFL.txt`).
- **Shizuku API** (`app/libs/shizuku/`).

## License

MIT — see [LICENSE](LICENSE).
