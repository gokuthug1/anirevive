package com.zenith.backend;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Shared extractor for MegaPlay players (`megaplay.buzz/stream/...`).
 * Used by both {@link MegaPlayDirectResolver} (AniList/MAL ID direct lookup)
 * and {@link MegaResolver} (Anikoto/HiAnime embed extraction).
 */
public final class MegaPlayExtractor {
    private static final Pattern PLAYER_DATA_ID =
            Pattern.compile("id=\"megaplay-player\"[\\s\\S]{0,400}?data-id=\"(\\d+)\"");
    private static final Pattern FALLBACK_DATA_ID = Pattern.compile("data-id=\"(\\d+)\"");
    private static final Pattern TRACK_BLOCK =
            Pattern.compile("\\{[^{}]*\"kind\"\\s*:\\s*\"captions\"[^{}]*\\}", Pattern.CASE_INSENSITIVE);
    private static final Pattern DIRECT_M3U8 =
            Pattern.compile("\"file\"\\s*:\\s*\"(https?://[^\"]+\\.m3u8[^\"]*)\"");
    private static final Pattern PREVIEW_URL =
            Pattern.compile("\"file\"\\s*:\\s*\"(https?://[^\"]+/preview/[^\"]+)\"");

    private MegaPlayExtractor() {
    }

    public static ProviderResult.LangStream extract(String embedUrl, String referer,
                                                    String serverName, String providerId) {
        String host = HttpUtil.hostOf(embedUrl);
        if (host == null || host.isEmpty()) {
            return null;
        }
        String origin = "https://" + host;

        Map<String, String> pageHeaders = new LinkedHashMap<>();
        pageHeaders.put("Accept", "*/*");
        pageHeaders.put("X-Requested-With", "XMLHttpRequest");
        pageHeaders.put("Referer", referer != null && !referer.isEmpty() ? referer : origin + "/");

        String page = HttpUtil.get(embedUrl, pageHeaders, 10000);
        if (page == null || page.isEmpty()) {
            return null;
        }

        String fileId = findFirstGroup(PLAYER_DATA_ID, page);
        if (fileId == null) {
            fileId = findFirstGroup(FALLBACK_DATA_ID, page);
        }
        if (fileId == null) {
            return null;
        }

        Map<String, String> apiHeaders = new LinkedHashMap<>(pageHeaders);
        apiHeaders.put("Referer", origin + "/");
        apiHeaders.put("Origin", origin);

        String raw = HttpUtil.get(origin + "/stream/getSources?id=" + fileId, apiHeaders, 10000);
        if (raw == null || raw.isEmpty()) {
            return null;
        }

        JSONObject parsed = null;
        try {
            parsed = new JSONObject(raw);
        } catch (Throwable ignored) {
        }
        String unescaped = HttpUtil.unescapeJson(raw);

        List<ProviderResult.Track> tracks = parseTracks(parsed, unescaped);
        String mediaDir = null;
        for (ProviderResult.Track track : tracks) {
            mediaDir = mediaDirOf(track.url);
            if (mediaDir != null) {
                break;
            }
        }

        if (mediaDir == null && parsed != null) {
            JSONObject sourcesObj = parsed.optJSONObject("sources");
            if (sourcesObj != null) {
                String file = sourcesObj.optString("file", "").trim();
                if (file.startsWith("http")) {
                    mediaDir = mediaDirOf(file);
                }
            }
        }
        if (mediaDir == null) {
            String directFile = findFirstGroup(DIRECT_M3U8, unescaped);
            if (directFile != null) {
                mediaDir = mediaDirOf(directFile);
            }
        }
        if (mediaDir == null) {
            String thumb = findFirstGroup(PREVIEW_URL, unescaped);
            if (thumb != null) {
                int idx = thumb.indexOf("/preview/");
                if (idx > 8) {
                    mediaDir = thumb.substring(0, idx);
                }
            }
        }
        if (mediaDir == null) {
            return null;
        }

        String masterUrl = mediaDir + "/master.m3u8";
        String playlist = HttpUtil.get(masterUrl, apiHeaders, 10000);
        if (playlist == null || !playlist.trim().startsWith("#EXTM3U")) {
            return null;
        }

        ProviderResult.LangStream stream =
                new ProviderResult.LangStream(masterUrl, serverName, providerId);
        stream.headers.put("Referer", origin + "/");
        stream.headers.put("Origin", origin);
        stream.headers.put("Accept", "*/*");
        stream.subtitles.addAll(tracks);

        if (parsed != null) {
            long[] intro = HttpUtil.parseRangeObject(parsed.optJSONObject("intro"));
            if (intro != null) {
                stream.introStartSec = intro[0];
                stream.introEndSec = intro[1];
            }
            long[] outro = HttpUtil.parseRangeObject(parsed.optJSONObject("outro"));
            if (outro != null) {
                stream.outroStartSec = outro[0];
                stream.outroEndSec = outro[1];
            }
        }
        return stream;
    }

    static List<ProviderResult.Track> parseTracks(JSONObject parsed, String unescaped) {
        List<ProviderResult.Track> out = new ArrayList<>();
        if (parsed != null) {
            JSONArray arr = parsed.optJSONArray("tracks");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    String kind = item.optString("kind", "").trim();
                    if (!kind.isEmpty() && !"captions".equalsIgnoreCase(kind)
                            && !"subtitles".equalsIgnoreCase(kind)) {
                        continue;
                    }
                    String url = item.optString("file", "").trim();
                    if (url.isEmpty()) {
                        url = item.optString("url", "").trim();
                    }
                    String label = item.optString("label", "").trim();
                    if (label.isEmpty()) {
                        label = "Subtitles";
                    }
                    String lang = item.optString("lang", "").trim();
                    if (lang.isEmpty()) {
                        lang = MegaResolver.shortLangCode(label);
                    }
                    if (HttpUtil.isValidSubtitleTrack(url, label, kind)) {
                        out.add(new ProviderResult.Track(url, label, lang));
                    }
                }
                if (!out.isEmpty()) {
                    return out;
                }
            }
        }

        Matcher m = TRACK_BLOCK.matcher(unescaped);
        while (m.find()) {
            String block = m.group();
            String url = HttpUtil.jsonField(block, "file");
            String label = HttpUtil.jsonField(block, "label");
            if (label == null || label.isEmpty()) {
                label = "Subtitles";
            }
            String lang = HttpUtil.jsonField(block, "lang");
            if (lang == null || lang.isEmpty()) {
                lang = MegaResolver.shortLangCode(label);
            }
            if (HttpUtil.isValidSubtitleTrack(url, label, "captions")) {
                out.add(new ProviderResult.Track(url, label, lang));
            }
        }
        return out;
    }

    static String mediaDirOf(String trackUrl) {
        if (trackUrl == null || !trackUrl.startsWith("http")) {
            return null;
        }
        String lower = trackUrl.toLowerCase();
        if (lower.contains("/preview/") || lower.contains("thumbnails")) {
            return null;
        }
        int subsIdx = trackUrl.indexOf("/subtitles/");
        if (subsIdx > 0) {
            return trackUrl.substring(0, subsIdx);
        }
        int slashIdx = trackUrl.lastIndexOf('/');
        return slashIdx > 8 ? trackUrl.substring(0, slashIdx) : null;
    }

    private static String findFirstGroup(Pattern pattern, String input) {
        Matcher m = pattern.matcher(input);
        return m.find() ? m.group(1) : null;
    }
}
