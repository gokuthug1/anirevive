package com.zenith.backend;

import android.content.Context;
import co.notix.R;
import i8.y;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;
import p060g6.o;

/* JADX INFO: loaded from: classes2.dex */
public final class ZenithBackend {
    private static volatile ZenithBackend instance;
    private final AniListClient aniList;
    private final Context appContext;
    private volatile Map<String, Endpoint> exactRoutes;
    private volatile List<Map.Entry<String, Endpoint>> sortedRoutes;
    private final ZenithLocalStore store;
    private final ZenithStreamResolver streamResolver;

    private enum Endpoint {
        HOME,
        ALL_SETTINGS,
        GENRES,
        AVATARS,
        MOVIE_DETAIL,
        LIST_EPISODES,
        EPISODE_DETAIL,
        RELATED,
        SEARCH,
        FILTER,
        CATEGORY_GENRES,
        MOVIE_LIST_BY_ID,
        LATEST,
        SCHEDULE,
        LOGIN,
        REGISTER,
        GOOGLE_LOGIN,
        USER_INFO,
        UPDATE_USER_INFO,
        CHANGE_PASSWORD,
        LOGOUT,
        WATCHLIST_IDS,
        WATCHLIST_PAGE,
        ADD_WATCHLIST,
        REMOVE_WATCHLIST,
        PIN_MOVIE,
        CONTINUE_WATCH_LIST,
        SAVE_CONTINUE_WATCH,
        DELETE_CONTINUE_WATCH,
        MOVIE_VOTE,
        VOTE_MOVIE,
        COMMENT_LIST,
        REPLY_COMMENTS,
        COMMENT_INFO,
        ADD_COMMENT,
        REPLY_COMMENT,
        DELETE_COMMENT,
        CREATE_VOTE_COMMENT,
        DELETE_VOTE_COMMENT,
        SYNC_LOCAL,
        SYNC_LOCAL_ALT,
        MAL_IDS,
        SYNC_MAL
    }

