package com.zenith.backend;

import android.content.Context;
import i8.F;
import i8.G;
import i8.K;
import i8.L;
import i8.r;
import i8.w;
import i8.z;
import java.io.IOException;
import o8.d;
import x8.C1250g;

/* JADX INFO: loaded from: classes2.dex */
public final class ZenithInterceptor implements z {
    private final Context appContext;

    public ZenithInterceptor(Context context) {
        this.appContext = context.getApplicationContext();
    }

    @Override // i8.z
    public L a(d dVar) throws IOException {
        String strQ0;
        G g9 = dVar.f21782e;
        if (g9.f19034d != null) {
            try {
                C1250g c1250g = new C1250g();
                g9.f19034d.c(c1250g);
                strQ0 = c1250g.q0();
            } catch (Throwable th) {
                strQ0 = null;
            }
        } else {
            strQ0 = null;
        }
        ZenithLocalStore.ApiReply apiReplyHandle = ZenithBackend.getInstance(this.appContext).handle(g9.f19032b, g9.f19031a, strQ0);
        if (apiReplyHandle == null) {
            return dVar.b(g9);
        }
        K k5 = new K();
        k5.f19043a = g9;
        k5.f19044b = F.HTTP_1_1;
        k5.f19045c = apiReplyHandle.code;
        k5.f19046d = (apiReplyHandle.code < 200 || apiReplyHandle.code >= 300) ? "Error" : "OK";
        k5.c(new w(new String[]{"Content-Type", "application/json; charset=utf-8"}));
        k5.f19049g = r.d(apiReplyHandle.json != null ? apiReplyHandle.json : "{}");
        return k5.a();
    }
}
