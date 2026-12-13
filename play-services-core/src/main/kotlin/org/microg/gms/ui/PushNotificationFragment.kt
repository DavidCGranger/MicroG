/*
 * SPDX-FileCopyrightText: 2020, microG Project Team
 * SPDX-License-Identifier: Apache-2.0
 */
package org.microg.gms.ui

import android.os.Bundle
import android.view.*
import android.support.v4.app.Fragment
import com.mgoogle.android.gms.R
import org.microg.gms.checkin.getCheckinServiceInfo
import org.microg.gms.gcm.ServiceInfo
import org.microg.gms.gcm.getGcmServiceInfo
import org.microg.gms.gcm.setGcmServiceConfiguration

@Suppress("Warnings")
class PushNotificationFragment : Fragment() {
    private lateinit var switchBar: PreferenceSwitchBar

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        val view = inflater.inflate(R.layout.push_notification_fragment, container, false)
        switchBar = PreferenceSwitchBar(view, R.string.pref_gcm_switcher_title) { setEnabled(it) }
        return view
    }

    fun setEnabled(newStatus: Boolean) {
        val appContext = requireContext().applicationContext
        launch {
            val info = getGcmServiceInfo(appContext)
            val newConfiguration = info.configuration.copy(enabled = newStatus)
            setGcmServiceConfiguration(appContext, newConfiguration)
            displayServiceInfo(info.copy(configuration = newConfiguration))
        }
    }

    private fun displayServiceInfo(serviceInfo: ServiceInfo) {
        switchBar.checked = serviceInfo.configuration.enabled
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        addChild(R.id.sub_preferences) { PushNotificationPreferencesFragment() }
    }

    override fun onResume() {
        super.onResume()
        val appContext = requireContext().applicationContext
        launch {
            displayServiceInfo(getGcmServiceInfo(appContext))
            switchBar.enabled = getCheckinServiceInfo(appContext).configuration.enabled
        }
    }

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        super.onActivityCreated(savedInstanceState)
        setHasOptionsMenu(true)
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        menu.add(0, MENU_ADVANCED, 0, R.string.menu_advanced)
        super.onCreateOptionsMenu(menu, inflater)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            MENU_ADVANCED -> {
                open(PushNotificationAdvancedFragment(), getString(R.string.service_name_mcs))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    companion object {
        private const val MENU_ADVANCED = Menu.FIRST
    }
}

