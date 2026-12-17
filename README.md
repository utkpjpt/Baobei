<div align="center">

<img src="assets/baobei-banner.png" alt="Baobei — Future Design & Matrix Dotted Music Player" width="100%" />

<br /><br />

<img src="assets/baobei-icon.png" alt="Baobei app icon" width="112" height="112" />

<h1>Baobei</h1>

<p><strong>A Future Design &amp; Matrix Dotted music player for Android featuring monochrome dot-matrix telemetry, interactive dotted scrubbing, Vinyl Disc &amp; Cassette player views, an offline &amp; live Auto-Mix DJ engine, AI DJ Mix generation, and universal playlist import.</strong></p>

<p>
  <a href="https://github.com/utkpjpt/Baobei/releases/latest">
    <img src="https://img.shields.io/github/v/release/utkpjpt/Baobei?style=for-the-badge&color=ea1537&labelColor=0d1117" alt="Latest release" />
  </a>
  <a href="https://github.com/utkpjpt/Baobei/blob/main/LICENSE">
    <img src="https://img.shields.io/github/license/utkpjpt/Baobei?style=for-the-badge&color=e5e5e5&labelColor=0d1117" alt="GPL-3.0 License" />
  </a>
  <a href="https://github.com/utkpjpt/Baobei/releases">
    <img src="https://img.shields.io/github/downloads/utkpjpt/Baobei/total?style=for-the-badge&color=8e9492&labelColor=0d1117" alt="Total downloads" />
  </a>
</p>

<p>
  <a href="#changelog-v215">Changelog</a> ·
  <a href="#download">Download APK</a> ·
  <a href="#features">Features</a> ·
  <a href="#future-design--matrix-dotted-ui">Future Design</a> ·
  <a href="#auto-mix-dj-engine">Auto-Mix DJ</a> ·
  <a href="#build-from-source">Build from Source</a>
</p>

</div>

---

## Changelog (v2.1.5)

- **Layered Grid Mesh & Red Selection** — Added grid-type mesh (denser upper layers) on Player, Top Bar, and Navigation Bar with `#EA1537` red selection in both Dark and Light modes.
- **Light Mode Contrast & Lifted Liquid** — Fixed Player/Lyrics light-mode contrast, removed Speed Dial whitish glare and `NOW PLAYING` header, and added lifted liquid containers on Artist monthly-audience and Album song lists.
- **Streamlined Settings & Expressive MiniPlayer** — Enlarged Settings icons with greyish-tinted tiles, fixed Expressive MiniPlayer, and removed clutter toggles.
- **BitChord Audio & ONNX Suite** — Integrated BitChord's AutoMix ONNX models, AutoMix Performance, Disable on Speakerphone, Karaoke Mode, Spatial Audio, Bit-Perfect Output, Output Precision, Smart Audio Alignment, Miniplayer Art Transition, and Spotify Login.

## Changelog (v2.1.4)

- **Future Design & Matrix Dotted Design** — Rebuilt monochrome obsidian palette (`#1A1D1C`), signature red accent (`#EA1537`), translucent gradient dot-matrix canvas across every screen, and `Ndot 57 Aligned` dot-matrix display typography.
- **New Dot-Matrix `B.` Icon Repo-Wide** — Updated adaptive launcher icon, splash graphic, Play Store asset, desktop icons, iOS icon, and README banner.
- **Interactive Dotted Scrubber & Stereo Telemetry** — Tap or drag directly on the dotted progress track to scrub smoothly, with `NOW PLAYING` header and live `AUDIO // STEREO` telemetry.
- **Square / Vinyl Disc / Vintage Cassette Artwork** — Switch between clean Square artwork, spinning Vinyl Disc, and animated analog Cassette tape on the full Player.
- **Compact 2x2 Home Grid & Unified Top Bar** — Clean 2x2 Home Speed Dial cards, de-cluttered discovery feed, solid monochrome MiniPlayer, and squarish bottom dock with active red dot.
- **Monochrome Library & Squarish Settings Boxes** — Monochrome cover treatment across Library, crisp heart Liked Songs icon, shiny Baobei Wrapped badge, dot-matrix Artist/Album/Playlist headers, and 2-column oversized-icon Settings tiles.
- **Lighter CPU / GPU Overhead** — Removed heavy glass blur and bounds morphing passes for responsive `120 Hz+` scrolling and R8-optimized release APKs.

