/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

@file:Suppress("DEPRECATION")

package org.microg.gms.ui

import android.accounts.Account
import android.accounts.AccountManager
import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.preference.CheckBoxPreference
import android.preference.ListPreference
import android.preference.Preference
import android.preference.PreferenceActivity
import android.preference.PreferenceCategory
import android.preference.PreferenceGroup
import android.preference.PreferenceScreen
import android.text.format.DateUtils
import android.util.Log
import android.view.View
import android.widget.CheckBox
import android.widget.CompoundButton
import android.widget.TextView
import com.mgoogle.android.gms.BuildConfig
import com.mgoogle.android.gms.R
import kotlinx.coroutines.runBlocking
import org.microg.gms.auth.AuthConstants
import org.microg.gms.auth.login.OldLoginActivity
import org.microg.gms.checkin.CheckinManager
import org.microg.gms.checkin.getCheckinServiceInfo
import org.microg.gms.checkin.setCheckinServiceConfiguration
import org.microg.gms.gcm.GcmDatabase
import org.microg.gms.gcm.GcmPrefs
import org.microg.gms.gcm.PushRegisterManager
import org.microg.gms.gcm.getGcmServiceInfo
import org.microg.gms.gcm.setGcmServiceConfiguration
import org.microg.gms.profile.ProfileManager
import org.microg.mgms.settings.SettingsContract
import java.io.File
import java.io.FileOutputStream

private const val EXTRA_PAGE = "page"
private const val EXTRA_NAME = "name"

private const val PAGE_ACCOUNT = "account"
private const val PAGE_REGISTRATION = "registration"
private const val PAGE_PUSH = "push"
private const val PAGE_PUSH_APPS = "push_apps"
private const val PAGE_PUSH_APP = "push_app"
private const val PAGE_PUSH_NETWORKS = "push_networks"
private const val PAGE_ABOUT = "about"

private const val REQUEST_PROFILE = 1
private const val UPDATE_INTERVAL = 5000L
private const val APPS_AT_ONCE = 3

/**
 * The settings on Android 1.5 and 1.6: what SettingsActivity (made of the support libraries, which need
 * Android 2.1) has, page by page, and the accounts, which there have no place in the system's settings.
 */
