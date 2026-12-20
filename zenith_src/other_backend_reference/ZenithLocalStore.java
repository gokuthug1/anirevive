package com.zenith.backend;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/* JADX INFO: loaded from: classes2.dex */
public final class ZenithLocalStore {
    private static final String[] AVATAR_URLS = {"https://s4.anilist.co/file/anilistcdn/character/large/b127691-9zqh1xpIubn7.png", "https://s4.anilist.co/file/anilistcdn/character/large/b45627-CR68RyZmddGG.png", "https://s4.anilist.co/file/anilistcdn/character/large/b40-MNypXsxSRb1R.png", "https://s4.anilist.co/file/anilistcdn/character/large/b27-Z5O02kQUydpT.jpg", "https://s4.anilist.co/file/anilistcdn/character/large/b40882-dsj7IP943WFF.jpg", "https://s4.anilist.co/file/anilistcdn/character/large/b62-S7oAeA9WInjV.png", "https://s4.anilist.co/file/anilistcdn/character/large/b417-gVLmIJu9phcK.png", "https://s4.anilist.co/file/anilistcdn/character/large/b88572-IzTwXEHSobRs.jpg"};
    private static final String KEY_CURRENT_EMAIL = "current_email";
    private static final String KEY_MOVIE_CACHE = "movie_cache_";
    private static final String KEY_USERS = "users_json";
    private static final String PREF_NAME = "zenith_local_store";
    private final Context appContext;
    private final SharedPreferences prefs;

    public ZenithLocalStore(Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = this.appContext.getSharedPreferences("zenith_local_store", 0);
    }

    public void cacheMovieJson(long j, JSONObject jSONObject) {
        if (j <= 0 || jSONObject == null) {
            return;
        }
        try {
            this.prefs.edit().putString(KEY_MOVIE_CACHE + j, jSONObject.toString()).apply();
        } catch (Throwable th) {
        }
    }

    public JSONObject getCachedMovieJson(long j) {
        String string = this.prefs.getString(KEY_MOVIE_CACHE + j, null);
        if (string == null || string.isEmpty()) {
            return null;
        }
        try {
            return new JSONObject(string);
        } catch (Throwable th) {
            return null;
        }
    }

    private synchronized JSONObject getUsersMap() {
        try {
        } catch (Throwable th) {
            return new JSONObject();
        }
        return new JSONObject(this.prefs.getString(KEY_USERS, "{}"));
    }

    private synchronized void saveUsersMap(JSONObject jSONObject) {
        this.prefs.edit().putString(KEY_USERS, jSONObject.toString()).apply();
    }

    private String currentEmailOrNull() {
        String string = this.prefs.getString(KEY_CURRENT_EMAIL, "");
        if (string == null || string.isEmpty()) {
            return null;
        }
        return string;
    }

    private String scopeKey() {
        String strCurrentEmailOrNull = currentEmailOrNull();
        return strCurrentEmailOrNull == null ? "guest" : sha256(strCurrentEmailOrNull).substring(0, 16);
    }

    public static JSONObject buildAvatarJson(long j) {
        int iMax = ((int) (Math.max(1L, j) - 1)) % AVATAR_URLS.length;
        String str = AVATAR_URLS[iMax];
        JSONObject jSONObject = new JSONObject();
        try {
            jSONObject.put("id", ((long) iMax) + 1);
            jSONObject.put("url", str);
            jSONObject.put("path", str);
            jSONObject.put("group", 1);
        } catch (JSONException e8) {
        }
        return jSONObject;
    }

    public String getAvatarsApiJson() throws JSONException {
        JSONArray jSONArray = new JSONArray();
        for (int i9 = 0; i9 < AVATAR_URLS.length; i9++) {
            jSONArray.put(buildAvatarJson(((long) i9) + 1));
        }
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("avatars", jSONArray);
        return wrapSuccess(jSONObject);
    }

    private JSONObject toUserResponseJson(JSONObject jSONObject) throws JSONException {
        long jOptLong = jSONObject.optLong("avatar_id", 1L);
        JSONObject jSONObjectBuildAvatarJson = buildAvatarJson(jOptLong > 0 ? jOptLong : 1L);
        String strOptString = jSONObject.optString("photo_url", "");
        if (!strOptString.isEmpty()) {
            jOptLong = -1;
            jSONObjectBuildAvatarJson.put("id", -1L);
            jSONObjectBuildAvatarJson.put("url", strOptString);
            jSONObjectBuildAvatarJson.put("path", strOptString);
        }
        JSONObject jSONObject2 = new JSONObject();
        jSONObject2.put("id", jSONObject.optLong("id", 1001L));
        jSONObject2.put("name", jSONObject.optString("name", "Local Profile"));
        jSONObject2.put("email", jSONObject.optString("email", ""));
        jSONObject2.put("status", 1);
        jSONObject2.put("country", "US");
        jSONObject2.put("avatar", jSONObjectBuildAvatarJson);
        jSONObject2.put("avatar_id", jOptLong);
        jSONObject2.put("is_email_verified", 1);
        jSONObject2.put("has_password", 0);
        return jSONObject2;
    }

    public synchronized void setCustomAvatar(String str) {
        try {
            JSONObject usersMap = getUsersMap();
            String strCurrentEmailOrNull = currentEmailOrNull();
            JSONObject jSONObjectOptJSONObject = strCurrentEmailOrNull != null ? usersMap.optJSONObject(strCurrentEmailOrNull) : null;
            if (jSONObjectOptJSONObject == null) {
                strCurrentEmailOrNull = "local";
                jSONObjectOptJSONObject = ensureLocalUserRec(usersMap);
            }
            if (str == null || str.trim().isEmpty()) {
                jSONObjectOptJSONObject.remove("photo_url");
                if (jSONObjectOptJSONObject.optLong("avatar_id", -1L) <= 0) {
                    jSONObjectOptJSONObject.put("avatar_id", 1L);
                }
            } else {
                jSONObjectOptJSONObject.put("photo_url", str.trim());
                jSONObjectOptJSONObject.put("avatar_id", -1L);
            }
            usersMap.put(strCurrentEmailOrNull, jSONObjectOptJSONObject);
            saveUsersMap(usersMap);
        } catch (Throwable th) {
        }
    }

