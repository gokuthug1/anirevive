package com.zenith.backend;

import S1.l;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Outline;
import android.graphics.drawable.AnimatedImageDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/* JADX INFO: loaded from: classes2.dex */
public final class ZenithAvatarHelper {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int MAX_AVATAR_BYTES = 16777216;
    private static final int TAG_AVATAR_URL = 2046951425;

    private ZenithAvatarHelper() {
    }

    public static String resolveAvatarUrl(Context context, String str) {
        if (context != null) {
            try {
                String customAvatarOrNull = ZenithBackend.getInstance(context).getStore().getCustomAvatarOrNull();
                if (customAvatarOrNull != null && !customAvatarOrNull.isEmpty()) {
                    return customAvatarOrNull;
                }
            } catch (Throwable th) {
            }
        }
        return str;
    }

    public static boolean isCustomOrGifAvatar(Context context, String str) {
        String strResolveAvatarUrl = resolveAvatarUrl(context, str);
        if (strResolveAvatarUrl == null || strResolveAvatarUrl.isEmpty()) {
            return false;
        }
        String lowerCase = strResolveAvatarUrl.toLowerCase();
        return strResolveAvatarUrl.startsWith("file:") || strResolveAvatarUrl.startsWith("/") || lowerCase.contains(".gif") || lowerCase.contains("format=gif");
    }

