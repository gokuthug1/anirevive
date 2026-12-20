# AniLab 1.1.3 Smali Hook Map

All custom code lives in `classes2.dex` under `com.zenith.backend`. Below are the hook points inside AniLab 1.1.3 (`classes.dex` / `apktool/smali/` and `classes2.dex` / `apktool/smali_classes2/`) that call into `com.zenith.backend`.

| File | Hook / Call | Purpose |
|---|---|---|
| `apktool/smali/com/anilab/android/ui/settings/PlayerSettingsFragment.smali` | `ZenithPlayerHelper.setupCastSettingRow`, `setupTapToSeekSettingRow`, `setupDefaultCaptionRow`, `setupDefaultServerRow` | Binds the 4 custom rows in `fragment_player_settings.xml` |
| `apktool/smali/s8/n.smali` | `ZenithPlayerHelper.inferMimeType(Uri, String)` | Fixes AniLab's hardcoded HLS fallback so `.mp4`, `.m4v`, `/get_video`, `.webm`, and `.mkv` streams play natively in ExoPlayer |
| `apktool/smali_classes2/com/zenith/backend/ZenithBackend.smali` | `ZenithPlayerHelper.setAppContext(Context)` | Initializes app context in `<init>` so the saved Default Server applies on cold start |
| `apktool/smali/Q2/J.smali` | `ZenithPlayerHelper.isTapToSeekDisabled(Context)` | Disables double-tap seek when toggled on in Player Settings |
| `apktool/smali/G2/j.smali` | `ZenithBackend.serverName(String, String)` & `serverHeaders(String, Map)` | Applies human-readable server names (e.g., `AniEmbed • Yuki`, `MegaPlay Direct`, `AnimeGG (720p MP4)`) and per-server HTTP headers |
| `apktool/smali/I1/i.smali` | `new ZenithInterceptor(Context)` | Intercepts AniLab API calls and routes them through `ZenithBackend` |
| `apktool/smali/C2/S.smali` | `ZenithDownloader.fetchHlsWithHeaders(String)` | Fetches HLS playlists using stored per-stream headers |
| `apktool/smali/g2.1/h.1.smali` | `ZenithPlayerHelper.stepEpisode(a0, long, int)` | Next/previous episode stepping |
| `apktool/smali/g2.1/u.1.smali` | `ZenithPlayerHelper.canGoNextEpisode(a0)` | Checks if a next episode exists |
| `apktool/smali/g2.1/j.1.smali` | `ZenithPlayerHelper.lockScreen` / `unlockScreen` | Player lock/unlock controls |
| `apktool/smali/e2.1/c.smali` | `ZenithPlayerHelper.shouldProceedConfirmedAction` | Confirmation dialog before destructive actions |
| `apktool/smali/I5/k.smali` | `ZenithPlayerHelper.shouldProceedConfirmedAction` & `ZenithAvatarHelper.onPresetAvatarSelected` | Confirmation dialog & custom preset avatar selection |

## Resource Additions (`patch/res/`)

- `patch/res/layout/fragment_player_settings.xml` — Adds TV/Cast switch, Disable tap-to-seek switch, Default Captions picker, and **Default Server** picker.
- `patch/res/values/zenith_ids.xml` — Custom `zenith*` IDs (including `zenithDefaultServerRow` = `0x7f0a0462` and `zenithDefaultServerValue` = `0x7f0a0463`).