    public static ZenithBackend getInstance(Context context) {
        if (instance == null) {
            synchronized (ZenithBackend.class) {
                if (instance == null) {
                    instance = new ZenithBackend(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    public static String serverName(String str, String str2) {
        ZenithBackend zenithBackend = instance;
        return zenithBackend != null ? zenithBackend.streamResolver.getServerName(str, str2) : str2;
    }

    public static Map<String, String> serverHeaders(String str, Map<String, String> map) {
        ZenithBackend zenithBackend = instance;
        return zenithBackend != null ? zenithBackend.streamResolver.getHeadersForUrl(str, map) : map;
    }

    public static void rememberDerivedHeaders(String str, String str2) {
        Map<String, String> headersForUrl;
        ZenithBackend zenithBackend = instance;
        if (zenithBackend != null && str2 != null && !str2.isEmpty() && (headersForUrl = zenithBackend.streamResolver.getHeadersForUrl(str, null)) != null && !headersForUrl.isEmpty()) {
            zenithBackend.streamResolver.associateHeaders(str2, headersForUrl);
        }
    }

    private ZenithBackend(Context context) {
        this.appContext = context.getApplicationContext();
        this.store = new ZenithLocalStore(this.appContext);
        this.aniList = new AniListClient(this.store);
        this.streamResolver = new ZenithStreamResolver(this.aniList);
    }

    public ZenithLocalStore getStore() {
        return this.store;
    }

    public Context getAppContext() {
        return this.appContext;
    }

    private void ensureRoutesInitialized() {
        if (this.exactRoutes != null) {
            return;
        }
        synchronized (this) {
            if (this.exactRoutes != null) {
                return;
            }
            LinkedHashMap linkedHashMap = new LinkedHashMap();
            o oVar = o.f17787a;
            addRoute(linkedHashMap, "GET", safeStr(oVar.M()), Endpoint.HOME);
            addRoute(linkedHashMap, "GET", safeStr(oVar.k()), Endpoint.ALL_SETTINGS);
            addRoute(linkedHashMap, "GET", safeStr(oVar.J()), Endpoint.GENRES);
            addRoute(linkedHashMap, "GET", safeStr(oVar.m()), Endpoint.AVATARS);
            addRoute(linkedHashMap, "GET", safeStr(oVar.E0()), Endpoint.MOVIE_DETAIL);
            addRoute(linkedHashMap, "GET", safeStr(oVar.u0()), Endpoint.LIST_EPISODES);
            addRoute(linkedHashMap, "GET", safeStr(oVar.H()), Endpoint.EPISODE_DETAIL);
            addRoute(linkedHashMap, "GET", safeStr(oVar.L0()), Endpoint.RELATED);
            addRoute(linkedHashMap, "GET", safeStr(oVar.Q0()), Endpoint.SEARCH);
            addRoute(linkedHashMap, "GET", safeStr(oVar.I()), Endpoint.FILTER);
            addRoute(linkedHashMap, "GET", safeStr(oVar.D0()), Endpoint.CATEGORY_GENRES);
            addRoute(linkedHashMap, "GET", safeStr(oVar.v0()), Endpoint.MOVIE_LIST_BY_ID);
            addRoute(linkedHashMap, "GET", safeStr(oVar.U0()), Endpoint.LATEST);
            addRoute(linkedHashMap, "GET", safeStr(oVar.P0()), Endpoint.SCHEDULE);
            addRoute(linkedHashMap, "POST", safeStr(oVar.x0()), Endpoint.LOGIN);
            addRoute(linkedHashMap, "POST", safeStr(oVar.K0()), Endpoint.REGISTER);
            addRoute(linkedHashMap, "POST", safeStr(oVar.y0()), Endpoint.GOOGLE_LOGIN);
            addRoute(linkedHashMap, "GET", safeStr(oVar.Y0()), Endpoint.USER_INFO);
            addRoute(linkedHashMap, "PUT", safeStr(oVar.V0()), Endpoint.UPDATE_USER_INFO);
            addRoute(linkedHashMap, "PUT", safeStr(oVar.p()), Endpoint.CHANGE_PASSWORD);
            addRoute(linkedHashMap, "POST", safeStr(oVar.z0()), Endpoint.LOGOUT);
            addRoute(linkedHashMap, "GET", safeStr(oVar.w0()), Endpoint.WATCHLIST_IDS);
            addRoute(linkedHashMap, "GET", safeStr(oVar.b1()), Endpoint.WATCHLIST_PAGE);
            addRoute(linkedHashMap, "POST", safeStr(oVar.i()), Endpoint.ADD_WATCHLIST);
            addRoute(linkedHashMap, "DELETE", safeStr(oVar.N0()), Endpoint.REMOVE_WATCHLIST);
            addRoute(linkedHashMap, "POST", safeStr(oVar.H0()), Endpoint.PIN_MOVIE);
            addRoute(linkedHashMap, "GET", safeStr(oVar.v()), Endpoint.CONTINUE_WATCH_LIST);
            addRoute(linkedHashMap, "POST", safeStr(oVar.w()), Endpoint.SAVE_CONTINUE_WATCH);
            addRoute(linkedHashMap, "DELETE", safeStr(oVar.M0()), Endpoint.DELETE_CONTINUE_WATCH);
            addRoute(linkedHashMap, "GET", safeStr(oVar.a1()), Endpoint.MOVIE_VOTE);
            addRoute(linkedHashMap, "POST", safeStr(oVar.S0()), Endpoint.VOTE_MOVIE);
            addRoute(linkedHashMap, "GET", safeStr(oVar.r()), Endpoint.COMMENT_LIST);
            addRoute(linkedHashMap, "GET", safeStr(oVar.O0()), Endpoint.REPLY_COMMENTS);
            addRoute(linkedHashMap, "GET", safeStr(oVar.q()), Endpoint.COMMENT_INFO);
            addRoute(linkedHashMap, "POST", safeStr(oVar.h()), Endpoint.ADD_COMMENT);
            addRoute(linkedHashMap, "POST", safeStr(oVar.c()), Endpoint.REPLY_COMMENT);
            addRoute(linkedHashMap, "DELETE", safeStr(oVar.z()), Endpoint.DELETE_COMMENT);
            addRoute(linkedHashMap, "POST", safeStr(oVar.x()), Endpoint.CREATE_VOTE_COMMENT);
            addRoute(linkedHashMap, "DELETE", safeStr(oVar.A()), Endpoint.DELETE_VOTE_COMMENT);
            addRoute(linkedHashMap, "POST", safeStr(oVar.o0()), Endpoint.SYNC_LOCAL);
            addRoute(linkedHashMap, "POST", safeStr(oVar.n0()), Endpoint.SYNC_LOCAL_ALT);
            addRoute(linkedHashMap, "GET", safeStr(oVar.j()), Endpoint.MAL_IDS);
            addRoute(linkedHashMap, "POST", safeStr(oVar.T0()), Endpoint.SYNC_MAL);
            ArrayList arrayList = new ArrayList(linkedHashMap.entrySet());
            arrayList.sort(new Comparator() { // from class: com.zenith.backend.ZenithBackend$$ExternalSyntheticLambda0
                @Override // java.util.Comparator
                public final int compare(Object obj, Object obj2) {
                    return Integer.compare(((String) ((Map.Entry) obj2).getKey()).length(), ((String) ((Map.Entry) obj).getKey()).length());
                }
            });
            this.sortedRoutes = arrayList;
            this.exactRoutes = linkedHashMap;
        }
    }

    private Endpoint matchEndpoint(String str, String str2) {
        ensureRoutesInitialized();
        String upperCase = str != null ? str.toUpperCase(Locale.US) : "GET";
        Endpoint endpoint = this.exactRoutes.get(upperCase + " " + str2);
        if (endpoint != null) {
            return endpoint;
        }
        for (Map.Entry<String, Endpoint> entry : this.sortedRoutes) {
            String key = entry.getKey();
            int iIndexOf = key.indexOf(32);
            if (iIndexOf > 0) {
                String strSubstring = key.substring(0, iIndexOf);
                String strSubstring2 = key.substring(iIndexOf + 1);
                if (strSubstring.equals(upperCase) && (str2.equals(strSubstring2) || str2.endsWith(strSubstring2))) {
                    return entry.getValue();
                }
            }
        }
        return null;
    }

    public ZenithLocalStore.ApiReply handle(String str, y yVar, String str2) {
        if (yVar == null) {
            return null;
        }
        String string = yVar.toString();
        Endpoint endpointMatchEndpoint = matchEndpoint(str, normalizeRoutePath(string));
        if (endpointMatchEndpoint == null) {
            return null;
        }
        Map<String, List<String>> queryParams = parseQueryParams(string);
        try {
            switch (endpointMatchEndpoint.ordinal()) {
                case 0:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getHomeJson());
                case 1:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getAllSettingsJson());
                case 2:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getGenresJson());
                case 3:
                    return ZenithLocalStore.ApiReply.ok(this.store.getAvatarsApiJson());
                case 4:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getMovieDetailJson(queryLong(queryParams, "id", 0L)));
                case 5:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getEpisodesJson(queryLong(queryParams, "movieId", 0L)));
                case 6:
                    return this.streamResolver.resolveEpisode(queryLong(queryParams, "id", 0L));
                case 7:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getRelatedJson(queryLong(queryParams, "movieId", 0L)));
                case 8:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getSearchJson(queryInt(queryParams, "page", 1), queryStr(queryParams, "keyword", ""), queryInt(queryParams, "limit", 20)));
                case 9:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getFilterJson(queryInt(queryParams, "page", 1), queryOptInt(queryParams, "type"), queryOptInt(queryParams, "status"), queryStr(queryParams, "order", "popular"), queryLongList(queryParams, "genres[]"), queryInt(queryParams, "limit", 20)));
                case R.styleable.GradientColor_android_endX /* 10 */:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getCategoryJson(queryLongList(queryParams, "genres[]"), queryInt(queryParams, "page", 1), queryInt(queryParams, "limit", 20)));
                case R.styleable.GradientColor_android_endY /* 11 */:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getMovieListByIdJson(queryStr(queryParams, "list_id", "trending"), queryInt(queryParams, "page", 1), queryInt(queryParams, "limit", 20)));
                case 12:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getLatestJson(queryInt(queryParams, "limit", 20)));
                case 13:
                    return ZenithLocalStore.ApiReply.ok(this.aniList.getScheduleJson(queryLong(queryParams, "start", 0L), queryLong(queryParams, "end", 0L)));
                case 14:
                case 15:
                case 16:
                case 19:
                    return ZenithLocalStore.ApiReply.error(404, "Disabled.");
                case 17:
                    return this.store.userInfo();
                case 18:
                    return this.store.updateUserInfo(str2);
                case 20:
                    return this.store.logout();
                case 21:
                    return ZenithLocalStore.ApiReply.ok(this.store.getWatchListIdsJson());
                case 22:
                    return ZenithLocalStore.ApiReply.ok(this.store.getWatchListPageJson(queryInt(queryParams, "page", 1), queryInt(queryParams, "limit", 20), this.aniList));
                case 23:
                    return this.store.addWatchList(str2);
                case 24:
                    return this.store.removeWatchList(str2);
                case 25:
                    return this.store.pinMovie(str2);
                case 26:
                    return ZenithLocalStore.ApiReply.ok(this.store.getContinueWatchPageJson(queryInt(queryParams, "page", 1), queryInt(queryParams, "limit", 20), this.aniList));
                case 27:
                    return this.store.saveContinueWatch(str2);
                case 28:
                    return this.store.deleteContinueWatch(str2);
                case 29:
                    return ZenithLocalStore.ApiReply.ok(this.store.getMovieVoteJson(queryLong(queryParams, "movie_id", 0L)));
                case 30:
                    return this.store.submitMovieVote(str2);
                case 31:
                    return ZenithLocalStore.ApiReply.ok(this.store.listCommentsJson(queryLong(queryParams, "movie_id", 0L), queryInt(queryParams, "page", 1), queryInt(queryParams, "limit", 20)));
                case 32:
                    return ZenithLocalStore.ApiReply.ok(this.store.listRepliesJson(queryStr(queryParams, "parentId", "")));
                case 33:
                    return ZenithLocalStore.ApiReply.ok(this.store.commentInfoJson(queryStr(queryParams, "commentId", "")));
                case 34:
                    return this.store.addComment(str2);
                case 35:
                    return this.store.replyComment(str2);
                case 36:
                    return this.store.deleteComment(str2);
                case 37:
                    return this.store.voteComment(str2, false);
                case 38:
                    return this.store.voteComment(str2, true);
                case 39:
                case 40:
                    return ZenithLocalStore.ApiReply.ok(ZenithLocalStore.wrapSuccess(new JSONObject()));
                case 41:
                    return ZenithLocalStore.ApiReply.ok(this.store.getWatchListIdsJson());
                case 42:
                    return handleSyncMal(str2);
                default:
                    return null;
            }
        } catch (Throwable th) {
            return ZenithLocalStore.ApiReply.error(400, "Request failed");
        }
    }

    private ZenithLocalStore.ApiReply handleSyncMal(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            JSONArray jSONArrayOptJSONArray = jSONObject.optJSONArray("ids");
            boolean z9 = jSONObject.optInt("is_replace", 0) == 1;
            ArrayList arrayList = new ArrayList();
            if (jSONArrayOptJSONArray != null) {
                for (int i9 = 0; i9 < jSONArrayOptJSONArray.length(); i9++) {
                    long jOptLong = jSONArrayOptJSONArray.optLong(i9, 0L);
                    if (jOptLong > 0) {
                        arrayList.add(Long.valueOf(jOptLong));
                    }
                }
            }
            this.store.addMalImportedIds(this.aniList.resolveMalIdsToAniList(arrayList), z9);
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("is_sync", true);
            return ZenithLocalStore.ApiReply.ok(ZenithLocalStore.wrapSuccess(jSONObject2));
        } catch (Throwable th) {
            return ZenithLocalStore.ApiReply.ok("{\"success\":true,\"code\":200,\"result\":{\"is_sync\":false}}");
        }
    }

    private static void addRoute(Map<String, Endpoint> map, String str, String str2, Endpoint endpoint) {
        String strNormalizeRoutePath = normalizeRoutePath(str2);
        if (!strNormalizeRoutePath.isEmpty()) {
            map.put(str + " " + strNormalizeRoutePath, endpoint);
        }
    }

    private static String safeStr(String str) {
        return str != null ? str : "";
    }

    private static String normalizeRoutePath(String str) {
        if (str == null) {
            return "";
        }
        String strTrim = str.trim();
        if (strTrim.isEmpty()) {
            return "";
        }
        int iIndexOf = strTrim.indexOf("://");
        if (iIndexOf >= 0) {
            int iIndexOf2 = strTrim.indexOf(47, iIndexOf + 3);
            strTrim = iIndexOf2 >= 0 ? strTrim.substring(iIndexOf2) : "/";
        }
        int iIndexOf3 = strTrim.indexOf(63);
        if (iIndexOf3 >= 0) {
            strTrim = strTrim.substring(0, iIndexOf3);
        }
        int iIndexOf4 = strTrim.indexOf(35);
        if (iIndexOf4 >= 0) {
            strTrim = strTrim.substring(0, iIndexOf4);
        }
        String lowerCase = strTrim.replaceAll("/+", "/").toLowerCase(Locale.US);
        if (!lowerCase.startsWith("/")) {
            lowerCase = "/" + lowerCase;
        }
        if (lowerCase.length() > 1 && lowerCase.endsWith("/")) {
            return lowerCase.substring(0, lowerCase.length() - 1);
        }
        return lowerCase;
    }

    private static Map<String, List<String>> parseQueryParams(String str) {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        int iIndexOf = str.indexOf(63);
        if (iIndexOf < 0 || iIndexOf >= str.length() - 1) {
            return linkedHashMap;
        }
        String strSubstring = str.substring(iIndexOf + 1);
        int iIndexOf2 = strSubstring.indexOf(35);
        if (iIndexOf2 >= 0) {
            strSubstring = strSubstring.substring(0, iIndexOf2);
        }
        for (String str2 : strSubstring.split("&")) {
            if (!str2.isEmpty()) {
                int iIndexOf3 = str2.indexOf(61);
                String strUrlDecode = urlDecode(iIndexOf3 >= 0 ? str2.substring(0, iIndexOf3) : str2);
                String strUrlDecode2 = iIndexOf3 >= 0 ? urlDecode(str2.substring(iIndexOf3 + 1)) : "";
                List arrayList = (List) linkedHashMap.get(strUrlDecode);
                if (arrayList == null) {
                    arrayList = new ArrayList();
                    linkedHashMap.put(strUrlDecode, arrayList);
                }
                arrayList.add(strUrlDecode2);
            }
        }
        return linkedHashMap;
    }

    private static String urlDecode(String str) {
        try {
            return URLDecoder.decode(str, "UTF-8");
        } catch (Throwable th) {
            return str;
        }
    }

    private static String queryStr(Map<String, List<String>> map, String str, String str2) {
        String str3;
        List<String> list = map.get(str);
        return (list == null || list.isEmpty() || (str3 = list.get(0)) == null || str3.isEmpty()) ? str2 : str3;
    }

    private static int queryInt(Map<String, List<String>> map, String str, int i9) {
        String strQueryStr = queryStr(map, str, null);
        if (strQueryStr == null) {
            return i9;
        }
        try {
            return Integer.parseInt(strQueryStr);
        } catch (NumberFormatException e8) {
            return i9;
        }
    }

    private static Integer queryOptInt(Map<String, List<String>> map, String str) {
        String strQueryStr = queryStr(map, str, null);
        if (strQueryStr == null) {
            return null;
        }
        try {
            return Integer.valueOf(strQueryStr);
        } catch (NumberFormatException e8) {
            return null;
        }
    }

    private static long queryLong(Map<String, List<String>> map, String str, long j) {
        String strQueryStr = queryStr(map, str, null);
        if (strQueryStr == null) {
            return j;
        }
        try {
            return Long.parseLong(strQueryStr);
        } catch (NumberFormatException e8) {
            return j;
        }
    }

    private static List<Long> queryLongList(Map<String, List<String>> map, String str) {
        ArrayList arrayList = new ArrayList();
        List<String> list = map.get(str);
        if (list == null && str.endsWith("[]")) {
            list = map.get(str.substring(0, str.length() - 2));
        }
        if (list == null) {
            return arrayList;
        }
        for (String str2 : list) {
            if (str2 != null && !str2.isEmpty()) {
                for (String str3 : str2.split(",")) {
                    try {
                        arrayList.add(Long.valueOf(Long.parseLong(str3.trim())));
                    } catch (NumberFormatException e8) {
                    }
                }
            }
        }
        return arrayList;
    }
}
