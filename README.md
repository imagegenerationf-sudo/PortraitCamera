# TelePortrait AI Camera

An Android camera app project aimed at making better-looking 2×/3× portraits from a phone's main camera.

## Current version: 0.1.0 (camera MVP)

### Implemented in this repository
- CameraX live camera preview.
- 1×, 2× and 3× zoom presets (limited automatically by the selected camera's reported zoom range).
- A continuous zoom slider from 1× to 3×.
- Front/back camera switching.
- High-quality JPEG capture.
- Saves photos to **Pictures/PortraitCamera** in the device gallery.

### Important: what this version does not do yet
This is the first camera MVP, not the finished AI telephoto camera. It does **not** yet add AI detail reconstruction, face/eye enhancement, or portrait background segmentation/blur. Digital zoom crops the camera image; it cannot reproduce the optical detail of a real telephoto lens. AI enhancement will need careful testing to avoid inventing facial details.

## Open in Android Studio
1. Clone or download this repository.
2. Open the repository root in Android Studio.
3. Allow Gradle to sync and install the Android SDK Platform 35 if prompted.
4. Connect an Android phone, allow USB debugging, and press **Run**.
5. Grant camera permission when the app asks.

The project uses Kotlin, Android Gradle Plugin 8.7.3, Kotlin 2.0.21, and CameraX 1.4.1. A local Gradle installation (8.9+) can be used to run:

```bash
gradle :app:assembleDebug
```

## Target device
The initial target for hands-on testing is Samsung Galaxy A53 on Android 16. Camera zoom ranges and image quality are device/firmware dependent. The app uses CameraX's reported zoom range rather than assuming every camera supports 3×.

## Roadmap
1. Test preview, zoom, capture and saved image quality on the Galaxy A53.
2. Add an optional portrait segmentation pipeline and adjustable background blur.
3. Evaluate multi-frame/detail enhancement against original captures, with a clear original-photo fallback.
4. Add image comparison and user-controlled enhancement strength.

## Privacy
The MVP requests camera permission only. It does not include analytics, advertising, account sign-in, or network upload code.

Build fix: portrait segmentation mask buffer parsing corrected.
