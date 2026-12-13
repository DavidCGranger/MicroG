/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.common.lifecycle

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * How long a service runs, for its coroutines: what microG uses of androidx.lifecycle, which needs
 * Android 4.0.
 */
class Lifecycle {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Runs block on the main thread, until the service is destroyed. */
    fun launchWhenStarted(block: suspend CoroutineScope.() -> Unit) {
        scope.launch(block = block)
    }

    fun destroy() = scope.cancel()
}

val LifecycleOwner.lifecycleScope: Lifecycle
    get() = lifecycle
