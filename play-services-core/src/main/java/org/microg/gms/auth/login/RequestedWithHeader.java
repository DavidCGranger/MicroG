/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.auth.login;

import android.annotation.SuppressLint;
import android.os.Build;
import android.util.Log;
import android.webkit.WebSettings;
import android.webkit.WebView;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * androidx.webkit's WebSettingsCompat.setRequestedWithHeaderOriginAllowList, which needs Android
 * 4.0 itself: the same calls to the interfaces the WebView has for it, taken from the WebView.
 */
final class RequestedWithHeader {
    private static final String TAG = "GmsAuthLoginBrowser";
    private static final String BOUNDARY = "org.chromium.support_lib_boundary.";
    private static final String FEATURE = "REQUESTED_WITH_HEADER_ALLOW_LIST";

    private RequestedWithHeader() {
    }

    /** No origin gets the header, where the WebView allows it (110 on). */
    static void sendToNone(WebSettings settings) {
        if (Build.VERSION.SDK_INT < 21) return;
        try {
            ClassLoader webView = webViewClassLoader();
            InvocationHandler factory = (InvocationHandler) Class.forName("org.chromium.support_lib_glue.SupportLibReflectionUtil", false, webView)
                    .getDeclaredMethod("createWebViewProviderFactory").invoke(null);
            Class<?> factoryInterface = webView.loadClass(BOUNDARY + "WebViewProviderFactoryBoundaryInterface");
            List<String> features = Arrays.asList((String[]) call(factory, factoryInterface.getMethod("getSupportedFeatures")));
            if (!features.contains(FEATURE) && !features.contains(FEATURE + ":dev")) return;
            InvocationHandler converter = (InvocationHandler) call(factory, factoryInterface.getMethod("getWebkitToCompatConverter"));
            InvocationHandler compat = (InvocationHandler) call(converter, webView.loadClass(BOUNDARY + "WebkitToCompatConverterBoundaryInterface")
                    .getMethod("convertSettings", WebSettings.class), settings);
            call(compat, webView.loadClass(BOUNDARY + "WebSettingsBoundaryInterface")
                    .getMethod("setRequestedWithHeaderOriginAllowList", Set.class), Collections.emptySet());
        } catch (Throwable e) {
            Log.d(TAG, "X-Requested-With stays as the WebView sends it: " + e);
        }
    }

    private static Object call(InvocationHandler handler, Method method, Object... arguments) throws Throwable {
        return handler.invoke(null, method, arguments);
    }

    @SuppressLint("PrivateApi")
    private static ClassLoader webViewClassLoader() throws Exception {
        if (Build.VERSION.SDK_INT >= 28) return WebView.getWebViewClassLoader();
        Method getFactory = WebView.class.getDeclaredMethod("getFactory");
        getFactory.setAccessible(true);
        return getFactory.invoke(null).getClass().getClassLoader();
    }
}
