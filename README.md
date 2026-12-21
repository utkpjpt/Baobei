<div align="center">
  <img src="app/src/main/res/drawable/baobei_butterfly_logo.png" alt="Baobei Logo" width="128"/>

  # Baobei

  <p align="center">
    <strong>A modern, lossless Android music player built with Kotlin, Jetpack Compose, Media3, and custom audio DSP.</strong>
  </p>

  <p align="center">
    <a href="LICENSE">
      <img src="https://img.shields.io/badge/License-GPLv3-FF984A.svg?style=for-the-badge" alt="GNU GPL v3.0" />
    </a>
    <a href="https://github.com/utkpjpt/Baobei/releases">
      <img src="https://img.shields.io/github/v/release/utkpjpt/Baobei?style=for-the-badge&color=FF984A&labelColor=140B08" alt="Latest release" />
    </a>
    <img src="https://img.shields.io/badge/Kotlin-2.0.20-7F52FF?style=for-the-badge&logo=kotlin" alt="Kotlin" />
    <img src="https://img.shields.io/badge/Jetpack_Compose-UI-4285F4?style=for-the-badge&logo=android" alt="Jetpack Compose" />
  </p>

  <img src="Banner/Update.png" alt="Baobei v3.6.0 Crystal Butterfly Edition Banner" width="760"/>

  <br/><br/>

  [**Download**](#download) · [**Features**](#features) · [**Tech Stack**](#tech-stack) · [**Building**](#building-from-source) · [**Support**](#support) · [**Disclaimer**](#disclaimer) · [**License**](#license)
</div>

> [!IMPORTANT]
> **Baobei** is an independent third-party audio player and client developed by **Utkarsh (`@utkpjpt`)**. It is not affiliated with, endorsed by, or connected to YouTube, Google, Spotify, or any third-party service in any way. Use it at your own discretion.

---

## <a id="features"></a>Features

- **Crystal Butterfly Identity & Polished Opening:** Custom amber/ruby crystal butterfly icon and in-app branding, with a 3D wing-flutter opening splash, sparkling crystal-dust trail, S-curve fly-away takeoff, and a sleek 3-page animated onboarding flow.
- **Immersive Player & Track Transitions:** Default **3D Shatter** music change transition plus **Meltdown**, **Bouncy**, **Rubberband**, **Sketch**, and **Classic** styles.
- **Real-Time Synced Lyrics:** Line- and word-level synced lyrics featuring **Focus**, **Dynamic**, **Kinetic**, **Timeline**, and **Classic** styles with translation support and multiple lyric providers.
- **Studio Lossless Audio & DSP:** Powered by **Media3 (ExoPlayer)**, native **libFLAC** C/C++ decoding, precision audio sink, crossfade/AutoMix transitions, and **JadOO DSP** processing.
- **Display & Playback Controls:** Toggles in **Settings → Appearance** for **Haptic Feedback**, **Auto-Play on Bluetooth** (off by default), **90 Hz Fixed**, and **Max Refresh Rate** (120/144Hz), with GPU hardware composition and 16sp minimum typography.
- **Flexible Sign-In:** Sign in to YouTube Music via built-in **Browser Login** or paste cookies directly with **Login via Token**.
- **Optimized Performance:** Full **R8** minification and resource shrinking (**60.6 MB** release APK), home-screen widgets, Android Auto, offline downloads, and sleep timer.

## <a id="download"></a>Download

- **Latest Release (`v3.6.0`):** [Download Baobei-v3.6.0.apk](https://github.com/utkpjpt/Baobei/releases/download/v3.6.0/Baobei-v3.6.0.apk) (60.6 MB)
- **All Releases:** [GitHub Releases](https://github.com/utkpjpt/Baobei/releases)

> Sideloading requires enabling *"Install unknown apps"* for the browser or file manager you download the APK with.

## <a id="tech-stack"></a>Tech Stack

- **Language & Build:** Kotlin (`2.0.20`), Android Gradle Plugin, KSP, R8 Optimization
- **UI:** Jetpack Compose, Material 3, Haze, Cupertino Compose
- **Playback & Audio:** AndroidX Media3 (`ExoPlayer`, `HLS`, `DASH`, `Session`), native `libFLAC` (C/C++ via NDK & CMake)
- **Architecture & DI:** MVVM, Coroutines & Flow, Dagger Hilt
- **Networking & Storage:** OkHttp, Coil, Room Database, WorkManager

## <a id="building-from-source"></a>Building from Source

### Prerequisites
- **JDK:** 17
- **Android Studio** (or Android SDK CLI tools)
- **Android SDK:** `compileSdk 36` (`minSdk 24`, `targetSdk 35`)
- **NDK:** `27.0.12077973`
- **CMake:** `3.22.1`

### Steps

1. Clone the repository:
   ```bash
   git clone https://github.com/utkpjpt/Baobei.git
   cd Baobei
   ```
2. Open the project in **Android Studio** (or set `ANDROID_HOME` in your environment).
3. Build the R8-optimized release APK (configure `keystore.properties` or place your keystore at `keystore/baobei-release.jks`):
   ```bash
   ./gradlew :app:assembleRelease
   ```
4. Install directly from Android Studio (**Run**) or via `adb install`.

## <a id="support"></a>Support

- **Developer:** Utkarsh ([@utkpjpt](https://github.com/utkpjpt))
- **UPI:** `utkarshprp23-2@oksbi`
- **GitHub:** [utkpjpt/Baobei](https://github.com/utkpjpt/Baobei)
- **Issues & Feedback:** [GitHub Issues](https://github.com/utkpjpt/Baobei/issues)

## <a id="disclaimer"></a>Disclaimer & Legal Notice

**Baobei** is an independent, community-driven audio player and client. It is **not** affiliated with Google LLC, YouTube, Spotify, or any of their parent companies.

- **No Media Hosting:** Baobei does not host, upload, or store copyrighted media files. It operates strictly as a local player and client interface to user-accessible or public APIs.
- **User Responsibility:** Users are responsible for ensuring their use of external streaming or metadata services complies with applicable local laws and service terms.
- **Copyleft:** Baobei is free software under the GPLv3. Any redistribution of binaries must also provide the Corresponding Source under the same license.

## <a id="license"></a>License

**Baobei** is free software released under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for the full license text.

Third-party libraries, native codecs (`libFLAC`), extractors, shaders, typography assets, and audio DSP credits are documented in [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
