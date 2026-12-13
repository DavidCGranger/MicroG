/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui;

import android.app.Activity;
import android.os.Build;
import android.support.annotation.RequiresApi;
import android.window.OnBackInvokedDispatcher;

/**
 * Back as onBackPressed on every Android: from 16 on it is no longer called for apps made for it,
 * unless the manifest asks for that (enableOnBackInvokedCallback="false"), which is to go away.
 * Where that still holds, Android ignores this.
 */
public final class BackButton {
    private BackButton() {
    }

    public static void callsOnBackPressed(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33) Api33.register(activity);
    }

    @RequiresApi(33)
    private static class Api33 {
        static void register(Activity activity) {
            activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, activity::onBackPressed);
        }
    }
}
