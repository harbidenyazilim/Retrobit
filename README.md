<div align="center">
  <img src="docs/assets/retrobit-icon.png" alt="Retrobit Icon" width="96" />
  <h1>Retrobit — Every Era. One Universe.</h1>
  <p><strong>A retro game library and all-in-one emulator built for Android TV, phones, and tablets.</strong><br/>Nine classic consoles, 4-player PhonePad couch co-op, automatic box art, zero ads, zero tracking.</p>

  <p>
    <a href="https://play.google.com/store/apps/details?id=com.retrobit.app">
      <img src="https://img.shields.io/badge/Google%20Play-Download-36E0CD?style=for-the-badge&logo=google-play&logoColor=08111F" alt="Get it on Google Play" />
    </a>
    <a href="https://github.com/harbidenyazilim/Retrobit/releases">
      <img src="https://img.shields.io/badge/GitHub%20Releases-v1.25.9%20APK-8B78FF?style=for-the-badge&logo=github&logoColor=white" alt="GitHub Releases" />
    </a>
    <a href="#fire-tv-installation-guide">
      <img src="https://img.shields.io/badge/Downloader%20Code-8270554-FF9900?style=for-the-badge&logo=amazon&logoColor=08111F" alt="Downloader Code 8270554" />
    </a>
    <a href="https://harbidenyazilim.github.io/Retrobit/">
      <img src="https://img.shields.io/badge/Website%20%26%20Privacy-Retrobit-FF4E9B?style=for-the-badge&logo=githubpages&logoColor=white" alt="Website & Privacy Policy" />
    </a>
  </p>

  <p>
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Android%20TV-D--Pad%20Ready-00B0FF?style=flat-square&logo=android&logoColor=white" alt="Android TV Ready" />
    <img src="https://img.shields.io/badge/Fire%20TV-Fire%20OS%207%2B-FF9900?style=flat-square&logo=amazon&logoColor=white" alt="Fire OS 7+" />
    <img src="https://img.shields.io/badge/License-GPL--3.0--or--later-blue?style=flat-square" alt="GPL-3.0" />
    <img src="https://img.shields.io/badge/Ads%20%26%20Tracking-Zero-success?style=flat-square" alt="Zero Ads" />
  </p>

  <img src="docs/assets/retrobit-banner.jpeg" alt="Retrobit Banner" width="100%" />
</div>

---

## Download & Install

### 1. Google Play (Recommended — Android TV, Google TV, Phones & Tablets)

Install directly from Google Play for automatic updates and seamless device optimization:

