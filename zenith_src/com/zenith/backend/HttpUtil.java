package com.zenith.backend;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;
import org.json.JSONObject;

/**
 * Clean HTTP and parsing helpers used by all Zenith stream resolvers.
 * Replaces the decompiled jadx output (which contained a broken finally/read loop).
 */
public final class HttpUtil {
    public static final String DEFAULT_UA =
            "Mozilla/5.0 (Linux; Android 15; SM-S166V) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36";

    private HttpUtil() {
    }

    public static String get(String url, Map<String, String> headers, int timeoutMs) {
        return request("GET", url, null, headers, timeoutMs);
    }

    public static String postJson(String url, String jsonBody, Map<String, String> headers, int timeoutMs) {
        return request("POST", url, jsonBody, headers, timeoutMs);
    }

    private static String request(String method, String url, String body,
                                  Map<String, String> headers, int timeoutMs) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setRequestMethod(method);
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(timeoutMs);
            conn.setReadTimeout(timeoutMs);
            conn.setRequestProperty("Accept-Encoding", "gzip");

            boolean hasUserAgent = false;
            if (headers != null) {
                for (Map.Entry<String, String> entry : headers.entrySet()) {
                    String key = entry.getKey();
                    String value = entry.getValue();
                    if (key != null && value != null && !value.isEmpty()) {
                        if ("User-Agent".equalsIgnoreCase(key)) {
                            hasUserAgent = true;
                        }
                        conn.setRequestProperty(key, value);
                    }
                }
            }
            if (!hasUserAgent) {
                conn.setRequestProperty("User-Agent", DEFAULT_UA);
            }

            if (body != null) {
                conn.setDoOutput(true);
                if (headers == null || !hasHeaderIgnoreCase(headers, "Content-Type")) {
                    conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                try (OutputStream out = conn.getOutputStream()) {
                    out.write(bytes);
                }
            }

            int status = conn.getResponseCode();
            if (status < 200 || status >= 300) {
                return null;
            }

            InputStream rawStream = conn.getInputStream();
            if ("gzip".equalsIgnoreCase(conn.getContentEncoding())) {
                rawStream = new GZIPInputStream(rawStream);
            }

            StringBuilder sb = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(rawStream, StandardCharsets.UTF_8))) {
                char[] buf = new char[4096];
                int n;
                while ((n = reader.read(buf)) != -1) {
                    sb.append(buf, 0, n);
                }
            }
            return sb.toString();
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    private static boolean hasHeaderIgnoreCase(Map<String, String> headers, String name) {
        for (String key : headers.keySet()) {
            if (name.equalsIgnoreCase(key)) {
                return true;
            }
        }
        return false;
    }

    public static String hostOf(String url) {
        if (url == null || url.isEmpty()) {
            return null;
        }
        try {
            String host = URI.create(url).getHost();
            return host != null ? host.toLowerCase(Locale.US) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String urlEncode(String value) {
        if (value == null) {
            return "";
        }
        try {
            return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
        } catch (Throwable ignored) {
            return value;
        }
    }

    public static String unescapeJson(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.replace("\\n", " ")
                .replace("\\/", "/")
                .replace("\\\"", "\"");
    }

    public static String jsonField(String json, String fieldName) {
        if (json == null || fieldName == null) {
            return null;
        }
        Matcher m = Pattern.compile("\"" + Pattern.quote(fieldName) + "\"\\s*:\\s*\"(.*?)\"")
                .matcher(json);
        return m.find() ? m.group(1) : null;
    }

    public static long[] parseRangeObject(JSONObject obj) {
        if (obj == null) {
            return null;
        }
        long start = obj.optLong("start", -1L);
        long end = obj.optLong("end", -1L);
        if (start >= 0L && end > start) {
            return new long[]{start, end};
        }
        return null;
    }

    public static String decodeHtmlEntities(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("&#039;", "'")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&quot;", "\"")
                .replace("&#34;", "\"")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replaceAll("(?i)&#x27;", "'");
    }

    public static String stripHtml(String html) {
        if (html == null) {
            return "";
        }
        return decodeHtmlEntities(
                html.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("<[^>]+>", ""))
                .replaceAll("\n{3,}", "\n\n")
                .trim();
    }

    public static String slugify(String text) {
        if (text == null) {
            return "anime";
        }
        String slug = text.toLowerCase(Locale.US)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return slug.isEmpty() ? "anime" : slug;
    }

    public static String formatTimeHms(long totalSeconds) {
        long clamped = Math.max(0L, totalSeconds);
        return String.format(Locale.US, "%02d:%02d:%02d",
                clamped / 3600L, (clamped % 3600L) / 60L, clamped % 60L);
    }

    public static boolean isValidSubtitleTrack(String url, String label, String kind) {
        if (url == null || !url.startsWith("http")) {
            return false;
        }
        String k = kind != null ? kind.toLowerCase(Locale.US) : "";
        if ("thumbnails".equals(k) || "metadata".equals(k) || "chapters".equals(k)) {
            return false;
        }
        String u = url.toLowerCase(Locale.US);
        if (u.contains("thumbnail") || u.contains("/preview/") || u.contains("sprite")
                || u.contains(".webp") || u.contains(".jpg")
                || u.contains(".png") || u.contains(".bif")) {
            return false;
        }
        String lbl = label != null ? label.toLowerCase(Locale.US).trim() : "";
        return !lbl.contains("thumbnail") && !lbl.contains("sprite");
    }
}
