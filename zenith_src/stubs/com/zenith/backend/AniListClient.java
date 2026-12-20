package com.zenith.backend;

public final class AniListClient {
    public static final class AnimeMeta {
        public final long id;
        public final long malId;
        public final String title;
        public final String romajiTitle;
        public final String englishTitle;
        public final String nativeTitle;
        public final int totalEpisodes;
        public final int airedEpisodes;
        public final String status;
        public final String format;
        public final String bannerUrl;

        public AnimeMeta(long id, long malId, String title, String romajiTitle, String englishTitle,
                         String nativeTitle, int totalEpisodes, int airedEpisodes, String status,
                         String format, String bannerUrl) {
            this.id = id;
            this.malId = malId;
            this.title = title;
            this.romajiTitle = romajiTitle;
            this.englishTitle = englishTitle;
            this.nativeTitle = nativeTitle;
            this.totalEpisodes = totalEpisodes;
            this.airedEpisodes = airedEpisodes;
            this.status = status;
            this.format = format;
            this.bannerUrl = bannerUrl;
        }
    }

    public static long encodeEpisodeId(long movieId, int epNum) { throw new UnsupportedOperationException(); }
    public static long movieIdFromEpisodeId(long episodeId) { throw new UnsupportedOperationException(); }
    public static int epNumFromEpisodeId(long episodeId) { throw new UnsupportedOperationException(); }
    public AnimeMeta getOrFetchMeta(long movieId) { throw new UnsupportedOperationException(); }
}
