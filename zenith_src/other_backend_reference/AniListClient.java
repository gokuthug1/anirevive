package com.zenith.backend;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes2.dex */
public final class AniListClient {
    private static final long CACHE_TTL_MS = 300000;
    private static final String ENDPOINT = "https://graphql.anilist.co";
    private static final long EPISODE_ID_MULTIPLIER = 100000;
    private static final String MEDIA_FIELDS = "id idMal title { romaji english native } synonyms coverImage { large extraLarge } bannerImage description(asHtml: false) averageScore status episodes season seasonYear format isAdult genres nextAiringEpisode { airingAt timeUntilAiring episode }";
    private final ZenithLocalStore store;
    private static final Map<Long, String> ID_TO_GENRE = new LinkedHashMap();
    private static final Map<String, Long> GENRE_TO_ID = new HashMap();
    private final ConcurrentHashMap<String, CacheEntry> responseCache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, AnimeMeta> metaMap = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, Long> malToAniList = new ConcurrentHashMap<>();

    public static final class AnimeMeta {
        public final int airedEpisodes;
        public final String bannerUrl;
        public final String englishTitle;
        public final String format;
        public final long id;
        public final long malId;
        public final String nativeTitle;
        public final String romajiTitle;
        public final String status;
        public final String title;
        public final int totalEpisodes;

        public AnimeMeta(long j, long j4, String str, String str2, String str3, String str4, int i9, int i10, String str5, String str6, String str7) {
            this.id = j;
            this.malId = j4;
            this.title = str;
            this.romajiTitle = str2;
            this.englishTitle = str3;
            this.nativeTitle = str4;
            this.totalEpisodes = i9;
            this.airedEpisodes = i10;
            this.status = str5;
            this.format = str6;
            this.bannerUrl = str7;
        }
    }

    private static final class CacheEntry {
        final String data;
        final long expiresAt;

        CacheEntry(String str, long j) {
            this.data = str;
            this.expiresAt = j;
        }
    }

    static {
        String[] strArr = {"Action", "Adventure", "Comedy", "Drama", "Ecchi", "Fantasy", "Horror", "Mahou Shoujo", "Mecha", "Music", "Mystery", "Psychological", "Romance", "Sci-Fi", "Slice of Life", "Sports", "Supernatural", "Thriller"};
        for (int i9 = 0; i9 < 18; i9++) {
            long j = ((long) i9) + 1;
            ID_TO_GENRE.put(Long.valueOf(j), strArr[i9]);
            GENRE_TO_ID.put(strArr[i9].toLowerCase(Locale.US), Long.valueOf(j));
        }
    }

    public AniListClient(ZenithLocalStore zenithLocalStore) {
        this.store = zenithLocalStore;
    }

    public static long encodeEpisodeId(long j, int i9) {
        return (j * EPISODE_ID_MULTIPLIER) + ((long) Math.max(1, i9));
    }

    public static long movieIdFromEpisodeId(long j) {
        return j > EPISODE_ID_MULTIPLIER ? j / EPISODE_ID_MULTIPLIER : j;
    }

    public static int epNumFromEpisodeId(long j) {
        int i9;
        if (j > EPISODE_ID_MULTIPLIER && (i9 = (int) (j % EPISODE_ID_MULTIPLIER)) > 0) {
            return i9;
        }
        return 1;
    }

    public AnimeMeta getOrFetchMeta(long j) {
        AnimeMeta animeMeta = this.metaMap.get(Long.valueOf(j));
        if (animeMeta != null) {
            return animeMeta;
        }
        getMovieDetailJson(j);
        AnimeMeta animeMeta2 = this.metaMap.get(Long.valueOf(j));
        if (animeMeta2 != null) {
            return animeMeta2;
        }
        JSONObject cachedMovieJson = this.store.getCachedMovieJson(j);
        if (cachedMovieJson != null) {
            String strOptString = cachedMovieJson.optString("name", "");
            String strOptString2 = cachedMovieJson.optString("name_english", strOptString);
            String strOptString3 = cachedMovieJson.optString("name_japanese", "");
            int iOptInt = cachedMovieJson.optInt("total_episodes", 1);
            AnimeMeta animeMeta3 = new AnimeMeta(j, 0L, strOptString, strOptString, strOptString2, strOptString3, Math.max(1, iOptInt), Math.max(1, cachedMovieJson.optInt("latest_episode", Math.max(1, iOptInt))), "FINISHED", cachedMovieJson.optInt("type", 2) == 1 ? "MOVIE" : "TV", cachedMovieJson.optString("poster_url", ""));
            this.metaMap.put(Long.valueOf(j), animeMeta3);
            return animeMeta3;
        }
        return null;
    }

