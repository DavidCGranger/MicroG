/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.common;

import android.annotation.SuppressLint;
import android.os.Build;
import android.support.annotation.RequiresApi;
import android.util.Log;

import java.lang.reflect.Field;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/** The TLS this process uses by default. */
public final class Tls {
    private static final String TAG = "GmsTls";

    private Tls() {
    }

    public static void setDefaultContext(SSLContext context) {
        // (Before Android 2.3 there is no setting for it.)
        if (Build.VERSION.SDK_INT >= 9) Api9.setDefaultContext(context);
        HttpsURLConnection.setDefaultSSLSocketFactory(context.getSocketFactory());
    }

    /**
     * For microG's own process up to Android 4.1, once the bundled Conscrypt is the first provider: Mozilla's
     * present root certificates instead of the system's, which are from 2012 or before, and the same TLS for
     * WebViews. Before Android 3.0 those connect in Java, with a socket factory of their own whose TLS ends at
     * 1.0; from there on they have their own native TLS, which an app cannot replace.
     */
    @SuppressLint("PrivateApi")
    public static void modernize() {
        if (Build.VERSION.SDK_INT >= 17) return;
        try {
            X509TrustManager trust = Http.trust();
            SSLContext modern = SSLContext.getInstance("TLS");
            modern.init(null, new TrustManager[]{trust}, null);
            setDefaultContext(modern);
            if (Build.VERSION.SDK_INT >= 11) return;
            set(Class.forName("android.net.http.HttpsConnection"), "mSslSocketFactory", modern.getSocketFactory());
            // What the WebView checks certificates with.
            set(Class.forName("org.apache.harmony.xnet.provider.jsse.SSLParameters"
                    + (Build.VERSION.SDK_INT < 9 ? "" : "Impl")), "defaultTrustManager", trust);
        } catch (Exception e) {
            Log.w(TAG, e);
        }
    }

    private static void set(Class<?> owner, String name, Object value) throws NoSuchFieldException, IllegalAccessException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        synchronized (owner) {
            field.set(null, value);
        }
    }

    @RequiresApi(9)
    private static final class Api9 {
        static void setDefaultContext(SSLContext context) {
            SSLContext.setDefault(context);
        }
    }
}
