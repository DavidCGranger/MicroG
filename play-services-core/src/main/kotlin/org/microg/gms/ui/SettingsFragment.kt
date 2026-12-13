/*
 * SPDX-FileCopyrightText: 2020, microG Project Team
 * SPDX-License-Identifier: Apache-2.0
 */

@file:Suppress("UnusedImport")

package org.microg.gms.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.support.v7.preference.Preference
import android.support.v7.preference.SwitchPreferenceCompat
import com.google.android.gms.cast.media.CastMediaRouteProviderService
import com.mgoogle.android.gms.R
import org.microg.gms.auth.login.LoginActivity
import org.microg.gms.checkin.CheckinPrefs
import org.microg.gms.common.NetworkPrefs
import org.microg.gms.gcm.GcmDatabase
import org.microg.gms.gcm.getGcmServiceInfo
import org.microg.mgms.settings.SettingsContract
import org.microg.tools.ui.ResourceSettingsFragment

class SettingsFragment : ResourceSettingsFragment() {

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        super.onCreatePreferences(savedInstanceState, rootKey)

        val pm = requireActivity().packageManager

        preferenceScreen.find<Preference>(PREF_GOOGLE_MORE)?.isVisible = false
        preferenceScreen.find<Preference>(PREF_OTHER_DEVICE)?.apply {
            // (From 5.0 on the WebView is updated, so Google's sign-in page works.)
            isVisible = android.os.Build.VERSION.SDK_INT >= 21
            setOnPreferenceClickListener {
                startActivity(Intent(requireContext(), LoginActivity::class.java).putExtra(LoginActivity.EXTRA_FOR_OTHER_DEVICE, true))
                true
            }
        }
        preferenceScreen.find<Preference>(PREF_CHECKIN)?.setOnPreferenceClickListener {
            open(DeviceRegistrationFragment(), getString(R.string.service_name_checkin))
            true
        }
        preferenceScreen.find<Preference>(PREF_GCM)?.setOnPreferenceClickListener {
            open(PushNotificationFragment(), getString(R.string.service_name_mcs))
            true
        }
        preferenceScreen.find<Preference>(PREF_ABOUT)?.setOnPreferenceClickListener {
            open(AboutFragment(), getString(R.string.prefcat_about))
            true
        }
        preferenceScreen.find<Preference>(PREF_ABOUT)?.summary = getString(R.string.about_version_str, AboutFragment.getSelfVersion(context))

        preferenceScreen.find<SwitchPreferenceCompat>(PREF_CAST_DOUBLE_FIX_ENABLED)?.setOnPreferenceChangeListener { _, newValue ->
            pm?.setComponentEnabledSetting(
                    ComponentName(requireActivity().applicationContext, CastMediaRouteProviderService::class.java),
                    when (newValue) {
                        true -> PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                        else -> PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                    },
                    PackageManager.DONT_KILL_APP)
            true
        }

        preferenceScreen.find<SwitchPreferenceCompat>(SettingsContract.Network.DNS_FALLBACK)?.apply {
            isChecked = NetworkPrefs.isDnsFallbackAllowed(requireContext())
            setOnPreferenceChangeListener { _, newValue ->
                NetworkPrefs.setDnsFallbackAllowed(requireContext(), newValue as Boolean)
                true
            }
        }

        preferenceScreen.find<SwitchPreferenceCompat>(SettingsContract.CheckIn.HIDE_LAUNCHER_ICON)?.apply {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                setOnPreferenceChangeListener { _, newValue ->
                    requireActivity().hideIcon(newValue as Boolean)
                    true
                }
            } else {
                preferenceScreen.removePreference(this)
            }

        }
    }

    override fun onResume() {
        super.onResume()
        val context = requireContext()
        launch {
            updateDetails(context)
        }
    }

    private suspend fun updateDetails(context: Context) {
        val gcmServiceInfo = getGcmServiceInfo(context)
        if (gcmServiceInfo.configuration.enabled) {
            val database = GcmDatabase(context)
            val regCount = database.registrationList.size
            database.close()
            preferenceScreen.find<Preference>(PREF_GCM)?.summary = context.resources.getString(R.string.service_status_enabled_short) + " - " + resources.getQuantityString(R.plurals.gcm_registered_apps_counter, regCount, regCount)
        } else {
            preferenceScreen.find<Preference>(PREF_GCM)?.setSummary(R.string.service_status_disabled_short)
        }

        preferenceScreen.find<Preference>(PREF_CHECKIN)?.setSummary(if (CheckinPrefs.isEnabled(context)) R.string.service_status_enabled_short else R.string.service_status_disabled_short)
    }

    companion object {
        const val PREF_ABOUT = "pref_about"
        const val PREF_GCM = "pref_gcm"
        const val PREF_GOOGLE_MORE = "pref_google_more"
        const val PREF_OTHER_DEVICE = "pref_other_device"
        const val PREF_CHECKIN = "pref_checkin"
        const val PREF_CAST_DOUBLE_FIX_ENABLED = "pref_cast_double_fix_enabled"
    }

    init {
        preferencesResource = R.xml.preferences_start
    }
}
