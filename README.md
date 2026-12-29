# Sado — Offline System-Wide Voice-to-Text for Android

Sado is a native Android app (Kotlin + Jetpack Compose, Material 3) that adds a draggable **floating microphone bubble** over any text field in any app while keeping your existing Samsung (or any other) keyboard unchanged. Speech recognition runs 100% on-device using **[tinyasr](https://github.com/dkaraush/tinyasr)** — nothing is ever sent to the internet except on-demand model downloads.

> **License Note (GPL-3.0-or-later):** `tinyasr` and its models are licensed under **GPL-3.0-or-later**. This repository includes a `LICENSE` file. If you distribute APKs or AABs of Sado, you **must publish the complete corresponding source code** under GPL-3.0-or-later.

---

## Key Features

- **System-Wide Floating Mic Bubble:** Appears automatically when any editable text field is focused (`AccessibilityService` + `TYPE_APPLICATION_OVERLAY`), remembers its last position, and ignores password fields.
- **Keep Your Keyboard:** Uses `AccessibilityNodeInfo.ACTION_SET_TEXT` preserving existing text at the cursor, falls back to `ACTION_PASTE` (restoring the previous clipboard), and if an app blocks insertion it copies to clipboard and shows a toast.
- **On-Device Engine Layer (`tinyasr`):** JNI wrapper (`TinyAsrEngine` + `tinyasr_jni.cpp`) designed for `tinyasr`'s C API (`include/tinyasr.h`) with streaming partial results, final full-context pass, Silero VAD silence detection, punctuation, capitalization, and word timestamps.
- **75+ Languages & Script Variants:** Includes Uzbek (`Latin`, `Mixed`, `Cyrillic`), English, Russian, Turkish, Kazakh, Kyrgyz, Tajik, Turkmen, Arabic, Chinese, Japanese, Korean, European, Indic, and more. Models are **not** bundled in the APK and download on demand over HTTPS with Range resume, retry, size & SHA-256 verification.
- **Text Post-Processing:** Dedicated `UzbekScriptConverter` (Latin ↔ Cyrillic mapping table) and extensible JSON voice command parser (`res/raw/voice_commands.json` — `"nuqta"`, `"vergul"`, `"yangi qator"`, `"period"`, `"comma"`, `"new line"`, etc.).
- **Local History & Settings:** Offline Room database (searchable, copy/share/delete, toggle off anytime), DataStore preferences, Dark/Light/System theme, and Uzbek Latin (default) / English / Russian UI localization.

---

## Build Instructions

### 1. Cross-Compile `tinyasr` for Android with `cargo-ndk`

```bash
# Install Rust Android targets and cargo-ndk
rustup target add aarch64-linux-android armv7-linux-androideabi
cargo install cargo-ndk

# Point to your Android NDK
export ANDROID_NDK_HOME="$HOME/Android/Sdk/ndk/27.0.12077973"

# Run the helper script (or execute the commands below manually)
bash scripts/build_tinyasr_android.sh ../tinyasr
```

Manual commands:

```bash
git clone https://github.com/dkaraush/tinyasr.git
cd tinyasr

# Desktop smoke check
cargo build --release --features c-api

# Android ABIs
cargo ndk -t arm64-v8a build --release --features c-api
cargo ndk -t armeabi-v7a build --release --features c-api

# Copy static libraries and exact header into the Android project
mkdir -p ../sado/app/src/main/jniLibs/arm64-v8a ../sado/app/src/main/jniLibs/armeabi-v7a
cp target/aarch64-linux-android/release/libtinyasr.a ../sado/app/src/main/jniLibs/arm64-v8a/
cp target/armv7-linux-androideabi/release/libtinyasr.a ../sado/app/src/main/jniLibs/armeabi-v7a/
cp include/tinyasr.h ../sado/app/src/main/cpp/include/tinyasr.h
```

Then enable CMake inside `app/build.gradle.kts` under `android { }`:

```kotlin
externalNativeBuild {
    cmake {
        path = file("src/main/cpp/CMakeLists.txt")
        version = "3.22.1"
    }
}
```

## Build in GitHub Actions

You do not need Android Studio, Rust, or a local computer to build the **arm64-v8a** APK (for Samsung SM-A175F and other 64-bit Android devices):

1. Push this repository to GitHub (every push triggers `.github/workflows/build-apk.yml`, or trigger it manually from the **Actions** tab with **Run workflow**).
2. The workflow automatically:
   - Checks out `dkaraush/tinyasr`
   - Installs JDK 17, Android SDK, NDK `26.1.10909125`, Rust stable (`aarch64-linux-android`), and `cargo-ndk`
   - Downloads `uz.tzf.gz` and `silero_vad.onnx.gz` from HuggingFace into `app/src/main/assets/models/`
   - Cross-compiles `tinyasr` for `arm64-v8a`, links `app/src/main/cpp/tinyasr_jni.c` into `app/src/main/jniLibs/arm64-v8a/libtinyasr_jni.so` (16 KB page-size aligned)
   - Runs `./gradlew :app:assembleDebug` and prints the packaged `.so` files and APK size
3. Open the finished workflow run in GitHub **Actions** → **Artifacts** → download **`itsabu-tts-debug-arm64-v8a`**.
4. Unzip the downloaded file on your phone, install the `.apk`, open **itsabu TTS → Settings → Errors**, and tap **Self-test** to verify `libtinyasr_jni.so`, `uz.tzf`, language count, and `tinyasr_version()`.

### Install the right APK

- **Only** install the APK downloaded from the latest green **GitHub Actions** run artifact (`itsabu-tts-debug-arm64-v8a`). Preview/local APKs built without Rust/`cargo-ndk` do not contain `lib/arm64-v8a/libtinyasr_jni.so` or the bundled models.
- **Uninstall the old app first** before installing a new CI APK, because each CI run generates a fresh debug signing key unless `debug.keystore` is committed to the repository.

### 2. Local Build & Install (Optional)

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### 3. Enable the Accessibility Service & Permissions

1. Launch **Sado** and complete the step-by-step onboarding wizard (or open **Settings → Permission setup**).
2. Grant **Microphone** (`RECORD_AUDIO`) and **Notifications** (`POST_NOTIFICATIONS`).
3. Grant **Display over other apps** (`SYSTEM_ALERT_WINDOW`).
4. Open **Settings → Accessibility → Installed apps → Sado — Voice Input** and toggle it **On**.
5. Open the **Languages** tab inside Sado and download your preferred model (e.g. *Uzbek (Latin)*).

---

## Required Permissions

| Permission | Purpose |
| :--- | :--- |
| `RECORD_AUDIO` | Records speech strictly while you tap the in-app mic button or floating bubble. Never records in the background. |
| `SYSTEM_ALERT_WINDOW` | Draws the draggable floating microphone bubble over other apps when a text field is focused. |
| `POST_NOTIFICATIONS` | Shows the persistent service notification with a quick **Stop** button (Android 13+). |
| `INTERNET` | Used **solely** to download and verify offline `tinyasr` model files over HTTPS. |
| `ACCESS_NETWORK_STATE` | Checks connectivity before starting or resuming model downloads. |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MICROPHONE` | Keeps the persistent notification and active dictation session alive reliably. |
| `VIBRATE` | Optional haptic feedback on recording start and stop. |

---

## Privacy

- **Zero telemetry:** No analytics, no ads, no crash-reporting or tracking SDKs.
- **On-device audio:** Raw audio is processed solely in RAM and never uploaded or written to disk.
- **Password safety:** The accessibility service ignores password/secure input fields automatically.
- **Local storage:** Downloaded models live in app-private storage (`filesDir/models/`), and transcription history stays in a local Room database that you can turn off or clear at any time.

---

## Known Limitations

1. **Native binary not prebuilt in cloud template:** Because `cargo-ndk` and the Rust toolchain are not present in the Android container, `libtinyasr_jni.so` is not pre-packaged. Until you build and link `libtinyasr.a` using the steps above, the UI shows a clear status banner while still displaying real live microphone amplitude (`AudioRecord`).
2. **Model manifest URLs & checksums:** `TinyAsrModels.kt` targets the upstream `TelegramMessenger/TinyASR` HTTPS mirror layout (`https://huggingface.co/TelegramMessenger/TinyASR/resolve/main/`). Always pin exact upstream SHA-256 checksums and byte sizes from the release manifest before shipping to end users.
3. **Hostile third-party fields:** Some secure banking apps, WebViews, or games block `ACTION_SET_TEXT` and `ACTION_PASTE`. Sado handles these gracefully by copying the recognized text to the clipboard and showing a toast.
4. **C API alignment:** `app/src/main/cpp/include/tinyasr.h` matches the documented opaque-struct C API pattern. Verify exact symbol signatures against the commit of `dkaraush/tinyasr` you compile.

---

## About Screen and Links

The **Haqida / About** tab displays the **itsabu TTS** logo, version number (`BuildConfig.VERSION_NAME`), short description, four social link buttons, and an animated `"Created by ITSABU"` footer that respects the system reduce-motion setting.

All social handles, URLs, deep links, and the WhatsApp phone number live in one file:

- `app/src/main/java/com/example/util/Links.kt`

To customize them:

1. Open `Links.kt`.
2. Update the handle/domain constants (`INSTAGRAM_USERNAME`, `INSTAGRAM_HANDLE`, `TELEGRAM_PROFILE_DOMAIN`, `TELEGRAM_PROFILE_HANDLE`, `TELEGRAM_CHANNEL_DOMAIN`, `TELEGRAM_CHANNEL_HANDLE`, `WHATSAPP_HANDLE`).
3. Replace `WHATSAPP_PHONE_NUMBER = "PHONE_NUMBER"` with the full international phone number containing digits only (for example `"998901234567"`).
4. Each button automatically tries the native app deep link first (`instagram://`, `tg://`, `whatsapp://`), falls back to the HTTPS URL in a browser, and displays a Snackbar with a Copy button if no app can handle the link.
