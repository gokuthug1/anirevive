package com.zenith.backend;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Direct progressive MP4 resolver for AnimeGG (`www.animegg.org`).
 *
 * Returns the highest available MP4 quality (1080p -> 720p -> 480p -> 360p) per audio track.
 * Requires the MIME-type fix in `s8/n.smali` -> {@link ZenithPlayerHelper#inferMimeType} so
 * AniLab's ExoPlayer plays `.mp4` streams as `video/mp4` instead of forcing HLS.
 */
public final class AnimeGGResolver {
    private static final String HOST = "https://www.animegg.org";

    private static final Pattern SERIES_LINK =
            Pattern.compile("href=\"(/series/[^\"]+)\"[^>]*>([\\s\\S]{0,200}?)</a>", Pattern.CASE_INSENSITIVE);
    private static final Pattern VERSIONED_EMBED =
            Pattern.compile("data-version=\"(subbed|dubbed|raw)\"[\\s\\S]{0,400}?(/embed/\\d+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern ANY_EMBED = Pattern.compile("(/embed/\\d+)");
    private static final Pattern VIDEO_SOURCES =
            Pattern.compile("videoSources\\s*=\\s*\\[([\\s\\S]*?)\\]");
    private static final Pattern SOURCE_ENTRY =
            Pattern.compile("\\{[^}]*file\\s*:\\s*[\"']([^\"']+)[\"'][^}]*\\}", Pattern.CASE_INSENSITIVE);
    private static final Pattern LABEL_FIELD =
            Pattern.compile("label\\s*:\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern RES_NUMBER = Pattern.compile("(\\d{3,4})");

    private static final class SeriesCandidate {
        final String path;
        final int score;

        SeriesCandidate(String path, int score) {
            this.path = path;
            this.score = score;
        }
    }

    private static final class EmbedEntry {
        final String path;
        final boolean isDub;

        EmbedEntry(String path, boolean isDub) {
            this.path = path;
            this.isDub = isDub;
        }
    }

    public ProviderResult resolve(AniListClient.AnimeMeta meta, int episodeNum) {
        ProviderResult result = new ProviderResult();
        if (meta == null || episodeNum <= 0) {
            return result;
        }
        try {
            List<SeriesCandidate> seriesList = findSeriesCandidates(meta);
            int maxTries = Math.min(3, seriesList.size());
            for (int i = 0; i < maxTries; i++) {
                String seriesPath = seriesList.get(i).path;
                String seriesHtml = HttpUtil.get(HOST + seriesPath, refererMap(HOST + "/"), 9000);
                if (seriesHtml == null) {
                    continue;
                }
                String epPath = findEpisodePath(seriesHtml, episodeNum);
                if (epPath == null) {
                    continue;
                }
                String epUrl = HOST + epPath;
                String epHtml = HttpUtil.get(epUrl, refererMap(HOST + seriesPath), 9000);
                if (epHtml == null) {
                    continue;
                }
                List<EmbedEntry> embeds = parseEmbeds(epHtml);
                for (EmbedEntry entry : embeds) {
                    if (entry.isDub && result.dub != null) {
                        continue;
                    }
                    if (!entry.isDub && result.sub != null) {
                        continue;
                    }
                    String embedUrl = entry.path.startsWith("http") ? entry.path : HOST + entry.path;
                    String embedHtml = HttpUtil.get(embedUrl, refererMap(epUrl), 9000);
                    if (embedHtml == null) {
                        continue;
                    }
                    ProviderResult.LangStream best = parseBestMp4(embedHtml, embedUrl);
                    if (best != null) {
                        if (entry.isDub) {
                            result.addDub(best);
                        } else {
                            result.addSub(best);
                        }
                    }
                }
                if (result.hasAny()) {
                    return result;
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static List<SeriesCandidate> findSeriesCandidates(AniListClient.AnimeMeta meta) {
        List<String> queries = new ArrayList<>();
        addDistinct(queries, meta.title);
        addDistinct(queries, meta.englishTitle);
        addDistinct(queries, meta.romajiTitle);

        List<String> wantedNorms = new ArrayList<>();
        for (String q : queries) {
            wantedNorms.add(normalize(q));
        }

        LinkedHashMap<String, Integer> scores = new LinkedHashMap<>();
        for (String q : queries) {
            String html = HttpUtil.get(HOST + "/search/?q=" + HttpUtil.urlEncode(q), refererMap(HOST + "/"), 9000);
            if (html == null) {
                continue;
            }
            Matcher m = SERIES_LINK.matcher(html);
            while (m.find()) {
                String path = m.group(1).trim();
                String text = m.group(2).replaceAll("<[^>]*>", " ").trim();
                String slugName = path.replaceFirst("^/series/", "").replace("-", " ");
                int score = Math.max(scoreMatch(wantedNorms, text), scoreMatch(wantedNorms, slugName));
                Integer prev = scores.get(path);
                if (prev == null || score > prev) {
                    scores.put(path, score);
                }
            }
            boolean exactFound = false;
            for (Integer score : scores.values()) {
                if (score >= 1000) {
                    exactFound = true;
                    break;
                }
            }
            if (exactFound) {
                break;
            }
        }

        List<SeriesCandidate> out = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : scores.entrySet()) {
            if (entry.getValue() >= 500) {
                out.add(new SeriesCandidate(entry.getKey(), entry.getValue()));
            }
        }
        out.sort(new Comparator<SeriesCandidate>() {
            @Override
            public int compare(SeriesCandidate a, SeriesCandidate b) {
                return Integer.compare(b.score, a.score);
            }
        });
        return out;
    }

    private static String findEpisodePath(String seriesHtml, int epNum) {
        Matcher exact = Pattern.compile("href=\"(/[^\"#?]+-episode-" + epNum + ")\"",
                Pattern.CASE_INSENSITIVE).matcher(seriesHtml);
        if (exact.find()) {
            return exact.group(1);
        }
        Matcher padded = Pattern.compile("href=\"(/[^\"#?]+-episode-0?" + epNum + ")\"",
                Pattern.CASE_INSENSITIVE).matcher(seriesHtml);
        return padded.find() ? padded.group(1) : null;
    }

    private static List<EmbedEntry> parseEmbeds(String epHtml) {
        List<EmbedEntry> out = new ArrayList<>();
        Matcher versioned = VERSIONED_EMBED.matcher(epHtml);
        while (versioned.find()) {
            boolean isDub = "dubbed".equalsIgnoreCase(versioned.group(1));
            out.add(new EmbedEntry(versioned.group(2), isDub));
        }
        if (!out.isEmpty()) {
            return out;
        }
        Matcher any = ANY_EMBED.matcher(epHtml);
        while (any.find()) {
            out.add(new EmbedEntry(any.group(1), false));
        }
        return out;
    }

    private static ProviderResult.LangStream parseBestMp4(String embedHtml, String embedUrl) {
        Matcher blockMatcher = VIDEO_SOURCES.matcher(embedHtml);
        if (!blockMatcher.find()) {
            return null;
        }
        String block = blockMatcher.group(1);
        String bestUrl = null;
        String bestLabel = "";
        int bestRank = -1;

        Matcher entryMatcher = SOURCE_ENTRY.matcher(block);
        while (entryMatcher.find()) {
            String rawEntry = entryMatcher.group();
            String rawFile = entryMatcher.group(1).trim();
            if (rawFile.isEmpty()) {
                continue;
            }
            String lower = rawFile.toLowerCase(Locale.US);
            if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".webp")) {
                continue;
            }
            String fullUrl;
            if (rawFile.startsWith("http")) {
                fullUrl = rawFile;
            } else if (rawFile.startsWith("//")) {
                fullUrl = "https:" + rawFile;
            } else if (rawFile.startsWith("/")) {
                fullUrl = HOST + rawFile;
            } else {
                fullUrl = HOST + "/" + rawFile;
            }

            Matcher labelMatcher = LABEL_FIELD.matcher(rawEntry);
            String label = labelMatcher.find() ? labelMatcher.group(1).trim() : "720p";
            if (label.isEmpty()) {
                label = "720p";
            }

            int rank = parseResolutionRank(label);
            if (rank > bestRank) {
                bestRank = rank;
                bestUrl = fullUrl;
                bestLabel = label;
            }
        }

        if (bestUrl == null) {
            return null;
        }
        String serverName = "AnimeGG (" + bestLabel + " MP4)";
        ProviderResult.LangStream stream =
                new ProviderResult.LangStream(bestUrl, serverName, "animegg");
        stream.headers.put("Referer", embedUrl);
        stream.headers.put("Origin", HOST);
        return stream;
    }

    private static int parseResolutionRank(String label) {
        Matcher m = RES_NUMBER.matcher(label);
        if (m.find()) {
            try {
                return Integer.parseInt(m.group(1));
            } catch (NumberFormatException ignored) {
            }
        }
        return 720;
    }

    private static int scoreMatch(List<String> wantedNorms, String candidate) {
        String norm = normalize(candidate);
        if (norm.isEmpty()) {
            return 0;
        }
        int best = 0;
        for (String w : wantedNorms) {
            if (w.isEmpty()) {
                continue;
            }
            int score;
            if (norm.equals(w)) {
                score = 1000;
            } else if (norm.equals(w + "tv")) {
                score = 950;
            } else if (norm.startsWith(w)) {
                score = 700 - Math.min(200, norm.length() - w.length());
            } else if (norm.contains(w)) {
                score = 500;
            } else {
                score = 0;
            }
            if (score > best) {
                best = score;
            }
        }
        return best;
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.US).replaceAll("[^a-z0-9]", "");
    }

    private static Map<String, String> refererMap(String referer) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("Referer", referer);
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
}
