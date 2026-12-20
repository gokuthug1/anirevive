package com.zenith.backend;

import I2.c;
import android.R;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import android.widget.Toast;
import com.anilab.domain.model.MovieDownload;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/* JADX INFO: loaded from: classes2.dex */
public final class ZenithDownloader {
    private static final String CHANNEL_DONE = "zenith_downloads_done";
    private static final String CHANNEL_PROGRESS = "zenith_downloads_progress";
    private static final String TAG = "ZenithDownloader";
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicInteger NOTIF_SEQ = new AtomicInteger(4000);
    private static final ConcurrentHashMap<String, String> PLAYLIST_URL_FIXES = new ConcurrentHashMap<>();
    private static final Pattern URI_ATTR = Pattern.compile("URI=\"([^\"]+)\"");
    private static final Pattern IV_ATTR = Pattern.compile("IV=0x([0-9a-fA-F]+)");
    private static final Pattern BANDWIDTH_ATTR = Pattern.compile("BANDWIDTH=(\\d+)");
    private static final Pattern RES_ATTR = Pattern.compile("RESOLUTION=(\\d+)x(\\d+)");

    private ZenithDownloader() {
    }

    public static String fetchHlsWithHeaders(String str) {
        if (str == null || str.trim().isEmpty()) {
            return null;
        }
        Map<String, String> mapHeadersFor = headersFor(str);
        String str2 = HttpUtil.get(str, mapHeadersFor, 15000);
        if (str2 != null && !str2.isEmpty()) {
            String strSubstring = str.contains("/") ? str.substring(0, str.lastIndexOf(47)) : str;
            for (String str3 : str2.split("\\r?\\n")) {
                String strTrim = str3.trim();
                if (!strTrim.isEmpty()) {
                    if (strTrim.startsWith("#")) {
                        Matcher matcher = URI_ATTR.matcher(strTrim);
                        strTrim = matcher.find() ? matcher.group(1) : null;
                    }
                    if (strTrim != null && !strTrim.isEmpty()) {
                        String strResolveUrl = resolveUrl(str, strTrim);
                        ZenithBackend.rememberDerivedHeaders(str, strResolveUrl);
                        if (!strTrim.startsWith("http")) {
                            PLAYLIST_URL_FIXES.put(strSubstring + "/" + strTrim, strResolveUrl);
                        }
                        PLAYLIST_URL_FIXES.put(strTrim, strResolveUrl);
                    }
                }
            }
        } else {
            Log.w(TAG, "fetchHlsWithHeaders empty/failed url=" + str + " hdrs=" + mapHeadersFor.keySet());
        }
        return str2;
    }

