package com.zenith.backend;

public final class ZenithLocalStore {
    public static final class ApiReply {
        public final int code;
        public final String json;
        private ApiReply(int code, String json) { this.code = code; this.json = json; }
        public static ApiReply ok(String json) { throw new UnsupportedOperationException(); }
        public static ApiReply error(int code, String message) { throw new UnsupportedOperationException(); }
    }

    public static String wrapSuccess(Object result) { throw new UnsupportedOperationException(); }
    public void recordContinueWatchSync(long movieId, long epId, int epNum, long posMs, int percent) {
        throw new UnsupportedOperationException();
    }
}
