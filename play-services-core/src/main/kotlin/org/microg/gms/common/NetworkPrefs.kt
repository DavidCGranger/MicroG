/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.common

import android.content.Context
import org.microg.mgms.settings.SettingsContract
import org.microg.mgms.settings.SettingsContract.Network

object NetworkPrefs {

    /** Whether the network's own DNS server may be asked when none of those over HTTPS can be reached. */
    @JvmStatic
    fun isDnsFallbackAllowed(context: Context): Boolean {
        return SettingsContract.getSettings(context, Network.getContentUri(context), arrayOf(Network.DNS_FALLBACK)) { c ->
            c.getInt(0) != 0
        }
    }

    @JvmStatic
    fun setDnsFallbackAllowed(context: Context, allowed: Boolean) {
        SettingsContract.setSettings(context, Network.getContentUri(context)) {
            put(Network.DNS_FALLBACK, allowed)
        }
    }
}
