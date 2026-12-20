package com.zenith.backend;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Coordinates all working direct stream resolvers in parallel:
 * 1. {@link AniEmbedResolver} (multi-CDN: Yuki, Zuna, Sora, Nero)
 * 2. {@link MegaPlayDirectResolver} (direct AniList/MAL ID lookup)
 * 3. {@link MegaResolver} (Anikoto/HiAnime + MegaCloud + StreamTape)
 * 4. {@link AnimeGGResolver} (direct progressive MP4)
 *
 * AllAnime is intentionally excluded because its episode endpoint currently returns NEED_CAPTCHA.
 * Sorts results so the user's chosen Default Server in Player Settings appears first (index 0),
 * which AniLab automatically selects for playback while keeping every other server in the list.
 */
public final class ZenithStreamResolver {
    private static final long EP_CACHE_TTL_MS = 180000L;
    private static final long RESOLVER_DEADLINE_MS = 14000L;

    private static volatile ZenithStreamResolver activeInstance;

    private final AniListClient aniList;
    private final AniEmbedResolver aniEmbedResolver = new AniEmbedResolver();
    private final MegaPlayDirectResolver megaPlayDirectResolver = new MegaPlayDirectResolver();
    private final MegaResolver megaResolver = new MegaResolver();
    private final AnimeGGResolver animeGGResolver = new AnimeGGResolver();

    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final ConcurrentHashMap<Long, CachedEp> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> urlServerNames = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Map<String, String>> urlHeaders = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Map<String, String>> hostHeaders = new ConcurrentHashMap<>();
    private volatile Map<String, String> lastStreamHeaders = Collections.emptyMap();

    private static final class CachedEp {
        final String json;
        final String defaultServerUsed;
        final long expiresAt;

        CachedEp(String json, String defaultServerUsed, long expiresAt) {
            this.json = json;
            this.defaultServerUsed = defaultServerUsed;
            this.expiresAt = expiresAt;
        }
    }

    public ZenithStreamResolver(AniListClient aniListClient) {
        this.aniList = aniListClient;
        activeInstance = this;
    }

    /** Called by {@link ZenithPlayerHelper#setDefaultServer} so the next play applies immediately. */
    public static void clearActiveCache() {
        ZenithStreamResolver inst = activeInstance;
        if (inst != null) {
            inst.cache.clear();
        }
    }

    public String getServerName(String url, String fallback) {
        if (url != null) {
            String mapped = this.urlServerNames.get(url);
            if (mapped != null && !mapped.isEmpty()) {
                return mapped;
            }
        }
        return fallback;
    }

    public void associateHeaders(String url, Map<String, String> headers) {
        if (url == null || url.isEmpty() || headers == null || headers.isEmpty()) {
            return;
        }
        Map<String, String> copy = Collections.unmodifiableMap(new LinkedHashMap<>(headers));
        this.urlHeaders.put(url, copy);
        String host = HttpUtil.hostOf(url);
        if (host != null && !host.isEmpty()) {
            this.hostHeaders.put(host, copy);
        }
        this.lastStreamHeaders = copy;
    }

    public Map<String, String> getHeadersForUrl(String url, Map<String, String> fallback) {
        if (url != null) {
            Map<String, String> exact = this.urlHeaders.get(url);
            if (exact != null && !exact.isEmpty()) {
                return exact;
            }
            String host = HttpUtil.hostOf(url);
            if (host != null) {
                Map<String, String> byHost = this.hostHeaders.get(host);
                if (byHost != null && !byHost.isEmpty()) {
                    return byHost;
                }
            }
        }
        if ((fallback == null || fallback.isEmpty()) && !this.lastStreamHeaders.isEmpty()) {
            return this.lastStreamHeaders;
        }
        return fallback;
    }