    public static void startDownload(Context context, MovieDownload movieDownload, c cVar) {
        if (context == null || movieDownload == null || movieDownload.f14463c == null || movieDownload.f14463c.trim().isEmpty()) {
            showToast(context, "No downloadable video URL found for this episode");
            return;
        }
        final Context applicationContext = context.getApplicationContext();
        final String strSanitizeFileName = sanitizeFileName(movieDownload.f14461a != null ? movieDownload.f14461a : "Anime_Episode");
        int i9 = movieDownload.f14462b != null ? movieDownload.f14462b.f4178a : 0;
        String strTrim = movieDownload.f14463c.trim();
        final String orDefault = PLAYLIST_URL_FIXES.getOrDefault(strTrim, strTrim);
        String strTrim2 = "";
        final String strTrim3 = (cVar == null || cVar.f3472c == null) ? "" : cVar.f3472c.trim();
        if (cVar != null && cVar.f3473d != null) {
            strTrim2 = cVar.f3473d.trim();
        }
        final String str = strTrim2;
        Log.i(TAG, "startDownload name=" + strSanitizeFileName + " h=" + i9 + " url=" + orDefault);
        ensureChannels(applicationContext);
        final int iIncrementAndGet = NOTIF_SEQ.incrementAndGet();
        showToast(applicationContext, "Downloading " + strSanitizeFileName + "...");
        postNotification(applicationContext, iIncrementAndGet, CHANNEL_PROGRESS, "Downloading " + strSanitizeFileName, "Preparing stream...", 0, true);
        final int i10 = i9;
        EXECUTOR.execute(new Runnable() { // from class: com.zenith.backend.ZenithDownloader.1
            @Override // java.lang.Runnable
            public void run() {
                boolean zExists;
                File file = null;
                try {
                    Map mapHeadersFor = ZenithDownloader.headersFor(orDefault);
                    boolean z9 = orDefault.toLowerCase(Locale.US).contains(".m3u8") || ZenithDownloader.looksLikeHls(orDefault, mapHeadersFor);
                    String strGuessProgressiveExt = z9 ? "ts" : ZenithDownloader.guessProgressiveExt(orDefault);
                    File fileCreateTempFile = File.createTempFile("zdl_", "." + strGuessProgressiveExt, applicationContext.getCacheDir());
                    try {
                        if (z9) {
                            try {
                                String strDownloadHlsToTemp = ZenithDownloader.downloadHlsToTemp(applicationContext, iIncrementAndGet, strSanitizeFileName, orDefault, i10, mapHeadersFor, fileCreateTempFile);
                                fileCreateTempFile = fileCreateTempFile;
                                strGuessProgressiveExt = strDownloadHlsToTemp;
                            } catch (Throwable th) {
                                th = th;
                                fileCreateTempFile = fileCreateTempFile;
                                file = fileCreateTempFile;
                                try {
                                    Log.e(ZenithDownloader.TAG, "Download failed url=" + orDefault, th);
                                    ZenithDownloader.cancelNotification(applicationContext, iIncrementAndGet);
                                    ZenithDownloader.postNotification(applicationContext, iIncrementAndGet + 10000, ZenithDownloader.CHANNEL_DONE, "Download failed", strSanitizeFileName + ": " + (th.getMessage() != null ? th.getMessage() : "Error"), 0, false);
                                    ZenithDownloader.showToast(applicationContext, "Download failed: " + (th.getMessage() != null ? th.getMessage() : "Network error"));
                                    if (file != null) {
                                        if (zExists) {
                                            return;
                                        } else {
                                            return;
                                        }
                                    }
                                    return;
                                } finally {
                                    if (file != null && file.exists()) {
                                        file.delete();
                                    }
                                }
                            }
                        } else {
                            ZenithDownloader.downloadDirectToTemp(applicationContext, iIncrementAndGet, strSanitizeFileName, orDefault, mapHeadersFor, fileCreateTempFile);
                        }
                        if (fileCreateTempFile.exists() && fileCreateTempFile.length() > 0) {
                            String str2 = strSanitizeFileName + "." + strGuessProgressiveExt;
                            String strExportToDownloads = ZenithDownloader.exportToDownloads(applicationContext, fileCreateTempFile, str2, ZenithDownloader.mimeForExt(strGuessProgressiveExt));
                            String size = ZenithDownloader.formatSize(fileCreateTempFile.length());
                            if (!str.isEmpty() && str.startsWith("http")) {
                                ZenithDownloader.downloadSubtitle(applicationContext, strSanitizeFileName, strTrim3, str);
                            }
                            ZenithDownloader.cancelNotification(applicationContext, iIncrementAndGet);
                            ZenithDownloader.postNotification(applicationContext, iIncrementAndGet + 10000, ZenithDownloader.CHANNEL_DONE, "Download complete", str2 + " (" + size + ") in Downloads/Anilab", 100, false);
                            ZenithDownloader.showToast(applicationContext, "Saved to " + strExportToDownloads + " (" + size + ")");
                            if (fileCreateTempFile != null && fileCreateTempFile.exists()) {
                                fileCreateTempFile.delete();
                                return;
                            }
                            return;
                        }
                        throw new IllegalStateException("Server returned an empty video file");
                    } catch (Throwable th2) {
                        th = th2;
                    }
                } catch (Throwable th3) {
                    th = th3;
                }
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r12v0 */
    /* JADX WARN: Type inference failed for: r12v1, types: [java.lang.Object] */
    /* JADX WARN: Type inference failed for: r12v11 */
    /* JADX WARN: Type inference failed for: r12v12 */
    /* JADX WARN: Type inference failed for: r12v13 */
    /* JADX WARN: Type inference failed for: r12v14 */
    /* JADX WARN: Type inference failed for: r12v15 */
    /* JADX WARN: Type inference failed for: r12v16 */
    /* JADX WARN: Type inference failed for: r12v17 */
    /* JADX WARN: Type inference failed for: r9v16, types: [java.lang.String] */
    public static String downloadHlsToTemp(Context context, int i9, String str, String str2, int i10, Map<String, String> map, File file) throws Exception {
        String strPickVariantUrl;
        String str3 = HttpUtil.get(str2, headersFor(str2, map), 15000);
        if (str3 == null || str3.trim().isEmpty()) {
            throw new IllegalStateException("Could not load HLS playlist");
        }
        if (str3.contains("#EXT-X-STREAM-INF") && (strPickVariantUrl = pickVariantUrl(str2, str3, i10)) != null && !strPickVariantUrl.isEmpty()) {
            String str4 = HttpUtil.get(strPickVariantUrl, headersFor(strPickVariantUrl, map), 15000);
            if (str4 != null && !str4.trim().isEmpty()) {
                str3 = str4;
            }
        } else {
            strPickVariantUrl = str2;
        }
        ArrayList arrayList = new ArrayList();
        String[] strArrSplit = str3.split("\\r?\\n");
        int i11 = 0;
        int i12 = 0;
        int i13 = 0;
        String strResolveUrl = null;
        byte[] hexIv = null;
        byte[] bArrFetchBytes = null;
        ?? r12 = 0;
        while (i12 < strArrSplit.length) {
            String strTrim = strArrSplit[i12].trim();
            if (!strTrim.isEmpty()) {
                if (strTrim.startsWith("#EXT-X-MEDIA-SEQUENCE:")) {
                    try {
                        i13 = Integer.parseInt(strTrim.substring("#EXT-X-MEDIA-SEQUENCE:".length()).trim());
                    } catch (Throwable th) {
                    }
                } else if (strTrim.startsWith("#EXT-X-MAP:")) {
                    Matcher matcher = URI_ATTR.matcher(strTrim);
                    if (matcher.find()) {
                        strResolveUrl = resolveUrl(strPickVariantUrl, matcher.group(1));
                    }
                } else if (strTrim.startsWith("#EXT-X-KEY:")) {
                    if (strTrim.contains("METHOD=NONE")) {
                        hexIv = null;
                        bArrFetchBytes = null;
                        r12 = 0;
                    } else if (strTrim.contains("METHOD=AES-128")) {
                        Matcher matcher2 = URI_ATTR.matcher(strTrim);
                        r12 = r12;
                        if (matcher2.find()) {
                            ?? ResolveUrl = resolveUrl(strPickVariantUrl, matcher2.group(1));
                            boolean zEquals = ResolveUrl.equals(r12);
                            r12 = r12;
                            if (!zEquals) {
                                bArrFetchBytes = fetchBytes(ResolveUrl, headersFor(ResolveUrl, map));
                                r12 = ResolveUrl;
                            }
                        }
                        Matcher matcher3 = IV_ATTR.matcher(strTrim);
                        if (matcher3.find()) {
                            hexIv = parseHexIv(matcher3.group(1));
                        } else {
                            hexIv = null;
                        }
                    }
                } else if (!strTrim.startsWith("#")) {
                    arrayList.add(new SegmentEntry(resolveUrl(strPickVariantUrl, strTrim), bArrFetchBytes, hexIv != null ? hexIv : sequenceIv(arrayList.size() + i13)));
                }
            }
            i12++;
            r12 = r12;
        }
        if (arrayList.isEmpty()) {
            throw new IllegalStateException("HLS playlist contained no video segments");
        }
        String str5 = strResolveUrl != null ? "mp4" : "ts";
        FileOutputStream fileOutputStream = new FileOutputStream(file);
        if (strResolveUrl != null) {
            try {
                byte[] bArrFetchBytes2 = fetchBytes(strResolveUrl, headersFor(strResolveUrl, map));
                if (bArrFetchBytes2 != null) {
                    fileOutputStream.write(bArrFetchBytes2);
                }
            } catch (Throwable th2) {
                try {
                    fileOutputStream.close();
                    throw th2;
                } catch (Throwable th3) {
                    th2.addSuppressed(th3);
                    throw th2;
                }
            }
        }
        int size = arrayList.size();
        long j = 0;
        while (i11 < size) {
            SegmentEntry segmentEntry = (SegmentEntry) arrayList.get(i11);
            byte[] bArrFetchBytesWithRetry = fetchBytesWithRetry(segmentEntry.url, headersFor(segmentEntry.url, map), 2);
            if (bArrFetchBytesWithRetry == null || bArrFetchBytesWithRetry.length == 0) {
                throw new IllegalStateException("Failed downloading segment " + (i11 + 1) + "/" + size);
            }
            if (segmentEntry.key != null && segmentEntry.key.length == 16) {
                bArrFetchBytesWithRetry = decryptAes128(bArrFetchBytesWithRetry, segmentEntry.key, segmentEntry.iv);
            }
            fileOutputStream.write(bArrFetchBytesWithRetry);
            long jCurrentTimeMillis = System.currentTimeMillis();
            if (jCurrentTimeMillis - j > 650 || i11 == size - 1) {
                int i14 = i11 + 1;
                postNotification(context, i9, CHANNEL_PROGRESS, "Downloading " + str, i14 + "/" + size + " (" + formatSize(file.length()) + ")", Math.max(1, Math.min(99, (i14 * 100) / size)), false);
            } else {
                jCurrentTimeMillis = j;
            }
            i11++;
            j = jCurrentTimeMillis;
        }
        fileOutputStream.close();
        return str5;
    }

    /* JADX INFO: Access modifiers changed from: private */
    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r1v10 */
    /* JADX WARN: Type inference failed for: r1v11 */
    /* JADX WARN: Type inference failed for: r1v12 */
    /* JADX WARN: Type inference failed for: r1v2, types: [java.net.HttpURLConnection] */
    /* JADX WARN: Type inference failed for: r1v8 */
    /* JADX WARN: Type inference failed for: r25v0, types: [java.lang.String] */
    /* JADX WARN: Type inference failed for: r25v1 */
    /* JADX WARN: Type inference failed for: r25v10 */
    /* JADX WARN: Type inference failed for: r25v2, types: [java.net.HttpURLConnection] */
    /* JADX WARN: Type inference failed for: r25v3 */
    /* JADX WARN: Type inference failed for: r25v4 */
    /* JADX WARN: Type inference failed for: r25v5 */
    /* JADX WARN: Type inference failed for: r25v6 */
    /* JADX WARN: Type inference failed for: r25v7 */
    /* JADX WARN: Type inference failed for: r25v8 */
    /* JADX WARN: Type inference failed for: r25v9, types: [java.net.HttpURLConnection] */
    public static void downloadDirectToTemp(Context context, int i9, String str, String str2, Map<String, String> map, File file) throws Exception {
        ?? r1 = (HttpURLConnection) new URL(str2).openConnection();
        r1.setConnectTimeout(20000);
        r1.setReadTimeout(30000);
        r1.setInstanceFollowRedirects(true);
        for (Map.Entry<String, String> entry : map.entrySet()) {
            r1.setRequestProperty(entry.getKey(), entry.getValue());
        }
        int responseCode = r1.getResponseCode();
        if (responseCode < 200 || responseCode >= 300) {
            throw new IllegalStateException("HTTP " + responseCode);
        }
        long contentLength = r1.getContentLength();
        try {
            try {
                InputStream inputStream = r1.getInputStream();
                try {
                    FileOutputStream fileOutputStream = new FileOutputStream(file);
                    try {
                        try {
                            byte[] bArr = new byte[65536];
                            long j = 0;
                            long j4 = 0;
                            long j9 = 0;
                            r1 = r1;
                            while (true) {
                                int i10 = inputStream.read(bArr);
                                if (i10 == -1) {
                                    break;
                                }
                                fileOutputStream.write(bArr, 0, i10);
                                str2 = r1;
                                j4 += (long) i10;
                                try {
                                    long jCurrentTimeMillis = System.currentTimeMillis();
                                    if (jCurrentTimeMillis - j9 > 650) {
                                        postNotification(context, i9, CHANNEL_PROGRESS, "Downloading " + str, formatSize(j4), contentLength > j ? (int) Math.min(99L, (100 * j4) / contentLength) : 0, contentLength <= j);
                                        j9 = jCurrentTimeMillis;
                                    }
                                    r1 = str2;
                                    j = 0;
                                } catch (Throwable th) {
                                    th = th;
                                }
                                Throwable th2 = th;
                                try {
                                    fileOutputStream.close();
                                    throw th2;
                                } catch (Throwable th3) {
                                    th2.addSuppressed(th3);
                                    throw th2;
                                }
                            }
                            ?? r25 = r1;
                            fileOutputStream.close();
                            if (inputStream != null) {
                                inputStream.close();
                            }
                            r25.disconnect();
                        } catch (Throwable th4) {
                            th = th4;
                            Throwable th5 = th;
                            if (inputStream == null) {
                                throw th5;
                            }
                            try {
                                inputStream.close();
                                throw th5;
                            } catch (Throwable th6) {
                                th5.addSuppressed(th6);
                                throw th5;
                            }
                        }
                    } catch (Throwable th7) {
                        th = th7;
                        str2 = r1;
                    }
                } catch (Throwable th8) {
                    th = th8;
                    str2 = r1;
                }
            } catch (Throwable th9) {
                th = th9;
                str2.disconnect();
                throw th;
            }
        } catch (Throwable th10) {
            th = th10;
            str2 = r1;
            str2.disconnect();
            throw th;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void downloadSubtitle(Context context, String str, String str2, String str3) {
        try {
            String str4 = HttpUtil.get(str3, headersFor(str3), 12000);
            if (str4 != null && !str4.trim().isEmpty()) {
                String strSanitizeFileName = str2.isEmpty() ? "sub" : sanitizeFileName(str2);
                String str5 = str3.toLowerCase(Locale.US).contains(".srt") ? "srt" : "vtt";
                File fileCreateTempFile = File.createTempFile("zsub_", "." + str5, context.getCacheDir());
                FileOutputStream fileOutputStream = new FileOutputStream(fileCreateTempFile);
                try {
                    fileOutputStream.write(str4.getBytes(StandardCharsets.UTF_8));
                    fileOutputStream.close();
                    exportToDownloads(context, fileCreateTempFile, str + "_" + strSanitizeFileName + "." + str5, "srt".equals(str5) ? "application/x-subrip" : "text/vtt");
                    fileCreateTempFile.delete();
                } catch (Throwable th) {
                    try {
                        fileOutputStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            }
        } catch (Throwable th3) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String exportToDownloads(Context context, File file, String str, String str2) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues contentValues = new ContentValues();
            contentValues.put("_display_name", str);
            contentValues.put("mime_type", str2);
            contentValues.put("relative_path", Environment.DIRECTORY_DOWNLOADS + "/Anilab");
            contentValues.put("is_pending", (Integer) 1);
            ContentResolver contentResolver = context.getContentResolver();
            Uri uriInsert = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues);
            if (uriInsert != null) {
                FileInputStream fileInputStream = new FileInputStream(file);
                try {
                    OutputStream outputStreamOpenOutputStream = contentResolver.openOutputStream(uriInsert);
                    try {
                        if (outputStreamOpenOutputStream == null) {
                            throw new IllegalStateException("Cannot open Downloads stream");
                        }
                        byte[] bArr = new byte[65536];
                        while (true) {
                            int i9 = fileInputStream.read(bArr);
                            if (i9 == -1) {
                                break;
                            }
                            outputStreamOpenOutputStream.write(bArr, 0, i9);
                        }
                        if (outputStreamOpenOutputStream != null) {
                            outputStreamOpenOutputStream.close();
                        }
                        fileInputStream.close();
                        ContentValues contentValues2 = new ContentValues();
                        contentValues2.put("is_pending", (Integer) 0);
                        contentResolver.update(uriInsert, contentValues2, null, null);
                        return "Downloads/Anilab/" + str;
                    } catch (Throwable th) {
                        if (outputStreamOpenOutputStream != null) {
                            try {
                                outputStreamOpenOutputStream.close();
                            } catch (Throwable th2) {
                                th.addSuppressed(th2);
                            }
                        }
                        throw th;
                    }
                } catch (Throwable th3) {
                    try {
                        fileInputStream.close();
                    } catch (Throwable th4) {
                        th3.addSuppressed(th4);
                    }
                    throw th3;
                }
            }
        }
        File file2 = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Anilab");
        if (!file2.exists()) {
            file2.mkdirs();
        }
        File file3 = new File(file2, str);
        FileInputStream fileInputStream2 = new FileInputStream(file);
        try {
            FileOutputStream fileOutputStream = new FileOutputStream(file3);
            try {
                byte[] bArr2 = new byte[65536];
                while (true) {
                    int i10 = fileInputStream2.read(bArr2);
                    if (i10 == -1) {
                        fileOutputStream.close();
                        fileInputStream2.close();
                        MediaScannerConnection.scanFile(context, new String[]{file3.getAbsolutePath()}, new String[]{str2}, null);
                        return "Downloads/Anilab/" + str;
                    }
                    fileOutputStream.write(bArr2, 0, i10);
                    try {
                        fileInputStream2.close();
                    } catch (Throwable th5) {
                        th.addSuppressed(th5);
                    }
                    throw th;
                }
            } catch (Throwable th6) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th7) {
                    th6.addSuppressed(th7);
                }
                throw th6;
            }
        } catch (Throwable th8) {
            fileInputStream2.close();
            throw th8;
        }
    }

    private static String pickVariantUrl(String str, String str2, int i9) {
        int i10;
        int i11;
        String strTrim;
        int iAbs;
        String[] strArrSplit = str2.split("\\r?\\n");
        int i12 = -1;
        String strResolveUrl = null;
        int i13 = 0;
        while (i13 < strArrSplit.length) {
            String strTrim2 = strArrSplit[i13].trim();
            if (strTrim2.startsWith("#EXT-X-STREAM-INF:")) {
                Matcher matcher = RES_ATTR.matcher(strTrim2);
                if (matcher.find()) {
                    try {
                        i10 = Integer.parseInt(matcher.group(2));
                    } catch (Throwable th) {
                        i10 = 0;
                    }
                } else {
                    i10 = 0;
                }
                Matcher matcher2 = BANDWIDTH_ATTR.matcher(strTrim2);
                if (matcher2.find()) {
                    try {
                        i11 = Integer.parseInt(matcher2.group(1));
                    } catch (Throwable th2) {
                        i11 = 0;
                    }
                } else {
                    i11 = 0;
                }
                int i14 = i13 + 1;
                while (true) {
                    if (i14 >= strArrSplit.length) {
                        strTrim = null;
                        break;
                    }
                    strTrim = strArrSplit[i14].trim();
                    if (strTrim.isEmpty() || strTrim.startsWith("#")) {
                        i14++;
                    } else {
                        i13 = i14;
                        break;
                    }
                }
                if (strTrim != null) {
                    if (i9 > 0 && i10 > 0) {
                        if (i10 == i9) {
                            iAbs = i11 + 1000000;
                        } else {
                            iAbs = i10 < i9 ? 500000 + i10 : 100000 - Math.abs(i10 - i9);
                        }
                    } else {
                        iAbs = (i11 / 1000) + (i10 * 1000);
                    }
                    if (iAbs > i12) {
                        strResolveUrl = resolveUrl(str, strTrim);
                        i12 = iAbs;
                    }
                }
            }
            i13++;
        }
        return strResolveUrl;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static boolean looksLikeHls(String str, Map<String, String> map) {
        HttpURLConnection httpURLConnection = null;
        try {
            HttpURLConnection httpURLConnection2 = (HttpURLConnection) new URL(str).openConnection();
            try {
                httpURLConnection2.setConnectTimeout(8000);
                httpURLConnection2.setReadTimeout(8000);
                for (Map.Entry<String, String> entry : map.entrySet()) {
                    httpURLConnection2.setRequestProperty(entry.getKey(), entry.getValue());
                }
                InputStream inputStream = httpURLConnection2.getInputStream();
                try {
                    byte[] bArr = new byte[64];
                    int i9 = inputStream.read(bArr);
                    if (i9 > 0) {
                        boolean zContains = new String(bArr, 0, i9, StandardCharsets.UTF_8).contains("#EXTM3U");
                        if (inputStream != null) {
                            inputStream.close();
                        }
                        if (httpURLConnection2 != null) {
                            httpURLConnection2.disconnect();
                        }
                        return zContains;
                    }
                    if (inputStream != null) {
                        inputStream.close();
                    }
                    if (httpURLConnection2 != null) {
                        httpURLConnection2.disconnect();
                    }
                    return false;
                    return false;
                } catch (Throwable th) {
                    if (inputStream != null) {
                        try {
                            inputStream.close();
                        } catch (Throwable th2) {
                            th.addSuppressed(th2);
                        }
                    }
                    throw th;
                }
            } catch (Throwable th3) {
                httpURLConnection = httpURLConnection2;
            }
            httpURLConnection = httpURLConnection2;
        } catch (Throwable th4) {
        }
        if (httpURLConnection != null) {
            httpURLConnection.disconnect();
        }
    }

    private static byte[] fetchBytesWithRetry(String str, Map<String, String> map, int i9) {
        int i10 = 0;
        while (i10 <= i9) {
            byte[] bArrFetchBytes = fetchBytes(str, map);
            if (bArrFetchBytes != null && bArrFetchBytes.length > 0) {
                return bArrFetchBytes;
            }
            i10++;
            try {
                Thread.sleep(((long) i10) * 300);
            } catch (InterruptedException e8) {
            }
        }
        return null;
    }

    /* JADX WARN: Code duplicated, block: B:58:0x0085 A[EXC_TOP_SPLITTER, SYNTHETIC] */
    private static byte[] fetchBytes(String str, Map<String, String> map) {
        HttpURLConnection httpURLConnection;
        try {
            httpURLConnection = (HttpURLConnection) new URL(str).openConnection();
            try {
                httpURLConnection.setConnectTimeout(15000);
                httpURLConnection.setReadTimeout(20000);
                httpURLConnection.setInstanceFollowRedirects(true);
                for (Map.Entry<String, String> entry : map.entrySet()) {
                    httpURLConnection.setRequestProperty(entry.getKey(), entry.getValue());
                }
                int responseCode = httpURLConnection.getResponseCode();
                if (responseCode >= 200 && responseCode < 300) {
                    InputStream inputStream = httpURLConnection.getInputStream();
                    try {
                        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
                        try {
                            byte[] bArr = new byte[32768];
                            while (true) {
                                int i9 = inputStream.read(bArr);
                                if (i9 == -1) {
                                    break;
                                }
                                byteArrayOutputStream.write(bArr, 0, i9);
                                if (inputStream != null) {
                                    try {
                                        inputStream.close();
                                    } catch (Throwable th) {
                                        th.addSuppressed(th);
                                    }
                                }
                                throw th;
                            }
                            byte[] byteArray = byteArrayOutputStream.toByteArray();
                            byteArrayOutputStream.close();
                            if (inputStream != null) {
                                inputStream.close();
                            }
                            if (httpURLConnection != null) {
                                httpURLConnection.disconnect();
                            }
                            return byteArray;
                        } catch (Throwable th2) {
                            try {
                                byteArrayOutputStream.close();
                            } catch (Throwable th3) {
                                th2.addSuppressed(th3);
                            }
                            throw th2;
                        }
                    } catch (Throwable th4) {
                        if (inputStream != null) {
                            inputStream.close();
                        }
                        throw th4;
                    }
                }
                if (httpURLConnection != null) {
                    httpURLConnection.disconnect();
                }
                return null;
            } catch (Throwable th5) {
                if (httpURLConnection != null) {
                    httpURLConnection.disconnect();
                }
                return null;
            }
        } catch (Throwable th6) {
            httpURLConnection = null;
        }
    }

    private static byte[] decryptAes128(byte[] bArr, byte[] bArr2, byte[] bArr3) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(2, new SecretKeySpec(bArr2, "AES"), new IvParameterSpec(bArr3));
        return cipher.doFinal(bArr);
    }

    private static byte[] parseHexIv(String str) {
        if (str.length() > 32) {
            str = str.substring(str.length() - 32);
        }
        while (str.length() < 32) {
            str = "0" + str;
        }
        byte[] bArr = new byte[16];
        for (int i9 = 0; i9 < 16; i9++) {
            int i10 = i9 * 2;
            bArr[i9] = (byte) Integer.parseInt(str.substring(i10, i10 + 2), 16);
        }
        return bArr;
    }

    private static byte[] sequenceIv(int i9) {
        byte[] bArr = new byte[16];
        bArr[12] = (byte) ((i9 >>> 24) & 255);
        bArr[13] = (byte) ((i9 >>> 16) & 255);
        bArr[14] = (byte) ((i9 >>> 8) & 255);
        bArr[15] = (byte) (i9 & 255);
        return bArr;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static Map<String, String> headersFor(String str) {
        return headersFor(str, null);
    }

    private static Map<String, String> headersFor(String str, Map<String, String> map) {
        LinkedHashMap linkedHashMap = new LinkedHashMap();
        if (map != null) {
            linkedHashMap.putAll(map);
        }
        try {
            Map<String, String> mapServerHeaders = ZenithBackend.serverHeaders(str, null);
            if (mapServerHeaders != null && !mapServerHeaders.isEmpty()) {
                linkedHashMap.putAll(mapServerHeaders);
            }
        } catch (Throwable th) {
        }
        if (!linkedHashMap.containsKey("User-Agent")) {
            linkedHashMap.put("User-Agent", HttpUtil.DEFAULT_UA);
        }
        return linkedHashMap;
    }

    private static String resolveUrl(String str, String str2) {
        if (str2 == null) {
            return str;
        }
        String strTrim = str2.trim();
        if (strTrim.startsWith("http://") || strTrim.startsWith("https://")) {
            return strTrim;
        }
        try {
            return URI.create(str).resolve(strTrim).toString();
        } catch (Throwable th) {
            return strTrim;
        }
    }

    private static String sanitizeFileName(String str) {
        String strReplaceAll = str.replaceAll("[^a-zA-Z0-9._-]+", "_");
        while (strReplaceAll.startsWith("_")) {
            strReplaceAll = strReplaceAll.substring(1);
        }
        while (strReplaceAll.endsWith("_")) {
            strReplaceAll = strReplaceAll.substring(0, strReplaceAll.length() - 1);
        }
        if (strReplaceAll.isEmpty()) {
            strReplaceAll = "Anilab_Episode";
        }
        return strReplaceAll.length() > 70 ? strReplaceAll.substring(0, 70) : strReplaceAll;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String guessProgressiveExt(String str) {
        String lowerCase = str.toLowerCase(Locale.US);
        if (lowerCase.contains(".mkv")) {
            return "mkv";
        }
        return lowerCase.contains(".ts") ? "ts" : "mp4";
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String mimeForExt(String str) {
        if ("mp4".equals(str)) {
            return "video/mp4";
        }
        return "mkv".equals(str) ? "video/x-matroska" : "video/mp2t";
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String formatSize(long j) {
        return String.format(Locale.US, "%.1f MB", Double.valueOf(j / 1048576.0d));
    }

    private static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                NotificationManager notificationManager = (NotificationManager) context.getSystemService("notification");
                if (notificationManager == null) {
                    return;
                }
                NotificationChannel notificationChannel = new NotificationChannel(CHANNEL_PROGRESS, "Episode Downloads", 2);
                NotificationChannel notificationChannel2 = new NotificationChannel(CHANNEL_DONE, "Download Alerts", 3);
                notificationManager.createNotificationChannel(notificationChannel);
                notificationManager.createNotificationChannel(notificationChannel2);
            } catch (Throwable th) {
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void postNotification(Context context, int i9, String str, String str2, String str3, int i10, boolean z9) {
        Notification.Builder builder;
        try {
            NotificationManager notificationManager = (NotificationManager) context.getSystemService("notification");
            if (notificationManager == null) {
                return;
            }
            if (Build.VERSION.SDK_INT >= 26) {
                builder = new Notification.Builder(context, str);
            } else {
                builder = new Notification.Builder(context);
            }
            builder.setSmallIcon(R.drawable.stat_sys_download).setContentTitle(str2).setContentText(str3).setAutoCancel(!z9);
            if (CHANNEL_PROGRESS.equals(str)) {
                builder.setOngoing(true);
                builder.setOnlyAlertOnce(true);
                builder.setProgress(100, i10, z9);
            } else {
                builder.setSmallIcon(R.drawable.stat_sys_download_done);
            }
            notificationManager.notify(i9, builder.build());
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void cancelNotification(Context context, int i9) {
        try {
            NotificationManager notificationManager = (NotificationManager) context.getSystemService("notification");
            if (notificationManager != null) {
                notificationManager.cancel(i9);
            }
        } catch (Throwable th) {
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void showToast(final Context context, final String str) {
        if (context == null || str == null) {
            return;
        }
        MAIN.post(new Runnable() { // from class: com.zenith.backend.ZenithDownloader.2
            @Override // java.lang.Runnable
            public void run() {
                Toast.makeText(context.getApplicationContext(), str, 1).show();
            }
        });
    }

    private static final class SegmentEntry {
        final byte[] iv;
        final byte[] key;
        final String url;

        SegmentEntry(String str, byte[] bArr, byte[] bArr2) {
            this.url = str;
            this.key = bArr;
            this.iv = bArr2;
        }
    }
}