👉 **[Get Retrobit on Google Play](https://play.google.com/store/apps/details?id=com.retrobit.app)**

### 2. Direct APK via GitHub Releases (Fire TV & Non-Play Devices)

For **Amazon Fire TV** and Android devices without Google Play, official store-compatible Universal APKs are published in parallel with Google Play releases:

👉 **[Download Official Release APK (GitHub Releases)](https://github.com/harbidenyazilim/Retrobit/releases)**

> **Note:** GitHub Releases only distribute production-signed builds matching the current Google Play version (`com.retrobit.app`). Test or debug builds are never published here.

---

## Highlights

- **9 Built-in Classic Consoles (10 Bundled Libretro Cores):** NES, SNES, Nintendo 64 (N64), Game Boy / Game Boy Color (GB/GBC), Game Boy Advance (GBA), SEGA (Genesis / Mega Drive, Master System, Game Gear, SG-1000), PlayStation 1 (PS1), PSP, and Neo Geo (AES / MVS) — ready to play out of the box with no external emulator setup required.
- **Built for Android TV & 4-Player Couch Co-op:** Full D-pad remote navigation from the first launch. **PhonePad** turns up to 4 phones into wireless gamepads via local Wi-Fi QR pairing or Bluetooth HID.
- **One-Step Import & Automatic Box Art:** Import a ZIP, 7z archive, or folder (on phone/tablet), or connect your own custom JSON library feed. Retrobit sorts games by console and fetches cover art and metadata automatically.
- **Modern Player Features:** Fast-forward (up to 8×, touch & L1+R1), CRT/LCD shaders, built-in cheat codes, auto-recovery save states, Touch Studio custom layouts, and ZIP save backups.
- **Free Forever, Optional Extras:** Zero ads, zero tracking SDKs, no developer account required. Optional visual upgrades and cloud conveniences are available in the Arcade Shop (Lifetime Supporter Pack with 12-second live previews, Unlimited Cloud Pass, and token packs with free daily refills).
- **Bring Your Own Backups:** Retrobit includes **no commercial ROMs or BIOS files**.

---

## Fire TV Installation Guide

Retrobit requires **Android 8.0 or higher (API 26+)**. Check your Fire TV compatibility before installing:

| Fire TV / Fire OS Version | Underlying Android | Compatible? | Example Models |
| :--- | :--- | :---: | :--- |
| **Fire OS 8** | Android 11 (API 30) | ✅ Yes | Fire TV Stick 4K (2nd Gen), 4K Max (2nd Gen) |
| **Fire OS 7** | Android 9 (API 28) | ✅ Yes | Fire TV Stick Lite, 3rd Gen, 4K Max (1st Gen), HD (2024) |
| **Fire OS 6 & older** | Android 7.1 (API 25) or lower | ❌ No | Fire TV Stick 4K (1st Gen, 2018) and older |
| **Vega OS** | Linux-based (non-Android) | ❌ No | Newer entry-level Fire TV models running Vega OS |

### How to Sideload on Fire OS 7 / 8

1. On your Fire TV, go to **Settings → My Fire TV → About**, select your device name **7 times** to unlock **Developer Options**.
2. Install the **Downloader** app (by AFTVnews) from the Amazon Appstore.
3. Go to **Settings → My Fire TV → Developer Options → Install unknown apps** and enable **Downloader**.
4. Open **Downloader** and enter the official Downloader code:
   ```text
   8270554
   ```
   *(Direct short link: `http://aftv.news/8270554` — always downloads the latest official `retrobit-universal.apk` from GitHub Releases.)*
5. When the download finishes, confirm **Install**.

> **Important:** Always install the official **Universal APK** (`retrobit-universal.apk`) via Downloader code **`8270554`** or [GitHub Releases](https://github.com/harbidenyazilim/Retrobit/releases). Installing a partial/split APK from third-party mirrors will cause crashes or installation errors on Fire TV.

---

## FAQ & Troubleshooting

<details>
<summary><strong>Does Retrobit support PS2, GameCube, or Dreamcast?</strong></summary>

Not currently. On the PlayStation side, Retrobit includes built-in support for **PS1** and **PSP**, alongside **NES, SNES, N64, GB/GBC, GBA, SEGA (Mega Drive/Genesis, Master System, Game Gear, SG-1000), and Neo Geo**.

</details>

<details>
<summary><strong>Why doesn't Retrobit install or open on my Fire TV?</strong></summary>

There are three common reasons:
1. **Fire OS 6 or older (Android 7.1 / API 25):** Devices like the 1st-Gen Fire TV Stick 4K (2018) run Android 7.1, while Retrobit requires **Android 8.0+ (API 26)** for low-latency AAudio and modern graphics drivers.
2. **Vega OS:** Newer Amazon devices running Linux-based Vega OS cannot install Android APKs.
3. **Incomplete/Split APK from third-party sites:** Always use the official **Universal APK** from [GitHub Releases](https://github.com/harbidenyazilim/Retrobit/releases).

</details>

<details>
<summary><strong>How does Retrobit compare to minimalist frontends like Cannoli?</strong></summary>

**Cannoli** is a great choice if you want an ultra-minimal, MinUI-style text-only launcher with external emulator/RetroArch hooks. **Retrobit** takes a different approach: it is a visual, couch-friendly all-in-one emulator with 10 bundled cores (zero RetroArch setup), automatic cover art & metadata, CRT/LCD shaders, console themes, and built-in **PhonePad** wireless controllers for Android TV.

</details>

<details>
<summary><strong>Why does Retrobit require Android 8.0+ (API 26)?</strong></summary>

Android 8.0 introduced **AAudio** (low-latency native audio used by our `libretrodroid`/Oboe audio pipeline) and stabilized OpenGL/Vulkan drivers across TV devices. Over 99% of active Android devices — and virtually all modern Android TV / Google TV boxes (Mi Box S, Mi TV Stick, Nvidia Shield, Chromecast with Google TV, Onn 4K, Fire OS 7/8) — run Android 9 or newer.

</details>

<details>
<summary><strong>Does Retrobit come with games or BIOS files?</strong></summary>

No. Retrobit does not include, host, or link to commercial ROMs or BIOS files. Import only backups of games you own.

</details>

<details>
<summary><strong>How do I use my phone as a wireless gamepad on TV (PhonePad)?</strong></summary>

1. Open Retrobit on your **Android TV / Fire TV** and open **PhonePad** from the top bar or Settings.
2. Open Retrobit on your **phone** and select **PhonePad**.
3. Scan the **QR code** (both devices on the same Wi-Fi network) or connect via **Bluetooth HID**. Up to **4 players** are supported simultaneously.

</details>

<details>
<summary><strong>Where are my save backups stored?</strong></summary>

When you create a ZIP backup from **Settings → Save Backups**, Retrobit saves it to your device's visible `Download/Retrobit_Backups` folder so you can safely keep or transfer your saves even if you reinstall the app.

</details>

<details>
<summary><strong>Found a bug or need help with a specific device?</strong></summary>

- Open an issue on **[GitHub Issues](https://github.com/harbidenyazilim/Retrobit/issues)** with your **device model**, **Android / Fire OS version**, **Retrobit version**, and steps to reproduce.
- Or email us at **harbidenyazilim@gmail.com**.

</details>

---

## Community & Links

- 🌐 **Website & Privacy Policy:** [harbidenyazilim.github.io/Retrobit](https://harbidenyazilim.github.io/Retrobit/)
- ▶️ **Google Play:** [play.google.com/store/apps/details?id=com.retrobit.app](https://play.google.com/store/apps/details?id=com.retrobit.app)
- 📸 **Instagram:** [@retrobitapp](https://www.instagram.com/retrobitapp/)
- 🎵 **TikTok:** [@retrobitapp](https://www.tiktok.com/@retrobitapp)
- 📺 **YouTube:** [@Harbidenyazilim](https://www.youtube.com/@Harbidenyazilim)

---

## Build from Source

Requirements: Java 17+, Android SDK 36, Android NDK `28.0.13004108`, CMake `3.22.1`, and Ninja.

```bash
git clone https://github.com/harbidenyazilim/Retrobit.git
cd Retrobit
git submodule update --init --jobs 4
./gradlew :app:assemblePlayDebug
```

Release signing is enabled only when all four environment variables are set: `RETROBIT_STORE_FILE`, `RETROBIT_STORE_PASSWORD`, `RETROBIT_KEY_ALIAS`, and `RETROBIT_KEY_PASSWORD`. Play release builds also require `RETROBIT_BILLING_KEY` or `-PbillingPublicKey`; `verifyStorePackage` rejects a missing key. Keys and passwords must never be committed.

The bundled libretro cores are pinned as Git submodules. Their exact revisions, licenses, binary SHA-256 values, and build adjustments are recorded in `app/src/main/assets/licenses/EMULATOR_COMPONENTS.txt`. Rebuild all Play ABIs with:

```bash
./tools/build-android-cores.sh
```

See [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) for architecture, build/test workflow, design language, and roadmap.

## Privacy

The English and Turkish privacy policy is published at [harbidenyazilim.github.io/Retrobit](https://harbidenyazilim.github.io/Retrobit/) (source: [docs/index.md](docs/index.md)). Retrobit has no ads, analytics, tracking SDK, developer account system, or developer-operated data server.

## License

Retrobit application source is licensed under **GPL-3.0-or-later**. Third-party components retain their own licenses; see `app/src/main/assets/licenses/` and each pinned submodule.
