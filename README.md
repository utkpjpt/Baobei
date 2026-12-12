<div align="center">

<img src="assets/baobei-banner.png" alt="Baobei — Liquid Glass Music Player" width="100%" />

<br /><br />

<img src="assets/baobei-icon.png" alt="Baobei app icon" width="112" height="112" />

<h1>Baobei</h1>

<p><strong>A Liquid Glass music player for Android with smooth Melt transitions, an offline &amp; live Auto-Mix DJ engine, AI DJ Mix generation, and instant Spotify / Apple Music playlist import.</strong></p>

<p>
  <a href="https://github.com/utkpjpt/Baobei/releases/latest">
    <img src="https://img.shields.io/github/v/release/utkpjpt/Baobei?style=for-the-badge&color=8ab4f8&labelColor=0d1117" alt="Latest release" />
  </a>
  <a href="https://github.com/utkpjpt/Baobei/blob/main/LICENSE">
    <img src="https://img.shields.io/github/license/utkpjpt/Baobei?style=for-the-badge&color=a8c7fa&labelColor=0d1117" alt="GPL-3.0 License" />
  </a>
  <a href="https://github.com/utkpjpt/Baobei/releases">
    <img src="https://img.shields.io/github/downloads/utkpjpt/Baobei/total?style=for-the-badge&color=c58af9&labelColor=0d1117" alt="Total downloads" />
  </a>
</p>

<p>
  <a href="#download">Download APK</a> ·
  <a href="#features">Features</a> ·
  <a href="#liquid-glass--performance">Liquid Glass &amp; 120 Hz</a> ·
  <a href="#auto-mix-dj-engine">Auto-Mix DJ</a> ·
  <a href="#build-from-source">Build from Source</a>
</p>

</div>

---

## Features

- **Liquid Glass Interface** — Real-time hardware-accelerated GPU blur across navigation bars, top bars, MiniPlayer, and modal player sheets, with live adjustable intensity (`0–80`, calibrated at `43`) and specular glass borders.
- **Force 120 Hz & GPU Composition** — Built-in toggle in `Settings → Appearance` and quick Mix controls to lock supported displays up to `120 Hz` and enforce `FLAG_HARDWARE_ACCELERATED` GPU rendering for jitter-free scrolling.
- **Smooth Melt Transitions** — Organic radial melt artwork transitions and reactive glow across the full player and MiniPlayer.
- **Auto-Mix DJ Engine (Offline & Live)** — Real-time and offline BPM beat-matching, Camelot harmonic key alignment, phrase-aware transition cueing, smooth bass-swap EQ curves, and gapless audio scheduling with zero cracks or dead air.
- **Creative Tuning FX** — Toggleable beat-locked effects including Stereo / Ping-Pong / Warm Tape / Filtered sync delay, Room / Plate / Hall reverb blooms, echo freeze, pitch blends, tape stops, and bass drops.
- **AI DJ Mix Generator** — Prompt-based playlist and mix builder anchored right above Shuffle for flexible natural-language mood, genre, tempo, and vibe prompts.
- **Spotify, Apple Music & Universal Import** — Paste playlist links directly from Spotify, Apple Music, YouTube, Deezer, Tidal, or Amazon Music to bring your libraries into Baobei.
- **Private App-Internal Storage** — Downloaded songs and album artwork are stored cleanly inside Baobei so they never clutter your device photo gallery or media scanner.
- **Ad-Free YouTube Music Streaming** — Stream tracks and music videos with or without signing in, complete with synced lyrics (translations & romanization), offline caching, audio normalization, equalizer, Shazam recognition, Last.fm / ListenBrainz scrobbling, Listen Together, Android Auto, and Google Cast / DLNA support.
- **Direct In-App Updates** — Checks [`utkpjpt/Baobei`](https://github.com/utkpjpt/Baobei/releases) natively for seamless updates.

---

## Liquid Glass & Performance

Baobei renders frosted Liquid Glass surfaces using a shared downsampled `GraphicsLayer` backdrop pass on the GPU `RenderThread`, avoiding redundant CPU blur work while updating smoothly behind scrollable feeds:

| Control | Location | Behavior |
| --- | --- | --- |
| **Liquid Glass blur** | `Settings → Appearance` & Quick Mix sheet | Adjusts backdrop blur intensity (`0–80`, default `43`) in real time |
| **Force 120 Hz & GPU composition** | `Settings → Appearance` & Quick Mix sheet | Enforces hardware GPU window composition and requests `120 Hz` / max refresh rate |
| **MiniPlayer & Navigation Glass** | App-wide | Frosted backdrop refraction on both floating pills and docked navigation bars |

---

## Auto-Mix DJ Engine

| Mode / Toggle | Description |
| --- | --- |
| **Crossfade** | Smooth overlapping transitions (`1–15s`) with calibrated gain curves |
| **Auto-Mix** | Beat-matched offline & live BPM tempo sync, Camelot harmonic alignment, and bass swap |
| **Creative Tuning** | Beat-locked sync delay (`Auto`, `Stereo`, `Ping-Pong`, `Warm Tape`, `Filtered Echo`, `Slapback`) and reverb blooms (`Auto`, `Room`, `Plate`, `Hall`) |

---

## Download

Baobei publishes 64-bit (`arm64-v8a`) Android release APKs (`com.baobei.music`, Android 7.0+ / API 24+):

1. Open the [**Latest Baobei Release**](https://github.com/utkpjpt/Baobei/releases/latest) on GitHub.
2. Download **`Baobei-v2.1.3.apk`** (or the newest versioned APK).
3. Install the APK on your Android device — future versions can update directly from **Settings → Updates** inside Baobei.

> **Installation note:** See [Android install guide](docs/install/android.md) if you need help enabling unknown app sources or configuring Android Auto.

---

## Build from Source

Requires Android SDK (API 37) and JDK 25 (`JAVA_HOME` configured):

```sh
git clone https://github.com/utkpjpt/Baobei.git
cd Baobei
./gradlew :androidApp:assembleRelease
```

On Windows PowerShell:

```powershell
.\gradlew.bat :androidApp:assembleRelease --no-daemon --console=plain
```

Run the Auto-Mix engine unit tests:

```sh
./gradlew :androidApp:testDebugUnitTest --tests "*AutoMix*"
```

---

## Disclaimer & License

- Baobei is an independent, open-source music client and is not affiliated with, endorsed by, or connected to Google LLC, YouTube, Spotify, Apple, or any third-party streaming service. All trademarks belong to their respective owners.
- Released under the **[GNU General Public License v3.0 (GPL-3.0)](LICENSE)**.

<div align="center">

---

**Baobei** — Developed by **Utkarsh** ([`utkpjpt`](https://github.com/utkpjpt))

*For my loved ones.*

</div>
