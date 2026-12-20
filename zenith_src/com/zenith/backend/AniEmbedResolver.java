package com.zenith.backend;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Multi-CDN direct HLS resolver backed by AniEmbed (`aniembed.se` -> `pp.animex.one`).
 * Returns each working CDN (`Yuki`, `Zuna`, `Sora`, `Nero`, etc.) as its own selectable server
 * with per-CDN headers, VTT subtitles, and OP/ED chapters.
 */
public final class AniEmbedResolver {
    private static final String EMBED_BASE = "https://aniembed.se/e/";
    private static final String SOURCES_API = "https://pp.animex.one/rest/api/sources";
    private static final int MAX_WORKING_CDNS = 4;

    private static final String[] PREFERRED_PROVIDERS = {"yuki", "zuna", "sora", "nero", "loli"};
    private static final ConcurrentHashMap<Long, Long> MAL_TO_ANILIST_CACHE = new ConcurrentHashMap<>();

    private static final Pattern SLUG_PATTERN =
            Pattern.compile("\\bid\\s*:\\s*\"([^\"]+)\"\\s*,\\s*anilistId\\s*:");
    private static final Pattern SLUG_FALLBACK =
            Pattern.compile("dubProviders\\s*:[\\s\\S]*?\\bid\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern SUB_PROVIDERS =
            Pattern.compile("subProviders\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern DUB_PROVIDERS =
            Pattern.compile("dubProviders\\s*:\\s*\\[([^\\]]*)\\]");
    private static final Pattern PROV_ID_PATTERN =
            Pattern.compile("id\\s*:\\s*\"([^\"]+)\"");

    public ProviderResult resolve(long aniListId, int episodeNum) {
        return resolve(aniListId, 0L, episodeNum);
    }

    public ProviderResult resolve(long aniListId, long malId, int episodeNum) {
        ProviderResult result = new ProviderResult();
        if (episodeNum <= 0) {
            return result;
        }
        long resolvedAniListId = aniListId > 0L ? aniListId : lookupAniListIdByMal(malId);
        if (resolvedAniListId <= 0L) {
            return result;
        }

        Map<String, String> pageHeaders = new LinkedHashMap<>();
        pageHeaders.put("Referer", "https://aniembed.se/");
        String pageUrl = EMBED_BASE + resolvedAniListId + "/" + episodeNum + "?lang=sub&autoplay=1";
        String html = HttpUtil.get(pageUrl, pageHeaders, 10000);
        if (html == null || html.isEmpty()) {
            return result;
        }

        String slug = findGroup(SLUG_PATTERN, html);
        if (slug == null) {
            slug = findGroup(SLUG_FALLBACK, html);
        }
        if (slug == null || slug.isEmpty()) {
            return result;
        }

        List<String> subProviders = orderProviders(parseProviderList(html, SUB_PROVIDERS));
        List<String> dubProviders = orderProviders(parseProviderList(html, DUB_PROVIDERS));

        for (ProviderResult.LangStream stream : fetchProviders(slug, episodeNum, "sub", subProviders)) {
            result.addSub(stream);
        }
        if (!dubProviders.isEmpty()) {
            for (ProviderResult.LangStream stream : fetchProviders(slug, episodeNum, "dub", dubProviders)) {
                result.addDub(stream);
            }
        }
        return result;
    }

    private List<ProviderResult.LangStream> fetchProviders(String slug, int episodeNum,
                                                           String type, List<String> providerIds) {
        List<ProviderResult.LangStream> out = new ArrayList<>();
        Map<String, String> apiHeaders = new LinkedHashMap<>();
        apiHeaders.put("Origin", "https://aniembed.se");
        apiHeaders.put("Referer", "https://aniembed.se/");
        apiHeaders.put("Accept", "application/json");

        for (String providerId : providerIds) {
            if (out.size() >= MAX_WORKING_CDNS) {
                break;
            }
            ProviderResult.LangStream stream = fetchSingleProvider(slug, episodeNum, type, providerId, apiHeaders);
            if (stream != null) {
                out.add(stream);
            }
        }
        return out;
    }

    private ProviderResult.LangStream fetchSingleProvider(String slug, int episodeNum, String type,
                                                          String providerId, Map<String, String> apiHeaders) {
        String apiUrl = SOURCES_API
                + "?id=" + HttpUtil.urlEncode(slug)
                + "&epNum=" + episodeNum
                + "&type=" + HttpUtil.urlEncode(type)
                + "&providerId=" + HttpUtil.urlEncode(providerId);
        String body = HttpUtil.get(apiUrl, apiHeaders, 9000);
        if (body == null || body.isEmpty()) {
            return null;
        }
        try {
            JSONObject json = new JSONObject(body);
            JSONArray sources = json.optJSONArray("sources");
            if (sources == null || sources.length() == 0) {
                return null;
            }
            String streamUrl = null;
            for (int i = 0; i < sources.length(); i++) {
                JSONObject src = sources.optJSONObject(i);
                if (src == null) {
                    continue;
                }
                String candidate = src.optString("url", "").trim();
                if (candidate.startsWith("http")) {
                    streamUrl = candidate;
                    break;
                }
            }
            if (streamUrl == null) {
                return null;
            }

            String lowerId = providerId.toLowerCase(Locale.US);
            String label = capitalize(lowerId);
            String serverName = "AniEmbed \u2022 " + label;
            String canonicalId = "aniembed_" + lowerId;

            ProviderResult.LangStream stream =
                    new ProviderResult.LangStream(streamUrl, serverName, canonicalId);

            JSONObject headersObj = json.optJSONObject("headers");
            boolean hasReferer = false;
            if (headersObj != null) {
                JSONArray names = headersObj.names();
                if (names != null) {
                    for (int i = 0; i < names.length(); i++) {
                        String key = names.optString(i, "");
                        String val = headersObj.optString(key, "").trim();
                        if (!key.isEmpty() && !val.isEmpty()) {
                            stream.headers.put(key, val);
                            if ("Referer".equalsIgnoreCase(key)) {
                                hasReferer = true;
                            }
                        }
                    }
                }
            }
            if (!hasReferer) {
                stream.headers.put("Referer", "https://aniembed.se/");
            }

            JSONArray tracks = json.optJSONArray("tracks");
            if (tracks != null) {
                for (int i = 0; i < tracks.length(); i++) {
                    JSONObject track = tracks.optJSONObject(i);
                    if (track == null) {
                        continue;
                    }
                    String kind = track.optString("kind", "");
                    if (!kind.isEmpty() && !"captions".equalsIgnoreCase(kind)
                            && !"subtitles".equalsIgnoreCase(kind)) {
                        continue;
                    }
                    String trackUrl = track.optString("url", "").trim();
                    if (trackUrl.isEmpty()) {
                        trackUrl = track.optString("file", "").trim();
                    }
                    String trackLabel = track.optString("label", "").trim();
                    String trackLang = track.optString("lang", "").trim();
                    if (!HttpUtil.isValidSubtitleTrack(trackUrl, trackLabel, kind)) {
                        continue;
                    }
                    if (trackLabel.isEmpty() && trackLang.isEmpty()) {
                        continue;
                    }
                    if (trackLabel.isEmpty()) {
                        trackLabel = trackLang;
                    }
                    String code = !trackLang.isEmpty()
                            ? MegaResolver.shortLangCode(trackLang)
                            : MegaResolver.shortLangCode(trackLabel);
                    stream.subtitles.add(new ProviderResult.Track(trackUrl, trackLabel, code));
                }
            }

            JSONArray chapters = json.optJSONArray("chapters");
            if (chapters != null) {
                for (int i = 0; i < chapters.length(); i++) {
                    JSONObject ch = chapters.optJSONObject(i);
                    if (ch == null) {
                        continue;
                    }
                    String title = ch.optString("title", "").toLowerCase(Locale.US);
                    long start = (long) ch.optDouble("start", -1.0);
                    long end = (long) ch.optDouble("end", -1.0);
                    if (start >= 0L && end > start) {
                        if (title.contains("intro") || "op".equals(title) || title.contains("opening")) {
                            stream.introStartSec = start;
                            stream.introEndSec = end;
                        } else if (title.contains("outro") || "ed".equals(title)
                                || title.contains("ending") || title.contains("credit")) {
                            stream.outroStartSec = start;
                            stream.outroEndSec = end;
                        }
                    }
                }
            }
            return stream;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static long lookupAniListIdByMal(long malId) {
        if (malId <= 0L) {
            return 0L;
        }
        Long cached = MAL_TO_ANILIST_CACHE.get(malId);
        if (cached != null) {
            return cached;
        }
        try {
            Map<String, String> headers = new LinkedHashMap<>();
            headers.put("Accept", "application/json");
            String raw = HttpUtil.get("https://api.ani.zip/mappings?mal_id=" + malId, headers, 8000);
            if (raw != null && !raw.isEmpty()) {
                JSONObject mappings = new JSONObject(raw).optJSONObject("mappings");
                long mapped = mappings != null ? mappings.optLong("anilist_id", 0L) : 0L;
                if (mapped > 0L) {
                    MAL_TO_ANILIST_CACHE.put(malId, mapped);
                    return mapped;
                }
            }
        } catch (Throwable ignored) {
        }
        return 0L;
    }

    private static List<String> parseProviderList(String html, Pattern blockPattern) {
        List<String> out = new ArrayList<>();
        Matcher blockMatcher = blockPattern.matcher(html);
        if (!blockMatcher.find()) {
            return out;
        }
        Matcher idMatcher = PROV_ID_PATTERN.matcher(blockMatcher.group(1));
        while (idMatcher.find()) {
            String id = idMatcher.group(1);
            if (id != null && !id.trim().isEmpty()) {
                String clean = id.trim();
                if (!out.contains(clean)) {
                    out.add(clean);
                }
            }
        }
        return out;
    }

    private static List<String> orderProviders(List<String> advertised) {
        Set<String> ordered = new LinkedHashSet<>();
        if (advertised.isEmpty()) {
            for (String p : PREFERRED_PROVIDERS) {
                ordered.add(p);
            }
            return new ArrayList<>(ordered);
        }
        for (String p : PREFERRED_PROVIDERS) {
            if (advertised.contains(p)) {
                ordered.add(p);
            }
        }
        ordered.addAll(advertised);
        return new ArrayList<>(ordered);
    }

    private static String findGroup(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) {
            return "CDN";
        }
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
