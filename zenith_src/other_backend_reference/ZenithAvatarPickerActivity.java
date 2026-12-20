package com.zenith.backend;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

/* JADX INFO: loaded from: classes2.dex */
public class ZenithAvatarPickerActivity extends Activity {
    private static final int REQ_PICK = 9401;
    private static volatile Callback pendingCallback;

    public interface Callback {
        void onPicked(Uri uri);
    }

    public static void launch(Activity activity, Callback callback) {
        if (activity == null) {
            return;
        }
        pendingCallback = callback;
        activity.startActivity(new Intent(activity, (Class<?>) ZenithAvatarPickerActivity.class));
    }

    @Override // android.app.Activity
    protected void onCreate(Bundle bundle) {
        super.onCreate(bundle);
        if (bundle != null) {
            return;
        }
        try {
            Intent intent = new Intent("android.intent.action.OPEN_DOCUMENT");
            intent.addCategory("android.intent.category.OPENABLE");
            intent.setType("image/*");
            intent.putExtra("android.intent.extra.MIME_TYPES", new String[]{"image/png", "image/jpeg", "image/webp", "image/gif"});
            startActivityForResult(intent, REQ_PICK);
        } catch (Throwable th) {
            try {
                Intent intent2 = new Intent("android.intent.action.GET_CONTENT");
                intent2.addCategory("android.intent.category.OPENABLE");
                intent2.setType("image/*");
                startActivityForResult(Intent.createChooser(intent2, "Select Avatar Image or GIF"), REQ_PICK);
            } catch (Throwable th2) {
                Callback callback = pendingCallback;
                pendingCallback = null;
                if (callback != null) {
                    callback.onPicked(null);
                }
                finish();
            }
        }
    }

    @Override // android.app.Activity
    protected void onActivityResult(int i9, int i10, Intent intent) {
        Uri data;
        super.onActivityResult(i9, i10, intent);
        if (i9 == REQ_PICK && i10 == -1 && intent != null) {
            data = intent.getData();
            if (data != null) {
                try {
                    getContentResolver().takePersistableUriPermission(data, 1);
                } catch (Throwable th) {
                }
            }
        } else {
            data = null;
        }
        Callback callback = pendingCallback;
        pendingCallback = null;
        if (callback != null) {
            callback.onPicked(data);
        }
        finish();
    }
}