    public ZenithLocalStore.ApiReply resolveEpisode(long episodeId) {
        final String defaultServer = ZenithPlayerHelper.getActiveDefaultServer();
        long now = System.currentTimeMillis();
        CachedEp cached = this.cache.get(episodeId);
        if (cached != null && cached.expiresAt > now
                && defaultServer.equals(cached.defaultServerUsed)) {
            return ZenithLocalStore.ApiReply.ok(cached.json);
        }

        final long movieId = AniListClient.movieIdFromEpisodeId(episodeId);
        final int epNum = AniListClient.epNumFromEpisodeId(episodeId);
        final AniListClient.AnimeMeta meta = this.aniList.getOrFetchMeta(movieId);
        final long malId = meta != null ? meta.malId : 0L;

        Future<ProviderResult> aniEmbedFuture = this.pool.submit(new Callable<ProviderResult>() {
            @Override
            public ProviderResult call() {
                return aniEmbedResolver.resolve(movieId, malId, epNum);
            }
        });
        Future<ProviderResult> megaPlayFuture = this.pool.submit(new Callable<ProviderResult>() {
            @Override
            public ProviderResult call() {
                return megaPlayDirectResolver.resolve(movieId, malId, epNum);
            }
        });
        Future<ProviderResult> megaFuture = this.pool.submit(new Callable<ProviderResult>() {
            @Override
            public ProviderResult call() {
                return megaResolver.resolve(meta, epNum);
            }
        });
        Future<ProviderResult> animeGGFuture = this.pool.submit(new Callable<ProviderResult>() {
            @Override
            public ProviderResult call() {
                return animeGGResolver.resolve(meta, epNum);
            }
        });

        List<ProviderResult.LangStream> rawSubs = new ArrayList<>();
        List<ProviderResult.LangStream> rawDubs = new ArrayList<>();

        long deadlineMs = System.currentTimeMillis() + RESOLVER_DEADLINE_MS;
        collectStreams(safeGet(aniEmbedFuture, deadlineMs), rawSubs, rawDubs);
        collectStreams(safeGet(megaPlayFuture, deadlineMs), rawSubs, rawDubs);
        collectStreams(safeGet(megaFuture, deadlineMs), rawSubs, rawDubs);
        collectStreams(safeGet(animeGGFuture, deadlineMs), rawSubs, rawDubs);

        List<ProviderResult.LangStream> subs = orderAndDedupe(rawSubs, defaultServer);
        List<ProviderResult.LangStream> dubs = orderAndDedupe(rawDubs, defaultServer);

        if (subs.isEmpty() && dubs.isEmpty()) {
            return ZenithLocalStore.ApiReply.error(400,
                    "No playable streams found for Episode " + epNum);
        }

        try {
            String json = buildEpisodeDetailJson(episodeId, movieId, epNum, meta, subs, dubs);
            this.cache.put(episodeId,
                    new CachedEp(json, defaultServer, System.currentTimeMillis() + EP_CACHE_TTL_MS));
            return ZenithLocalStore.ApiReply.ok(json);
        } catch (Throwable ignored) {
            return ZenithLocalStore.ApiReply.error(400, "Failed to prepare episode stream");
        }
    }

    private static void collectStreams(ProviderResult result,
                                       List<ProviderResult.LangStream> subs,
                                       List<ProviderResult.LangStream> dubs) {
        if (result == null) {
            return;
        }
        if (!result.subs.isEmpty()) {
            subs.addAll(result.subs);
        } else if (result.sub != null) {
            subs.add(result.sub);
        }
        if (!result.dubs.isEmpty()) {
            dubs.addAll(result.dubs);
        } else if (result.dub != null) {
            dubs.add(result.dub);
        }
    }

