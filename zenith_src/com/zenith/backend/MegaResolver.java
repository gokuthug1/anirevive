package com.zenith.backend;

import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Resolver for the Anikoto / HiAnime family (`anikototv.to`, `anikototv.bz`, `hianimes.re`,
 * `hianimez.org`). Includes MegaPlay, MegaCloud, and StreamTape extraction.
 *
 * Fixes:
 * - Handles absolute `https://.../watch/...` URLs returned by search (not just relative paths).
 * - Uses shared {@link MegaPlayExtractor} for MegaPlay embeds.
 * - Restricts MegaCloud parsing strictly to `sources` (never scanning `tracks`) and retries
 *   with a fresh key on decryption failure.
 * - Adds StreamTape progressive MP4 fallback extraction.
 */
public final class MegaResolver {
    private static final String[] HOSTS = {
            "https://anikototv.to",
            "https://anikototv.bz",
            "https://hianimes.re",
            "https://hianimez.org"
    };

    private static final String KEYS_URL =
            "https://raw.githubusercontent.com/yogesh-hacker/MegacloudKeys/refs/heads/main/keys.json";
    private static final String DECRYPT_ENDPOINT =
            "https://script.google.com/macros/s/AKfycbxHbYHbrGMXYD2-bC-C43D3njIbU-wGiYQuJL61H4vyy6YVXkybMNNEPJNPPuZrD1gRVA/exec";

