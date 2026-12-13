/*
 * SPDX-FileCopyrightText: 2020, microG Project Team
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.support.annotation.RequiresApi

fun PackageManager.getApplicationInfoIfExists(packageName: String?, flags: Int = 0): ApplicationInfo? = packageName?.let {
    try {
        getApplicationInfo(it, flags)
    } catch (e: Exception) {
        Log.w(TAG, "Package $packageName not installed.")
        null
    }
}

@RequiresApi(Build.VERSION_CODES.M)
fun Context.hideIcon(hide: Boolean) {
    packageManager.setComponentEnabledSetting(
            ComponentName(this, "org.microg.gms.ui.SettingsActivityLauncher"),
            when (hide) {
                true -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                false -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            },
            PackageManager.DONT_KILL_APP
    )
}