    public synchronized void setPresetAvatar(long j) {
        try {
            JSONObject usersMap = getUsersMap();
            String strCurrentEmailOrNull = currentEmailOrNull();
            JSONObject jSONObjectOptJSONObject = strCurrentEmailOrNull != null ? usersMap.optJSONObject(strCurrentEmailOrNull) : null;
            if (jSONObjectOptJSONObject == null) {
                strCurrentEmailOrNull = "local";
                jSONObjectOptJSONObject = ensureLocalUserRec(usersMap);
            }
            if (j <= 0) {
                j = 1;
            }
            jSONObjectOptJSONObject.put("avatar_id", j);
            jSONObjectOptJSONObject.remove("photo_url");
            usersMap.put(strCurrentEmailOrNull, jSONObjectOptJSONObject);
            saveUsersMap(usersMap);
        } catch (Throwable th) {
        }
    }

    public synchronized String getCustomAvatarOrNull() {
        try {
            JSONObject usersMap = getUsersMap();
            String strCurrentEmailOrNull = currentEmailOrNull();
            JSONObject jSONObjectOptJSONObject = strCurrentEmailOrNull != null ? usersMap.optJSONObject(strCurrentEmailOrNull) : null;
            if (jSONObjectOptJSONObject == null) {
                jSONObjectOptJSONObject = usersMap.optJSONObject("local");
            }
            if (jSONObjectOptJSONObject == null) {
                return null;
            }
            String strTrim = jSONObjectOptJSONObject.optString("photo_url", "").trim();
            return strTrim.isEmpty() ? null : strTrim;
        } catch (Throwable th) {
            return null;
        }
    }

    private JSONObject toLoginResultJson(JSONObject jSONObject) throws JSONException {
        JSONObject jSONObject2 = new JSONObject();
        jSONObject2.put("token", "zenith_" + jSONObject.optString("token", UUID.randomUUID().toString()));
        jSONObject2.put("expires", "2099-12-31T23:59:59.000Z");
        JSONObject jSONObject3 = new JSONObject();
        jSONObject3.put("token", "zenith_ref_" + UUID.randomUUID().toString());
        jSONObject3.put("expires", "2099-12-31T23:59:59.000Z");
        JSONObject jSONObject4 = new JSONObject();
        jSONObject4.put("access", jSONObject2);
        jSONObject4.put("refresh", jSONObject3);
        JSONObject jSONObject5 = new JSONObject();
        jSONObject5.put("user", toUserResponseJson(jSONObject));
        jSONObject5.put("tokens", jSONObject4);
        return jSONObject5;
    }

