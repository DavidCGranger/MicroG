/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.common;

import android.app.PendingIntent;
import android.os.Build;

public final class PendingIntents {
    /** For a pending intent nobody may change: Android 12 on wants that said, 6.0 on knows it. */
    public static final int IMMUTABLE = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0;

    private PendingIntents() {
    }
}
