# `zenith_src/` — Readable, Editable Java Source

All custom backend, streaming, server-selection, and player-settings code for **AniRevive** lives here.

- **`com/zenith/backend/`** — Active, clean Java source (**9 files**). Automatically compiled by `..\scripts\rebuild.ps1` (`javac --release 11` → `d8` → `apktool` smali) and packaged into `classes2.dex`.
- **`other_backend_reference/`** — Untouched original `com.zenith.backend` files (**8 files**, jadx-decompiled for reference). Kept untouched so login, watchlist, comments, downloads, and avatars remain regression-free; **not** recompiled by `rebuild.ps1`.
- **`stubs/`** — Compile-only empty Java signatures for AniLab's R8-obfuscated classes (`g2.a0`, `j3.r0`, `I2.a`, etc.) and the untouched `com.zenith.backend` classes so `javac` can compile `com/zenith/backend/` cleanly. Files in `stubs/` are **never** packaged into the APK.

## Active Editable Files (`com/zenith/backend/`)

| File | Purpose |
|---|---|
| `ZenithStreamResolver.java` | Runs all working direct resolvers in parallel (shared 14 s deadline), orders results so your chosen **Default Server** is first (index `0`), deduplicates URLs/names, and caches per episode + default server. |
| `AniEmbedResolver.java` | Multi-CDN direct HLS resolver (`aniembed.se` → `pp.animex.one`): exposes **Yuki**, **Zuna**, **Sora**, and **Nero** as individual servers with per-CDN headers, VTT subtitles, and OP/ED chapters. Includes AniZip MAL→AniList lookup. |
| `MegaPlayDirectResolver.java` | Direct AniList/MAL ID resolver (`megaplay.buzz/stream/ani/...` and `/stream/mal/...`) — skips title search completely. |
| `MegaPlayExtractor.java` | Shared MegaPlay player extractor used by both `MegaPlayDirectResolver` and `MegaResolver`. |
| `MegaResolver.java` | Anikoto / HiAnime resolver (`anikototv.to`, `anikototv.bz`, `hianimes.re`, `hianimez.org`) with absolute watch-URL handling, MegaPlay, MegaCloud (key-rotation retry + strict `sources` parsing), StreamTape MP4 fallback, and `skip_data` chapters. |
| `AnimeGGResolver.java` | Direct progressive MP4 resolver (`www.animegg.org`) selecting the highest available quality (`1080p` → `720p` → `480p` → `360p`). |
| `ProviderResult.java` | Result container holding multiple `LangStream` entries per language (`sub`/`dub`), headers, VTT tracks, and intro/outro timestamps. |
| `HttpUtil.java` | Clean `HttpURLConnection` helper with gzip, timeouts, HTML/JSON helpers, and subtitle validation (fixes jadx's broken decompiled read loop). |
| `ZenithPlayerHelper.java` | Player Settings UI wiring (**Default Server**, **Default Captions**, **TV/Cast**, **Disable tap-to-seek**), cold-start app context holder, MP4/WebM/MKV/StreamTape MIME-type inference for ExoPlayer, lock/unlock overlay, continue-watch sync, episode stepping, and confirm dialogs. |

## Reference-Only Backend Files (`other_backend_reference/`)

`AniListClient.java`, `ZenithAvatarHelper.java`, `ZenithAvatarPickerActivity.java`, `ZenithBackend.java`, `ZenithCropDialog.java`, `ZenithDownloader.java`, `ZenithInterceptor.java`, `ZenithLocalStore.java`.
