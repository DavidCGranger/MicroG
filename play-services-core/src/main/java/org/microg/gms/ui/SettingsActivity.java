package org.microg.gms.ui;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.support.annotation.Nullable;
import android.support.v4.app.ActivityCompat;
import android.support.v4.app.Fragment;
import android.support.v4.app.FragmentManager;
import android.support.v4.app.FragmentTransaction;
import android.support.v4.content.ContextCompat;
import android.support.v7.app.AppCompatActivity;

import com.mgoogle.android.gms.R;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class SettingsActivity extends AppCompatActivity {

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.settings_root_activity);

        FragmentManager fragments = getSupportFragmentManager();
        if (fragments.findFragmentById(R.id.settings_page) == null) {
            fragments.beginTransaction().add(R.id.settings_page, new SettingsFragment()).commit();
        }
        fragments.addOnBackStackChangedListener(this::showPageTitle);
        showPageTitle();
        BackButton.callsOnBackPressed(this);
        if (savedInstanceState == null) askForPermissions();
    }

    /** Notifications (Android 13) for the push service's, the local network (17) for Cast devices. */
    private void askForPermissions() {
        List<String> missing = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) missing.add(Manifest.permission.POST_NOTIFICATIONS);
        if (Build.VERSION.SDK_INT >= 37) missing.add("android.permission.ACCESS_LOCAL_NETWORK");
        for (Iterator<String> i = missing.iterator(); i.hasNext(); ) {
            if (ContextCompat.checkSelfPermission(this, i.next()) == PackageManager.PERMISSION_GRANTED) i.remove();
        }
        if (!missing.isEmpty()) ActivityCompat.requestPermissions(this, missing.toArray(new String[0]), 0);
    }

    /** Shows another page; Back and Up return to this one. */
    public void open(Fragment page, CharSequence title) {
        FragmentTransaction change = getSupportFragmentManager().beginTransaction();
        // (Before Android 3.0 a page could stay empty after its animation.)
        if (Build.VERSION.SDK_INT >= 11) {
            change.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out);
        }
        change.replace(R.id.settings_page, page)
                .setBreadCrumbTitle(title)
                .addToBackStack(null)
                .commit();
    }

    private void showPageTitle() {
        FragmentManager fragments = getSupportFragmentManager();
        int depth = fragments.getBackStackEntryCount();
        if (depth == 0) {
            setTitle(R.string.gms_settings_name);
        } else {
            setTitle(fragments.getBackStackEntryAt(depth - 1).getBreadCrumbTitle());
        }
        if (getSupportActionBar() != null) getSupportActionBar().setDisplayHomeAsUpEnabled(depth > 0);
    }

    @Override
    public boolean onSupportNavigateUp() {
        return getSupportFragmentManager().popBackStackImmediate() || super.onSupportNavigateUp();
    }
}