    public String getAllSettingsJson() throws JSONException {
        JSONObject jSONObject = new JSONObject();
        JSONObject jSONObject2 = new JSONObject();
        jSONObject2.put("allow", 1);
        jSONObject2.put("deeplink", JSONObject.NULL);
        jSONObject2.put("url_download", JSONObject.NULL);
        jSONObject.put("download", jSONObject2);
        JSONObject jSONObject3 = new JSONObject();
        JSONArray jSONArray = new JSONArray();
        jSONArray.put(filterConfig("All", null));
        jSONArray.put(filterConfig("Airing", "1"));
        jSONArray.put(filterConfig("Completed", "2"));
        jSONArray.put(filterConfig("Upcoming", "3"));
        jSONObject3.put("airingStatus", jSONArray);
        JSONArray jSONArray2 = new JSONArray();
        jSONArray2.put(filterConfig("All", null));
        jSONArray2.put(filterConfig("Movie", "1"));
        jSONArray2.put(filterConfig("TV Series", "2"));
        jSONObject3.put("types", jSONArray2);
        JSONArray jSONArray3 = new JSONArray();
        jSONArray3.put(filterConfig("Most Popular", "popular"));
        jSONArray3.put(filterConfig("Trending Now", "trending"));
        jSONArray3.put(filterConfig("Top Rated", "score"));
        jSONArray3.put(filterConfig("Latest Release", "newest"));
        jSONArray3.put(filterConfig("Title A-Z", "title"));
        jSONObject3.put("order", jSONArray3);
        jSONObject3.put("orderDefault", "popular");
        jSONObject.put("movieConfig", jSONObject3);
        JSONObject jSONObject4 = new JSONObject();
        jSONObject4.put("like", 1);
        JSONObject jSONObject5 = new JSONObject();
        jSONObject5.put("commentVoteTypes", jSONObject4);
        jSONObject.put("commentConfig", jSONObject5);
        JSONObject jSONObject6 = new JSONObject();
        jSONObject6.put("website", "https://anilist.co");
        jSONObject6.put("twitter", "");
        jSONObject6.put("telegram", "");
        jSONObject.put("contactUs", jSONObject6);
        JSONObject jSONObject7 = new JSONObject();
        jSONObject7.put("host_name", "");
        jSONObject7.put("timeout", 15000L);
        JSONArray jSONArray4 = new JSONArray();
        jSONArray4.put(1);
        jSONArray4.put(2);
        jSONObject7.put("server_list", jSONArray4);
        jSONObject.put("srcConfig", jSONObject7);
        JSONObject jSONObject8 = new JSONObject();
        jSONObject8.put("allowed", false);
        jSONObject8.put("percent_show", 0);
        jSONObject8.put("force", 0);
        jSONObject8.put("players", new JSONArray());
        jSONObject.put("player", jSONObject8);
        jSONObject.put("app_token", "");
        jSONObject.put("client_id", "");
        return ZenithLocalStore.wrapSuccess(jSONObject);
    }

    private static JSONObject filterConfig(String str, String str2) throws JSONException {
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("title", str);
        Object obj = str2;
        if (str2 == null) {
            obj = JSONObject.NULL;
        }
        jSONObject.put("value", obj);
        return jSONObject;
    }

    public String getGenresJson() throws JSONException {
        JSONArray jSONArray = new JSONArray();
        for (Map.Entry<Long, String> entry : ID_TO_GENRE.entrySet()) {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("id", entry.getKey());
            jSONObject.put("name", entry.getValue());
            jSONObject.put("slug", HttpUtil.slugify(entry.getValue()));
            jSONObject.put("publish", 1);
            jSONArray.put(jSONObject);
        }
        JSONObject jSONObject2 = new JSONObject();
        jSONObject2.put("genres", jSONArray);
        return ZenithLocalStore.wrapSuccess(jSONObject2);
    }

    /* JADX WARN: Unreachable blocks removed: 2, instructions: 2 */
    public String getHomeJson() {
        try {
            JSONArray jSONArrayFetchMediaPage = fetchMediaPage("TRENDING", 1, 15, null, null, null, null);
            try {
                JSONArray jSONArrayFetchMediaPage2 = fetchMediaPage("POPULAR", 1, 15, null, null, null, null);
                JSONArray jSONArrayFetchMediaPage3 = fetchMediaPage("SCORE", 1, 15, null, null, null, null);
                JSONArray jSONArrayFetchMediaPage4 = fetchMediaPage("AIRING", 1, 15, null, "RELEASING", null, null);
                JSONArray jSONArrayFetchMediaPage5 = fetchMediaPage("MOVIES", 1, 15, "MOVIE", null, null, null);
                JSONArray jSONArray = new JSONArray();
                for (int i9 = 0; i9 < Math.min(8, jSONArrayFetchMediaPage.length()); i9++) {
                    jSONArray.put(decorateCopy(jSONArrayFetchMediaPage.getJSONObject(i9)));
                }
                JSONArray jSONArray2 = new JSONArray();
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("id", "spotlight");
                jSONObject.put("title", "Spotlight");
                jSONObject.put("type", 1);
                jSONObject.put("data", jSONArray);
                jSONObject.put("filter", new JSONArray());
                jSONArray2.put(jSONObject);
                JSONArray jSONArrayBuildContinueWatchRows = this.store.buildContinueWatchRows(1, 20, this);
                if (jSONArrayBuildContinueWatchRows.length() > 0) {
                    JSONObject jSONObject2 = new JSONObject();
                    jSONObject2.put("id", "continue_watch");
                    jSONObject2.put("title", "Continue Watching");
                    jSONObject2.put("type", 4);
                    jSONObject2.put("continue-watch", jSONArrayBuildContinueWatchRows);
                    jSONArray2.put(jSONObject2);
                }
                jSONArray2.put(homeMovieSection("trending", "Trending Now", 3, jSONArrayFetchMediaPage));
                jSONArray2.put(homeMovieSection("airing", "Currently Airing", 2, jSONArrayFetchMediaPage4));
                jSONArray2.put(homeMovieSection("popular", "Most Popular", 2, jSONArrayFetchMediaPage2));
                jSONArray2.put(homeMovieSection("top_rated", "Top Rated", 2, jSONArrayFetchMediaPage3));
                jSONArray2.put(homeMovieSection("movies", "Anime Movies", 2, jSONArrayFetchMediaPage5));
                return ZenithLocalStore.wrapSuccess(jSONArray2);
            } catch (Throwable th) {
                return ZenithLocalStore.wrapSuccess(new JSONArray());
            }
        } catch (Throwable th2) {
            return ZenithLocalStore.wrapSuccess(new JSONArray());
        }
    }

    private JSONObject homeMovieSection(String str, String str2, int i9, JSONArray jSONArray) throws JSONException {
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("id", str);
        jSONObject.put("title", str2);
        jSONObject.put("type", i9);
        JSONArray jSONArray2 = new JSONArray();
        for (int i10 = 0; i10 < jSONArray.length(); i10++) {
            jSONArray2.put(decorateCopy(jSONArray.getJSONObject(i10)));
        }
        jSONObject.put("data", jSONArray2);
        jSONObject.put("filter", new JSONArray());
        return jSONObject;
    }

