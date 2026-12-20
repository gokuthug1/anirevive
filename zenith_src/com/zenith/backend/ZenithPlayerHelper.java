package com.zenith.backend;

import A7.h;
import H2.i;
import I2.a;
import I2.f;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CompoundButton;
import android.widget.TextView;
import com.anilab.android.App;
import com.anilab.exoplayer.StyledPlayerView;
import g2.a0;
import i4.t;
import i4.u;
import i4.v;
import j3.F0;
import j3.G0;
import j3.M;
import j3.r0;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import u4.b;

/**
 * Clean, readable Java replacement for ZenithPlayerHelper.
 * Manages all custom Player Settings rows (Cast, Tap-to-Seek, Default Captions, Default Server),
 * screen lock/unlock, continue-watch sync, episode stepping, confirmation dialogs, and MP4 MIME
 * type detection for AniLab's ExoPlayer.
 */
public final class ZenithPlayerHelper {
    public static final String PREF_STORE = "zenith_local_store";
    public static final String KEY_CAST_ENABLED = "cast_enabled";
    public static final String KEY_DEFAULT_CAPTION_LANG = "default_caption_lang";
    public static final String KEY_DISABLE_TAP_SEEK = "disable_tap_to_seek";
    public static final String KEY_DEFAULT_SERVER = "default_server";

    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean historyDirty = new AtomicBoolean(false);
    private static Runnable pendingHideUnlock;
    private static String lastAppliedTrackKey = "";
    private static volatile boolean bypassNextConfirm = false;
    private static volatile Context sAppContext;

    private static final String[] CAPTION_CODES = {
            "en", "off", "auto", "es", "pt", "fr", "de", "it", "ar", "id", "ru", "ja"
    };
    private static final String[] CAPTION_LABELS = {
            "English", "Off (Disabled)", "Auto (First available)", "Spanish", "Portuguese",
            "French", "German", "Italian", "Arabic", "Indonesian", "Russian", "Japanese"
    };

    private static final String[] SERVER_IDS = {
            "auto",
            "aniembed_yuki",
            "aniembed_zuna",
            "aniembed_sora",
            "aniembed_nero",
            "megaplay",
            "mega",
            "animegg"
    };
    private static final String[] SERVER_LABELS = {
            "Auto (Best Available)",
            "AniEmbed \u2022 Yuki",
            "AniEmbed \u2022 Zuna",
            "AniEmbed \u2022 Sora",
            "AniEmbed \u2022 Nero",
            "MegaPlay Direct",
            "Mega (Anikoto)",
            "AnimeGG (MP4)"
    };

    private ZenithPlayerHelper() {
    }

    private static void rememberContext(Context context) {
        if (context != null && sAppContext == null) {
            sAppContext = context.getApplicationContext();
        }
    }

    /** Called from ZenithBackend.<init> so Default Server is known on cold start. */
    public static void setAppContext(Context context) {
        rememberContext(context);
    }

    private static SharedPreferences prefs(Context context) {
        rememberContext(context);
        return context.getApplicationContext().getSharedPreferences(PREF_STORE, Context.MODE_PRIVATE);
    }

    // -------------------------------------------------------------------------
    // MIME-type helper (fixes AniLab's hardcoded HLS fallback for MP4 streams)
    // -------------------------------------------------------------------------

    public static String inferMimeType(Uri uri, String fallback) {
        if (uri != null) {
            String path = uri.getPath();
            String check = (path != null ? path : uri.toString()).toLowerCase(Locale.US);
            if (check.endsWith(".mp4") || check.endsWith(".m4v") || check.contains("/get_video")) {
                return "video/mp4";
            }
            if (check.endsWith(".webm")) {
                return "video/webm";
            }
            if (check.endsWith(".mkv")) {
                return "video/x-matroska";
            }
            if (check.endsWith(".m3u8")) {
                return "application/x-mpegURL";
            }
        }
        return fallback;
    }

    // -------------------------------------------------------------------------
    // Default Server preference & Player Settings row
    // -------------------------------------------------------------------------