    private static List<ProviderResult.LangStream> orderAndDedupe(
            List<ProviderResult.LangStream> input, final String defaultServer) {
        if (input.isEmpty()) {
            return input;
        }
        List<ProviderResult.LangStream> sorted = new ArrayList<>(input);
        sorted.sort(new Comparator<ProviderResult.LangStream>() {
            @Override
            public int compare(ProviderResult.LangStream a, ProviderResult.LangStream b) {
                return Integer.compare(priorityOf(a, defaultServer), priorityOf(b, defaultServer));
            }
        });

        List<ProviderResult.LangStream> deduped = new ArrayList<>();
        Set<String> seenUrls = new LinkedHashSet<>();
        Set<String> seenNames = new LinkedHashSet<>();
        for (ProviderResult.LangStream stream : sorted) {
            if (stream.url == null || stream.url.isEmpty() || !seenUrls.add(stream.url)) {
                continue;
            }
            String name = stream.serverName != null && !stream.serverName.isEmpty()
                    ? stream.serverName : "Server";
            String uniqueName = name;
            int suffix = 2;
            while (!seenNames.add(uniqueName)) {
                uniqueName = name + " (" + suffix + ")";
                suffix++;
            }
            if (!uniqueName.equals(stream.serverName)) {
                ProviderResult.LangStream renamed =
                        new ProviderResult.LangStream(stream.url, uniqueName, stream.providerId);
                renamed.headers.putAll(stream.headers);
                renamed.subtitles.addAll(stream.subtitles);
                renamed.introStartSec = stream.introStartSec;
                renamed.introEndSec = stream.introEndSec;
                renamed.outroStartSec = stream.outroStartSec;
                renamed.outroEndSec = stream.outroEndSec;
                deduped.add(renamed);
            } else {
                deduped.add(stream);
            }
        }
        return deduped;
    }

    private static int priorityOf(ProviderResult.LangStream stream, String defaultServer) {
        String id = stream.providerId != null ? stream.providerId.toLowerCase(Locale.US) : "";
        String pref = defaultServer != null ? defaultServer.toLowerCase(Locale.US) : "auto";
        if (!"auto".equals(pref) && !pref.isEmpty()) {
            if (id.equals(pref) || ("aniembed_direct".equals(pref) && id.startsWith("aniembed_"))) {
                return 0;
            }
        }
        if ("aniembed_yuki".equals(id)) return 10;
        if ("megaplay".equals(id)) return 20;
        if ("aniembed_zuna".equals(id)) return 30;
        if ("aniembed_sora".equals(id)) return 40;
        if ("aniembed_nero".equals(id)) return 50;
        if (id.startsWith("aniembed_")) return 60;
        if ("mega".equals(id)) return 70;
        if ("animegg".equals(id)) return 80;
        return 100;
    }

    private ProviderResult safeGet(Future<ProviderResult> future, long deadlineMs) {
        long remainingMs = Math.max(1L, deadlineMs - System.currentTimeMillis());
        try {
            return future.get(remainingMs, TimeUnit.MILLISECONDS);
        } catch (Throwable ignored) {
            future.cancel(true);
            return null;
        }
    }