    public String getMovieListByIdJson(String str, int i9, int i10) {
        String str2;
        String str3;
        String str4;
        int iMax = Math.max(1, i9);
        int iMax2 = Math.max(1, Math.min(30, i10));
        String lowerCase = str != null ? str.toLowerCase(Locale.US) : "trending";
        if (lowerCase.contains("trend") || lowerCase.contains("spotlight")) {
            str2 = "TRENDING";
            str3 = null;
            str4 = null;
        } else if (lowerCase.contains("top") || lowerCase.contains("rate") || lowerCase.contains("score")) {
            str2 = "SCORE";
            str3 = null;
            str4 = null;
        } else if (lowerCase.contains("air")) {
            str2 = "AIRING";
            str3 = null;
            str4 = "RELEASING";
        } else if (lowerCase.contains("movie")) {
            str2 = "MOVIES";
            str4 = null;
            str3 = "MOVIE";
        } else if (lowerCase.contains("new") || lowerCase.contains("latest")) {
            str2 = "NEWEST";
            str3 = null;
            str4 = null;
        } else {
            str2 = "POPULAR";
            str3 = null;
            str4 = null;
        }
        return queryPagedMovies("list:" + lowerCase + ":" + iMax + ":" + iMax2, iMax, iMax2, str2, str3, str4, null, null);
    }

    public String getLatestJson(int i9) {
        int iMax = Math.max(1, Math.min(30, i9));
        return queryPagedMovies("latest:" + iMax, 1, iMax, "AIRING", null, "RELEASING", null, null);
    }

    public String getSearchJson(int i9, String str, int i10) {
        int iMax = Math.max(1, i9);
        int iMax2 = Math.max(1, Math.min(30, i10));
        String strTrim = str != null ? str.trim() : "";
        String str2 = "search:" + strTrim + ":" + iMax + ":" + iMax2;
        if (strTrim.isEmpty()) {
            strTrim = null;
        }
        return queryPagedMovies(str2, iMax, iMax2, "POPULAR", null, null, null, strTrim);
    }

    public String getCategoryJson(List<Long> list, int i9, int i10) {
        int iMax = Math.max(1, i9);
        int iMax2 = Math.max(1, Math.min(30, i10));
        List<String> listResolveGenreNames = resolveGenreNames(list);
        return queryPagedMovies("cat:" + listResolveGenreNames + ":" + iMax + ":" + iMax2, iMax, iMax2, "POPULAR", null, null, listResolveGenreNames, null);
    }

    /* JADX WARN: Code duplicated, block: B:10:0x002a  */
    /* JADX WARN: Code duplicated, block: B:22:0x004d  */
    /* JADX WARN: Code duplicated, block: B:47:0x00a9  */
    public String getFilterJson(int i9, Integer num, Integer num2, String str, List<Long> list, int i10) {
        String str2;
        String str3;
        String str4;
        int iMax = Math.max(1, i9);
        int iMax2 = Math.max(1, Math.min(30, i10));
        if (num != null) {
            if (num.intValue() == 1) {
                str2 = "MOVIE";
            } else if (num.intValue() == 2) {
                str2 = "TV";
            } else {
                str2 = null;
            }
        } else {
            str2 = null;
        }
        if (num2 != null) {
            if (num2.intValue() == 1) {
                str3 = "RELEASING";
            } else if (num2.intValue() == 2) {
                str3 = "FINISHED";
            } else if (num2.intValue() == 3) {
                str3 = "NOT_YET_RELEASED";
            } else {
                str3 = null;
            }
        } else {
            str3 = null;
        }
        if (str != null) {
            String lowerCase = str.toLowerCase(Locale.US);
            if (lowerCase.contains("trend")) {
                str4 = "TRENDING";
            } else if (lowerCase.contains("score") || lowerCase.contains("rate")) {
                str4 = "SCORE";
            } else if (lowerCase.contains("new") || lowerCase.contains("release") || lowerCase.contains("update")) {
                str4 = "NEWEST";
            } else if (lowerCase.contains("title") || lowerCase.contains("az")) {
                str4 = "TITLE";
            } else {
                str4 = "POPULAR";
            }
        } else {
            str4 = "POPULAR";
        }
        List<String> listResolveGenreNames = resolveGenreNames(list);
        return queryPagedMovies("filter:" + iMax + ":" + str2 + ":" + str3 + ":" + str4 + ":" + listResolveGenreNames, iMax, iMax2, str4, str2, str3, listResolveGenreNames, null);
    }

    private List<String> resolveGenreNames(List<Long> list) {
        String str;
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        ArrayList arrayList = new ArrayList();
        for (Long l9 : list) {
            if (l9 != null && (str = ID_TO_GENRE.get(l9)) != null) {
                arrayList.add(str);
            }
        }
        return arrayList;
    }

