package com.zenith.backend;

import java.util.ArrayList;
import java.util.List;

/**
 * Direct AniList / MAL resolver for MegaPlay (`megaplay.buzz/stream/ani/{id}/{ep}/{lang}`
 * and `/stream/mal/{malId}/{ep}/{lang}`).
 *
 * Bypasses title search completely — zero wrong-show mismatches — returning direct HLS
 * streams, multi-language VTT subtitles, and exact intro/outro chapters.
 */
public final class MegaPlayDirectResolver {
    private static final String BASE_URL = "https://megaplay.buzz";
    private static final String REFERER = BASE_URL + "/";

    public ProviderResult resolve(long aniListId, long malId, int episodeNum) {
        ProviderResult result = new ProviderResult();
        if (episodeNum <= 0 || (aniListId <= 0L && malId <= 0L)) {
            return result;
        }

        ProviderResult.LangStream sub = resolveForLanguage(aniListId, malId, episodeNum, "sub");
        if (sub != null) {
            result.addSub(sub);
        }
        ProviderResult.LangStream dub = resolveForLanguage(aniListId, malId, episodeNum, "dub");
        if (dub != null) {
            result.addDub(dub);
        }
        return result;
    }

    private ProviderResult.LangStream resolveForLanguage(long aniListId, long malId,
                                                         int episodeNum, String lang) {
        List<String> candidates = new ArrayList<>();
        if (aniListId > 0L) {
            candidates.add(BASE_URL + "/stream/ani/" + aniListId + "/" + episodeNum + "/" + lang);
        }
        if (malId > 0L) {
            candidates.add(BASE_URL + "/stream/mal/" + malId + "/" + episodeNum + "/" + lang);
        }
        for (String embedUrl : candidates) {
            ProviderResult.LangStream stream =
                    MegaPlayExtractor.extract(embedUrl, REFERER, "MegaPlay Direct", "megaplay");
            if (stream != null) {
                return stream;
            }
        }
        return null;
    }
}