    private String buildEpisodeDetailJson(long episodeId, long movieId, int epNum,
                                          AniListClient.AnimeMeta meta,
                                          List<ProviderResult.LangStream> subs,
                                          List<ProviderResult.LangStream> dubs) throws JSONException {
        JSONArray subUrls = new JSONArray();
        JSONArray dubUrls = new JSONArray();
        for (ProviderResult.LangStream s : subs) {
            registerStreamMeta(s);
            subUrls.put(s.url);
        }
        for (ProviderResult.LangStream s : dubs) {
            registerStreamMeta(s);
            dubUrls.put(s.url);
        }

        JSONObject dataStream = new JSONObject();
        dataStream.put("sub", subUrls);
        dataStream.put("dub", dubUrls);

        List<ProviderResult.Track> allTracks = new ArrayList<>();
        for (ProviderResult.LangStream s : subs) {
            allTracks.addAll(s.subtitles);
        }
        for (ProviderResult.LangStream s : dubs) {
            allTracks.addAll(s.subtitles);
        }

        List<ProviderResult.Track> englishTracks = new ArrayList<>();
        List<ProviderResult.Track> otherTracks = new ArrayList<>();
        Set<String> seenTrackUrls = new LinkedHashSet<>();
        for (ProviderResult.Track track : allTracks) {
            if (!HttpUtil.isValidSubtitleTrack(track.url, track.label, "captions")) {
                continue;
            }
            if (!seenTrackUrls.add(track.url)) {
                continue;
            }
            if ("en".equalsIgnoreCase(track.langCode)
                    || track.label.toLowerCase(Locale.US).contains("english")) {
                englishTracks.add(track);
            } else {
                otherTracks.add(track);
            }
        }

        List<ProviderResult.Track> orderedTracks = new ArrayList<>(englishTracks);
        orderedTracks.addAll(otherTracks);
        JSONArray subsJson = new JSONArray();
        long trackId = 1L;
        for (ProviderResult.Track track : orderedTracks) {
            JSONObject obj = new JSONObject();
            obj.put("id", trackId++);
            obj.put("lang_name", track.label);
            obj.put("lang_code", track.langCode);
            obj.put("path", track.url);
            subsJson.put(obj);
            if (subsJson.length() >= 25) {
                break;
            }
        }

        JSONArray headersJson = new JSONArray();
        ProviderResult.LangStream primary = !subs.isEmpty() ? subs.get(0) : dubs.get(0);
        for (Map.Entry<String, String> entry : primary.headers.entrySet()) {
            JSONObject hdr = new JSONObject();
            hdr.put("key", entry.getKey());
            hdr.put("value", entry.getValue());
            headersJson.put(hdr);
        }

        JSONObject detail = new JSONObject();
        detail.put("id", episodeId);
        detail.put("movie_id", movieId);
        detail.put("movie_mal_id", meta != null ? meta.malId : 0L);
        detail.put("number", epNum);
        detail.put("name", "Episode " + epNum);
        detail.put("name_english", meta != null ? meta.englishTitle : "Episode " + epNum);
        detail.put("name_japanese", meta != null ? meta.nativeTitle : "");
        String slug = meta != null ? HttpUtil.slugify(meta.title) : "anime";
        detail.put("slug", slug + "-episode-" + epNum);
        detail.put("slug_english", slug + "-episode-" + epNum);
        detail.put("overview", "");
        detail.put("aired", "");
        detail.put("is_filler", 0);
        detail.put("publish", 1);
        long nowSec = System.currentTimeMillis() / 1000L;
        detail.put("created_at", nowSec);
        detail.put("updated_at", nowSec);
        detail.put("dataStream", dataStream);
        detail.put("subs", subsJson);
        detail.put("headers", headersJson);
        detail.put("sub_intro", extractTimePair(subs, true));
        detail.put("sub_outro", extractTimePair(subs, false));
        detail.put("dub_intro", extractTimePair(dubs, true));
        detail.put("dub_outro", extractTimePair(dubs, false));
        return ZenithLocalStore.wrapSuccess(detail);
    }

    private void registerStreamMeta(ProviderResult.LangStream stream) {
        if (stream.url == null || stream.url.isEmpty()) {
            return;
        }
        this.urlServerNames.put(stream.url, stream.serverName);
        if (!stream.headers.isEmpty()) {
            associateHeaders(stream.url, stream.headers);
        } else {
            Map<String, String> fallback = new LinkedHashMap<>();
            fallback.put("User-Agent", HttpUtil.DEFAULT_UA);
            associateHeaders(stream.url, fallback);
        }
    }

    private static JSONArray extractTimePair(List<ProviderResult.LangStream> streams, boolean isIntro) {
        for (ProviderResult.LangStream stream : streams) {
            long start = isIntro ? stream.introStartSec : stream.outroStartSec;
            long end = isIntro ? stream.introEndSec : stream.outroEndSec;
            if (start >= 0L && end > start) {
                JSONArray pair = new JSONArray();
                pair.put(HttpUtil.formatTimeHms(start));
                pair.put(HttpUtil.formatTimeHms(end));
                return pair;
            }
        }
        return new JSONArray();
    }
}
