/*
 * SPDX-FileCopyrightText: 2026, microG Project Team
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms;

import android.app.Application;
import android.content.Context;
import android.os.Build;

import com.google.android.gms.common.security.ProviderInstallerImpl;

import org.microg.gms.common.Http;
import org.microg.gms.common.NetworkPrefs;
import org.microg.gms.common.PackageUtils;
import org.microg.gms.common.Tls;

/**
 * microG's own process. Its own connections (sign-in, check-in, GCM) are Http's. Before Android 10 the
 * platform has no TLS 1.3, so the bundled Conscrypt also becomes the first security provider there and the
 * default TLS of everything else in the process, as it is for apps through ProviderInstaller.
 */
public class MicroGApplication extends Application {
    static {
        // Kotlin's coroutines make a table for all the threads there may be: 8 MB for the 2 million it sets, of the 16
        // an app has on Android 1.5. (Before content providers, which come before onCreate.)
        System.setProperty("kotlinx.coroutines.scheduler.max.pool.size", "128");
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        // (Content providers ask for it.)
        PackageUtils.initProcessName(base);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Http.init(this, new Http.DnsFallback() {
            @Override
            public boolean allowed() {
                return NetworkPrefs.isDnsFallbackAllowed(MicroGApplication.this);
            }
        });
        if (Build.VERSION.SDK_INT < 29) {
            ProviderInstallerImpl.insertProvider(this);
            Tls.modernize();
        }
    }
}