    public static String getDefaultServer(Context context) {
        if (context == null) {
            return "auto";
        }
        String raw = prefs(context).getString(KEY_DEFAULT_SERVER, "auto");
        if (raw == null || raw.trim().isEmpty()) {
            return "auto";
        }
        return raw.trim().toLowerCase(Locale.US);
    }

    /** Used by {@link ZenithStreamResolver} where no Context parameter is passed. */
    public static String getActiveDefaultServer() {
        return getDefaultServer(sAppContext);
    }

    public static void setDefaultServer(Context context, String serverId) {
        if (context == null) {
            return;
        }
        String normalized = (serverId == null || serverId.trim().isEmpty())
                ? "auto" : serverId.trim().toLowerCase(Locale.US);
        prefs(context).edit().putString(KEY_DEFAULT_SERVER, normalized).commit();
        ZenithStreamResolver.clearActiveCache();
    }

    public static String getDefaultServerLabel(Context context) {
        String current = getDefaultServer(context);
        for (int i = 0; i < SERVER_IDS.length; i++) {
            if (SERVER_IDS[i].equals(current)) {
                return SERVER_LABELS[i];
            }
        }
        return SERVER_LABELS[0];
    }

    public static void setupDefaultServerRow(Context context, View rootView) {
        if (context == null || rootView == null) {
            return;
        }
        rememberContext(context);
        View row = rootView.findViewWithTag("zenith_default_server_row");
        View valueView = rootView.findViewWithTag("zenith_default_server_value");
        final TextView valueText = valueView instanceof TextView ? (TextView) valueView : null;
        if (valueText != null) {
            valueText.setText(getDefaultServerLabel(context));
        }
        View target = row != null ? row : valueText;
        if (target == null) {
            return;
        }
        target.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDefaultServerPicker(v.getContext(), valueText);
            }
        });
    }

    public static void showDefaultServerPicker(final Context context, final TextView valueText) {
        if (context == null) {
            return;
        }
        String current = getDefaultServer(context);
        int checkedIndex = 0;
        for (int i = 0; i < SERVER_IDS.length; i++) {
            if (SERVER_IDS[i].equals(current)) {
                checkedIndex = i;
                break;
            }
        }
        AlertDialog.Builder builder =
                new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle("Default Server");
        builder.setSingleChoiceItems(SERVER_LABELS, checkedIndex, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (which >= 0 && which < SERVER_IDS.length) {
                    setDefaultServer(context, SERVER_IDS[which]);
                    if (valueText != null) {
                        valueText.setText(SERVER_LABELS[which]);
                    }
                }
                dialog.dismiss();
            }
        });
        builder.setNegativeButton("Cancel", null);
        builder.create().show();
    }

    // -------------------------------------------------------------------------
    // Disable tap-to-seek toggle
    // -------------------------------------------------------------------------

    public static boolean isTapToSeekDisabled(Context context) {
        return context != null && prefs(context).getBoolean(KEY_DISABLE_TAP_SEEK, false);
    }

    public static void setTapToSeekDisabled(Context context, boolean disabled) {
        if (context != null) {
            prefs(context).edit().putBoolean(KEY_DISABLE_TAP_SEEK, disabled).commit();
        }
    }

    public static void setupTapToSeekSettingRow(final Context context, View rootView) {
        if (context == null || rootView == null) {
            return;
        }
        View v = rootView.findViewWithTag("zenith_disable_tap_seek_switch");
        if (v instanceof CompoundButton) {
            CompoundButton toggle = (CompoundButton) v;
            toggle.setOnCheckedChangeListener(null);
            toggle.setChecked(isTapToSeekDisabled(context));
            toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    setTapToSeekDisabled(context, isChecked);
                }
            });
        }
    }

    // -------------------------------------------------------------------------
    // TV / Cast toggle
    // -------------------------------------------------------------------------

    public static boolean isCastEnabled(Context context) {
        return context != null && prefs(context).getBoolean(KEY_CAST_ENABLED, false);
    }

    public static boolean isCastDisabled(Context context) {
        return !isCastEnabled(context);
    }

    public static void setCastEnabled(Context context, boolean enabled) {
        if (context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        prefs(appCtx).edit().putBoolean(KEY_CAST_ENABLED, enabled).commit();
        try {
            if (!enabled) {
                App.i.set(true);
            } else {
                try {
                    b.a(appCtx);
                    App.i.set(false);
                } catch (Throwable ignored) {
                    App.i.set(true);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static void applyCastVisibility(Context context, View view) {
        if (view != null) {
            view.setVisibility(isCastEnabled(context) ? View.VISIBLE : View.GONE);
        }
    }

    public static void setupCastSettingRow(final Context context, View rootView) {
        if (context == null || rootView == null) {
            return;
        }
        View v = rootView.findViewWithTag("zenith_cast_switch");
        if (v instanceof CompoundButton) {
            CompoundButton toggle = (CompoundButton) v;
            toggle.setOnCheckedChangeListener(null);
            toggle.setChecked(isCastEnabled(context));
            toggle.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                    setCastEnabled(context, isChecked);
                }
            });
        }
    }

    // -------------------------------------------------------------------------
    // Screen lock / unlock helpers
    // -------------------------------------------------------------------------

    public static void lockScreen(StyledPlayerView playerView, View unlockButton) {
        if (playerView != null) {
            playerView.setUseController(false);
        }
        showUnlockTemporarily(unlockButton);
    }

    public static void unlockScreen(StyledPlayerView playerView, View unlockButton) {
        cancelUnlockAutoHide(unlockButton);
        if (playerView != null) {
            playerView.setUseController(true);
            playerView.g(playerView.f());
        }
    }

    public static void onDispatchTouchLocked(StyledPlayerView playerView, View unlockButton, MotionEvent ev) {
        if (playerView != null && unlockButton != null && ev != null
                && ev.getActionMasked() == MotionEvent.ACTION_DOWN
                && !playerView.getUseController()) {
            showUnlockTemporarily(unlockButton);
        }
    }

    public static synchronized void showUnlockTemporarily(final View unlockButton) {
        if (unlockButton == null) {
            return;
        }
        if (pendingHideUnlock != null) {
            MAIN_HANDLER.removeCallbacks(pendingHideUnlock);
        }
        unlockButton.clearAnimation();
        unlockButton.animate().cancel();
        unlockButton.setAlpha(1.0f);
        unlockButton.setVisibility(View.VISIBLE);
        unlockButton.setClickable(true);
        unlockButton.setEnabled(true);
        unlockButton.bringToFront();
        pendingHideUnlock = new Runnable() {
            @Override
            public void run() {
                unlockButton.setVisibility(View.GONE);
            }
        };
        MAIN_HANDLER.postDelayed(pendingHideUnlock, 3500L);
    }

    public static synchronized void cancelUnlockAutoHide(View unlockButton) {
        if (pendingHideUnlock != null) {
            MAIN_HANDLER.removeCallbacks(pendingHideUnlock);
            pendingHideUnlock = null;
        }
        if (unlockButton != null) {
            unlockButton.clearAnimation();
            unlockButton.animate().cancel();
            unlockButton.setVisibility(View.GONE);
        }
    }

    // -------------------------------------------------------------------------
    // Continue-watch history sync
    // -------------------------------------------------------------------------

    public static void saveContinueWatch(Context context, a0 vm, long positionMs, long durationMs) {
        if (context == null || vm == null) {
            return;
        }
        rememberContext(context);
        try {
            long epId = 0L;
            int epNum = 1;
            if (vm.p != null) {
                epId = vm.p.a;
                epNum = vm.p.b;
            }
            long movieId = vm.o != null ? vm.o.a : 0L;
            if (epId <= 0L && vm.o != null && vm.o.f != null) {
                for (Object item : vm.o.f) {
                    if (item instanceof a) {
                        a ep = (a) item;
                        if (ep.j && ep.a > 0L) {
                            epId = ep.a;
                            epNum = ep.b;
                            break;
                        }
                    }
                }
            }
            if (movieId <= 0L && epId > 0L) {
                movieId = AniListClient.movieIdFromEpisodeId(epId);
            }
            if (epNum <= 0 && epId > 0L) {
                epNum = AniListClient.epNumFromEpisodeId(epId);
            }
            if (movieId <= 0L || epId <= 0L) {
                return;
            }
            long clampedPos = Math.max(0L, positionMs);
            int percent;
            if (durationMs > 0L) {
                percent = (int) Math.max(1L, Math.min(100L, (clampedPos * 100L) / durationMs));
                if (clampedPos > durationMs) {
                    clampedPos = durationMs;
                }
            } else {
                percent = clampedPos > 0L ? 5 : 1;
            }
            ZenithBackend.getInstance(context).getStore()
                    .recordContinueWatchSync(movieId, epId, epNum, clampedPos, percent);
            historyDirty.set(true);
        } catch (Throwable ignored) {
        }
    }

    public static boolean consumeHistoryDirty() {
        return historyDirty.getAndSet(false);
    }

    public static void markHistoryDirty() {
        historyDirty.set(true);
    }

    // -------------------------------------------------------------------------
    // Default Captions preference & ExoPlayer track selection
    // -------------------------------------------------------------------------

    public static String getDefaultCaptionLang(Context context) {
        if (context == null) {
            return "en";
        }
        String raw = prefs(context).getString(KEY_DEFAULT_CAPTION_LANG, "en");
        if (raw == null || raw.trim().isEmpty()) {
            return "en";
        }
        return raw.trim().toLowerCase(Locale.US);
    }

    public static void setDefaultCaptionLang(Context context, String langCode) {
        if (context == null) {
            return;
        }
        String normalized = (langCode == null || langCode.trim().isEmpty())
                ? "en" : langCode.trim().toLowerCase(Locale.US);
        prefs(context).edit().putString(KEY_DEFAULT_CAPTION_LANG, normalized).commit();
        lastAppliedTrackKey = "";
    }

    public static String getEffectiveCaptionCode(Context context) {
        String pref = getDefaultCaptionLang(context);
        if ("off".equals(pref)) {
            return "";
        }
        return "auto".equals(pref) ? "en" : pref;
    }

    public static String getDefaultCaptionLabel(Context context) {
        String pref = getDefaultCaptionLang(context);
        for (int i = 0; i < CAPTION_CODES.length; i++) {
            if (CAPTION_CODES[i].equals(pref)) {
                return CAPTION_LABELS[i];
            }
        }
        return "English";
    }

    public static void resetCaptionSession() {
        lastAppliedTrackKey = "";
    }

    public static void applyConfigCaptionDefault(Context context, a0 vm) {
        rememberContext(context);
        lastAppliedTrackKey = "";
        if (context == null || vm == null || vm.v == null) {
            return;
        }
        if ("off".equals(getDefaultCaptionLang(context))) {
            vm.v.h = "";
            vm.v.j = new h(0L, 0L);
            return;
        }
        long currentEpId = vm.p != null ? vm.p.a : 0L;
        long savedEpId = 0L;
        if (vm.v.j != null && vm.v.j.a instanceof Number) {
            savedEpId = ((Number) vm.v.j.a).longValue();
        }
        if (currentEpId <= 0L || savedEpId != currentEpId) {
            vm.v.h = getEffectiveCaptionCode(context);
            vm.v.j = new h(0L, 0L);
        }
    }

    public static void applyDefaultCaptionTrack(Context context, r0 player, a0 vm, G0 tracks) {
        if (context == null || player == null || tracks == null || tracks.a == null) {
            return;
        }
        rememberContext(context);
        try {
            long epId = (vm != null && vm.p != null) ? vm.p.a : 0L;
            String prefLang = getDefaultCaptionLang(context);

            int textTrackCount = 0;
            boolean anyTextSelected = false;
            for (int i = 0; i < tracks.a.size(); i++) {
                Object groupObj = tracks.a.get(i);
                if (groupObj instanceof F0) {
                    F0 group = (F0) groupObj;
                    if (group.b != null && group.b.c == 3) {
                        textTrackCount += group.a;
                        if (group.e != null) {
                            for (boolean sel : group.e) {
                                if (sel) {
                                    anyTextSelected = true;
                                }
                            }
                        }
                    }
                }
            }

            if (textTrackCount == 0 && !"off".equals(prefLang)) {
                return;
            }
            String key = epId + ":" + textTrackCount + ":" + prefLang;
            v currentParams = player.M();
            if (currentParams == null) {
                return;
            }
            u builder = currentParams.a();
            if (builder == null) {
                return;
            }

            if ("off".equals(prefLang)) {
                if (anyTextSelected || !key.equals(lastAppliedTrackKey)) {
                    lastAppliedTrackKey = key;
                    builder.b(3);
                    if (builder.z != null) {
                        builder.z.add(3);
                    }
                    player.P(builder.a());
                }
                return;
            }

            F0 matchedGroup = null;
            int matchedIndex = -1;
            F0 fallbackGroup = null;
            int fallbackIndex = -1;

            for (int i = 0; i < tracks.a.size() && matchedGroup == null; i++) {
                Object groupObj = tracks.a.get(i);
                if (!(groupObj instanceof F0)) {
                    continue;
                }
                F0 group = (F0) groupObj;
                if (group.b == null || group.b.c != 3 || group.b.d == null) {
                    continue;
                }
                for (int j = 0; j < group.a && j < group.b.d.length; j++) {
                    if (!group.a(j)) {
                        continue;
                    }
                    M format = group.b.d[j];
                    if (format == null) {
                        continue;
                    }
                    if (fallbackGroup == null) {
                        fallbackGroup = group;
                        fallbackIndex = j;
                    }
                    String label = format.b != null ? format.b : "";
                    String lang = format.c != null ? format.c : "";
                    if (matchesCaptionLang(prefLang, label, lang)) {
                        matchedGroup = group;
                        matchedIndex = j;
                        break;
                    }
                }
            }

            if (matchedGroup == null && "auto".equals(prefLang)) {
                matchedGroup = fallbackGroup;
                matchedIndex = fallbackIndex;
            }
            if (matchedGroup == null || matchedIndex < 0) {
                return;
            }

            boolean alreadySelected = matchedGroup.e != null
                    && matchedIndex < matchedGroup.e.length
                    && matchedGroup.e[matchedIndex];
            if (alreadySelected || key.equals(lastAppliedTrackKey)) {
                lastAppliedTrackKey = key;
                return;
            }
            lastAppliedTrackKey = key;
            builder.h(3);
            builder.b(3);
            builder.g(new t(matchedGroup.b, Collections.singletonList(matchedIndex)));
            player.P(builder.a());
        } catch (Throwable err) {
            Log.e("ZenithCap", "applyDefaultCaptionTrack failed", err);
        }
    }

    private static boolean matchesCaptionLang(String pref, String labelRaw, String codeRaw) {
        String label = labelRaw == null ? "" : labelRaw.toLowerCase(Locale.US).trim();
        String code = codeRaw == null ? "" : codeRaw.toLowerCase(Locale.US).trim();
        if ("auto".equals(pref)) {
            return label.contains("english") || code.equals("en") || code.equals("eng");
        }
        if (pref.equalsIgnoreCase(label) || pref.equalsIgnoreCase(code)) {
            return true;
        }
        if (!label.isEmpty() && pref.equalsIgnoreCase(MegaResolver.shortLangCode(label))) {
            return true;
        }
        if (!code.isEmpty() && pref.equalsIgnoreCase(MegaResolver.shortLangCode(code))) {
            return true;
        }
        if ("en".equals(pref)) return label.contains("english") || code.contains("english");
        if ("es".equals(pref)) return label.contains("spanish") || label.contains("espa");
        if ("pt".equals(pref)) return label.contains("portug");
        if ("fr".equals(pref)) return label.contains("french");
        if ("de".equals(pref)) return label.contains("german") || label.contains("deutsch");
        if ("it".equals(pref)) return label.contains("ital");
        if ("ar".equals(pref)) return label.contains("arab");
        if ("id".equals(pref)) return label.contains("indones");
        if ("ru".equals(pref)) return label.contains("russ");
        return "ja".equals(pref) && label.contains("japan");
    }

    public static void setupDefaultCaptionRow(Context context, View rootView, final f config) {
        if (context == null || rootView == null) {
            return;
        }
        rememberContext(context);
        View row = rootView.findViewWithTag("zenith_default_caption_row");
        View valueView = rootView.findViewWithTag("zenith_default_caption_value");
        final TextView valueText = valueView instanceof TextView ? (TextView) valueView : null;
        if (valueText != null) {
            valueText.setText(getDefaultCaptionLabel(context));
        }
        View target = row != null ? row : valueText;
        if (target == null) {
            return;
        }
        target.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showDefaultCaptionPicker(v.getContext(), valueText, config);
            }
        });
    }

    public static void showDefaultCaptionPicker(final Context context, final TextView valueText, final f config) {
        if (context == null) {
            return;
        }
        String current = getDefaultCaptionLang(context);
        int checkedIndex = 0;
        for (int i = 0; i < CAPTION_CODES.length; i++) {
            if (CAPTION_CODES[i].equals(current)) {
                checkedIndex = i;
                break;
            }
        }
        AlertDialog.Builder builder =
                new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle("Default Captions");
        builder.setSingleChoiceItems(CAPTION_LABELS, checkedIndex, new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dialog, int which) {
                if (which >= 0 && which < CAPTION_CODES.length) {
                    setDefaultCaptionLang(context, CAPTION_CODES[which]);
                    if (config != null) {
                        config.h = getEffectiveCaptionCode(context);
                    }
                    if (valueText != null) {
                        valueText.setText(CAPTION_LABELS[which]);
                    }
                }
                dialog.dismiss();
            }
        });
        builder.setNegativeButton("Cancel", null);
        builder.create().show();
    }

    // -------------------------------------------------------------------------
    // Episode navigation helpers
    // -------------------------------------------------------------------------

    public static long resolveEpisode1IdFromAdapter(Object adapter, long movieId) {
        if (adapter != null) {
            try {
                int count = ((Number) adapter.getClass().getMethod("a").invoke(adapter)).intValue();
                if (count > 0) {
                    Object first = adapter.getClass().getMethod("n", Integer.TYPE).invoke(adapter, 0);
                    if (first instanceof i) {
                        long id = ((i) first).a;
                        if (id > 0L) {
                            return id;
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        return resolveEpisode1Id(null, movieId);
    }

    public static long resolveEpisode1Id(List episodes, long movieId) {
        long bestId = -1L;
        int bestNum = Integer.MAX_VALUE;
        if (episodes != null) {
            for (Object item : episodes) {
                if (item instanceof i) {
                    i ep = (i) item;
                    if (ep.a > 0L) {
                        int num = ep.c > 0 ? ep.c : Integer.MAX_VALUE;
                        if (num < bestNum || bestId <= 0L) {
                            bestId = ep.a;
                            bestNum = num;
                        }
                    }
                }
            }
        }
        if (bestId > 0L) {
            return bestId;
        }
        return movieId > 0L ? AniListClient.encodeEpisodeId(movieId, 1) : -2L;
    }

    public static boolean canGoNextEpisode(a0 vm) {
        if (vm == null || vm.o == null || vm.o.f == null || vm.o.f.isEmpty()) {
            return false;
        }
        int idx = findCurrentEpisodeIndex(vm);
        return idx >= 0 && idx < vm.o.f.size() - 1;
    }

    public static boolean stepEpisode(a0 vm, long currentPosMs, int delta) {
        if (vm == null || vm.o == null || vm.o.f == null || vm.o.f.isEmpty()) {
            return false;
        }
        List list = vm.o.f;
        int currentIdx = findCurrentEpisodeIndex(vm);
        if (currentIdx < 0) {
            currentIdx = 0;
        }
        int targetIdx = currentIdx + delta;
        if (targetIdx < 0 || targetIdx >= list.size()) {
            return false;
        }
        for (int i = 0; i < list.size(); i++) {
            Object item = list.get(i);
            if (item instanceof a) {
                a ep = (a) item;
                if (i == currentIdx) {
                    ep.i = Math.max(0L, currentPosMs);
                    if (delta > 0) {
                        ep.l = true;
                    }
                }
                ep.j = (i == targetIdx);
            }
        }
        vm.m(true, true);
        return true;
    }

    private static int findCurrentEpisodeIndex(a0 vm) {
        List list = vm.o.f;
        long currentId = vm.p != null ? vm.p.a : 0L;
        if (currentId > 0L) {
            for (int i = 0; i < list.size(); i++) {
                Object item = list.get(i);
                if (item instanceof a && ((a) item).a == currentId) {
                    return i;
                }
            }
        }
        for (int i = 0; i < list.size(); i++) {
            Object item = list.get(i);
            if (item instanceof a && ((a) item).j) {
                return i;
            }
        }
        return -1;
    }

    // -------------------------------------------------------------------------
    // Confirmation dialogs
    // -------------------------------------------------------------------------

    public static void showConfirmDialog(Context context, String title, String message,
                                         String positiveLabel, final Runnable onConfirm) {
        if (context == null) {
            return;
        }
        String confirmText = positiveLabel != null ? positiveLabel : "Remove";
        try {
            String pkg = context.getPackageName();
            int layoutId = context.getResources().getIdentifier("confirm_dialog", "layout", pkg);
            if (layoutId != 0) {
                View view = LayoutInflater.from(context).inflate(layoutId, null);
                TextView tvTitle = view.findViewById(context.getResources().getIdentifier("textTitle", "id", pkg));
                TextView tvMsg = view.findViewById(context.getResources().getIdentifier("textMessage", "id", pkg));
                TextView btnPos = view.findViewById(context.getResources().getIdentifier("buttonPositive", "id", pkg));
                TextView btnNeg = view.findViewById(context.getResources().getIdentifier("buttonNegative", "id", pkg));
                if (tvTitle != null) tvTitle.setText(title);
                if (tvMsg != null) tvMsg.setText(message);
                if (btnPos != null) btnPos.setText(confirmText);
                if (btnNeg != null) btnNeg.setText("Cancel");
                final AlertDialog dialog = new AlertDialog.Builder(context)
                        .setView(view)
                        .setCancelable(true)
                        .create();
                if (dialog.getWindow() != null) {
                    dialog.getWindow().setBackgroundDrawable(new ColorDrawable(0));
                }
                if (btnNeg != null) {
                    btnNeg.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dialog.dismiss();
                        }
                    });
                }
                if (btnPos != null) {
                    btnPos.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            dialog.dismiss();
                            if (onConfirm != null) {
                                onConfirm.run();
                            }
                        }
                    });
                }
                dialog.show();
                return;
            }
        } catch (Throwable ignored) {
        }
        new AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(confirmText, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (onConfirm != null) {
                            onConfirm.run();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    public static boolean shouldProceedConfirmedAction(final View view,
                                                       final View.OnClickListener listener,
                                                       String title, String message) {
        if (bypassNextConfirm) {
            bypassNextConfirm = false;
            return true;
        }
        if (view == null || listener == null) {
            return true;
        }
        showConfirmDialog(view.getContext(), title, message, "Remove", new Runnable() {
            @Override
            public void run() {
                bypassNextConfirm = true;
                try {
                    listener.onClick(view);
                } finally {
                    bypassNextConfirm = false;
                }
            }
        });
        return false;
    }

    public static boolean shouldProceedHostRemove(final Object fragment, final int position) {
        if (bypassNextConfirm) {
            bypassNextConfirm = false;
            return true;
        }
        if (fragment == null) {
            return true;
        }
        Context context = null;
        try {
            context = (Context) fragment.getClass().getMethod("m").invoke(fragment);
        } catch (Throwable ignored) {
        }
        if (context == null) {
            try {
                context = (Context) fragment.getClass().getMethod("k").invoke(fragment);
            } catch (Throwable ignored) {
            }
        }
        if (context == null) {
            return true;
        }
        try {
            showConfirmDialog(
                    context,
                    "Remove from Watch History",
                    "Are you sure you want to remove this show from your watch history?",
                    "Remove",
                    new Runnable() {
                        @Override
                        public void run() {
                            bypassNextConfirm = true;
                            try {
                                fragment.getClass().getMethod("k0", Integer.TYPE)
                                        .invoke(fragment, position);
                            } catch (Throwable ignored) {
                            } finally {
                                bypassNextConfirm = false;
                            }
                        }
                    });
            return false;
        } catch (Throwable ignored) {
            return true;
        }
    }
}
