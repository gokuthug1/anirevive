# AniRevive (`anilab_1.1.3_patched`)

Clean, readable source and rebuild pipeline for **AniRevive** — a revived/patched AniLab `1.1.3` (`com.anilab.android`) powered by a local AniList backend, multi-provider direct HLS/MP4 resolvers, and custom player settings.

## Clean Repository Structure

```text
anirevive/
├── README.md                          # Overview, provider list, and build guide
├── .gitignore                         # Keeps APKs, keystores, and raw R8/SDK dumps out of Git
├── zenith_src/                        # <-- Clean, readable Java source
│   ├── README.md                      # File-by-file map
│   ├── com/zenith/backend/            # 9 clean Java files compiled straight into the APK
│   ├── other_backend_reference/       # 8 untouched backend classes (decompiled reference copy)
│   └── stubs/                         # Compile-only signatures for AniLab's obfuscated classes
├── patch/                             # Minimal AniLab 1.1.3 UI/resource & smali hook map
│   ├── hooks.md                       # Every smali hook point inside AniLab 1.1.3
│   └── res/
│       ├── layout/fragment_player_settings.xml
│       └── values/zenith_ids.xml
└── scripts/
    └── rebuild.ps1                    # Compiles zenith_src -> smali -> APK -> zipalign -> sign -> verify
```

### Local-only folders (excluded from Git via `.gitignore`)

- `anilab_1.1.3_patched.apk` / `anilab_1.1.3_patched_rebuilt.apk` — Compiled APK binaries.
- `.signing/debug.keystore` — Local signing key (or override via `-Keystore` / `$env:ANIREVIVE_KEYSTORE`).
- `apktool/` — Decoded APK tree used by `scripts/rebuild.ps1`.
- `src/` — Raw `jadx` dump of the original APK (`7,659` `.java` files across `473` folders; see breakdown below).

## Features & Live-Verified Streaming Providers

### Default Server Picker (Settings → Player Settings)
- Adds a persistent **Default Server** selector (`zenithDefaultServerRow` / `zenithDefaultServerValue`, `0x7f0a0462` / `0x7f0a0463`) alongside **TV / Cast & Screen Sharing**, **Disable screen taps to seek**, and **Default Captions**.
- Stored in `SharedPreferences("zenith_local_store")` under `default_server`, initialized on cold start in `ZenithBackend.<init>`, and immediately clears the episode cache so your chosen server appears first (index `0`, auto-selected) while keeping every other working server in the list.

### Supported Direct Resolvers

| Server Option | ID | Upstream | Notes |
|---|---|---|---|
| Auto (Best Available) | `auto` | Automatic | Yuki → MegaPlay Direct → Zuna → Sora → Nero → Mega → AnimeGG |
| AniEmbed • Yuki | `aniembed_yuki` | `aniembed.se` → `pp.animex.one` | Direct HLS + VTT subtitles + OP/ED chapters |
| AniEmbed • Zuna | `aniembed_zuna` | `aniembed.se` → `pp.animex.one` | Direct HLS CDN (when advertised for a show) |
| AniEmbed • Sora | `aniembed_sora` | `aniembed.se` → `pp.animex.one` | Direct HLS + VTT subtitles + OP/ED chapters |
| AniEmbed • Nero | `aniembed_nero` | `aniembed.se` → `pp.animex.one` | Direct HLS + OP/ED chapters |
| MegaPlay Direct | `megaplay` | `megaplay.buzz/stream/ani\|mal/...` | Direct ID lookup (bypasses title search) + subs + intro/outro |
| Mega (Anikoto) | `mega` | `anikototv.to/.bz`, `hianimes.re`, `hianimez.org` | Absolute watch-URL fix, MegaPlay, MegaCloud (key-rotation retry + strict `sources` parsing), StreamTape MP4 fallback, `skip_data` |
| AnimeGG (MP4) | `animegg` | `www.animegg.org` | Direct progressive MP4 (highest quality); native playback via `s8/n.smali` → `ZenithPlayerHelper.inferMimeType` |

**Intentionally excluded:**
- **AllAnime (`api.allanime.day`)** — episode endpoint currently returns `NEED_CAPTCHA`.
- **WebView-only embed mirrors** (`vidlink.pro`, `vidnest.fun`, `viduki.net`, `vidfast.pro`, `tryembed.us.cc`, etc.) — AniLab uses native ExoPlayer (HLS/MP4) rather than iframe WebViews.

## Understanding the Decompiled `src/sources/` Folders

When `jadx` decompiles AniLab `1.1.3`, it produces **7,659 `.java` files across 473 top-level folders** — that's normal for a minified Android APK, not generated slop:

- **469 short/R8 folders (`A/`, `A0/`, `a2/`, `g2/`, `s8/`, ...)** — **5,540 files** (72.3%): R8/ProGuard renamed packages from AniLab's compiled code and libraries when building the release APK. Original names are permanently stripped inside the APK.
- **`co/notix/`** — **787 files**: Notix ad SDK.
- **`com/google/`** — **769 files**: Google Play Services, Cast, Firebase, Material.
- **`androidx/`** — **262 files**: AndroidX libraries.
- **`android/`** — **64 files**: Android compat classes.
- **`com/tencent/`** — **1 file**: bundled library helper.
- **`com/anilab/`** — **222 files**: AniLab's un-renamed shell classes (`android/` 46, `data/` 166, `domain/` 6, `exoplayer/` 4) — their internals still reference the R8-renamed classes above.
- **`com/zenith/`** — **14 original files** (now **17 total**: **9 rewritten cleanly** in `zenith_src/com/zenith/backend/` + **8 untouched reference copies** in `zenith_src/other_backend_reference/`).

## Rebuilding Locally

Prerequisites:
- Decoded `apktool/` folder from `anilab_1.1.3_patched.apk`
- `apktool.jar` v3.x at `..\.tools\apktool.jar`
- JDK 11+ (`javac`, `jar`) and Android SDK (`build-tools` for `d8`, `zipalign`, `apksigner`, plus a `platforms/android-*` `android.jar`)
- Matching debug keystore in `.signing\debug.keystore` (or pass `-Keystore <path>` / set `$env:ANIREVIVE_KEYSTORE`; defaults to `%USERPROFILE%\.android\debug.keystore`)

```powershell
# Compile zenith_src/com/zenith/backend -> smali -> APK -> zipalign -> sign -> verify
.\scripts\rebuild.ps1

# Skip Java recompilation (XML/smali edits only)
.\scripts\rebuild.ps1 -SkipJava

# Build, overwrite anilab_1.1.3_patched.apk, and install in-place via adb
.\scripts\rebuild.ps1 -OverwriteOriginal -Install
```
