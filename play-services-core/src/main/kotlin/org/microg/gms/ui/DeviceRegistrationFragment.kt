/*
 * SPDX-FileCopyrightText: 2020, microG Project Team
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.support.v4.app.Fragment
import com.mgoogle.android.gms.R
import org.microg.gms.checkin.ServiceInfo
import org.microg.gms.checkin.getCheckinServiceInfo
import org.microg.gms.checkin.setCheckinServiceConfiguration

class DeviceRegistrationFragment : Fragment() {
    private lateinit var switchBar: PreferenceSwitchBar

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val view = inflater.inflate(R.layout.device_registration_fragment, container, false)
        switchBar = PreferenceSwitchBar(view, R.string.pref_switcher_title) { setEnabled(it) }
        return view
    }

    fun setEnabled(newStatus: Boolean) {
        val appContext = requireContext().applicationContext
        launch {
            val info = getCheckinServiceInfo(appContext)
            val newConfiguration = info.configuration.copy(enabled = newStatus)
            setCheckinServiceConfiguration(appContext, newConfiguration)
            displayServiceInfo(info.copy(configuration = newConfiguration))
        }
    }

    private fun displayServiceInfo(serviceInfo: ServiceInfo) {
        switchBar.checked = serviceInfo.configuration.enabled
    }


    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        addChild(R.id.sub_preferences) { DeviceRegistrationPreferencesFragment() }
    }

    override fun onResume() {
        super.onResume()
        val appContext = requireContext().applicationContext
        launch {
            displayServiceInfo(getCheckinServiceInfo(appContext))
        }
    }
}