    public ApiReply register(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            String lowerCase = jSONObject.optString("email", "").trim().toLowerCase(Locale.US);
            String strTrim = jSONObject.optString("name", "").trim();
            String strOptString = jSONObject.optString("password", "");
            if (!lowerCase.isEmpty() && lowerCase.contains("@")) {
                if (strTrim.isEmpty()) {
                    strTrim = lowerCase.substring(0, lowerCase.indexOf(64));
                }
                if (strOptString.length() < 4) {
                    return ApiReply.error(400, "Password must be at least 4 characters.");
                }
                synchronized (this) {
                    JSONObject usersMap = getUsersMap();
                    if (usersMap.has(lowerCase)) {
                        return ApiReply.error(400, "An account with this email already exists.");
                    }
                    long jAbs = Math.abs(lowerCase.hashCode()) + 1000;
                    JSONObject jSONObject2 = new JSONObject();
                    jSONObject2.put("id", jAbs);
                    jSONObject2.put("email", lowerCase);
                    jSONObject2.put("name", strTrim);
                    jSONObject2.put("password_hash", sha256(strOptString));
                    jSONObject2.put("avatar_id", (jAbs % ((long) AVATAR_URLS.length)) + 1);
                    jSONObject2.put("token", UUID.randomUUID().toString());
                    usersMap.put(lowerCase, jSONObject2);
                    saveUsersMap(usersMap);
                    this.prefs.edit().putString(KEY_CURRENT_EMAIL, lowerCase).apply();
                    return ApiReply.ok(wrapSuccess(toLoginResultJson(jSONObject2)));
                }
            }
            return ApiReply.error(400, "Please enter a valid email address.");
        } catch (Throwable th) {
            return ApiReply.error(400, "Registration failed.");
        }
    }

    public ApiReply login(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            String lowerCase = jSONObject.optString("email", "").trim().toLowerCase(Locale.US);
            String strOptString = jSONObject.optString("password", "");
            synchronized (this) {
                JSONObject usersMap = getUsersMap();
                JSONObject jSONObjectOptJSONObject = usersMap.optJSONObject(lowerCase);
                if (jSONObjectOptJSONObject != null && sha256(strOptString).equals(jSONObjectOptJSONObject.optString("password_hash", ""))) {
                    jSONObjectOptJSONObject.put("token", UUID.randomUUID().toString());
                    usersMap.put(lowerCase, jSONObjectOptJSONObject);
                    saveUsersMap(usersMap);
                    this.prefs.edit().putString(KEY_CURRENT_EMAIL, lowerCase).apply();
                    return ApiReply.ok(wrapSuccess(toLoginResultJson(jSONObjectOptJSONObject)));
                }
                return ApiReply.error(400, "Invalid email or password.");
            }
        } catch (Throwable th) {
            return ApiReply.error(400, "Login failed.");
        }
    }

    private synchronized JSONObject ensureLocalUserRec(JSONObject jSONObject) throws JSONException {
        JSONObject jSONObjectOptJSONObject;
        jSONObjectOptJSONObject = jSONObject.optJSONObject("local");
        if (jSONObjectOptJSONObject == null) {
            jSONObjectOptJSONObject = new JSONObject();
            jSONObjectOptJSONObject.put("id", 1001L);
            jSONObjectOptJSONObject.put("email", "");
            jSONObjectOptJSONObject.put("name", "Local Profile");
            jSONObjectOptJSONObject.put("avatar_id", 1L);
            jSONObject.put("local", jSONObjectOptJSONObject);
            saveUsersMap(jSONObject);
        }
        return jSONObjectOptJSONObject;
    }

    public ApiReply userInfo() {
        ApiReply apiReplyOk;
        try {
            synchronized (this) {
                JSONObject usersMap = getUsersMap();
                String strCurrentEmailOrNull = currentEmailOrNull();
                JSONObject jSONObjectOptJSONObject = strCurrentEmailOrNull != null ? usersMap.optJSONObject(strCurrentEmailOrNull) : null;
                if (jSONObjectOptJSONObject == null) {
                    jSONObjectOptJSONObject = ensureLocalUserRec(usersMap);
                }
                JSONObject jSONObject = new JSONObject();
                jSONObject.put("user", toUserResponseJson(jSONObjectOptJSONObject));
                apiReplyOk = ApiReply.ok(wrapSuccess(jSONObject));
            }
            return apiReplyOk;
        } catch (Throwable th) {
            return ApiReply.error(401, "Failed to load user info.");
        }
    }

    public ApiReply updateUserInfo(String str) {
        ApiReply apiReplyOk;
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            synchronized (this) {
                JSONObject usersMap = getUsersMap();
                String strCurrentEmailOrNull = currentEmailOrNull();
                JSONObject jSONObjectOptJSONObject = strCurrentEmailOrNull != null ? usersMap.optJSONObject(strCurrentEmailOrNull) : null;
                if (jSONObjectOptJSONObject == null) {
                    strCurrentEmailOrNull = "local";
                    jSONObjectOptJSONObject = ensureLocalUserRec(usersMap);
                }
                if (jSONObject.has("name")) {
                    String strTrim = jSONObject.optString("name", "").trim();
                    if (!strTrim.isEmpty()) {
                        jSONObjectOptJSONObject.put("name", strTrim);
                    }
                }
                if (jSONObject.has("avatar_id") && !jSONObject.isNull("avatar_id")) {
                    long jOptLong = jSONObject.optLong("avatar_id", 1L);
                    if (jOptLong > 0) {
                        jSONObjectOptJSONObject.put("avatar_id", jOptLong);
                        jSONObjectOptJSONObject.remove("photo_url");
                    } else {
                        jSONObjectOptJSONObject.put("avatar_id", -1L);
                    }
                }
                usersMap.put(strCurrentEmailOrNull, jSONObjectOptJSONObject);
                saveUsersMap(usersMap);
                JSONObject jSONObject2 = new JSONObject();
                jSONObject2.put("user", toUserResponseJson(jSONObjectOptJSONObject));
                apiReplyOk = ApiReply.ok(wrapSuccess(jSONObject2));
            }
            return apiReplyOk;
        } catch (Throwable th) {
            return ApiReply.error(400, "Could not update profile.");
        }
    }

    public ApiReply changePassword(String str) {
        String strCurrentEmailOrNull = currentEmailOrNull();
        if (strCurrentEmailOrNull == null) {
            return ApiReply.error(401, "Not signed in.");
        }
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            String strOptString = jSONObject.optString("old_password", "");
            String strOptString2 = jSONObject.optString("new_password", "");
            if (strOptString2.length() < 4) {
                return ApiReply.error(400, "New password must be at least 4 characters.");
            }
            synchronized (this) {
                JSONObject usersMap = getUsersMap();
                JSONObject jSONObjectOptJSONObject = usersMap.optJSONObject(strCurrentEmailOrNull);
                if (jSONObjectOptJSONObject == null) {
                    return ApiReply.error(401, "Account not found.");
                }
                if (!strOptString.isEmpty() && !sha256(strOptString).equals(jSONObjectOptJSONObject.optString("password_hash", ""))) {
                    return ApiReply.error(400, "Current password is incorrect.");
                }
                jSONObjectOptJSONObject.put("password_hash", sha256(strOptString2));
                usersMap.put(strCurrentEmailOrNull, jSONObjectOptJSONObject);
                saveUsersMap(usersMap);
                return ApiReply.ok("{}");
            }
        } catch (Throwable th) {
            return ApiReply.error(400, "Password update failed.");
        }
    }

    public ApiReply loginWithGoogle(String str) {
        return ApiReply.error(404, "Sign-in is disabled.");
    }

    public ApiReply logout() {
        this.prefs.edit().remove(KEY_CURRENT_EMAIL).apply();
        return ApiReply.ok("{}");
    }

    private UserSummary getCurrentUserSummary() {
        JSONObject jSONObjectOptJSONObject;
        String strCurrentEmailOrNull = currentEmailOrNull();
        if (strCurrentEmailOrNull != null && (jSONObjectOptJSONObject = getUsersMap().optJSONObject(strCurrentEmailOrNull)) != null) {
            return new UserSummary(jSONObjectOptJSONObject.optLong("id", 1001L), jSONObjectOptJSONObject.optString("name", "Local Profile"), strCurrentEmailOrNull, jSONObjectOptJSONObject.optLong("avatar_id", 1L));
        }
        return new UserSummary(1001L, "Local Profile", "", 1L);
    }

    private String watchlistPrefKey() {
        return "watchlist_" + scopeKey();
    }

    private synchronized JSONObject getWatchlistMap() {
        try {
        } catch (Throwable th) {
            return new JSONObject();
        }
        return new JSONObject(this.prefs.getString(watchlistPrefKey(), "{}"));
    }

    private synchronized void saveWatchlistMap(JSONObject jSONObject) {
        this.prefs.edit().putString(watchlistPrefKey(), jSONObject.toString()).apply();
    }

    public boolean isInWatchlist(long j) {
        return getWatchlistMap().has(String.valueOf(j));
    }

    public boolean isPinned(long j) {
        JSONObject jSONObjectOptJSONObject = getWatchlistMap().optJSONObject(String.valueOf(j));
        return jSONObjectOptJSONObject != null && jSONObjectOptJSONObject.optInt("is_pin", 0) == 1;
    }

    public void decorateMovie(JSONObject jSONObject) {
        if (jSONObject == null) {
            return;
        }
        long jOptLong = jSONObject.optLong("id", 0L);
        try {
            int i9 = 1;
            jSONObject.put("in_watch_list", isInWatchlist(jOptLong) ? 1 : 0);
            if (!isPinned(jOptLong)) {
                i9 = 0;
            }
            jSONObject.put("is_pin", i9);
        } catch (JSONException e8) {
        }
    }

    public String getWatchListIdsJson() throws JSONException {
        JSONObject watchlistMap = getWatchlistMap();
        JSONArray jSONArray = new JSONArray();
        Iterator<String> itKeys = watchlistMap.keys();
        while (itKeys.hasNext()) {
            try {
                jSONArray.put(Long.parseLong(itKeys.next()));
            } catch (NumberFormatException e8) {
            }
        }
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("ids", jSONArray);
        return wrapSuccess(jSONObject);
    }

    public ApiReply addWatchList(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            long jOptLong = new JSONObject(str).optLong("movie_id", 0L);
            if (jOptLong <= 0) {
                return ApiReply.error(400, "Invalid anime id");
            }
            synchronized (this) {
                JSONObject watchlistMap = getWatchlistMap();
                JSONObject jSONObjectOptJSONObject = watchlistMap.optJSONObject(String.valueOf(jOptLong));
                if (jSONObjectOptJSONObject == null) {
                    jSONObjectOptJSONObject = new JSONObject();
                }
                jSONObjectOptJSONObject.put("id", jOptLong);
                jSONObjectOptJSONObject.put("is_pin", jSONObjectOptJSONObject.optInt("is_pin", 0));
                jSONObjectOptJSONObject.put("added_at", System.currentTimeMillis());
                watchlistMap.put(String.valueOf(jOptLong), jSONObjectOptJSONObject);
                saveWatchlistMap(watchlistMap);
            }
            return ApiReply.ok(wrapSuccess(new JSONObject()));
        } catch (Throwable th) {
            return ApiReply.error(400, "Failed to update My List");
        }
    }

    public ApiReply removeWatchList(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            long jOptLong = new JSONObject(str).optLong("movie_id", 0L);
            synchronized (this) {
                JSONObject watchlistMap = getWatchlistMap();
                watchlistMap.remove(String.valueOf(jOptLong));
                saveWatchlistMap(watchlistMap);
            }
            return ApiReply.ok(wrapSuccess(new JSONObject()));
        } catch (Throwable th) {
            return ApiReply.error(400, "Failed to update My List");
        }
    }

    public ApiReply pinMovie(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            long jOptLong = jSONObject.optLong("movie_id", 0L);
            int iOptInt = jSONObject.optInt("is_pin", 0);
            synchronized (this) {
                JSONObject watchlistMap = getWatchlistMap();
                JSONObject jSONObjectOptJSONObject = watchlistMap.optJSONObject(String.valueOf(jOptLong));
                if (jSONObjectOptJSONObject == null) {
                    jSONObjectOptJSONObject = new JSONObject();
                    jSONObjectOptJSONObject.put("id", jOptLong);
                    jSONObjectOptJSONObject.put("added_at", System.currentTimeMillis());
                }
                jSONObjectOptJSONObject.put("is_pin", iOptInt == 1 ? 1 : 0);
                watchlistMap.put(String.valueOf(jOptLong), jSONObjectOptJSONObject);
                saveWatchlistMap(watchlistMap);
            }
            return ApiReply.ok("{}");
        } catch (Throwable th) {
            return ApiReply.error(400, "Pin update failed");
        }
    }

    public synchronized void addMalImportedIds(List<Long> list, boolean z9) {
        try {
            JSONObject jSONObject = z9 ? new JSONObject() : getWatchlistMap();
            long jCurrentTimeMillis = System.currentTimeMillis();
            for (Long l9 : list) {
                if (l9 != null && l9.longValue() > 0) {
                    String strValueOf = String.valueOf(l9);
                    if (!jSONObject.has(strValueOf)) {
                        try {
                            JSONObject jSONObject2 = new JSONObject();
                            jSONObject2.put("id", l9);
                            jSONObject2.put("is_pin", 0);
                            long j = 1 + jCurrentTimeMillis;
                            try {
                                jSONObject2.put("added_at", jCurrentTimeMillis);
                                jSONObject.put(strValueOf, jSONObject2);
                                jCurrentTimeMillis = j;
                            } catch (JSONException e8) {
                                jCurrentTimeMillis = j;
                            }
                        } catch (JSONException e9) {
                        }
                    }
                }
            }
            saveWatchlistMap(jSONObject);
        } catch (Throwable th) {
            throw th;
        }
    }

    public String getWatchListPageJson(int i9, int i10, AniListClient aniListClient) throws JSONException {
        JSONObject watchlistMap = getWatchlistMap();
        ArrayList arrayList = new ArrayList();
        Iterator<String> itKeys = watchlistMap.keys();
        while (itKeys.hasNext()) {
            JSONObject jSONObjectOptJSONObject = watchlistMap.optJSONObject(itKeys.next());
            if (jSONObjectOptJSONObject != null) {
                arrayList.add(jSONObjectOptJSONObject);
            }
        }
        Collections.sort(arrayList, new Comparator<JSONObject>() { // from class: com.zenith.backend.ZenithLocalStore.1
            @Override // java.util.Comparator
            public int compare(JSONObject jSONObject, JSONObject jSONObject2) {
                int iCompare = Integer.compare(jSONObject2.optInt("is_pin", 0), jSONObject.optInt("is_pin", 0));
                return iCompare != 0 ? iCompare : Long.compare(jSONObject2.optLong("added_at", 0L), jSONObject.optLong("added_at", 0L));
            }
        });
        int size = arrayList.size();
        int iMax = Math.max(1, i10);
        int iMax2 = Math.max(1, ((size + iMax) - 1) / iMax);
        int iMax3 = Math.max(0, (Math.max(1, i9) - 1) * iMax);
        int iMin = Math.min(size, iMax3 + iMax);
        JSONArray jSONArray = new JSONArray();
        ArrayList arrayList2 = new ArrayList();
        for (int i11 = iMax3; i11 < iMin; i11++) {
            long jOptLong = ((JSONObject) arrayList.get(i11)).optLong("id", 0L);
            if (jOptLong > 0 && getCachedMovieJson(jOptLong) == null) {
                arrayList2.add(Long.valueOf(jOptLong));
            }
        }
        if (!arrayList2.isEmpty()) {
            aniListClient.prefetchMoviesByIds(arrayList2);
        }
        while (iMax3 < iMin) {
            JSONObject cachedMovieJson = getCachedMovieJson(((JSONObject) arrayList.get(iMax3)).optLong("id", 0L));
            if (cachedMovieJson != null) {
                decorateMovie(cachedMovieJson);
                jSONArray.put(cachedMovieJson);
            }
            iMax3++;
        }
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("page", i9);
        jSONObject.put("limit", iMax);
        jSONObject.put("total_pages", iMax2);
        jSONObject.put("count", size);
        jSONObject.put("rows", jSONArray);
        return wrapSuccess(jSONObject);
    }

    private String cwPrefKey() {
        return "cw_" + scopeKey();
    }

    private synchronized JSONObject getContinueWatchMap() {
        try {
        } catch (Throwable th) {
            return new JSONObject();
        }
        return new JSONObject(this.prefs.getString(cwPrefKey(), "{}"));
    }

    private synchronized void saveContinueWatchMap(JSONObject jSONObject) {
        this.prefs.edit().putString(cwPrefKey(), jSONObject.toString()).commit();
    }

    public void recordContinueWatchSync(long j, long j4, int i9, long j9, int i10) {
        if (j4 <= 0) {
            return;
        }
        long jMovieIdFromEpisodeId = j <= 0 ? AniListClient.movieIdFromEpisodeId(j4) : j;
        int iEpNumFromEpisodeId = i9 <= 0 ? AniListClient.epNumFromEpisodeId(j4) : i9;
        if (jMovieIdFromEpisodeId <= 0) {
            return;
        }
        try {
            long jCurrentTimeMillis = System.currentTimeMillis() / 1000;
            UserSummary currentUserSummary = getCurrentUserSummary();
            synchronized (this) {
                try {
                    JSONObject continueWatchMap = getContinueWatchMap();
                    JSONObject jSONObject = new JSONObject();
                    jSONObject.put("id", jMovieIdFromEpisodeId);
                    jSONObject.put("user_id", currentUserSummary.id);
                    jSONObject.put("movie_id", jMovieIdFromEpisodeId);
                    jSONObject.put("episode_id", j4);
                    jSONObject.put("episode_number", iEpNumFromEpisodeId);
                    jSONObject.put("time", Math.max(0L, j9));
                    jSONObject.put("percent", Math.max(1, Math.min(100, i10)));
                    jSONObject.put("updated_at", jCurrentTimeMillis);
                    continueWatchMap.put(String.valueOf(jMovieIdFromEpisodeId), jSONObject);
                    saveContinueWatchMap(continueWatchMap);
                } catch (Throwable th) {
                    throw th;
                }
            }
        } catch (Throwable th2) {
        }
    }

    public ApiReply saveContinueWatch(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            long jOptLong = jSONObject.optLong("episode_id", 0L);
            long jMax = Math.max(0L, jSONObject.optLong("time", 0L));
            int iMax = Math.max(1, Math.min(100, jSONObject.optInt("percent", 1)));
            if (jOptLong <= 0) {
                return ApiReply.ok("{}");
            }
            recordContinueWatchSync(AniListClient.movieIdFromEpisodeId(jOptLong), jOptLong, AniListClient.epNumFromEpisodeId(jOptLong), jMax, iMax);
            ZenithPlayerHelper.markHistoryDirty();
            return ApiReply.ok("{}");
        } catch (Throwable th) {
            return ApiReply.ok("{}");
        }
    }

    public ApiReply deleteContinueWatch(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            long jOptLong = new JSONObject(str).optLong("movieId", 0L);
            synchronized (this) {
                JSONObject continueWatchMap = getContinueWatchMap();
                continueWatchMap.remove(String.valueOf(jOptLong));
                saveContinueWatchMap(continueWatchMap);
            }
        } catch (Throwable th) {
        }
        return ApiReply.ok("{}");
    }

    public List<JSONObject> getContinueWatchForMovie(long j) {
        ArrayList arrayList = new ArrayList();
        JSONObject jSONObjectOptJSONObject = getContinueWatchMap().optJSONObject(String.valueOf(j));
        if (jSONObjectOptJSONObject != null) {
            arrayList.add(jSONObjectOptJSONObject);
        }
        return arrayList;
    }

    public JSONArray buildContinueWatchRows(int i9, int i10, AniListClient aniListClient) throws JSONException {
        JSONObject continueWatchMap = getContinueWatchMap();
        ArrayList arrayList = new ArrayList();
        Iterator<String> itKeys = continueWatchMap.keys();
        while (itKeys.hasNext()) {
            JSONObject jSONObjectOptJSONObject = continueWatchMap.optJSONObject(itKeys.next());
            if (jSONObjectOptJSONObject != null) {
                arrayList.add(jSONObjectOptJSONObject);
            }
        }
        Collections.sort(arrayList, new Comparator<JSONObject>() { // from class: com.zenith.backend.ZenithLocalStore.2
            @Override // java.util.Comparator
            public int compare(JSONObject jSONObject, JSONObject jSONObject2) {
                return Long.compare(jSONObject2.optLong("updated_at", 0L), jSONObject.optLong("updated_at", 0L));
            }
        });
        int iMax = Math.max(1, i10);
        int iMax2 = Math.max(0, (Math.max(1, i9) - 1) * iMax);
        int iMin = Math.min(arrayList.size(), iMax + iMax2);
        ArrayList arrayList2 = new ArrayList();
        for (int i11 = iMax2; i11 < iMin; i11++) {
            long jOptLong = ((JSONObject) arrayList.get(i11)).optLong("movie_id", 0L);
            if (jOptLong > 0 && getCachedMovieJson(jOptLong) == null) {
                arrayList2.add(Long.valueOf(jOptLong));
            }
        }
        if (!arrayList2.isEmpty()) {
            aniListClient.prefetchMoviesByIds(arrayList2);
        }
        JSONArray jSONArray = new JSONArray();
        while (iMax2 < iMin) {
            JSONObject jSONObject = new JSONObject(((JSONObject) arrayList.get(iMax2)).toString());
            JSONObject cachedMovieJson = getCachedMovieJson(jSONObject.optLong("movie_id", 0L));
            if (cachedMovieJson != null) {
                decorateMovie(cachedMovieJson);
                jSONObject.put("movie", cachedMovieJson);
                jSONArray.put(jSONObject);
            }
            iMax2++;
        }
        return jSONArray;
    }

    public String getContinueWatchPageJson(int i9, int i10, AniListClient aniListClient) throws JSONException {
        JSONArray jSONArrayBuildContinueWatchRows = buildContinueWatchRows(i9, i10, aniListClient);
        int length = getContinueWatchMap().length();
        int iMax = Math.max(1, i10);
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("page", i9);
        jSONObject.put("limit", iMax);
        jSONObject.put("total_pages", Math.max(1, ((length + iMax) - 1) / iMax));
        jSONObject.put("count", length);
        jSONObject.put("rows", jSONArrayBuildContinueWatchRows);
        return wrapSuccess(jSONObject);
    }

    private synchronized JSONObject getUserVotesMap() {
        try {
        } catch (Throwable th) {
            return new JSONObject();
        }
        return new JSONObject(this.prefs.getString("votes_" + scopeKey(), "{}"));
    }

    public ApiReply submitMovieVote(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            long jOptLong = jSONObject.optLong("movie_id", 0L);
            int iOptInt = jSONObject.optInt("vote", 5);
            synchronized (this) {
                JSONObject userVotesMap = getUserVotesMap();
                userVotesMap.put(String.valueOf(jOptLong), iOptInt);
                this.prefs.edit().putString("votes_" + scopeKey(), userVotesMap.toString()).apply();
            }
            return ApiReply.ok(wrapSuccess(new JSONObject()));
        } catch (Throwable th) {
            return ApiReply.error(400, "Failed to submit vote");
        }
    }

    public String getMovieVoteJson(long j) throws JSONException {
        JSONObject cachedMovieJson = getCachedMovieJson(j);
        double dOptDouble = cachedMovieJson != null ? cachedMovieJson.optDouble("mal_score", 8.0d) : 8.0d;
        double dMax = Math.max(1.0d, Math.min(5.0d, (dOptDouble > 0.0d ? dOptDouble : 8.0d) / 2.0d));
        int iOptInt = getUserVotesMap().optInt(String.valueOf(j), 0);
        int iRound = (int) Math.round(dMax * 20.0d);
        int[] iArr = new int[5];
        iArr[0] = 2;
        iArr[1] = 4;
        iArr[2] = 10;
        iArr[3] = 30;
        iArr[4] = iRound;
        if (iOptInt >= 1 && iOptInt <= 5) {
            int i9 = iOptInt - 1;
            iArr[i9] = iArr[i9] + 1;
        }
        JSONArray jSONArray = new JSONArray();
        for (int i10 = 5; i10 >= 1; i10--) {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("score", i10);
            jSONObject.put("count", iArr[i10 - 1]);
            jSONArray.put(jSONObject);
        }
        JSONObject jSONObject2 = new JSONObject();
        jSONObject2.put("movieId", j);
        jSONObject2.put("voteData", jSONArray);
        return wrapSuccess(jSONObject2);
    }

    private synchronized JSONObject getCommentsDb() {
        try {
        } catch (Throwable th) {
            return new JSONObject();
        }
        return new JSONObject(this.prefs.getString("comments_db_v1", "{}"));
    }

    private synchronized void saveCommentsDb(JSONObject jSONObject) {
        this.prefs.edit().putString("comments_db_v1", jSONObject.toString()).apply();
    }

    public ApiReply addComment(String str) {
        UserSummary currentUserSummary = getCurrentUserSummary();
        if (currentUserSummary.id == 0) {
            return ApiReply.error(401, "Please sign in to post comments.");
        }
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            long jOptLong = jSONObject.optLong("movie_id", 0L);
            String strTrim = jSONObject.optString("content", "").trim();
            if (strTrim.isEmpty()) {
                return ApiReply.error(400, "Comment cannot be empty.");
            }
            long jCurrentTimeMillis = System.currentTimeMillis();
            JSONObject jSONObject2 = new JSONObject();
            jSONObject2.put("_id", UUID.randomUUID().toString());
            jSONObject2.put("userId", currentUserSummary.id);
            jSONObject2.put("movieId", jOptLong);
            jSONObject2.put("content", strTrim);
            jSONObject2.put("totalLike", 0);
            jSONObject2.put("totalChildren", 0);
            jSONObject2.put("parentId", JSONObject.NULL);
            jSONObject2.put("createdAt", jCurrentTimeMillis);
            jSONObject2.put("updatedAt", jCurrentTimeMillis);
            jSONObject2.put("_user_name", currentUserSummary.name);
            jSONObject2.put("_user_email", currentUserSummary.email);
            jSONObject2.put("_user_avatar", currentUserSummary.avatarId);
            synchronized (this) {
                JSONObject commentsDb = getCommentsDb();
                JSONArray jSONArrayOptJSONArray = commentsDb.optJSONArray(String.valueOf(jOptLong));
                if (jSONArrayOptJSONArray == null) {
                    jSONArrayOptJSONArray = new JSONArray();
                }
                JSONArray jSONArray = new JSONArray();
                jSONArray.put(jSONObject2);
                for (int i9 = 0; i9 < jSONArrayOptJSONArray.length(); i9++) {
                    jSONArray.put(jSONArrayOptJSONArray.get(i9));
                }
                commentsDb.put(String.valueOf(jOptLong), jSONArray);
                saveCommentsDb(commentsDb);
            }
            return ApiReply.ok(wrapSuccess(jSONObject2));
        } catch (Throwable th) {
            return ApiReply.error(400, "Could not post comment.");
        }
    }

    public ApiReply replyComment(String str) {
        ApiReply apiReplyOk;
        UserSummary currentUserSummary = getCurrentUserSummary();
        long jOptLong = 0;
        if (currentUserSummary.id == 0) {
            return ApiReply.error(401, "Please sign in to reply.");
        }
        try {
            JSONObject jSONObject = new JSONObject(str != null ? str : "{}");
            String strOptString = jSONObject.optString("commentId", "");
            String strTrim = jSONObject.optString("content", "").trim();
            if (!strTrim.isEmpty() && !strOptString.isEmpty()) {
                long jCurrentTimeMillis = System.currentTimeMillis();
                synchronized (this) {
                    JSONObject commentsDb = getCommentsDb();
                    Iterator<String> itKeys = commentsDb.keys();
                    while (itKeys.hasNext()) {
                        String next = itKeys.next();
                        JSONArray jSONArrayOptJSONArray = commentsDb.optJSONArray(next);
                        if (jSONArrayOptJSONArray != null) {
                            for (int i9 = 0; i9 < jSONArrayOptJSONArray.length(); i9++) {
                                JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i9);
                                if (jSONObjectOptJSONObject != null && strOptString.equals(jSONObjectOptJSONObject.optString("_id"))) {
                                    jSONObjectOptJSONObject.put("totalChildren", jSONObjectOptJSONObject.optInt("totalChildren", 0) + 1);
                                    jOptLong = jSONObjectOptJSONObject.optLong("movieId", Long.parseLong(next));
                                }
                            }
                        }
                    }
                    JSONObject jSONObject2 = new JSONObject();
                    jSONObject2.put("_id", UUID.randomUUID().toString());
                    jSONObject2.put("userId", currentUserSummary.id);
                    jSONObject2.put("movieId", jOptLong);
                    jSONObject2.put("content", strTrim);
                    jSONObject2.put("totalLike", 0);
                    jSONObject2.put("totalChildren", 0);
                    jSONObject2.put("parentId", strOptString);
                    jSONObject2.put("createdAt", jCurrentTimeMillis);
                    jSONObject2.put("updatedAt", jCurrentTimeMillis);
                    jSONObject2.put("_user_name", currentUserSummary.name);
                    jSONObject2.put("_user_email", currentUserSummary.email);
                    jSONObject2.put("_user_avatar", currentUserSummary.avatarId);
                    JSONArray jSONArrayOptJSONArray2 = commentsDb.optJSONArray("replies_" + strOptString);
                    if (jSONArrayOptJSONArray2 == null) {
                        jSONArrayOptJSONArray2 = new JSONArray();
                    }
                    jSONArrayOptJSONArray2.put(jSONObject2);
                    commentsDb.put("replies_" + strOptString, jSONArrayOptJSONArray2);
                    saveCommentsDb(commentsDb);
                    apiReplyOk = ApiReply.ok(wrapSuccess(jSONObject2));
                }
                return apiReplyOk;
            }
            return ApiReply.error(400, "Reply cannot be empty.");
        } catch (Throwable th) {
            return ApiReply.error(400, "Reply failed.");
        }
    }

    public ApiReply deleteComment(String str) {
        try {
            if (str == null) {
                str = "{}";
            }
            String strOptString = new JSONObject(str).optString("id", "");
            synchronized (this) {
                JSONObject commentsDb = getCommentsDb();
                Iterator<String> itKeys = commentsDb.keys();
                while (itKeys.hasNext()) {
                    String next = itKeys.next();
                    JSONArray jSONArrayOptJSONArray = commentsDb.optJSONArray(next);
                    if (jSONArrayOptJSONArray != null) {
                        JSONArray jSONArray = new JSONArray();
                        for (int i9 = 0; i9 < jSONArrayOptJSONArray.length(); i9++) {
                            JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i9);
                            if (jSONObjectOptJSONObject != null && !strOptString.equals(jSONObjectOptJSONObject.optString("_id"))) {
                                jSONArray.put(jSONObjectOptJSONObject);
                            }
                        }
                        commentsDb.put(next, jSONArray);
                    }
                }
                saveCommentsDb(commentsDb);
            }
            return ApiReply.ok(wrapSuccess(new JSONObject()));
        } catch (Throwable th) {
            return ApiReply.ok(wrapSuccess(new JSONObject()));
        }
    }

    /* JADX WARN: Code duplicated, block: B:22:0x0068 A[DONT_INVERT, PHI: r8
  0x0068: PHI (r8v2 boolean) = (r8v1 boolean), (r8v1 boolean), (r8v4 boolean) binds: [B:16:0x0055, B:18:0x0061, B:20:0x0065] A[DONT_GENERATE, DONT_INLINE]] */
    /* JADX WARN: Code duplicated, block: B:23:0x006a A[Catch: all -> 0x011d, TryCatch #1 {, blocks: (B:9:0x001e, B:11:0x003d, B:12:0x0042, B:13:0x004b, B:15:0x0051, B:17:0x0057, B:24:0x006d, B:23:0x006a, B:27:0x0074, B:28:0x009a, B:36:0x00be, B:37:0x00c2, B:39:0x00c8, B:42:0x00d7, B:46:0x00df, B:48:0x00e5, B:50:0x00eb, B:52:0x00f7, B:53:0x0107, B:55:0x010b, B:56:0x010e), top: B:66:0x001e, outer: #0 }] */
    /* JADX WARN: Code duplicated, block: B:34:0x00bb  */
    /* JADX WARN: Code duplicated, block: B:71:0x006d A[SYNTHETIC] */
    public ApiReply voteComment(String str, boolean z9) {
        JSONArray jSONArrayOptJSONArray;
        UserSummary currentUserSummary = getCurrentUserSummary();
        try {
            if (str == null) {
                str = "{}";
            }
            JSONObject jSONObject = new JSONObject(str);
            String strOptString = jSONObject.optString("commentId", "");
            int i9 = 1;
            int iOptInt = jSONObject.optInt("voteType", 1);
            synchronized (this) {
                JSONObject commentsDb = getCommentsDb();
                JSONArray jSONArrayOptJSONArray2 = commentsDb.optJSONArray("votes_" + currentUserSummary.id);
                if (jSONArrayOptJSONArray2 == null) {
                    jSONArrayOptJSONArray2 = new JSONArray();
                }
                JSONArray jSONArray = new JSONArray();
                boolean z10 = false;
                for (int i10 = 0; i10 < jSONArrayOptJSONArray2.length(); i10++) {
                    JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray2.optJSONObject(i10);
                    if (jSONObjectOptJSONObject != null && strOptString.equals(jSONObjectOptJSONObject.optString("comment"))) {
                        z10 = true;
                        if (!z9) {
                            if (jSONObjectOptJSONObject != null) {
                                jSONArray.put(jSONObjectOptJSONObject);
                            }
                        }
                    } else if (jSONObjectOptJSONObject != null) {
                        jSONArray.put(jSONObjectOptJSONObject);
                    }
                }
                if (!z9 && !z10) {
                    JSONObject jSONObject2 = new JSONObject();
                    jSONObject2.put("_id", UUID.randomUUID().toString());
                    jSONObject2.put("comment", strOptString);
                    jSONObject2.put("userId", currentUserSummary.id);
                    jSONObject2.put("type", iOptInt);
                    jSONArray.put(jSONObject2);
                }
                commentsDb.put("votes_" + currentUserSummary.id, jSONArray);
                if (z9) {
                    if (z10) {
                        i9 = -1;
                    } else {
                        i9 = 0;
                    }
                } else if (z10) {
                    i9 = 0;
                }
                if (i9 != 0) {
                    Iterator<String> itKeys = commentsDb.keys();
                    while (itKeys.hasNext()) {
                        String next = itKeys.next();
                        if (!next.startsWith("votes_") && (jSONArrayOptJSONArray = commentsDb.optJSONArray(next)) != null) {
                            for (int i11 = 0; i11 < jSONArrayOptJSONArray.length(); i11++) {
                                JSONObject jSONObjectOptJSONObject2 = jSONArrayOptJSONArray.optJSONObject(i11);
                                if (jSONObjectOptJSONObject2 != null && strOptString.equals(jSONObjectOptJSONObject2.optString("_id"))) {
                                    jSONObjectOptJSONObject2.put("totalLike", Math.max(0, jSONObjectOptJSONObject2.optInt("totalLike", 0) + i9));
                                }
                            }
                        }
                    }
                }
                saveCommentsDb(commentsDb);
            }
            return ApiReply.ok(wrapSuccess(new JSONObject()));
        } catch (Throwable th) {
            return ApiReply.ok(wrapSuccess(new JSONObject()));
        }
    }

    public String listCommentsJson(long j, int i9, int i10) throws JSONException {
        JSONObject commentsDb = getCommentsDb();
        JSONArray jSONArrayOptJSONArray = commentsDb.optJSONArray(String.valueOf(j));
        if (jSONArrayOptJSONArray == null) {
            jSONArrayOptJSONArray = new JSONArray();
        }
        int length = jSONArrayOptJSONArray.length();
        int iMax = Math.max(1, i10);
        int iMax2 = Math.max(0, (Math.max(1, i9) - 1) * iMax);
        int iMin = Math.min(length, iMax2 + iMax);
        JSONArray jSONArray = new JSONArray();
        JSONArray jSONArray2 = new JSONArray();
        HashSet hashSet = new HashSet();
        while (iMax2 < iMin) {
            JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(iMax2);
            if (jSONObjectOptJSONObject != null) {
                jSONArray.put(jSONObjectOptJSONObject);
                long jOptLong = jSONObjectOptJSONObject.optLong("userId", 0L);
                if (hashSet.add(Long.valueOf(jOptLong))) {
                    jSONArray2.put(userStubFromComment(jSONObjectOptJSONObject, jOptLong));
                }
            }
            iMax2++;
        }
        JSONArray jSONArrayOptJSONArray2 = commentsDb.optJSONArray("votes_" + getCurrentUserSummary().id);
        if (jSONArrayOptJSONArray2 == null) {
            jSONArrayOptJSONArray2 = new JSONArray();
        }
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("page", i9);
        jSONObject.put("limit", iMax);
        jSONObject.put("total_pages", Math.max(1, ((length + iMax) - 1) / iMax));
        jSONObject.put("count", length);
        jSONObject.put("rows", jSONArray);
        jSONObject.put("users", jSONArray2);
        jSONObject.put("voteData", jSONArrayOptJSONArray2);
        return wrapSuccess(jSONObject);
    }

    public String listRepliesJson(String str) throws JSONException {
        JSONObject commentsDb = getCommentsDb();
        JSONArray jSONArrayOptJSONArray = commentsDb.optJSONArray("replies_" + str);
        if (jSONArrayOptJSONArray == null) {
            jSONArrayOptJSONArray = new JSONArray();
        }
        JSONArray jSONArray = new JSONArray();
        HashSet hashSet = new HashSet();
        for (int i9 = 0; i9 < jSONArrayOptJSONArray.length(); i9++) {
            JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i9);
            if (jSONObjectOptJSONObject != null) {
                long jOptLong = jSONObjectOptJSONObject.optLong("userId", 0L);
                if (hashSet.add(Long.valueOf(jOptLong))) {
                    jSONArray.put(userStubFromComment(jSONObjectOptJSONObject, jOptLong));
                }
            }
        }
        JSONArray jSONArrayOptJSONArray2 = commentsDb.optJSONArray("votes_" + getCurrentUserSummary().id);
        if (jSONArrayOptJSONArray2 == null) {
            jSONArrayOptJSONArray2 = new JSONArray();
        }
        JSONObject jSONObject = new JSONObject();
        jSONObject.put("comments", jSONArrayOptJSONArray);
        jSONObject.put("users", jSONArray);
        jSONObject.put("voteData", jSONArrayOptJSONArray2);
        return wrapSuccess(jSONObject);
    }

    public String commentInfoJson(String str) throws JSONException {
        JSONArray jSONArrayOptJSONArray;
        JSONObject commentsDb = getCommentsDb();
        Iterator<String> itKeys = commentsDb.keys();
        JSONObject jSONObject = null;
        while (itKeys.hasNext() && jSONObject == null) {
            String next = itKeys.next();
            if (!next.startsWith("votes_") && (jSONArrayOptJSONArray = commentsDb.optJSONArray(next)) != null) {
                for (int i9 = 0; i9 < jSONArrayOptJSONArray.length(); i9++) {
                    JSONObject jSONObjectOptJSONObject = jSONArrayOptJSONArray.optJSONObject(i9);
                    if (jSONObjectOptJSONObject != null && str.equals(jSONObjectOptJSONObject.optString("_id"))) {
                        jSONObject = jSONObjectOptJSONObject;
                        break;
                    }
                }
            }
        }
        JSONObject jSONObject2 = new JSONObject();
        if (jSONObject != null) {
            jSONObject2.put("comment", jSONObject);
            jSONObject2.put("child_comment", userStubFromComment(jSONObject, jSONObject.optLong("userId", 0L)));
        }
        return wrapSuccess(jSONObject2);
    }

    private JSONObject userStubFromComment(JSONObject jSONObject, long j) throws JSONException {
        JSONObject jSONObject2 = new JSONObject();
        jSONObject2.put("id", j);
        jSONObject2.put("name", jSONObject.optString("_user_name", "User"));
        jSONObject2.put("email", jSONObject.optString("_user_email", "user@local"));
        jSONObject2.put("avatar_id", jSONObject.optLong("_user_avatar", 1L));
        return toUserResponseJson(jSONObject2);
    }

    public static String wrapSuccess(Object obj) {
        try {
            JSONObject jSONObject = new JSONObject();
            jSONObject.put("success", true);
            jSONObject.put("code", 200);
            jSONObject.put("result", obj);
            return jSONObject.toString();
        } catch (JSONException e8) {
            return "{\"success\":false,\"code\":500}";
        }
    }

    private static String sha256(String str) {
        try {
            byte[] bArrDigest = MessageDigest.getInstance("SHA-256").digest(str.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b9 : bArrDigest) {
                String hexString = Integer.toHexString(b9 & 255);
                if (hexString.length() == 1) {
                    sb.append('0');
                }
                sb.append(hexString);
            }
            return sb.toString();
        } catch (Throwable th) {
            return String.valueOf(str.hashCode());
        }
    }

    private static final class UserSummary {
        final long avatarId;
        final String email;
        final long id;
        final String name;

        UserSummary(long j, String str, String str2, long j4) {
            this.id = j;
            this.name = str;
            this.email = str2;
            this.avatarId = j4;
        }
    }

    public static final class ApiReply {
        public final int code;
        public final String json;

        private ApiReply(int i9, String str) {
            this.code = i9;
            this.json = str;
        }

        public static ApiReply ok(String str) {
            return new ApiReply(200, str);
        }

        public static ApiReply error(int i9, String str) {
            return new ApiReply(i9, ZenithLocalStore.errorJson(i9, str));
        }
    }

    public static String errorJson(int i9, String str) {
        try {
            JSONObject jSONObject = new JSONObject();
            if (str == null) {
                str = "Error";
            }
            jSONObject.put("message", str);
            return jSONObject.toString();
        } catch (JSONException e8) {
            return "{\"message\":\"Error\"}";
        }
    }
}
