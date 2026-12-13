/*
 * SPDX-FileCopyrightText: 2020, microG Project Team
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.support.v4.content.ContextCompat
import android.support.v4.app.Fragment
import com.mgoogle.android.gms.R


class PushNotificationAppFragment : Fragment() {
    private lateinit var icon: ImageView
    private lateinit var title: TextView
    val packageName: String?
        get() = arguments?.getString("package")

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val view = inflater.inflate(R.layout.push_notification_app_fragment, container, false)
        icon = view.findViewById(R.id.icon) as ImageView
        title = view.findViewById(R.id.title) as TextView
        view.findViewById<View>(R.id.app).setOnClickListener { openAppInfo() }
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        addChild(R.id.sub_preferences) { PushNotificationAppPreferencesFragment().also { it.arguments = arguments } }
    }

    private fun openAppInfo() {
        // (Before Android 2.3 the settings have no such page.)
        val intent = Intent("android.settings.APPLICATION_DETAILS_SETTINGS", Uri.fromParts("package", packageName, null))
        try {
            startActivity(intent)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to launch app", e)
        }
    }

    override fun onResume() {
        super.onResume()
        val context = requireContext()
        launch {
            val pm = context.packageManager
            val applicationInfo = pm.getApplicationInfoIfExists(packageName)
            title.text = applicationInfo?.loadLabel(pm) ?: packageName
            icon.setImageDrawable(applicationInfo?.loadIcon(pm)
                    ?: ContextCompat.getDrawable(context, android.R.drawable.sym_def_app_icon))
        }
    }
}
