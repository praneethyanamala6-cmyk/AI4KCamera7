# AI4KCamera7

AI-powered 4K camera app for Android with smart photo and video capture.

A full-screen CameraX camera that captures **3840 × 2160 (4K UHD) stills** and
**UHD video** with audio, saving straight into `DCIM/AI4KCamera` via MediaStore.

---

## Get the APK

Every push to `main` and every pull request builds a signed-for-debug APK in CI.

| What you want | How to get it |
| --- | --- |
| **Downloadable APK file** | Open the **Actions** tab → latest *Build Android APK* run → **Artifacts** → `AI4KCamera-debug-apk` |
| **Release with APK attached** | Push a tag: `git tag v1.0.0 && git push origin v1.0.0` → the workflow publishes a GitHub Release with `app-debug.apk` |
| **Build it yourself** | `./gradlew assembleDebug` (see below) |

The workflow lives at [`.github/workflows/build-apk.yml`](.github/workflows/build-apk.yml)
and uploads the artifact with `if-no-files-found: error`, so a missing APK fails the
build loudly instead of silently producing nothing.

> Debug APKs are signed with the auto-generated debug keystore — fine for sideloading
> and testing, not for Play Store submission.

---

## Build locally

Requirements: **JDK 17**, **Android SDK 34**, `local.properties` pointing at your SDK
(or `ANDROID_HOME` set).

```bash
./gradlew assembleDebug          # -> app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug           # build + install on a connected device
```

The Gradle wrapper is committed (`gradle/wrapper/`, `gradlew`), pinned to **Gradle 8.6**,
so there is nothing to install first.

### Install the APK

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to the phone and open it (allow "install unknown apps" when prompted).

---

## Using the app

1. Grant **Camera** and **Microphone** permissions on first launch.
2. The rear camera preview opens full screen.
3. Tap the big **📸** button to capture.
4. Tap **Mode** (bottom-right) to switch between 4K photo and 4K video.
5. In video mode the same button starts and stops recording.

Photos and videos land in `DCIM/AI4KCamera` and appear in the system gallery.

---

## Permissions

| Permission | Why |
| --- | --- |
| `CAMERA` | Preview and capture — the app is useless without it |
| `RECORD_AUDIO` | Audio track in recorded video |
| `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` | Declared for gallery interoperability |

Only `CAMERA` and `RECORD_AUDIO` are requested at runtime. If the camera permission is
denied the app explains why and re-requests on the next launch.

---

## Project layout

```
app/src/main/
├── AndroidManifest.xml
├── java/com/ai4kcamera/MainActivity.kt   # camera setup, capture, video recording
└── res/
    ├── layout/activity_main.xml          # PreviewView + capture/mode buttons
    ├── mipmap-*/ic_launcher*.png         # launcher icons, mdpi → xxxhdpi
    ├── mipmap-anydpi-v26/                # adaptive icons (API 26+)
    ├── drawable/ic_launcher_foreground.xml
    └── values/                           # strings, colors, theme
.github/workflows/build-apk.yml           # CI: builds + uploads the APK
gradle/wrapper/                           # pinned Gradle 8.6 wrapper
```

---

## Implementation notes

- **4K stills** use `ResolutionSelector` with
  `FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER` targeting `3840 × 2160`, so devices without
  a true 4K sensor fall back to their closest larger/smaller still size instead of failing.
  `CAPTURE_MODE_MAXIMIZE_QUALITY` keeps full quality rather than shutter latency.
- **4K video** uses `QualitySelector.fromOrderedList(UHD, FHD, HD)` with
  `FallbackStrategy.higherQualityOrLowerThan(HD)`, so recording degrades gracefully on
  hardware that cannot do UHD.
- Capture and recording are bound to the activity lifecycle through
  `ProcessCameraProvider`, so the camera is released automatically when the app is
  backgrounded.
- Writes go through `MediaStore` (`RELATIVE_PATH` on API 29+), so no storage permission
  is needed on modern Android.

### Minimum / target

| | |
| --- | --- |
| `minSdk` | 24 (Android 7.0) |
| `targetSdk` / `compileSdk` | 34 (Android 14) |
| Language | Kotlin (JVM target 17) |
| Camera stack | CameraX 1.3.4 |

---

## Possible next steps

- Front/rear camera switch and flash toggle
- ML Kit scene labelling — `com.google.mlkit:image-labeling` is already a dependency but
  not yet wired into the capture flow
- Zoom, exposure compensation, and grid overlays
- Signed release builds (`assembleRelease` with a keystore) for distribution