    public String getMovieDetailJson(long j) {
        if (j <= 0) {
            return ZenithLocalStore.errorJson(400, "Invalid anime id");
        }
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("id", j);
            String strPostGraphqlCached = postGraphqlCached("detail:" + j, "query ($id: Int) { Media(id: $id, type: ANIME) { id idMal title { romaji english native } synonyms coverImage { large extraLarge } bannerImage description(asHtml: false) averageScore status episodes season seasonYear format isAdult genres nextAiringEpisode { airingAt timeUntilAiring episode } } }", jSONObject);
            if (strPostGraphqlCached != null) {
                JSONObject jSONObjectOptJSONObject = new JSONObject(strPostGraphqlCached).optJSONObject("data");
                JSONObject jSONObjectOptJSONObject2 = jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optJSONObject("Media") : null;
                if (jSONObjectOptJSONObject2 != null) {
                    return ZenithLocalStore.wrapSuccess(decorateCopy(parseAndCacheMedia(jSONObjectOptJSONObject2)));
                }
            }
        } catch (Throwable th) {
        }
        JSONObject cachedMovieJson = this.store.getCachedMovieJson(j);
        if (cachedMovieJson != null) {
            try {
                return ZenithLocalStore.wrapSuccess(decorateCopy(cachedMovieJson));
            } catch (JSONException e8) {
            }
        }
        return ZenithLocalStore.errorJson(400, "Failed to load anime details");
    }

    public String getEpisodesJson(long j) {
        try {
            AnimeMeta orFetchMeta = getOrFetchMeta(j);
            int iMax = orFetchMeta != null ? Math.max(1, orFetchMeta.airedEpisodes) : 1;
            JSONArray jSONArray = new JSONArray();
            String strSlugify = orFetchMeta != null ? HttpUtil.slugify(orFetchMeta.title) : "anime";
            for (int i9 = 1; i9 <= iMax; i9++) {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("id", encodeEpisodeId(j, i9));
                jSONObject.put("movie_id", j);
                jSONObject.put("number", i9);
                jSONObject.put("is_filler", 0);
                jSONObject.put("slug_english", strSlugify + "-episode-" + i9);
                jSONArray.put(jSONObject);
            }
            JSONArray jSONArray2 = new JSONArray();
            Iterator<JSONObject> it = this.store.getContinueWatchForMovie(j).iterator();
            while (it.hasNext()) {
                jSONArray2.put(it.next());
            }
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("episodes", jSONArray);
            jSONObject2.put("continueWatch", jSONArray2);
            return ZenithLocalStore.wrapSuccess(jSONObject2);
        } catch (Throwable th) {
            return "{\"success\":true,\"code\":200,\"result\":{\"episodes\":[],\"continueWatch\":[]}}";
        }
    }

    public String getRelatedJson(long j) {
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("id", j);
            String strPostGraphqlCached = postGraphqlCached("related:" + j, "query ($id: Int) { Media(id: $id, type: ANIME) { relations { edges { relationType node { id idMal title { romaji english native } synonyms coverImage { large extraLarge } bannerImage description(asHtml: false) averageScore status episodes season seasonYear format isAdult genres nextAiringEpisode { airingAt timeUntilAiring episode } } } } recommendations(page: 1, perPage: 12, sort: RATING_DESC) { nodes { mediaRecommendation { id idMal title { romaji english native } synonyms coverImage { large extraLarge } bannerImage description(asHtml: false) averageScore status episodes season seasonYear format isAdult genres nextAiringEpisode { airingAt timeUntilAiring episode } } } } } }", jSONObject);
            JSONArray jSONArray = new JSONArray();
            HashSet hashSet = new HashSet();
            hashSet.add(Long.valueOf(j));
            if (strPostGraphqlCached != null) {
                JSONObject jSONObjectOptJSONObject = new JSONObject(strPostGraphqlCached).optJSONObject("data");
                JSONObject jSONObjectOptJSONObject2 = jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optJSONObject("Media") : null;
                if (jSONObjectOptJSONObject2 != null) {
                    JSONObject jSONObjectOptJSONObject3 = jSONObjectOptJSONObject2.optJSONObject("relations");
                    JSONArray jSONArrayOptJSONArray = jSONObjectOptJSONObject3 != null ? jSONObjectOptJSONObject3.optJSONArray("edges") : null;
                    if (jSONArrayOptJSONArray != null) {
                        for (int i9 = 0; i9 < jSONArrayOptJSONArray.length(); i9++) {
                            JSONObject jSONObjectOptJSONObject4 = jSONArrayOptJSONArray.optJSONObject(i9);
                            JSONObject jSONObjectOptJSONObject5 = jSONObjectOptJSONObject4 != null ? jSONObjectOptJSONObject4.optJSONObject("node") : null;
                            if (jSONObjectOptJSONObject5 != null) {
                                long jOptLong = jSONObjectOptJSONObject5.optLong("id", 0L);
                                if (jOptLong > 0 && !hashSet.contains(Long.valueOf(jOptLong))) {
                                    String strOptString = jSONObjectOptJSONObject5.optString("format", "");
                                    if (!"MANGA".equals(strOptString) && !"NOVEL".equals(strOptString) && !"ONE_SHOT".equals(strOptString)) {
                                        hashSet.add(Long.valueOf(jOptLong));
                                        jSONArray.put(decorateCopy(parseAndCacheMedia(jSONObjectOptJSONObject5)));
                                    }
                                }
                            }
                        }
                    }
                    JSONObject jSONObjectOptJSONObject6 = jSONObjectOptJSONObject2.optJSONObject("recommendations");
                    JSONArray jSONArrayOptJSONArray2 = jSONObjectOptJSONObject6 != null ? jSONObjectOptJSONObject6.optJSONArray("nodes") : null;
                    if (jSONArrayOptJSONArray2 != null) {
                        for (int i10 = 0; i10 < jSONArrayOptJSONArray2.length(); i10++) {
                            JSONObject jSONObjectOptJSONObject7 = jSONArrayOptJSONArray2.optJSONObject(i10);
                            JSONObject jSONObjectOptJSONObject8 = jSONObjectOptJSONObject7 != null ? jSONObjectOptJSONObject7.optJSONObject("mediaRecommendation") : null;
                            if (jSONObjectOptJSONObject8 != null) {
                                long jOptLong2 = jSONObjectOptJSONObject8.optLong("id", 0L);
                                if (jOptLong2 > 0 && !hashSet.contains(Long.valueOf(jOptLong2))) {
                                    hashSet.add(Long.valueOf(jOptLong2));
                                    jSONArray.put(decorateCopy(parseAndCacheMedia(jSONObjectOptJSONObject8)));
                                }
                            }
                        }
                    }
                }
            }
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("movies", jSONArray);
            return ZenithLocalStore.wrapSuccess(jSONObject2);
        } catch (Throwable th) {
            return "{\"success\":true,\"code\":200,\"result\":{\"movies\":[]}}";
        }
    }

    public String getScheduleJson(long j, long j4) {
        JSONArray jSONArrayOptJSONArray;
        String str;
        String str2;
        String str3 = ":";
        long jCurrentTimeMillis = System.currentTimeMillis() / 1000;
        long j9 = j > 10000000000L ? j / 1000 : j;
        long j10 = j4 > 10000000000L ? j4 / 1000 : j4;
        long j11 = jCurrentTimeMillis - 86400;
        long jMax = Math.max(j9, j11);
        long jMin = Math.min(j10, jCurrentTimeMillis + 691200);
        if (jMin > jMax) {
            j10 = jMin;
            j9 = jMax;
        } else if (j10 <= j9) {
            j10 = jCurrentTimeMillis + 604800;
            j9 = j11;
        }
        String str4 = "query ($page: Int, $start: Int, $end: Int) { Page(page: $page, perPage: 50) { pageInfo { hasNextPage } airingSchedules(airingAt_greater: $start, airingAt_lesser: $end, sort: TIME) { id airingAt episode media { id idMal title { romaji english native } synonyms coverImage { large extraLarge } bannerImage description(asHtml: false) averageScore status episodes season seasonYear format isAdult genres nextAiringEpisode { airingAt timeUntilAiring episode } } } } }";
        JSONArray jSONArray = new JSONArray();
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.ENGLISH);
        simpleDateFormat.setTimeZone(TimeZone.getTimeZone("GMT"));
        int i9 = 1;
        while (i9 <= 4) {
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("page", i9);
                jSONObject.put("start", (int) j9);
                jSONObject.put("end", (int) j10);
                String strPostGraphqlCached = postGraphqlCached("sched:" + j9 + str3 + j10 + str3 + i9, str4, jSONObject);
                if (strPostGraphqlCached == null) {
                    break;
                }
                JSONObject jSONObjectOptJSONObject = new JSONObject(strPostGraphqlCached).optJSONObject("data");
                JSONObject jSONObjectOptJSONObject2 = jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optJSONObject("Page") : null;
                if (jSONObjectOptJSONObject2 != null && (jSONArrayOptJSONArray = jSONObjectOptJSONObject2.optJSONArray("airingSchedules")) != null) {
                    int i10 = 0;
                    while (i10 < jSONArrayOptJSONArray.length()) {
                        JSONObject jSONObjectOptJSONObject3 = jSONArrayOptJSONArray.optJSONObject(i10);
                        if (jSONObjectOptJSONObject3 == null) {
                            str = str3;
                            str2 = str4;
                        } else {
                            JSONObject jSONObjectOptJSONObject4 = jSONObjectOptJSONObject3.optJSONObject("media");
                            if (jSONObjectOptJSONObject4 == null) {
                                str = str3;
                                str2 = str4;
                            } else {
                                str = str3;
                                str2 = str4;
                                if (!jSONObjectOptJSONObject4.optBoolean("isAdult", false)) {
                                    long jOptLong = jSONObjectOptJSONObject3.optLong("airingAt", 0L);
                                    JSONObject andCacheMedia = parseAndCacheMedia(jSONObjectOptJSONObject4);
                                    JSONObject jSONObject2 = new JSONObject();
                                    jSONObject2.put("id", jSONObjectOptJSONObject3.optLong("id", jOptLong));
                                    jSONObject2.put("movie_id", andCacheMedia.optLong("id"));
                                    int iOptInt = jSONObjectOptJSONObject3.optInt("episode", 1);
                                    jSONObject2.put("episode_number", iOptInt);
                                    jSONObject2.put("episode_name", "Episode " + iOptInt);
                                    jSONObject2.put("datetime", simpleDateFormat.format(new Date(jOptLong * 1000)));
                                    jSONObject2.put("publish", 1);
                                    jSONObject2.put("created_at", jOptLong);
                                    jSONObject2.put("update_at", jOptLong);
                                    jSONObject2.put("movie", decorateCopy(andCacheMedia));
                                    jSONArray.put(jSONObject2);
                                }
                            }
                        }
                        i10++;
                        str4 = str2;
                        i9 = i9;
                        str3 = str;
                        j10 = j10;
                        j9 = j9;
                    }
                    String str5 = str3;
                    String str6 = str4;
                    long j12 = j10;
                    long j13 = j9;
                    int i11 = i9;
                    JSONObject jSONObjectOptJSONObject5 = jSONObjectOptJSONObject2.optJSONObject("pageInfo");
                    if (jSONObjectOptJSONObject5 == null || !jSONObjectOptJSONObject5.optBoolean("hasNextPage", false)) {
                        break;
                        break;
                    }
                    i9 = i11 + 1;
                    str4 = str6;
                    str3 = str5;
                    j10 = j12;
                    j9 = j13;
                } else {
                    break;
                    break;
                }
            } catch (Throwable th) {
                return "{\"success\":true,\"code\":200,\"result\":{\"schedules\":[]}}";
            }
        }
        JSONObject jSONObject3 = new JSONObject();
        jSONObject3.put("schedules", jSONArray);
        return ZenithLocalStore.wrapSuccess(jSONObject3);
    }

    public List<Long> resolveMalIdsToAniList(List<Long> list) {
        ArrayList arrayList = new ArrayList();
        if (list == null || list.isEmpty()) {
            return arrayList;
        }
        ArrayList arrayList2 = new ArrayList();
        for (Long l9 : list) {
            if (l9 != null && l9.longValue() > 0) {
                Long l10 = this.malToAniList.get(l9);
                if (l10 != null) {
                    arrayList.add(l10);
                } else {
                    arrayList2.add(l9);
                }
            }
        }
        int i9 = 0;
        while (i9 < arrayList2.size()) {
            int i10 = i9 + 40;
            List listSubList = arrayList2.subList(i9, Math.min(arrayList2.size(), i10));
            JSONArray jSONArray = new JSONArray();
            Iterator it = listSubList.iterator();
            while (it.hasNext()) {
                jSONArray.put((Long) it.next());
            }
            try {
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("ids", jSONArray);
                String strPostGraphql = postGraphql("query ($ids: [Int]) { Page(page: 1, perPage: 50) { media(idMal_in: $ids, type: ANIME) { id idMal title { romaji english native } synonyms coverImage { large extraLarge } bannerImage description(asHtml: false) averageScore status episodes season seasonYear format isAdult genres nextAiringEpisode { airingAt timeUntilAiring episode } } } }", jSONObject);
                if (strPostGraphql != null) {
                    JSONObject jSONObjectOptJSONObject = new JSONObject(strPostGraphql).optJSONObject("data");
                    JSONObject jSONObjectOptJSONObject2 = jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optJSONObject("Page") : null;
                    JSONArray jSONArrayOptJSONArray = jSONObjectOptJSONObject2 != null ? jSONObjectOptJSONObject2.optJSONArray("media") : null;
                    if (jSONArrayOptJSONArray != null) {
                        for (int i11 = 0; i11 < jSONArrayOptJSONArray.length(); i11++) {
                            JSONObject jSONObjectOptJSONObject3 = jSONArrayOptJSONArray.optJSONObject(i11);
                            if (jSONObjectOptJSONObject3 != null) {
                                long jOptLong = parseAndCacheMedia(jSONObjectOptJSONObject3).optLong("id", 0L);
                                if (jOptLong > 0) {
                                    arrayList.add(Long.valueOf(jOptLong));
                                }
                            }
                        }
                    }
                }
            } catch (Throwable th) {
            }
            i9 = i10;
        }
        return arrayList;
    }

    public void prefetchMoviesByIds(List<Long> list) {
        if (list == null || list.isEmpty()) {
            return;
        }
        int i9 = 0;
        while (i9 < list.size()) {
            int i10 = i9 + 30;
            List<Long> listSubList = list.subList(i9, Math.min(list.size(), i10));
            JSONArray jSONArray = new JSONArray();
            for (Long l9 : listSubList) {
                if (l9 != null && l9.longValue() > 0) {
                    jSONArray.put(l9);
                }
            }
            if (jSONArray.length() != 0) {
                try {
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put("ids", jSONArray);
                    String strPostGraphql = postGraphql("query ($ids: [Int]) { Page(page: 1, perPage: 50) { media(id_in: $ids, type: ANIME) { id idMal title { romaji english native } synonyms coverImage { large extraLarge } bannerImage description(asHtml: false) averageScore status episodes season seasonYear format isAdult genres nextAiringEpisode { airingAt timeUntilAiring episode } } } }", jSONObject);
                    if (strPostGraphql != null) {
                        JSONObject jSONObjectOptJSONObject = new JSONObject(strPostGraphql).optJSONObject("data");
                        JSONObject jSONObjectOptJSONObject2 = jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optJSONObject("Page") : null;
                        JSONArray jSONArrayOptJSONArray = jSONObjectOptJSONObject2 != null ? jSONObjectOptJSONObject2.optJSONArray("media") : null;
                        if (jSONArrayOptJSONArray != null) {
                            for (int i11 = 0; i11 < jSONArrayOptJSONArray.length(); i11++) {
                                JSONObject jSONObjectOptJSONObject3 = jSONArrayOptJSONArray.optJSONObject(i11);
                                if (jSONObjectOptJSONObject3 != null) {
                                    parseAndCacheMedia(jSONObjectOptJSONObject3);
                                }
                            }
                        }
                    }
                } catch (Throwable th) {
                }
            }
            i9 = i10;
        }
    }

    private String queryPagedMovies(String str, int i9, int i10, String str2, String str3, String str4, List<String> list, String str5) {
        try {
            JSONArray jSONArrayFetchMediaPageWithMeta = fetchMediaPageWithMeta(str, str2, i9, i10, str3, str4, list, str5);
            JSONArray jSONArray = new JSONArray();
            for (int i11 = 0; i11 < jSONArrayFetchMediaPageWithMeta.length(); i11++) {
                jSONArray.put(decorateCopy(jSONArrayFetchMediaPageWithMeta.getJSONObject(i11)));
            }
            int i12 = jSONArray.length() >= i10 ? i9 + 1 : i9;
            int length = ((i9 - 1) * i10) + jSONArray.length() + (jSONArray.length() >= i10 ? i10 : 0);
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("page", i9);
            jSONObject.put("limit", i10);
            jSONObject.put("total_pages", Math.max(1, i12));
            jSONObject.put("count", length);
            jSONObject.put("rows", jSONArray);
            return ZenithLocalStore.wrapSuccess(jSONObject);
        } catch (Throwable th) {
            return "{\"success\":true,\"code\":200,\"result\":{\"page\":" + i9 + ",\"limit\":" + i10 + ",\"total_pages\":1,\"count\":0,\"rows\":[]}}";
        }
    }

    private JSONArray fetchMediaPage(String str, int i9, int i10, String str2, String str3, List<String> list, String str4) throws JSONException {
        return fetchMediaPageWithMeta("m:" + str + ":" + i9 + ":" + i10 + ":" + str2 + ":" + str3 + ":" + list + ":" + str4, str, i9, i10, str2, str3, list, str4);
    }

    private JSONArray fetchMediaPageWithMeta(String str, String str2, int i9, int i10, String str3, String str4, List<String> list, String str5) throws JSONException {
        String str6;
        StringBuilder sb = new StringBuilder("$page: Int, $perPage: Int");
        StringBuilder sb2 = new StringBuilder("type: ANIME, isAdult: false");
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("page", i9);
        jSONObject.put("perPage", i10);
        if (str5 != null && !str5.isEmpty()) {
            sb.append(", $search: String");
            sb2.append(", search: $search");
            jSONObject.put("search", str5);
        }
        if (str3 != null && !str3.isEmpty()) {
            sb.append(", $format: MediaFormat");
            sb2.append(", format: $format");
            jSONObject.put("format", str3);
        }
        if (str4 != null && !str4.isEmpty()) {
            sb.append(", $status: MediaStatus");
            sb2.append(", status: $status");
            jSONObject.put("status", str4);
        }
        if (list != null && !list.isEmpty()) {
            sb.append(", $genres: [String]");
            sb2.append(", genre_in: $genres");
            jSONObject.put("genres", new JSONArray((Collection) list));
        }
        if (str5 != null && !str5.isEmpty()) {
            str6 = "SEARCH_MATCH";
        } else if ("TRENDING".equals(str2)) {
            str6 = "TRENDING_DESC";
        } else if ("SCORE".equals(str2)) {
            str6 = "SCORE_DESC";
        } else if ("AIRING".equals(str2)) {
            str6 = "POPULARITY_DESC";
        } else if ("NEWEST".equals(str2)) {
            str6 = "START_DATE_DESC";
        } else if (!"TITLE".equals(str2)) {
            str6 = "POPULARITY_DESC";
        } else {
            str6 = "TITLE_ROMAJI";
        }
        sb2.append(", sort: [").append(str6).append("]");
        String strPostGraphqlCached = postGraphqlCached(str, "query (" + ((Object) sb) + ") { Page(page: $page, perPage: $perPage) { media(" + ((Object) sb2) + ") { " + MEDIA_FIELDS + " } } }", jSONObject);
        JSONArray jSONArray = new JSONArray();
        if (strPostGraphqlCached == null) {
            return jSONArray;
        }
        JSONObject jSONObjectOptJSONObject = new JSONObject(strPostGraphqlCached).optJSONObject("data");
        JSONObject jSONObjectOptJSONObject2 = jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optJSONObject("Page") : null;
        JSONArray jSONArrayOptJSONArray = jSONObjectOptJSONObject2 != null ? jSONObjectOptJSONObject2.optJSONArray("media") : null;
        if (jSONArrayOptJSONArray == null) {
            return jSONArray;
        }
        for (int i11 = 0; i11 < jSONArrayOptJSONArray.length(); i11++) {
            JSONObject jSONObjectOptJSONObject3 = jSONArrayOptJSONArray.optJSONObject(i11);
            if (jSONObjectOptJSONObject3 != null) {
                jSONArray.put(parseAndCacheMedia(jSONObjectOptJSONObject3));
            }
        }
        return jSONArray;
    }

    /* JADX WARN: Type inference fix 'apply assigned field type' failed
    java.lang.UnsupportedOperationException: ArgType.getObject(), call class: class jadx.core.dex.instructions.args.ArgType$PrimitiveArg
    	at jadx.core.dex.instructions.args.ArgType.getObject(ArgType.java:596)
    	at jadx.core.dex.attributes.nodes.ClassTypeVarsAttr.getTypeVarsMapFor(ClassTypeVarsAttr.java:35)
    	at jadx.core.dex.nodes.utils.TypeUtils.replaceClassGenerics(TypeUtils.java:177)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.insertExplicitUseCast(FixTypesVisitor.java:397)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.tryFieldTypeWithNewCasts(FixTypesVisitor.java:359)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.applyFieldType(FixTypesVisitor.java:309)
    	at jadx.core.dex.visitors.typeinference.FixTypesVisitor.visit(FixTypesVisitor.java:94)
     */
    private JSONObject parseAndCacheMedia(JSONObject jSONObject) throws JSONException {
        long j;
        String strCleanStr;
        int i9;
        int i10;
        String str;
        Object obj;
        long jOptLong = jSONObject.optLong("id", 0L);
        long jOptLong2 = jSONObject.optLong("idMal", 0L);
        if (jOptLong2 > 0 && jOptLong > 0) {
            this.malToAniList.put(Long.valueOf(jOptLong2), Long.valueOf(jOptLong));
        }
        JSONObject jSONObjectOptJSONObject = jSONObject.optJSONObject("title");
        String strCleanStr2 = cleanStr(jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optString("english", "") : "");
        String strCleanStr3 = cleanStr(jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optString("romaji", "") : "");
        String strCleanStr4 = cleanStr(jSONObjectOptJSONObject != null ? jSONObjectOptJSONObject.optString("native", "") : "");
        String str2 = strCleanStr2.isEmpty() ? !strCleanStr3.isEmpty() ? strCleanStr3 : strCleanStr4 : strCleanStr2;
        if (str2.isEmpty()) {
            str2 = "Anime #" + jOptLong;
        }
        ArrayList arrayList = new ArrayList();
        if (!strCleanStr3.isEmpty() && !strCleanStr3.equalsIgnoreCase(str2)) {
            arrayList.add(strCleanStr3);
        }
        JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray("synonyms");
        if (jSONArrayOptJSONArray == null) {
            j = jOptLong2;
        } else {
            int i11 = 0;
            while (true) {
                j = jOptLong2;
                if (i11 >= Math.min(4, jSONArrayOptJSONArray.length())) {
                    break;
                }
                String strCleanStr5 = cleanStr(jSONArrayOptJSONArray.optString(i11, ""));
                if (!strCleanStr5.isEmpty() && !arrayList.contains(strCleanStr5)) {
                    arrayList.add(strCleanStr5);
                }
                i11++;
                jOptLong2 = j;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i12 = 0; i12 < arrayList.size(); i12++) {
            if (i12 > 0) {
                sb.append(", ");
            }
            sb.append((String) arrayList.get(i12));
        }
        JSONObject jSONObjectOptJSONObject2 = jSONObject.optJSONObject("coverImage");
        if (jSONObjectOptJSONObject2 != null) {
            strCleanStr = cleanStr(jSONObjectOptJSONObject2.optString("extraLarge", ""));
            if (strCleanStr.isEmpty()) {
                strCleanStr = cleanStr(jSONObjectOptJSONObject2.optString("large", ""));
            }
        } else {
            strCleanStr = "";
        }
        String strCleanStr6 = cleanStr(jSONObject.optString("bannerImage", ""));
        if (strCleanStr.isEmpty()) {
            strCleanStr = strCleanStr6;
        }
        Object objStripHtml = HttpUtil.stripHtml(cleanStr(jSONObject.optString("description", "")));
        String strCleanStr7 = cleanStr(jSONObject.optString("format", "TV"));
        String strCleanStr8 = cleanStr(jSONObject.optString("status", "FINISHED"));
        Object season = formatSeason(cleanStr(jSONObject.optString("season", "")));
        int iOptInt = jSONObject.optInt("seasonYear", 0);
        int iOptInt2 = jSONObject.optInt("episodes", 0);
        JSONObject jSONObjectOptJSONObject3 = jSONObject.optJSONObject("nextAiringEpisode");
        int iOptInt3 = jSONObjectOptJSONObject3 != null ? jSONObjectOptJSONObject3.optInt("episode", 0) : 0;
        if ("RELEASING".equals(strCleanStr8) && iOptInt3 > 1) {
            i9 = iOptInt3 - 1;
        } else if (iOptInt2 > 0) {
            i9 = iOptInt2;
        } else if ("NOT_YET_RELEASED".equals(strCleanStr8)) {
            i9 = 1;
        } else {
            i9 = 12;
        }
        int i13 = iOptInt2 > 0 ? iOptInt2 : i9;
        double dOptDouble = jSONObject.optDouble("averageScore", 0.0d);
        JSONArray jSONArray = new JSONArray();
        JSONArray jSONArrayOptJSONArray2 = jSONObject.optJSONArray("genres");
        if (jSONArrayOptJSONArray2 != null) {
            int i14 = 0;
            while (true) {
                i10 = i9;
                if (i14 >= jSONArrayOptJSONArray2.length()) {
                    break;
                }
                String strCleanStr9 = cleanStr(jSONArrayOptJSONArray2.optString(i14, ""));
                if (strCleanStr9.isEmpty()) {
                    strCleanStr7 = strCleanStr7;
                    season = season;
                } else {
                    Long l9 = GENRE_TO_ID.get(strCleanStr9.toLowerCase(Locale.US));
                    JSONObject jSONObject2 = new JSONObject();
                    jSONObject2.put("id", l9 != null ? l9.longValue() : Math.abs((strCleanStr9.hashCode() % 10000) + 100));
                    jSONObject2.put("name", strCleanStr9);
                    jSONObject2.put("slug", HttpUtil.slugify(strCleanStr9));
                    jSONObject2.put("publish", 1);
                    jSONArray.put(jSONObject2);
                }
                i14++;
                i9 = i10;
                jSONArrayOptJSONArray2 = jSONArrayOptJSONArray2;
                strCleanStr7 = strCleanStr7;
                season = season;
            }
            str = strCleanStr7;
            obj = season;
        } else {
            i10 = i9;
            str = strCleanStr7;
            obj = season;
        }
        JSONObject jSONObject3 = new JSONObject();
        jSONObject3.put("id", jOptLong);
        jSONObject3.put("name_english", !strCleanStr2.isEmpty() ? strCleanStr2 : str2);
        jSONObject3.put("name", str2);
        jSONObject3.put("name_synonyms", sb.toString());
        jSONObject3.put("name_japanese", strCleanStr4);
        jSONObject3.put("overview", objStripHtml);
        jSONObject3.put("poster_url", strCleanStr);
        jSONObject3.put("premiered_season", obj);
        if (iOptInt > 0) {
            jSONObject3.put("premiered_year", iOptInt);
        } else {
            jSONObject3.put("premiered_year", JSONObject.NULL);
        }
        String str3 = str;
        jSONObject3.put("type", "MOVIE".equalsIgnoreCase(str3) ? 1 : 2);
        jSONObject3.put("slug_english", HttpUtil.slugify(str2));
        jSONObject3.put("total_episodes", i13);
        int i15 = i10;
        jSONObject3.put("latest_episode", i15);
        jSONObject3.put("has_dub", 1);
        if (dOptDouble > 0.0d) {
            jSONObject3.put("mal_score", Math.round(dOptDouble) / 10.0d);
        } else {
            jSONObject3.put("mal_score", JSONObject.NULL);
        }
        jSONObject3.put("update_at", System.currentTimeMillis() / 1000);
        jSONObject3.put("genres", jSONArray);
        jSONObject3.put("in_watch_list", this.store.isInWatchlist(jOptLong) ? 1 : 0);
        jSONObject3.put("rating_type", jSONObject.optBoolean("isAdult", false) ? "18+" : "PG-13");
        jSONObject3.put("quality", "HD");
        jSONObject3.put("is_pin", this.store.isPinned(jOptLong) ? 1 : 0);
        this.store.cacheMovieJson(jOptLong, jSONObject3);
        if (jOptLong > 0) {
            String str4 = str2;
            this.metaMap.put(Long.valueOf(jOptLong), new AnimeMeta(jOptLong, j, str4, !strCleanStr3.isEmpty() ? strCleanStr3 : str4, !strCleanStr2.isEmpty() ? strCleanStr2 : str4, strCleanStr4, i13, i15, strCleanStr8, str3, !strCleanStr6.isEmpty() ? strCleanStr6 : strCleanStr));
        }
        return jSONObject3;
    }

    private JSONObject decorateCopy(JSONObject jSONObject) throws JSONException {
        JSONObject jSONObject2 = new JSONObject(jSONObject.toString());
        this.store.decorateMovie(jSONObject2);
        return jSONObject2;
    }

    private String postGraphqlCached(String str, String str2, JSONObject jSONObject) {
        long jCurrentTimeMillis = System.currentTimeMillis();
        CacheEntry cacheEntry = this.responseCache.get(str);
        if (cacheEntry != null && cacheEntry.expiresAt > jCurrentTimeMillis) {
            return cacheEntry.data;
        }
        String strPostGraphql = postGraphql(str2, jSONObject);
        if (strPostGraphql != null && !strPostGraphql.isEmpty()) {
            this.responseCache.put(str, new CacheEntry(strPostGraphql, jCurrentTimeMillis + CACHE_TTL_MS));
        }
        return strPostGraphql;
    }

    private static String postGraphql(String str, JSONObject jSONObject) {
        try {
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("query", str);
            if (jSONObject != null) {
                jSONObject2.put("variables", jSONObject);
            }
            HashMap map = new HashMap();
            map.put("Content-Type", "application/json");
            map.put("Accept", "application/json");
            return HttpUtil.postJson(ENDPOINT, jSONObject2.toString(), map, 15000);
        } catch (Throwable th) {
            return null;
        }
    }

    private static String cleanStr(String str) {
        if (str == null || "null".equalsIgnoreCase(str.trim())) {
            return "";
        }
        return str.trim();
    }

    private static String formatSeason(String str) {
        if (str == null || str.isEmpty()) {
            return "";
        }
        String lowerCase = str.toLowerCase(Locale.US);
        return Character.toUpperCase(lowerCase.charAt(0)) + lowerCase.substring(1);
    }
}