    public static void bindAvatarIfCustomOrGif(final ImageView imageView, String str) {
        final Context context;
        final String strResolveAvatarUrl;
        if (imageView == null || (strResolveAvatarUrl = resolveAvatarUrl((context = imageView.getContext()), str)) == null || strResolveAvatarUrl.isEmpty()) {
            return;
        }
        applyCircularOutline(imageView);
        if (isCustomOrGifAvatar(context, strResolveAvatarUrl)) {
            imageView.setTag(TAG_AVATAR_URL, strResolveAvatarUrl);
            new Thread(new Runnable() { // from class: com.zenith.backend.ZenithAvatarHelper.1
                @Override // java.lang.Runnable
                public void run() {
                    try {
                        final Drawable drawableDecodeAvatarDrawable = ZenithAvatarHelper.decodeAvatarDrawable(context, strResolveAvatarUrl);
                        if (drawableDecodeAvatarDrawable != null) {
                            Handler handler = ZenithAvatarHelper.MAIN;
                            final String str2 = strResolveAvatarUrl;
                            final ImageView imageView2 = imageView;
                            handler.post(new Runnable(this) { // from class: com.zenith.backend.ZenithAvatarHelper.1.1
                                final /* synthetic */ AnonymousClass1 this$0;

                                {
                                    this.this$0 = this;
                                }

                                @Override // java.lang.Runnable
                                public void run() {
                                    if (str2.equals(imageView2.getTag(ZenithAvatarHelper.TAG_AVATAR_URL))) {
                                        ZenithAvatarHelper.applyCircularOutline(imageView2);
                                        imageView2.setScaleType(ImageView.ScaleType.CENTER_CROP);
                                        imageView2.setImageDrawable(drawableDecodeAvatarDrawable);
                                        if (Build.VERSION.SDK_INT >= 28 && (drawableDecodeAvatarDrawable instanceof AnimatedImageDrawable)) {
                                            ((AnimatedImageDrawable) drawableDecodeAvatarDrawable).start();
                                        }
                                    }
                                }
                            });
                        }
                    } catch (Throwable th) {
                    }
                }
            }).start();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static Drawable decodeAvatarDrawable(Context context, String str) throws Exception {
        byte[] bArrDownloadBytes;
        if (str.startsWith("file://")) {
            bArrDownloadBytes = readFileBytes(new File(Uri.parse(str).getPath()));
        } else if (str.startsWith("/")) {
            bArrDownloadBytes = readFileBytes(new File(str));
        } else {
            bArrDownloadBytes = downloadBytes(str);
        }
        if (bArrDownloadBytes == null || bArrDownloadBytes.length == 0) {
            return null;
        }
        if (Build.VERSION.SDK_INT >= 28) {
            File file = new File(context.getCacheDir(), "zenith_av_decode.tmp");
            FileOutputStream fileOutputStream = new FileOutputStream(file);
            fileOutputStream.write(bArrDownloadBytes);
            fileOutputStream.close();
            return ImageDecoder.decodeDrawable(ImageDecoder.createSource(file));
        }
        Bitmap bitmapDecodeByteArray = BitmapFactory.decodeByteArray(bArrDownloadBytes, 0, bArrDownloadBytes.length);
        if (bitmapDecodeByteArray != null) {
            return new BitmapDrawable(context.getResources(), bitmapDecodeByteArray);
        }
        return null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void applyCircularOutline(ImageView imageView) {
        imageView.setClipToOutline(true);
        imageView.setOutlineProvider(new ViewOutlineProvider() { // from class: com.zenith.backend.ZenithAvatarHelper.2
            @Override // android.view.ViewOutlineProvider
            public void getOutline(View view, Outline outline) {
                int width = view.getWidth();
                int height = view.getHeight();
                if (width > 0 && height > 0) {
                    outline.setOval(0, 0, width, height);
                }
            }
        });
    }

    public static void onPresetAvatarSelected(Context context, long j) {
        try {
            ZenithBackend zenithBackend = ZenithBackend.getInstance(context);
            if (zenithBackend != null && zenithBackend.getStore() != null) {
                zenithBackend.getStore().setPresetAvatar(j);
            }
        } catch (Throwable th) {
        }
    }

    public static void setupEditProfileActions(final Context context, View view, final l lVar) {
        if (context == null || view == null) {
            return;
        }
        String packageName = context.getPackageName();
        final ImageView imageView = (ImageView) view.findViewById(context.getResources().getIdentifier("imageAvatar", "id", packageName));
        final View viewFindViewById = view.findViewById(context.getResources().getIdentifier("buttonBackSelectAvatar", "id", packageName));
        View viewFindViewWithTag = view.findViewWithTag("zenith_avatar_url_btn");
        View viewFindViewWithTag2 = view.findViewWithTag("zenith_avatar_upload_btn");
        if (viewFindViewWithTag != null) {
            viewFindViewWithTag.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithAvatarHelper.3
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    ZenithAvatarHelper.showUrlDialog(view2.getContext(), imageView, viewFindViewById, lVar);
                }
            });
        }
        if (viewFindViewWithTag2 != null) {
            viewFindViewWithTag2.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithAvatarHelper.4
                @Override // android.view.View.OnClickListener
                public void onClick(View view2) {
                    if (context instanceof Activity) {
                        final Activity activity = (Activity) context;
                        final ImageView imageView2 = imageView;
                        final View view3 = viewFindViewById;
                        final l lVar2 = lVar;
                        ZenithAvatarPickerActivity.launch(activity, new ZenithAvatarPickerActivity.Callback(this) { // from class: com.zenith.backend.ZenithAvatarHelper.4.1
                            final /* synthetic */ AnonymousClass4 this$0;

                            {
                                this.this$0 = this;
                            }

                            @Override // com.zenith.backend.ZenithAvatarPickerActivity.Callback
                            public void onPicked(final Uri uri) {
                                if (uri == null) {
                                    return;
                                }
                                final Activity activity2 = activity;
                                final ImageView imageView3 = imageView2;
                                final View view4 = view3;
                                final l lVar3 = lVar2;
                                new Thread(new Runnable(this) { // from class: com.zenith.backend.ZenithAvatarHelper.4.1.1
                                    final /* synthetic */ AnonymousClass1 this$1;

                                    {
                                        this.this$1 = this;
                                    }

                                    @Override // java.lang.Runnable
                                    public void run() {
                                        RunnableC00011 runnableC00011;
                                        try {
                                            try {
                                                InputStream inputStreamOpenInputStream = activity2.getContentResolver().openInputStream(uri);
                                                try {
                                                    final byte[] streamLimited = ZenithAvatarHelper.readStreamLimited(inputStreamOpenInputStream);
                                                    Handler handler = ZenithAvatarHelper.MAIN;
                                                    final Activity activity3 = activity2;
                                                    final ImageView imageView4 = imageView3;
                                                    final View view5 = view4;
                                                    final l lVar4 = lVar3;
                                                    runnableC00011 = this;
                                                    try {
                                                        handler.post(new Runnable(runnableC00011) { // from class: com.zenith.backend.ZenithAvatarHelper.4.1.1.1
                                                            final /* synthetic */ RunnableC00011 this$2;

                                                            {
                                                                this.this$2 = runnableC00011;
                                                            }

                                                            @Override // java.lang.Runnable
                                                            public void run() {
                                                                if (streamLimited != null && streamLimited.length != 0) {
                                                                    ZenithAvatarHelper.handlePickedBytes(activity3, streamLimited, null, imageView4, view5, lVar4);
                                                                } else {
                                                                    Toast.makeText(activity3, "Could not read image", 0).show();
                                                                }
                                                            }
                                                        });
                                                        if (inputStreamOpenInputStream != null) {
                                                            inputStreamOpenInputStream.close();
                                                        }
                                                    } catch (Throwable th) {
                                                        th = th;
                                                        Throwable th2 = th;
                                                        if (inputStreamOpenInputStream == null) {
                                                            throw th2;
                                                        }
                                                        try {
                                                            inputStreamOpenInputStream.close();
                                                            throw th2;
                                                        } catch (Throwable th3) {
                                                            th2.addSuppressed(th3);
                                                            throw th2;
                                                        }
                                                    }
                                                } catch (Throwable th4) {
                                                    th = th4;
                                                    runnableC00011 = this;
                                                }
                                            } catch (Throwable th5) {
                                                Handler handler2 = ZenithAvatarHelper.MAIN;
                                                final Activity activity4 = activity2;
                                                handler2.post(new Runnable(this) { // from class: com.zenith.backend.ZenithAvatarHelper.4.1.1.2
                                                    final /* synthetic */ RunnableC00011 this$2;

                                                    {
                                                        this.this$2 = this;
                                                    }

                                                    @Override // java.lang.Runnable
                                                    public void run() {
                                                        Toast.makeText(activity4, "Failed to load selected file", 0).show();
                                                    }
                                                });
                                            }
                                        } catch (Throwable th6) {
                                            runnableC00011 = this;
                                            Handler handler3 = ZenithAvatarHelper.MAIN;
                                            final Activity activity5 = activity2;
                                            handler3.post(new Runnable(this) { // from class: com.zenith.backend.ZenithAvatarHelper.4.1.1.2
                                                final /* synthetic */ RunnableC00011 this$2;

                                                {
                                                    this.this$2 = this;
                                                }

                                                @Override // java.lang.Runnable
                                                public void run() {
                                                    Toast.makeText(activity5, "Failed to load selected file", 0).show();
                                                }
                                            });
                                        }
                                    }
                                }).start();
                            }
                        });
                    }
                }
            });
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void showUrlDialog(final Context context, final ImageView imageView, final View view, final l lVar) {
        float f9 = context.getResources().getDisplayMetrics().density;
        int i9 = (int) (20.0f * f9);
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(i9, i9, i9, i9);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(-14736854);
        float f10 = 16.0f * f9;
        gradientDrawable.setCornerRadius(f10);
        linearLayout.setBackground(gradientDrawable);
        TextView textView = new TextView(context);
        textView.setText("Avatar from URL / GIF");
        textView.setTextColor(-1);
        textView.setTextSize(19.0f);
        textView.setTypeface(null, 1);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(context);
        textView2.setText("Paste a direct image or animated GIF URL:");
        textView2.setTextColor(-5196868);
        textView2.setTextSize(13.0f);
        float f11 = 12.0f * f9;
        textView2.setPadding(0, (int) (6.0f * f9), 0, (int) f11);
        linearLayout.addView(textView2);
        final EditText editText = new EditText(context);
        editText.setHint("https://example.com/avatar.gif");
        editText.setHintTextColor(-8683636);
        editText.setTextColor(-1);
        editText.setTextSize(14.0f);
        editText.setSingleLine(true);
        GradientDrawable gradientDrawable2 = new GradientDrawable();
        gradientDrawable2.setColor(-14144457);
        gradientDrawable2.setCornerRadius(f11);
        editText.setBackground(gradientDrawable2);
        int i10 = (int) (14.0f * f9);
        editText.setPadding(i10, i10, i10, i10);
        linearLayout.addView(editText);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = (int) f10;
        linearLayout2.setLayoutParams(layoutParams);
        Button buttonMakeButton = makeButton(context, "Cancel", -13289409, f9);
        final Button buttonMakeButton2 = makeButton(context, "Load", -59580, f9);
        int i11 = (int) (44.0f * f9);
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, i11, 1.0f);
        layoutParams2.rightMargin = (int) (f9 * 8.0f);
        LinearLayout.LayoutParams layoutParams3 = new LinearLayout.LayoutParams(0, i11, 1.0f);
        linearLayout2.addView(buttonMakeButton, layoutParams2);
        linearLayout2.addView(buttonMakeButton2, layoutParams3);
        linearLayout.addView(linearLayout2);
        final AlertDialog alertDialogCreate = new AlertDialog.Builder(context).setView(linearLayout).setCancelable(true).create();
        if (alertDialogCreate.getWindow() != null) {
            alertDialogCreate.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        }
        buttonMakeButton.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithAvatarHelper.5
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                alertDialogCreate.dismiss();
            }
        });
        buttonMakeButton2.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithAvatarHelper.6
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                final String strTrim = editText.getText() != null ? editText.getText().toString().trim() : "";
                if (!strTrim.startsWith("http://") && !strTrim.startsWith("https://")) {
                    Toast.makeText(context, "Enter a valid http(s) image or GIF URL", 0).show();
                    return;
                }
                buttonMakeButton2.setEnabled(false);
                buttonMakeButton2.setText("Loading...");
                final AlertDialog alertDialog = alertDialogCreate;
                final Context context2 = context;
                final ImageView imageView2 = imageView;
                final View view3 = view;
                final l lVar2 = lVar;
                final Button button = buttonMakeButton2;
                new Thread(new Runnable(this) { // from class: com.zenith.backend.ZenithAvatarHelper.6.1
                    final /* synthetic */ AnonymousClass6 this$0;

                    {
                        this.this$0 = this;
                    }

                    @Override // java.lang.Runnable
                    public void run() {
                        AnonymousClass1 anonymousClass1;
                        try {
                            final byte[] bArrDownloadBytes = ZenithAvatarHelper.downloadBytes(strTrim);
                            Handler handler = ZenithAvatarHelper.MAIN;
                            final AlertDialog alertDialog2 = alertDialog;
                            final Context context3 = context2;
                            final String str = strTrim;
                            final ImageView imageView3 = imageView2;
                            final View view4 = view3;
                            final l lVar3 = lVar2;
                            anonymousClass1 = this;
                            try {
                                handler.post(new Runnable(anonymousClass1) { // from class: com.zenith.backend.ZenithAvatarHelper.6.1.1
                                    final /* synthetic */ AnonymousClass1 this$1;

                                    {
                                        this.this$1 = anonymousClass1;
                                    }

                                    @Override // java.lang.Runnable
                                    public void run() {
                                        alertDialog2.dismiss();
                                        if (bArrDownloadBytes != null && bArrDownloadBytes.length != 0) {
                                            ZenithAvatarHelper.handlePickedBytes(context3, bArrDownloadBytes, str, imageView3, view4, lVar3);
                                        } else {
                                            Toast.makeText(context3, "Failed to download image from URL", 0).show();
                                        }
                                    }
                                });
                            } catch (Throwable th) {
                                Handler handler2 = ZenithAvatarHelper.MAIN;
                                final Button button2 = button;
                                final Context context4 = context2;
                                handler2.post(new Runnable(this) { // from class: com.zenith.backend.ZenithAvatarHelper.6.1.2
                                    final /* synthetic */ AnonymousClass1 this$1;

                                    {
                                        this.this$1 = this;
                                    }

                                    @Override // java.lang.Runnable
                                    public void run() {
                                        button2.setEnabled(true);
                                        button2.setText("Load");
                                        Toast.makeText(context4, "Could not load URL", 0).show();
                                    }
                                });
                            }
                        } catch (Throwable th2) {
                            anonymousClass1 = this;
                        }
                    }
                }).start();
            }
        });
        alertDialogCreate.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void handlePickedBytes(final Context context, byte[] bArr, final String str, final ImageView imageView, final View view, final l lVar) {
        if (isGifMagic(bArr)) {
            showGifChoiceDialog(context, bArr, str, imageView, view, lVar);
            return;
        }
        Bitmap bitmapDecodeSampledBitmap = decodeSampledBitmap(bArr, 1440);
        if (bitmapDecodeSampledBitmap == null) {
            Toast.makeText(context, "Unsupported image format", 0).show();
        } else {
            ZenithCropDialog.show(context, bitmapDecodeSampledBitmap, new ZenithCropDialog.CropListener() { // from class: com.zenith.backend.ZenithAvatarHelper.7
                @Override // com.zenith.backend.ZenithCropDialog.CropListener
                public void onCropped(Bitmap bitmap) {
                    byte[] bArrEncodePng = ZenithAvatarHelper.encodePng(bitmap);
                    String strSaveAvatarBytes = bArrEncodePng != null ? ZenithAvatarHelper.saveAvatarBytes(context, bArrEncodePng, "png") : null;
                    if (strSaveAvatarBytes != null) {
                        ZenithAvatarHelper.applyFinalCustomAvatar(context, "file://" + strSaveAvatarBytes, imageView, view, lVar);
                    }
                }

                @Override // com.zenith.backend.ZenithCropDialog.CropListener
                public void onUseFull(Bitmap bitmap) {
                    if (str == null || str.isEmpty()) {
                        byte[] bArrEncodePng = ZenithAvatarHelper.encodePng(bitmap);
                        String strSaveAvatarBytes = bArrEncodePng != null ? ZenithAvatarHelper.saveAvatarBytes(context, bArrEncodePng, "png") : null;
                        if (strSaveAvatarBytes != null) {
                            ZenithAvatarHelper.applyFinalCustomAvatar(context, "file://" + strSaveAvatarBytes, imageView, view, lVar);
                            return;
                        }
                        return;
                    }
                    ZenithAvatarHelper.applyFinalCustomAvatar(context, str, imageView, view, lVar);
                }
            });
        }
    }

    private static void showGifChoiceDialog(final Context context, final byte[] bArr, final String str, final ImageView imageView, final View view, final l lVar) {
        float f9 = context.getResources().getDisplayMetrics().density;
        int i9 = (int) (20.0f * f9);
        LinearLayout linearLayout = new LinearLayout(context);
        linearLayout.setOrientation(1);
        linearLayout.setPadding(i9, i9, i9, i9);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(-14736854);
        gradientDrawable.setCornerRadius(16.0f * f9);
        linearLayout.setBackground(gradientDrawable);
        TextView textView = new TextView(context);
        textView.setText("Animated GIF");
        textView.setTextColor(-1);
        textView.setTextSize(19.0f);
        textView.setTypeface(null, 1);
        textView.setGravity(17);
        linearLayout.addView(textView);
        TextView textView2 = new TextView(context);
        textView2.setText("Keep full GIF animation, or crop a frame?");
        textView2.setTextColor(-3091492);
        textView2.setTextSize(14.0f);
        textView2.setGravity(17);
        int i10 = (int) (8.0f * f9);
        textView2.setPadding(0, i10, 0, (int) (18.0f * f9));
        linearLayout.addView(textView2);
        LinearLayout linearLayout2 = new LinearLayout(context);
        linearLayout2.setOrientation(0);
        Button buttonMakeButton = makeButton(context, "Crop Frame", -13289409, f9);
        Button buttonMakeButton2 = makeButton(context, "Use GIF", -59580, f9);
        int i11 = (int) (f9 * 46.0f);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(0, i11, 1.0f);
        layoutParams.rightMargin = i10;
        LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(0, i11, 1.0f);
        linearLayout2.addView(buttonMakeButton, layoutParams);
        linearLayout2.addView(buttonMakeButton2, layoutParams2);
        linearLayout.addView(linearLayout2);
        final AlertDialog alertDialogCreate = new AlertDialog.Builder(context).setView(linearLayout).setCancelable(true).create();
        if (alertDialogCreate.getWindow() != null) {
            alertDialogCreate.getWindow().setBackgroundDrawable(new ColorDrawable(0));
        }
        buttonMakeButton2.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithAvatarHelper.8
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                alertDialogCreate.dismiss();
                String strSaveAvatarBytes = ZenithAvatarHelper.saveAvatarBytes(context, bArr, "gif");
                if (strSaveAvatarBytes != null) {
                    ZenithAvatarHelper.applyFinalCustomAvatar(context, "file://" + strSaveAvatarBytes, imageView, view, lVar);
                } else if (str != null) {
                    ZenithAvatarHelper.applyFinalCustomAvatar(context, str, imageView, view, lVar);
                }
            }
        });
        buttonMakeButton.setOnClickListener(new View.OnClickListener() { // from class: com.zenith.backend.ZenithAvatarHelper.9
            @Override // android.view.View.OnClickListener
            public void onClick(View view2) {
                alertDialogCreate.dismiss();
                Bitmap bitmapDecodeSampledBitmap = ZenithAvatarHelper.decodeSampledBitmap(bArr, 1440);
                if (bitmapDecodeSampledBitmap == null) {
                    return;
                }
                Context context2 = context;
                final Context context3 = context;
                final ImageView imageView2 = imageView;
                final View view3 = view;
                final l lVar2 = lVar;
                ZenithCropDialog.show(context2, bitmapDecodeSampledBitmap, new ZenithCropDialog.CropListener(this) { // from class: com.zenith.backend.ZenithAvatarHelper.9.1
                    final /* synthetic */ AnonymousClass9 this$0;

                    {
                        this.this$0 = this;
                    }

                    @Override // com.zenith.backend.ZenithCropDialog.CropListener
                    public void onCropped(Bitmap bitmap) {
                        byte[] bArrEncodePng = ZenithAvatarHelper.encodePng(bitmap);
                        String strSaveAvatarBytes = bArrEncodePng != null ? ZenithAvatarHelper.saveAvatarBytes(context3, bArrEncodePng, "png") : null;
                        if (strSaveAvatarBytes != null) {
                            ZenithAvatarHelper.applyFinalCustomAvatar(context3, "file://" + strSaveAvatarBytes, imageView2, view3, lVar2);
                        }
                    }

                    @Override // com.zenith.backend.ZenithCropDialog.CropListener
                    public void onUseFull(Bitmap bitmap) {
                        byte[] bArrEncodePng = ZenithAvatarHelper.encodePng(bitmap);
                        String strSaveAvatarBytes = bArrEncodePng != null ? ZenithAvatarHelper.saveAvatarBytes(context3, bArrEncodePng, "png") : null;
                        if (strSaveAvatarBytes != null) {
                            ZenithAvatarHelper.applyFinalCustomAvatar(context3, "file://" + strSaveAvatarBytes, imageView2, view3, lVar2);
                        }
                    }
                });
            }
        });
        alertDialogCreate.show();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static void applyFinalCustomAvatar(Context context, String str, ImageView imageView, View view, l lVar) {
        View viewFindViewById;
        try {
            ZenithBackend.getInstance(context).getStore().setCustomAvatar(str);
            if (lVar != null) {
                lVar.f6756m = -1L;
            }
            if (imageView != null && isCustomOrGifAvatar(context, str)) {
                bindAvatarIfCustomOrGif(imageView, str);
            }
            if (context instanceof Activity) {
                viewFindViewById = ((Activity) context).findViewById(context.getResources().getIdentifier("groupSelectAvatar", "id", context.getPackageName()));
            } else {
                viewFindViewById = null;
            }
            if (view != null) {
                view.performClick();
            }
            if (viewFindViewById != null && viewFindViewById.getVisibility() == 0 && (context instanceof Activity)) {
                ((Activity) context).onBackPressed();
            }
            Toast.makeText(context, "Avatar updated — tap Update to save", 0).show();
        } catch (Throwable th) {
        }
    }

    private static boolean isGifMagic(byte[] bArr) {
        if (bArr != null && bArr.length >= 6 && bArr[0] == 71 && bArr[1] == 73 && bArr[2] == 70 && bArr[3] == 56) {
            return (bArr[4] == 55 || bArr[4] == 57) && bArr[5] == 97;
        }
        return false;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String saveAvatarBytes(Context context, byte[] bArr, String str) {
        try {
            File file = new File(context.getFilesDir(), "avatars");
            if (!file.exists()) {
                file.mkdirs();
            }
            File[] fileArrListFiles = file.listFiles();
            if (fileArrListFiles != null) {
                for (File file2 : fileArrListFiles) {
                    try {
                        file2.delete();
                    } catch (Throwable th) {
                    }
                }
            }
            File file3 = new File(file, "avatar_" + System.currentTimeMillis() + "." + str);
            FileOutputStream fileOutputStream = new FileOutputStream(file3);
            try {
                fileOutputStream.write(bArr);
                fileOutputStream.close();
                return file3.getAbsolutePath();
            } catch (Throwable th2) {
                try {
                    fileOutputStream.close();
                } catch (Throwable th3) {
                    th2.addSuppressed(th3);
                }
                throw th2;
            }
        } catch (Throwable th4) {
            return null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static byte[] encodePng(Bitmap bitmap) {
        try {
            ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, byteArrayOutputStream);
            return byteArrayOutputStream.toByteArray();
        } catch (Throwable th) {
            return null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static Bitmap decodeSampledBitmap(byte[] bArr, int i9) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        int i10 = 1;
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bArr, 0, bArr.length, options);
        int i11 = options.outWidth;
        int i12 = options.outHeight;
        while (true) {
            if (i11 / i10 > i9 || i12 / i10 > i9) {
                i10 *= 2;
            } else {
                options.inJustDecodeBounds = false;
                options.inSampleSize = i10;
                return BitmapFactory.decodeByteArray(bArr, 0, bArr.length, options);
            }
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static byte[] downloadBytes(String str) throws Exception {
        HttpURLConnection httpURLConnection = (HttpURLConnection) new URL(str).openConnection();
        httpURLConnection.setInstanceFollowRedirects(true);
        httpURLConnection.setConnectTimeout(12000);
        httpURLConnection.setReadTimeout(20000);
        httpURLConnection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android 14; Mobile) AppleWebKit/537.36");
        int responseCode = httpURLConnection.getResponseCode();
        if (responseCode < 200 || responseCode >= 400) {
            return null;
        }
        try {
            InputStream inputStream = httpURLConnection.getInputStream();
            try {
                byte[] streamLimited = readStreamLimited(inputStream);
                if (inputStream != null) {
                    inputStream.close();
                }
                httpURLConnection.disconnect();
                return streamLimited;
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
            httpURLConnection.disconnect();
            throw th3;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static byte[] readStreamLimited(InputStream inputStream) throws Exception {
        if (inputStream == null) {
            return null;
        }
        ByteArrayOutputStream byteArrayOutputStream = new ByteArrayOutputStream();
        byte[] bArr = new byte[16384];
        int i9 = 0;
        while (true) {
            int i10 = inputStream.read(bArr);
            if (i10 != -1) {
                i9 += i10;
                if (i9 > MAX_AVATAR_BYTES) {
                    return null;
                }
                byteArrayOutputStream.write(bArr, 0, i10);
            } else {
                return byteArrayOutputStream.toByteArray();
            }
        }
    }

    private static byte[] readFileBytes(File file) throws Exception {
        if (file == null || !file.exists()) {
            return null;
        }
        FileInputStream fileInputStream = new FileInputStream(file);
        try {
            byte[] streamLimited = readStreamLimited(fileInputStream);
            fileInputStream.close();
            return streamLimited;
        } catch (Throwable th) {
            try {
                fileInputStream.close();
            } catch (Throwable th2) {
                th.addSuppressed(th2);
            }
            throw th;
        }
    }

    private static Button makeButton(Context context, String str, int i9, float f9) {
        Button button = new Button(context);
        button.setText(str);
        button.setTextColor(-1);
        button.setTextSize(14.0f);
        button.setAllCaps(false);
        GradientDrawable gradientDrawable = new GradientDrawable();
        gradientDrawable.setColor(i9);
        gradientDrawable.setCornerRadius(f9 * 22.0f);
        button.setBackground(gradientDrawable);
        return button;
    }
}