class OldSettingsActivity : PreferenceActivity() {
    private val handler = Handler()
    private val update = Runnable { show() }
    private val page: String? get() = intent.getStringExtra(EXTRA_PAGE)
    private val name: String get() = intent.getStringExtra(EXTRA_NAME) ?: ""
    private var registering = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // (Android 2 to 4.0 show this one's icon too: they do not read which version a manifest value is for.)
        if (Build.VERSION.SDK_INT >= 5) {
            startActivity(Intent().setClassName(this, "org.microg.gms.ui.SettingsActivity"))
            finish()
            return
        }
        setContentView(R.layout.old_settings)
        when (page) {
            PAGE_ACCOUNT -> title = name
            PAGE_REGISTRATION -> setTitle(R.string.service_name_checkin)
            PAGE_PUSH, PAGE_PUSH_NETWORKS -> setTitle(R.string.service_name_mcs)
            PAGE_PUSH_APPS -> setTitle(R.string.prefcat_push_apps_title)
            PAGE_PUSH_APP -> setTitle(R.string.service_name_mcs)
            PAGE_ABOUT -> setTitle(R.string.prefcat_about)
        }
    }

    override fun onResume() {
        super.onResume()
        if (!isFinishing) show()
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(update)
    }

    /** Reads what the page shows, then shows it. */
    private fun show() {
        handler.removeCallbacks(update)
        when (page) {
            null -> start()
            PAGE_ACCOUNT -> account()
            PAGE_REGISTRATION -> registration()
            PAGE_PUSH -> push()
            PAGE_PUSH_APPS -> pushApps()
            PAGE_PUSH_APP -> pushApp()
            PAGE_PUSH_NETWORKS -> pushNetworks()
            PAGE_ABOUT -> about()
        }
    }

    // ---- The pages

    private class Start(val accounts: List<Account>, val registered: Boolean, val push: Boolean, val apps: Int)

    private fun start() = read({
        Start(accounts(), getCheckinServiceInfo(it).configuration.enabled, GcmPrefs.get(it).isEnabled, database(it) { db -> db.registrationList.size })
    }) { data ->
        category(R.string.pref_add_account_title) {
            for (account in data.accounts) entry(account.name, icon = icon(R.drawable.ic_account)) { open(PAGE_ACCOUNT, account.name) }
            entry(getString(R.string.pref_add_account_summary), icon = icon(R.drawable.ic_add_account)) { open(OldLoginActivity::class.java) }
        }
        category(R.string.prefcat_google_services) {
            entry(getString(R.string.service_name_checkin), onOff(data.registered), icon(R.drawable.ic_device_login)) { open(PAGE_REGISTRATION) }
            entry(getString(R.string.service_name_mcs), if (!data.push) onOff(false) else
                onOff(true) + " - " + resources.getQuantityString(R.plurals.gcm_registered_apps_counter, data.apps, data.apps), icon(R.drawable.ic_cloud_bell)) { open(PAGE_PUSH) }
        }
        entry(getString(R.string.pref_about_title), getString(R.string.about_version_str, BuildConfig.VERSION_NAME), icon(R.drawable.ic_info_outline)) { open(PAGE_ABOUT) }
    }

    private fun account() = read({
        accounts().find { account -> account.name == name } to SettingsContract.getSettings(it, SettingsContract.Auth.getContentUri(it),
            arrayOf(SettingsContract.Auth.TRUST_GOOGLE)) { c -> c.getInt(0) != 0 }
    }) { (account, trust) ->
        if (account == null) {
            this@OldSettingsActivity.finish()
            return@read
        }
        category(R.string.account_manager_title) {
            switch(R.string.pref_auth_trust_google_title, getString(R.string.pref_auth_trust_google_summary), trust) { context, on ->
                SettingsContract.setSettings(context, SettingsContract.Auth.getContentUri(context)) { put(SettingsContract.Auth.TRUST_GOOGLE, on) }
            }
        }
        category(R.string.pref_add_account_title) {
            entry(getString(R.string.pref_sign_in_again), getString(R.string.pref_sign_in_again_summary)) { open(OldLoginActivity::class.java) }
            entry(getString(R.string.pref_remove_account)) {
                ask(account.name, getString(R.string.pref_remove_account_question)) {
                    work { AccountManager.get(it).removeAccountExplicitly(account) }
                }
            }
        }
    }

    private class Registration(val enabled: Boolean, val last: Long, val androidId: Long, val profile: String, val serial: String,
                               val profiles: List<Pair<String, String>>)

    private fun registration() = read({
        val info = getCheckinServiceInfo(it)
        Registration(info.configuration.enabled, info.lastCheckin, info.androidId, ProfileManager.getConfiguredProfile(it),
            ProfileManager.getSerial(it), profiles(it))
    }) { data ->
        bar(R.string.pref_switcher_title, data.enabled) { context, on ->
            setCheckinServiceConfiguration(context, getCheckinServiceInfo(context).configuration.copy(enabled = on))
        }
        category(R.string.device_profile_name) {
            choice(getString(R.string.profile_name), data.profiles.find { it.first == data.profile }?.second, data.profiles, data.profile) { context, profile ->
                ProfileManager.setProfile(context, profile)
            }
            val choose = Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/xml")
            // (Android 1.x has nothing of its own to choose a file with.)
            if (packageManager.queryIntentActivities(choose, 0).isNotEmpty()) {
                entry(getString(R.string.import_profile_name), getString(R.string.import_profile_summary)) { startActivityForResult(choose, REQUEST_PROFILE) }
            }
            entry(getString(R.string.serial_name), data.serial)
        }
        if (data.enabled) {
            entry(getString(R.string.pref_info_status), when {
                registering -> getString(R.string.just_a_sec)
                data.last > 0 -> getString(R.string.checkin_last_registration, ago(data.last))
                else -> getString(R.string.checkin_not_registered)
            })
            if (data.last > 0) entry(getString(R.string.pref_device_registration_android_id), data.androidId.toString(16))
            entry(getString(R.string.pref_register_now)) {
                if (!registering) {
                    registering = true
                    work {
                        try {
                            CheckinManager.checkin(it, true)
                        } finally {
                            registering = false
                        }
                    }
                    show()
                }
            }
        }
        entry(null, getString(R.string.pref_checkin_enable_summary), icon(R.drawable.ic_info_outline))
    }

    private class Push(val registered: Boolean, val enabled: Boolean, val connected: Boolean, val since: Long, val apps: List<GcmDatabase.App>)

    private fun push() = read({
        val info = getGcmServiceInfo(it)
        Push(getCheckinServiceInfo(it).configuration.enabled, info.configuration.enabled, info.connected, info.startTimestamp,
            database(it) { db -> db.appList.sortedByDescending { app -> app.lastMessageTimestamp } })
    }) { data ->
        bar(R.string.pref_gcm_switcher_title, data.enabled, data.registered) { context, on ->
            setGcmServiceConfiguration(context, getGcmServiceInfo(context).configuration.copy(enabled = on))
        }
        category(R.string.prefcat_push_apps_title) {
            val installed = data.apps.filter { packageManager.getApplicationInfoIfExists(it.packageName) != null }.take(APPS_AT_ONCE)
            for (app in installed) entry(label(app.packageName), icon = appIcon(app.packageName), colored = true) { open(PAGE_PUSH_APP, app.packageName) }
            if (installed.size < data.apps.size) {
                entry(getString(R.string.list_item_see_all), icon = icon(R.drawable.ic_expand_apps)) { open(PAGE_PUSH_APPS) }
            } else if (installed.isEmpty()) {
                entry(getString(R.string.list_no_item_none))
            }
        }
        if (data.enabled) {
            entry(getString(R.string.prefcat_status_title), if (data.connected) getString(R.string.gcm_network_state_connected, ago(data.since))
                else getString(R.string.gcm_network_state_disconnected))
            entry(getString(R.string.menu_advanced)) { open(PAGE_PUSH_NETWORKS) }
        }
        entry(null, getString(R.string.pref_gcm_enable_mcs_summary), icon(R.drawable.ic_info_outline))
        handler.postDelayed(update, UPDATE_INTERVAL)
    }

    private fun pushApps() = read({
        database(it) { db -> db.appList.map { app -> app to db.getRegistrationsByApp(app.packageName).isNotEmpty() } }
    }) { data ->
        val apps = data.map { (app, registered) -> Triple(app, registered, label(app.packageName)) }.sortedBy { it.third.lowercase() }
        for ((title, wanted) in listOf(R.string.prefcat_push_apps_registered_title to true, R.string.prefcat_push_apps_unregistered_title to false)) {
            category(title) {
                for ((app, registered, label) in apps) if (registered == wanted) {
                    entry(label, if (app.lastMessageTimestamp > 0) getString(R.string.gcm_last_message_at, ago(app.lastMessageTimestamp)) else null,
                        appIcon(app.packageName), true) {
                        open(PAGE_PUSH_APP, app.packageName)
                    }
                }
                if (apps.none { it.second == wanted }) entry(getString(R.string.list_no_item_none))
            }
        }
    }

    private fun pushApp() = read({
        database(it) { db -> db.getApp(name) to db.getRegistrationsByApp(name) }
    }) { (app, registrations) ->
        entry(label(name), icon = appIcon(name), colored = true, layout = R.layout.old_settings_app)
        switch(R.string.pref_push_app_allow_register_title, getString(R.string.pref_push_app_allow_register_summary), app?.allowRegister ?: true) { context, on ->
            database(context) { it.setAppAllowRegister(name, on) }
            if (!on && registrations.isNotEmpty()) runOnUiThread { if (!isFinishing) unregister(registrations, R.string.gcm_unregister_after_deny_message) }
        }
        switch(R.string.pref_push_app_wake_for_delivery_title, getString(R.string.pref_push_app_wake_for_delivery_summary), app?.wakeForDelivery ?: true) { context, on ->
            database(context) { it.setAppWakeForDelivery(name, on) }
        }
        if (registrations.isNotEmpty()) {
            entry(getString(R.string.gcm_unregister_app)) { unregister(registrations, R.string.gcm_unregister_confirm_message) }
        }
        val status = ArrayList<String>()
        if (app == null || app.totalMessageCount == 0L) {
            status += getString(R.string.gcm_no_message_yet)
        } else {
            status += getString(R.string.gcm_messages_counter, app.totalMessageCount, app.totalMessageBytes)
            if (app.lastMessageTimestamp != 0L) status += getString(R.string.gcm_last_message_at, ago(app.lastMessageTimestamp))
        }
        registrations.mapTo(status) {
            if (it.timestamp == 0L) getString(R.string.gcm_registered) else getString(R.string.gcm_registered_since, ago(it.timestamp))
        }
        entry(getString(R.string.prefcat_status_title), status.joinToString("\n"))
    }

    private fun unregister(registrations: List<GcmDatabase.Registration>, question: Int) =
        ask(getString(R.string.gcm_unregister_confirm_title, label(name)), getString(question)) {
            work { context -> for (it in registrations) PushRegisterManager.unregister(context, it.packageName, it.signature, null, null) }
        }

    private fun pushNetworks() = read({ getGcmServiceInfo(it) }) { info ->
        val names = resources.getStringArray(R.array.gcm_network_config_names)
        val intervals = resources.getStringArray(R.array.gcm_network_config_values).mapIndexed { i, value -> value to names[i] }
        val now = info.configuration
        category(R.string.prefcat_push_networks_title) {
            fun network(title: Int, value: Int, learnt: Int, set: (Int) -> org.microg.gms.gcm.ServiceConfiguration) =
                choice(getString(title), interval(value, learnt), intervals, value.toString()) { context, chosen ->
                    setGcmServiceConfiguration(context, set(chosen.toInt()))
                }
            network(R.string.network_type_mobile, now.mobile, info.learntMobileInterval) { now.copy(mobile = it) }
            network(R.string.network_type_wifi, now.wifi, info.learntWifiInterval) { now.copy(wifi = it) }
            network(R.string.network_type_roaming, now.roaming, info.learntMobileInterval) { now.copy(roaming = it) }
            network(R.string.network_type_other, now.other, info.learntOtherInterval) { now.copy(other = it) }
        }
    }

    private fun interval(value: Int, learnt: Int): String {
        if (value == -1) return onOff(false)
        val every = if (value == 0) learnt else value * GcmPrefs.INTERVAL
        return onOff(true) + " / " + getString(if (value == 0) R.string.gcm_status_pref_default else R.string.gcm_status_pref_manual) + ": " +
            if (every < 120000) "${every / 1000} ${getString(R.string.gcm_status_pref_sec)}" else "${every / GcmPrefs.INTERVAL} ${getString(R.string.gcm_status_pref_min)}"
    }

    private fun about() = read({ Licenses.read(it) }) { libraries ->
        entry(getString(R.string.app_name), getString(R.string.about_version_str, BuildConfig.VERSION_NAME) + "\n\n" + getString(R.string.about_unofficial),
            icon(R.mipmap.ic_launcher), true, R.layout.old_settings_app)
        category(R.string.about_root_libraries) {
            for (library in libraries) entry(library.name.ifEmpty { getString(R.string.app_name) }, (library.copyright + "\n" + library.license).trim(),
                layout = R.layout.old_settings_library) {
                startActivity(Intent(this@OldSettingsActivity, LicensesActivity::class.java).putExtra(LicensesActivity.EXTRA_LIBRARY, library.name))
            }
        }
    }

    // ---- What they are made of

    /** Runs read in the background and show with what it gives, on a new page that takes the old one's place. */
    private fun <T> read(read: suspend (Context) -> T, show: PreferenceScreen.(T) -> Unit) {
        val context = applicationContext
        Thread({
            try {
                val data = runBlocking { read(context) }
                runOnUiThread {
                    if (!isFinishing) {
                        val position = listView.firstVisiblePosition
                        val offset = listView.getChildAt(0)?.top ?: 0
                        val screen = preferenceManager.createPreferenceScreen(this)
                        // (An entry only gets its place, and its own, on a page that is shown.)
                        screen.isOrderingAsAdded = true
                        screen.show(data)
                        preferenceScreen = screen
                        listView.setSelectionFromTop(position, offset)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, e)
            }
        }, TAG).start()
    }

    /** Does something in the background, then shows the page anew. */
    private fun work(action: suspend (Context) -> Unit) {
        val context = applicationContext
        Thread({
            try {
                runBlocking { action(context) }
            } catch (e: Exception) {
                Log.w(TAG, e)
            }
            runOnUiThread { if (!isFinishing) show() }
        }, TAG).start()
    }

    private fun PreferenceGroup.category(title: Int, fill: PreferenceGroup.() -> Unit) {
        val category = PreferenceCategory(this@OldSettingsActivity)
        category.setTitle(title)
        category.layoutResource = R.layout.old_settings_category
        addPreference(category)
        category.fill()
    }

    private fun PreferenceGroup.entry(title: String?, summary: String? = null, icon: Drawable? = null, colored: Boolean = false,
                                      layout: Int = R.layout.old_settings_row, action: (() -> Unit)? = null) {
        val entry = Entry(this@OldSettingsActivity, icon, colored)
        entry.layoutResource = layout
        entry.title = title
        entry.summary = summary
        entry.isSelectable = action != null
        entry.setOnPreferenceClickListener { action?.invoke(); true }
        addPreference(entry)
    }

    /** The switch of all that the page is about, above it. */
    private fun bar(title: Int, on: Boolean, enabled: Boolean = true, set: suspend (Context, Boolean) -> Unit) {
        val bar = findViewById<View>(R.id.switch_bar)
        (bar.findViewById(android.R.id.title) as TextView).setText(title)
        val switch = bar.findViewById(android.R.id.checkbox) as CheckBox
        OldWidgets.makeSwitch(switch, true)
        switch.isChecked = on
        switch.isEnabled = enabled
        bar.isFocusable = enabled
        bar.setOnClickListener {
            switch.toggle()
            val now = switch.isChecked
            work { set(it, now) }
        }
        bar.isClickable = enabled
        bar.visibility = View.VISIBLE
    }

    private fun PreferenceGroup.switch(title: Int, summary: String?, on: Boolean, set: suspend (Context, Boolean) -> Unit) {
        val entry = Switch(this@OldSettingsActivity)
        entry.layoutResource = R.layout.old_settings_row
        entry.widgetLayoutResource = R.layout.old_settings_switch
        entry.isPersistent = false
        entry.setTitle(title)
        entry.summary = summary
        addPreference(entry)
        entry.isChecked = on
        entry.setOnPreferenceChangeListener { _, value -> work { set(it, value as Boolean) }; true }
    }

    private fun PreferenceGroup.choice(title: String, summary: String?, values: List<Pair<String, String>>, value: String, set: suspend (Context, String) -> Unit) {
        val entry = Choice(this@OldSettingsActivity)
        entry.layoutResource = R.layout.old_settings_row
        entry.isPersistent = false
        // (The dialog's state is kept under it.)
        entry.key = title
        entry.title = title
        entry.dialogTitle = title
        entry.summary = summary
        entry.entryValues = values.map { it.first }.toTypedArray()
        entry.entries = values.map { it.second }.toTypedArray()
        entry.value = value
        addPreference(entry)
        entry.setOnPreferenceChangeListener { _, chosen -> work { set(it, chosen as String) }; true }
    }

    private fun ask(title: String, question: String, action: () -> Unit) {
        AlertDialog.Builder(this).setTitle(title).setMessage(question)
            .setPositiveButton(android.R.string.ok) { _, _ -> action() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun open(page: String, name: String? = null) =
        startActivity(Intent(this, OldSettingsActivity::class.java).putExtra(EXTRA_PAGE, page).putExtra(EXTRA_NAME, name))

    private fun open(activity: Class<out Activity>) = startActivity(Intent(this, activity))

    private fun onOff(on: Boolean) = getString(if (on) R.string.service_status_enabled_short else R.string.service_status_disabled_short)

    private fun ago(time: Long) = DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), 0).toString()

    private fun label(app: String) = packageManager.getApplicationInfoIfExists(app)?.loadLabel(packageManager)?.toString() ?: app

    private fun accounts() = AccountManager.get(applicationContext).getAccountsByType(AuthConstants.DEFAULT_ACCOUNT_TYPE).toList()

    private inline fun <T> database(context: Context, use: (GcmDatabase) -> T): T {
        val database = GcmDatabase(context)
        try {
            return use(database)
        } finally {
            database.close()
        }
    }

    // ---- Device profiles

    private fun profiles(context: Context): List<Pair<String, String>> {
        val native = getString(R.string.profile_name_native)
        val real = getString(R.string.profile_name_real)
        val automatic = when (val profile = ProfileManager.getAutoProfile(context)) {
            ProfileManager.PROFILE_NATIVE -> native
            ProfileManager.PROFILE_REAL -> real
            else -> ProfileManager.getProfileName(context, profile)
        }
        val profiles = arrayListOf(ProfileManager.PROFILE_AUTO to getString(R.string.profile_name_auto, automatic),
            ProfileManager.PROFILE_NATIVE to native, ProfileManager.PROFILE_REAL to real)
        for ((profile, title) in listOf(ProfileManager.PROFILE_SYSTEM to R.string.profile_name_system, ProfileManager.PROFILE_USER to R.string.profile_name_user)) {
            if (ProfileManager.hasProfile(context, profile)) profiles += profile to getString(title, ProfileManager.getProfileName(context, profile))
        }
        return profiles
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_PROFILE && resultCode == RESULT_OK) data?.data?.let { uri -> work { import(it, uri) } }
    }

    private fun import(context: Context, uri: Uri) {
        val file = File.createTempFile("profile_", ".xml", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.let { from ->
                val to = FileOutputStream(file)
                try {
                    from.copyTo(to)
                } finally {
                    to.close()
                    from.close()
                }
            }
            if (ProfileManager.importUserProfile(context, file) && ProfileManager.isAutoProfile(context, ProfileManager.PROFILE_USER)) {
                ProfileManager.setProfile(context, ProfileManager.PROFILE_USER)
            }
        } finally {
            file.delete()
        }
    }

    private fun icon(resource: Int) = resources.getDrawable(resource)

    private fun appIcon(app: String) = packageManager.getApplicationInfoIfExists(app)?.loadIcon(packageManager) ?: icon(android.R.drawable.sym_def_app_icon)

    private class Entry(context: Context, private val icon: Drawable?, private val colored: Boolean) : Preference(context) {
        override fun onBindView(view: View) {
            super.onBindView(view)
            OldWidgets.bind(view, icon, colored)
        }
    }

    private class Switch(context: Context) : CheckBoxPreference(context) {
        override fun onBindView(view: View) {
            super.onBindView(view)
            OldWidgets.bind(view, null, false)
            OldWidgets.makeSwitch(view.findViewById(android.R.id.checkbox) as CompoundButton, false)
        }
    }

    private class Choice(context: Context) : ListPreference(context) {
        override fun onBindView(view: View) {
            super.onBindView(view)
            OldWidgets.bind(view, null, false)
        }
    }
}
