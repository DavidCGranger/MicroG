/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.common.lifecycle;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

public class LifecycleService extends Service implements LifecycleOwner {
    private final Lifecycle lifecycle = new Lifecycle();

    @Override
    public Lifecycle getLifecycle() {
        return lifecycle;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        lifecycle.destroy();
        super.onDestroy();
    }
}
