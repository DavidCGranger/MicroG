/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.support.v4.app.Fragment
import android.support.v4.app.FragmentActivity
import android.support.v7.preference.Preference
import android.support.v7.preference.PreferenceGroup
import android.view.View
import android.view.ViewGroup
import com.mgoogle.android.gms.R
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

// What the settings use of newer support libraries, for the last one that runs on Android 2.2.

fun Fragment.requireContext(): Context = context ?: throw IllegalStateException("$this has no context")

fun Fragment.requireActivity(): FragmentActivity = activity ?: throw IllegalStateException("$this has no activity")

@Suppress("UNCHECKED_CAST")
fun <T : Preference> PreferenceGroup.find(key: String): T? = findPreference(key) as T?

/** Runs block on the main thread for as long as the fragment is on screen. */
fun Fragment.launch(block: suspend CoroutineScope.() -> Unit) {
    CoroutineScope(Job() + WhileAdded(this)).launch(block = block)
}

/** The main thread; a coroutine whose fragment is gone meanwhile is not continued. */
private class WhileAdded(private val fragment: Fragment) : CoroutineDispatcher() {
    override fun dispatch(context: CoroutineContext, block: Runnable) {
        handler.post { if (fragment.isAdded) block.run() }
    }

    private companion object {
        val handler = Handler(Looper.getMainLooper())
    }
}

/** Shows fragment in place of this one; Back returns. */
fun Fragment.open(fragment: Fragment, title: String, args: Bundle? = null) {
    if (args != null) fragment.arguments = args
    (requireActivity() as SettingsActivity).open(fragment, title)
}

/** A fragment in the view of that id within this one's, unless it was restored there already. */
fun Fragment.addChild(container: Int, child: () -> Fragment) {
    if (childFragmentManager.findFragmentById(container) == null) {
        childFragmentManager.beginTransaction().add(container, child()).commit()
    }
}

/** The bar with a switch on top of a settings page (preference_switch_bar). */
class PreferenceSwitchBar(page: View, title: Int, private val onChecked: (Boolean) -> Unit) {
    private val bar: ViewGroup = page.findViewById(R.id.switch_bar) as ViewGroup
    private val switch = bar.findViewById(R.id.switch_widget) as android.support.v7.widget.SwitchCompat

    init {
        (bar.findViewById(android.R.id.title) as android.widget.TextView).setText(title)
        bar.setOnClickListener { switch.toggle() }
        listen()
    }

    private fun listen() = switch.setOnCheckedChangeListener { _, checked -> onChecked(checked) }

    /** Shows the state, without reporting it as a change. */
    var checked: Boolean
        get() = switch.isChecked
        set(value) {
            switch.setOnCheckedChangeListener(null)
            switch.isChecked = value
            listen()
        }

    var enabled: Boolean
        get() = switch.isEnabled
        set(value) {
            switch.isEnabled = value
            bar.isEnabled = value
        }
}
