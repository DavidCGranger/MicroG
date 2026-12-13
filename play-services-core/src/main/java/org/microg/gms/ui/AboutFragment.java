/*
 * Copyright (C) 2013-2017 microG Project Team
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.microg.gms.ui;

import android.content.Intent;
import android.support.v4.app.Fragment;

import com.mgoogle.android.gms.R;

import org.microg.tools.ui.AbstractAboutFragment;
import org.microg.tools.ui.AbstractSettingsActivity;

import java.io.IOException;
import java.util.List;

public class AboutFragment extends AbstractAboutFragment {

    @Override
    protected String getSummary() {
        return getString(R.string.about_unofficial);
    }

    @Override
    protected void openLicense(Library library) {
        startActivity(new Intent(getContext(), LicensesActivity.class)
                .putExtra(LicensesActivity.EXTRA_LIBRARY, library.getName().equals(getAppName()) ? "" : library.getName()));
    }

    @Override
    protected void collectLibraries(List<Library> libraries) {
        try {
            for (Licenses.Library library : Licenses.read(getContext())) {
                libraries.add(library.name.length() == 0 ? new Library(getAppName(), library.license)
                        : new Library(library.name, library.copyright + "\n" + library.license));
            }
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static class AsActivity extends AbstractSettingsActivity {
        public AsActivity() {
            showHomeAsUp = true;
        }

        @Override
        protected Fragment getFragment() {
            return new AboutFragment();
        }
    }
}
