package com.zenith.backend;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Container returned by each Zenith stream resolver.
 * Supports multiple servers per language (for example, AniEmbed's Yuki/Sora/Nero CDNs)
 * while preserving the legacy {@link #sub} / {@link #dub} fields for compatibility.
 */
public final class ProviderResult {
    public LangStream sub;
    public LangStream dub;
    public final List<LangStream> subs = new ArrayList<>();
    public final List<LangStream> dubs = new ArrayList<>();

    public void addSub(LangStream stream) {
        if (stream == null || stream.url == null || stream.url.isEmpty()) {
            return;
        }
        if (this.sub == null) {
            this.sub = stream;
        }
        this.subs.add(stream);
    }

    public void addDub(LangStream stream) {
        if (stream == null || stream.url == null || stream.url.isEmpty()) {
            return;
        }
        if (this.dub == null) {
            this.dub = stream;
        }
        this.dubs.add(stream);
    }

    public boolean hasAny() {
        return !this.subs.isEmpty() || !this.dubs.isEmpty() || this.sub != null || this.dub != null;
    }

    public static final class Track {
        public final String url;
        public final String label;
        public final String langCode;

        public Track(String url, String label, String langCode) {
            this.url = url;
            this.label = label;
            this.langCode = langCode;
        }
    }

    public static final class LangStream {
        public final String url;
        public final String serverName;
        public final String providerId;
        public final Map<String, String> headers = new LinkedHashMap<>();
        public final List<Track> subtitles = new ArrayList<>();
        public long introStartSec = -1L;
        public long introEndSec = -1L;
        public long outroStartSec = -1L;
        public long outroEndSec = -1L;

        public LangStream(String url, String serverName) {
            this(url, serverName, "");
        }

        public LangStream(String url, String serverName, String providerId) {
            this.url = url;
            this.serverName = serverName;
            this.providerId = providerId != null ? providerId : "";
        }
    }
}