    private static final Pattern ITEM_PATTERN =
            Pattern.compile("<a class=\"item\" href=\"([^\"]+)\"([\\s\\S]*?)</a>", Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME_PATTERN =
            Pattern.compile("<div class=\"name d-title\"(?: data-jp=\"([^\"]*)\")?>([^<]*)</div>", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANCHOR_PATTERN =
            Pattern.compile("<a\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern SERVER_TOKEN_PATTERN =
            Pattern.compile("data-type=\"(sub|dub|raw)\"|<li\\b([^>]*)>([\\s\\S]*?)</li>", Pattern.CASE_INSENSITIVE);
    private static final Pattern TRACK_PATTERN =
            Pattern.compile("\\{[^{}]*\"kind\"\\s*:\\s*\"captions\"[^{}]*\\}", Pattern.CASE_INSENSITIVE);
    private static final Pattern SOURCES_BLOCK_PATTERN =
            Pattern.compile("\"sources\"\\s*:\\s*(\\[[\\s\\S]*?\\]|\"[^\"]+\")");
    private static final Pattern FILE_FIELD_PATTERN =
            Pattern.compile("\"file\"\\s*:\\s*\"(.*?)\"");
    private static final Pattern NONCE_48 = Pattern.compile("\\b[a-zA-Z0-9]{48}\\b");
    private static final Pattern NONCE_TRIPLE =
            Pattern.compile("\\b([a-zA-Z0-9]{16})\\b[\\s\\S]*?\\b([a-zA-Z0-9]{16})\\b[\\s\\S]*?\\b([a-zA-Z0-9]{16})\\b");
    private static final Pattern SCRIPT_PATTERN =
            Pattern.compile("<script\\b[^>]*>([\\s\\S]*?)</script>", Pattern.CASE_INSENSITIVE);

    private static final String STREAMTAPE_ORIGIN = "https://streamtape.com";
    private static final String STREAMTAPE_MARKER = "document.getElementById('robotlink')";
    private static final String STREAMTAPE_PREFIX = "document.getElementById('robotlink').innerHTML = '";
    private static final String STREAMTAPE_TOKEN = "+ ('xcd";

    private volatile String cachedMegaKey;

    private static final class Candidate {
        final String watchUrl;
        final String name;
        final int score;

        Candidate(String watchUrl, String name, int score) {
            this.watchUrl = watchUrl;
            this.name = name;
            this.score = score;
        }
    }

    private static final class ServerInfo {
        final String name;
        final String linkId;
        final boolean isDub;

        ServerInfo(String name, String linkId, boolean isDub) {
            this.name = name;
            this.linkId = linkId;
            this.isDub = isDub;
        }
    }

    public ProviderResult resolve(AniListClient.AnimeMeta meta, int episodeNum) {
        ProviderResult result = new ProviderResult();
        if (meta == null || episodeNum <= 0) {
            return result;
        }
        for (String host : HOSTS) {
            try {
                resolveOnHost(host, meta, episodeNum, result);
                if (result.hasAny()) {
                    return result;
                }
            } catch (Throwable ignored) {
            }
        }
        return result;
    }

    private void resolveOnHost(String host, AniListClient.AnimeMeta meta,
                               int episodeNum, ProviderResult result) {
        String searchReferer = host + "/";
        Map<String, String> searchHeaders = ajaxHeaders(searchReferer);
        List<Candidate> candidates = searchCandidates(host, meta, searchHeaders);
        if (candidates.isEmpty()) {
            return;
        }

        int maxCandidates = Math.min(3, candidates.size());
        for (int i = 0; i < maxCandidates; i++) {
            Candidate candidate = candidates.get(i);
            String watchOrigin = originOf(candidate.watchUrl, host);
            String watchReferer = watchOrigin + "/";
            Map<String, String> apiHeaders = ajaxHeaders(watchReferer);

            String watchHtml = HttpUtil.get(candidate.watchUrl, mapOf("Referer", watchReferer), 10000);
            if (watchHtml == null || watchHtml.isEmpty()) {
                continue;
            }
            String animeId = firstGroup(watchHtml, "data-anime-id=\"(\\d+)\"");
            if (animeId == null) {
                animeId = firstGroup(watchHtml, "data-id=\"(\\d+)\"");
            }
            if (animeId == null) {
                continue;
            }

            String epBody = HttpUtil.get(watchOrigin + "/ajax/episode/list/" + animeId, apiHeaders, 10000);
            if (epBody == null) {
                continue;
            }
            String epHtml = HttpUtil.unescapeJson(epBody);
            if (meta.malId > 0L) {
                String siteMal = firstGroup(epHtml, "data-mal=\"(\\d+)\"");
                if (siteMal != null && !siteMal.equals(String.valueOf(meta.malId))) {
                    continue;
                }
            }

            String episodeToken = findEpisodeToken(epHtml, episodeNum);
            if (episodeToken == null) {
                continue;
            }

            String serverBody = HttpUtil.get(
                    watchOrigin + "/ajax/server/list?servers=" + HttpUtil.urlEncode(episodeToken),
                    apiHeaders, 10000);
            if (serverBody == null) {
                continue;
            }
            List<ServerInfo> servers = parseServers(HttpUtil.unescapeJson(serverBody));
            if (servers.isEmpty()) {
                continue;
            }

            for (ServerInfo info : servers) {
                if (!info.isDub && result.sub == null) {
                    ProviderResult.LangStream stream =
                            extractServer(watchOrigin, watchReferer, apiHeaders, info);
                    if (stream != null) {
                        result.addSub(stream);
                    }
                }
            }
            for (ServerInfo info : servers) {
                if (info.isDub && result.dub == null) {
                    ProviderResult.LangStream stream =
                            extractServer(watchOrigin, watchReferer, apiHeaders, info);
                    if (stream != null) {
                        result.addDub(stream);
                    }
                }
            }
            if (result.hasAny()) {
                return;
            }
        }
    }

    private ProviderResult.LangStream extractServer(String hostOrigin, String referer,
                                                    Map<String, String> apiHeaders, ServerInfo info) {
        String body = HttpUtil.get(
                hostOrigin + "/ajax/server?get=" + HttpUtil.urlEncode(info.linkId),
                apiHeaders, 9000);
        if (body == null) {
            return null;
        }
        String unescaped = HttpUtil.unescapeJson(body);
        String embedUrl = HttpUtil.jsonField(unescaped, "url");
        if (embedUrl == null || !embedUrl.startsWith("http")) {
            embedUrl = HttpUtil.jsonField(unescaped, "link");
        }
        if (embedUrl == null || !embedUrl.startsWith("http")) {
            return null;
        }

        String lower = embedUrl.toLowerCase(Locale.US);
        ProviderResult.LangStream stream = null;
        if (lower.contains("megaplay") || lower.contains("/stream/s-")) {
            stream = MegaPlayExtractor.extract(embedUrl, referer, "Mega (Anikoto)", "mega");
        } else if (lower.contains("megacloud") || lower.contains("/e-1/")) {
            stream = extractMegaCloud(embedUrl);
        } else if (lower.contains("streamtape")) {
            stream = extractStreamTape(embedUrl);
        } else if (lower.contains(".m3u8") || lower.contains(".mp4")) {
            stream = new ProviderResult.LangStream(embedUrl, "Mega (Anikoto)", "mega");
            stream.headers.put("Referer", referer);
        }

        if (stream != null) {
            attachSkipData(body, stream);
        }
        return stream;
    }

    private static void attachSkipData(String rawJson, ProviderResult.LangStream stream) {
        try {
            JSONObject root = new JSONObject(rawJson);
            JSONObject result = root.optJSONObject("result");
            if (result == null) {
                return;
            }
            JSONObject skip = result.optJSONObject("skip_data");
            if (skip == null) {
                return;
            }
            if (stream.introStartSec < 0L) {
                long[] intro = HttpUtil.parseRangeObject(skip.optJSONObject("intro"));
                if (intro != null) {
                    stream.introStartSec = intro[0];
                    stream.introEndSec = intro[1];
                }
            }
            if (stream.outroStartSec < 0L) {
                long[] outro = HttpUtil.parseRangeObject(skip.optJSONObject("outro"));
                if (outro != null) {
                    stream.outroStartSec = outro[0];
                    stream.outroEndSec = outro[1];
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private ProviderResult.LangStream extractMegaCloud(String embedUrl) {
        int marker = embedUrl.indexOf("/e-1/");
        if (marker < 0) {
            return null;
        }
        String fileId = embedUrl.substring(marker + 5);
        int qIdx = fileId.indexOf('?');
        if (qIdx >= 0) {
            fileId = fileId.substring(0, qIdx);
        }
        String host = HttpUtil.hostOf(embedUrl);
        if (fileId.isEmpty() || host == null) {
            return null;
        }
        String origin = "https://" + host;
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Accept", "*/*");
        headers.put("X-Requested-With", "XMLHttpRequest");
        headers.put("Referer", origin + "/");
        headers.put("Origin", origin);

        String page = HttpUtil.get(embedUrl, headers, 10000);
        if (page == null) {
            return null;
        }
        String nonce = extractNonce(page);
        if (nonce == null) {
            return null;
        }

        String raw = HttpUtil.get(
                origin + "/embed-2/v3/e-1/getSources?id=" + fileId + "&_k=" + nonce,
                headers, 10000);
        if (raw == null) {
            return null;
        }

        JSONObject parsed = null;
        try {
            parsed = new JSONObject(raw);
        } catch (Throwable ignored) {
        }
        String unescaped = HttpUtil.unescapeJson(raw);
        boolean encrypted = (parsed != null && parsed.optBoolean("encrypted", false))
                || unescaped.contains("\"encrypted\":true");
        List<ProviderResult.Track> tracks = MegaPlayExtractor.parseTracks(parsed, unescaped);
        List<String> sourceFiles = extractMegaCloudSourceFiles(parsed, unescaped);

        for (String rawFile : sourceFiles) {
            String candidate = rawFile.trim();
            if (encrypted && !candidate.contains(".m3u8") && !candidate.contains(".mp4")) {
                candidate = decryptWithRetry(candidate, nonce);
            }
            if (candidate != null && candidate.startsWith("http")
                    && !candidate.endsWith(".vtt") && !candidate.endsWith(".srt")) {
                ProviderResult.LangStream stream =
                        new ProviderResult.LangStream(candidate, "Mega (Anikoto)", "mega");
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
        }
        return null;
    }

    private static List<String> extractMegaCloudSourceFiles(JSONObject parsed, String unescaped) {
        List<String> out = new ArrayList<>();
        if (parsed != null) {
            Object sourcesVal = parsed.opt("sources");
            if (sourcesVal instanceof String) {
                String s = ((String) sourcesVal).trim();
                if (!s.isEmpty()) {
                    out.add(s);
                }
            } else if (sourcesVal instanceof JSONArray) {
                JSONArray arr = (JSONArray) sourcesVal;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.optJSONObject(i);
                    if (obj == null) {
                        continue;
                    }
                    String f = obj.optString("file", "").trim();
                    if (f.isEmpty()) {
                        f = obj.optString("url", "").trim();
                    }
                    if (!f.isEmpty()) {
                        out.add(f);
                    }
                }
            } else if (sourcesVal instanceof JSONObject) {
                JSONObject obj = (JSONObject) sourcesVal;
                String f = obj.optString("file", "").trim();
                if (f.isEmpty()) {
                    f = obj.optString("url", "").trim();
                }
                if (!f.isEmpty()) {
                    out.add(f);
                }
            }
            if (!out.isEmpty()) {
                return out;
            }
        }

        Matcher blockMatcher = SOURCES_BLOCK_PATTERN.matcher(unescaped);
        if (!blockMatcher.find()) {
            return out;
        }
        String block = blockMatcher.group(1);
        if (block.startsWith("\"")) {
            String trimmed = block.substring(1, block.length() - 1).trim();
            if (!trimmed.isEmpty()) {
                out.add(trimmed);
            }
            return out;
        }
        Matcher fileMatcher = FILE_FIELD_PATTERN.matcher(block);
        while (fileMatcher.find()) {
            String f = fileMatcher.group(1);
            if (f != null && !f.isEmpty() && !f.toLowerCase(Locale.US).endsWith(".vtt")) {
                out.add(f);
            }
        }
        return out;
    }

    private String decryptWithRetry(String encryptedData, String nonce) {
        String firstKey = this.cachedMegaKey;
        if (firstKey == null) {
            firstKey = fetchMegaKey();
            this.cachedMegaKey = firstKey;
        }
        if (firstKey == null || firstKey.isEmpty()) {
            return null;
        }
        String decrypted = decryptWithKey(encryptedData, nonce, firstKey);
        if (decrypted != null) {
            return decrypted;
        }
        // Key may have rotated: invalidate cache and retry once.
        this.cachedMegaKey = null;
        String freshKey = fetchMegaKey();
        this.cachedMegaKey = freshKey;
        if (freshKey == null || freshKey.isEmpty() || freshKey.equals(firstKey)) {
            return null;
        }
        return decryptWithKey(encryptedData, nonce, freshKey);
    }

    private String fetchMegaKey() {
        String body = HttpUtil.get(KEYS_URL, null, 8000);
        return body != null ? HttpUtil.jsonField(body, "mega") : null;
    }

    private String decryptWithKey(String encryptedData, String nonce, String key) {
        String url = DECRYPT_ENDPOINT
                + "?encrypted_data=" + HttpUtil.urlEncode(encryptedData)
                + "&nonce=" + HttpUtil.urlEncode(nonce)
                + "&secret=" + HttpUtil.urlEncode(key);
        String body = HttpUtil.get(url, null, 10000);
        if (body == null) {
            return null;
        }
        String unescaped = HttpUtil.unescapeJson(body);
        String file = HttpUtil.jsonField(unescaped, "file");
        return file != null ? file : HttpUtil.jsonField(unescaped, "url");
    }

    private ProviderResult.LangStream extractStreamTape(String url) {
        String embedUrl = url;
        if (!url.startsWith(STREAMTAPE_ORIGIN + "/e/")) {
            String[] parts = url.split("/");
            if (parts.length <= 4 || parts[4].isEmpty()) {
                return null;
            }
            embedUrl = STREAMTAPE_ORIGIN + "/e/" + parts[4];
        }
        Map<String, String> headers = mapOf("Referer", STREAMTAPE_ORIGIN + "/");
        String html = HttpUtil.get(embedUrl, headers, 10000);
        if (html == null) {
            return null;
        }
        Matcher m = SCRIPT_PATTERN.matcher(html);
        String script = null;
        while (m.find()) {
            String candidate = m.group(1);
            if (candidate != null && candidate.contains(STREAMTAPE_MARKER)) {
                script = candidate;
                break;
            }
        }
        if (script == null || !script.contains(STREAMTAPE_PREFIX) || !script.contains(STREAMTAPE_TOKEN)) {
            return null;
        }
        String remainder = script.substring(script.indexOf(STREAMTAPE_PREFIX) + STREAMTAPE_PREFIX.length());
        int firstQuote = remainder.indexOf('\'');
        int tokenIdx = remainder.indexOf(STREAMTAPE_TOKEN);
        if (firstQuote < 0 || tokenIdx < 0) {
            return null;
        }
        String afterToken = remainder.substring(tokenIdx + STREAMTAPE_TOKEN.length());
        int tokenQuote = afterToken.indexOf('\'');
        if (tokenQuote < 0) {
            return null;
        }
        String link = "https:" + remainder.substring(0, firstQuote) + afterToken.substring(0, tokenQuote);
        if (!link.startsWith("http") || !link.contains("get_video")) {
            return null;
        }
        ProviderResult.LangStream stream =
                new ProviderResult.LangStream(link, "Mega (StreamTape)", "mega");
        stream.headers.put("Referer", STREAMTAPE_ORIGIN + "/");
        return stream;
    }

    private static String extractNonce(String page) {
        Matcher m = NONCE_48.matcher(page);
        if (m.find()) {
            return m.group();
        }
        Matcher triple = NONCE_TRIPLE.matcher(page);
        if (triple.find()) {
            return triple.group(1) + triple.group(2) + triple.group(3);
        }
        return null;
    }

    private static List<Candidate> searchCandidates(String host, AniListClient.AnimeMeta meta,
                                                    Map<String, String> headers) {
        List<String> queries = new ArrayList<>();
        addDistinct(queries, meta.title);
        addDistinct(queries, meta.englishTitle);
        addDistinct(queries, meta.romajiTitle);
        addDistinct(queries, meta.nativeTitle);

        LinkedHashMap<String, Candidate> bestByUrl = new LinkedHashMap<>();
        for (String query : queries) {
            String body = HttpUtil.get(
                    host + "/ajax/anime/search?keyword=" + HttpUtil.urlEncode(query),
                    headers, 9000);
            if (body == null) {
                continue;
            }
            Matcher itemMatcher = ITEM_PATTERN.matcher(HttpUtil.unescapeJson(body));
            while (itemMatcher.find()) {
                String watchUrl = normalizeWatchUrl(host, itemMatcher.group(1));
                if (watchUrl == null) {
                    continue;
                }
                Matcher nameMatcher = NAME_PATTERN.matcher(itemMatcher.group(2));
                if (!nameMatcher.find()) {
                    continue;
                }
                String jp = HttpUtil.decodeHtmlEntities(nameMatcher.group(1) != null ? nameMatcher.group(1) : "");
                String title = HttpUtil.decodeHtmlEntities(nameMatcher.group(2) != null ? nameMatcher.group(2) : "").trim();
                int score = scoreOf(query, title, jp);
                Candidate prev = bestByUrl.get(watchUrl);
                if (prev == null || prev.score < score) {
                    bestByUrl.put(watchUrl, new Candidate(watchUrl, title, score));
                }
            }
            boolean exactFound = false;
            for (Candidate c : bestByUrl.values()) {
                if (c.score >= 1000) {
                    exactFound = true;
                    break;
                }
            }
            if (exactFound) {
                break;
            }
        }

        List<Candidate> sorted = new ArrayList<>(bestByUrl.values());
        sorted.sort(new Comparator<Candidate>() {
            @Override
            public int compare(Candidate a, Candidate b) {
                return Integer.compare(b.score, a.score);
            }
        });
        return sorted;
    }

    private static String normalizeWatchUrl(String host, String href) {
        if (href == null) {
            return null;
        }
        String trimmed = href.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed;
        }
        if (trimmed.startsWith("/")) {
            return host + trimmed;
        }
        return host + "/" + trimmed;
    }

    private static String originOf(String url, String fallbackOrigin) {
        try {
            URI uri = URI.create(url);
            if (uri.getScheme() != null && uri.getHost() != null) {
                return uri.getScheme() + "://" + uri.getHost();
            }
        } catch (Throwable ignored) {
        }
        return fallbackOrigin;
    }

    private static String findEpisodeToken(String html, int episodeNum) {
        Matcher m = ANCHOR_PATTERN.matcher(html);
        while (m.find()) {
            String tag = m.group();
            String numStr = firstGroup(tag, "data-num=\"([0-9.]+)\"");
            if (numStr == null) {
                continue;
            }
            try {
                if ((int) Float.parseFloat(numStr) == episodeNum) {
                    String ids = firstGroup(tag, "data-ids=\"([^\"]+)\"");
                    if (ids != null) {
                        return ids;
                    }
                    String ep = firstGroup(tag, "href=\"[^\"]*[?&]ep=(\\d+)");
                    if (ep != null) {
                        return ep;
                    }
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private static List<ServerInfo> parseServers(String html) {
        List<ServerInfo> out = new ArrayList<>();
        Matcher m = SERVER_TOKEN_PATTERN.matcher(html);
        boolean inDub = false;
        while (m.find()) {
            String groupType = m.group(1);
            if (groupType != null && !groupType.isEmpty()) {
                inDub = "dub".equalsIgnoreCase(groupType);
                continue;
            }
            String attrs = m.group(2) != null ? m.group(2) : "";
            String linkId = firstGroup(attrs, "data-link-id=\"([^\"]+)\"");
            if (linkId == null) {
                linkId = firstGroup(attrs, "data-id=\"([^\"]+)\"");
            }
            if (linkId == null) {
                continue;
            }
            String inlineType = firstGroup(attrs, "(?i)data-type=\"(sub|dub)\"");
            boolean isDub = inlineType != null ? "dub".equalsIgnoreCase(inlineType) : inDub;
            String label = m.group(3) != null ? m.group(3).replaceAll("<[^>]*>", "").trim() : "Server";
            out.add(new ServerInfo(label.isEmpty() ? "Server" : label, linkId, isDub));
        }
        return out;
    }

    private static int scoreOf(String query, String title, String jp) {
        Set<String> queryTokens = tokensOf(query);
        if (queryTokens.isEmpty()) {
            return 0;
        }
        String queryNorm = normalize(query);
        int best = 0;
        String[] candidates = {title, jp};
        for (String candidate : candidates) {
            if (candidate == null || candidate.trim().isEmpty()) {
                continue;
            }
            Set<String> candTokens = tokensOf(candidate);
            if (candTokens.isEmpty()) {
                continue;
            }
            int overlap = 0;
            for (String token : queryTokens) {
                if (candTokens.contains(token)) {
                    overlap++;
                }
            }
            if (overlap == 0) {
                continue;
            }
            int score = (int) ((overlap * 500.0) / queryTokens.size());
            if (normalize(candidate).equals(queryNorm)) {
                score += 1000;
            }
            if (score > best) {
                best = score;
            }
        }
        return best;
    }

    private static Set<String> tokensOf(String text) {
        Set<String> tokens = new LinkedHashSet<>();
        for (String part : HttpUtil.decodeHtmlEntities(text).toLowerCase(Locale.US).split("[^a-z0-9]+")) {
            if (part.length() >= 2) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private static String normalize(String text) {
        return HttpUtil.decodeHtmlEntities(text).toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
    }

    private static String firstGroup(String input, String regex) {
        Matcher m = Pattern.compile(regex).matcher(input);
        return m.find() ? m.group(1) : null;
    }

    private static Map<String, String> ajaxHeaders(String referer) {
        Map<String, String> map = new HashMap<>();
        map.put("X-Requested-With", "XMLHttpRequest");
        map.put("Referer", referer);
        return map;
    }

    private static Map<String, String> mapOf(String key, String value) {
        Map<String, String> map = new HashMap<>();
        map.put(key, value);
        return map;
    }

    private static void addDistinct(List<String> list, String value) {
        if (value == null) {
            return;
        }
        String trimmed = value.trim();
        if (!trimmed.isEmpty() && !list.contains(trimmed)) {
            list.add(trimmed);
        }
    }

    /** Kept package-visible (and public-equivalent) for AniEmbedResolver & ZenithPlayerHelper. */
    public static String shortLangCode(String lang) {
        if (lang == null) {
            return "en";
        }
        String s = lang.toLowerCase(Locale.US).trim();
        if (s.startsWith("eng") || s.equals("en")) return "en";
        if (s.startsWith("spa") || s.equals("es") || s.contains("espa")) return "es";
        if (s.startsWith("por") || s.equals("pt")) return "pt";
        if (s.startsWith("fre") || s.startsWith("fra") || s.equals("fr")) return "fr";
        if (s.startsWith("ger") || s.startsWith("deu") || s.equals("de")) return "de";
        if (s.startsWith("ita") || s.equals("it")) return "it";
        if (s.startsWith("ara") || s.equals("ar")) return "ar";
        if (s.startsWith("ind") || s.equals("id")) return "id";
        if (s.startsWith("rus") || s.equals("ru")) return "ru";
        if (s.startsWith("jap") || s.startsWith("jpn") || s.equals("ja")) return "ja";
        if (s.startsWith("chi") || s.startsWith("zho") || s.equals("zh")) return "zh";
        if (s.startsWith("kor") || s.equals("ko")) return "ko";
        if (s.startsWith("vie") || s.equals("vi")) return "vi";
        if (s.startsWith("tha") || s.equals("th")) return "th";
        if (s.startsWith("tur") || s.equals("tr")) return "tr";
        if (s.startsWith("pol") || s.equals("pl")) return "pl";
        return s.length() >= 2 ? s.substring(0, 2) : "en";
    }
}