---

## Features

- **Future Design & Matrix Dotted UI** — App-wide translucent dot-matrix gradient backdrop, crisp squarish tiles with subtle edge sheen, rolling tabular timers, and hardware-accelerated high-refresh-rate motion.
- **Auto-Mix DJ Engine (Offline & Live)** — Real-time and offline BPM beat-matching, Camelot harmonic key alignment, elemental stem mixing, phrase-aware transition cueing, and gapless audio scheduling.
- **Creative Tuning FX** — Toggleable beat-locked effects including Stereo / Ping-Pong / Warm Tape / Filtered sync delay, Room / Plate / Hall reverb blooms, echo freeze, tape stops, and bass drops.
- **AI DJ Mix Generator** — Prompt-based playlist and concert mix builder for natural-language mood, genre, tempo, and vibe prompts.
- **Spotify, Apple Music & Universal Import** — Paste playlist links directly from Spotify, Apple Music, YouTube, Deezer, Tidal, or Amazon Music to bring your libraries into Baobei.
- **Private App-Internal Storage** — Downloaded songs and album artwork are stored cleanly inside Baobei so they never clutter your device photo gallery or media scanner.
- **Ad-Free YouTube Music Streaming** — Stream tracks and music videos with or without signing in, complete with synced lyrics (translations & romanization), offline caching, audio normalization, equalizer, Shazam recognition, Last.fm / ListenBrainz scrobbling, Listen Together, Android Auto, and Google Cast / DLNA support.
- **Direct In-App Updates** — Checks [`utkpjpt/Baobei`](https://github.com/utkpjpt/Baobei/releases) natively for seamless updates.

---

## Future Design & Matrix Dotted UI

| Element | Design Highlight |
| --- | --- |
| **Dot-Matrix Backdrop** | Monochrome gradient dot-matrix canvas rendered efficiently across Home, Search, Library, Player, and Settings |
| **Player Presentation** | `NOW PLAYING` header, `AUDIO // STEREO` badge, interactive dotted seek bar, and `SQUARE / DISC / TAPE` artwork toggle |
| **Navigation & MiniPlayer** | Unified squarish top bar, compact squarish bottom dock, and solid obsidian/ivory MiniPlayer with `#EA1537` progress track |
| **Library & Settings** | Monochrome Library cards, crisp heart Liked Songs silhouette, shiny Wrapped highlight, and bold squarish Settings category tiles |

---

## Auto-Mix DJ Engine

| Mode / Toggle | Description |
| --- | --- |
| **Crossfade** | Smooth overlapping transitions (`1–15s`) with calibrated gain curves |
| **Auto-Mix** | Beat-matched offline & live BPM tempo sync, Camelot harmonic alignment, and elemental stem/bass swap |
| **Creative Tuning** | Beat-locked sync delay (`Auto`, `Stereo`, `Ping-Pong`, `Warm Tape`, `Filtered Echo`, `Slapback`) and reverb blooms (`Auto`, `Room`, `Plate`, `Hall`) |

---

## Download

Baobei publishes 64-bit (`arm64-v8a`) R8-optimized Android release APKs (`com.baobei.music`, Android 7.0+ / API 24+):

1. Open the [**Latest Baobei Release**](https://github.com/utkpjpt/Baobei/releases/latest) on GitHub.
2. Download **`Baobei-v2.1.5.apk`** (or the newest versioned APK).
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

Run the unit tests:

```sh
./gradlew :shared:testAndroidHostTest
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
