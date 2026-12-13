/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui;

import android.app.ListActivity;
import android.os.Bundle;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import com.mgoogle.android.gms.R;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** The licenses of one library, or this app's: a title and the text for each. From Android 1.5 on. */
public class LicensesActivity extends ListActivity {
    private static final String TAG = "GmsLicenses";
    /** The library's name; none for the app itself. */
    static final String EXTRA_LIBRARY = "library";

    /** The list's rows: one text of this length would take Android 1.5 many seconds. */
    private final List<String> rows = new ArrayList<>();
    private final List<Boolean> titles = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.old_settings);
        String name = getIntent().getStringExtra(EXTRA_LIBRARY);
        if (name == null) name = "";
        setTitle(name.length() == 0 ? getString(R.string.app_name) : name);
        try {
            for (Licenses.Library library : Licenses.read(this)) {
                if (library.name.equals(name)) addTexts(library);
            }
        } catch (IOException e) {
            Log.w(TAG, e);
        }
        ListView list = getListView();
        list.setSelector(android.R.color.transparent);
        setListAdapter(new Rows());
    }

    private void addTexts(Licenses.Library library) throws IOException {
        if (library.copyright.length() > 0) add(library.copyright + "\n" + library.license, false);
        for (int i = 0; i < library.texts.length; i += 2) {
            add(library.texts[i], true);
            BufferedReader in = Licenses.text(this, library.texts[i + 1]);
            try {
                StringBuilder paragraph = new StringBuilder();
                for (String line; (line = in.readLine()) != null; ) {
                    if (line.length() == 0) {
                        if (paragraph.length() > 0) add(paragraph.toString(), false);
                        paragraph.setLength(0);
                    } else {
                        if (paragraph.length() > 0) paragraph.append('\n');
                        paragraph.append(line);
                    }
                }
                if (paragraph.length() > 0) add(paragraph.toString(), false);
            } finally {
                in.close();
            }
        }
    }

    private void add(String row, boolean title) {
        rows.add(row);
        titles.add(title);
    }

    private class Rows extends ArrayAdapter<String> {
        Rows() {
            super(LicensesActivity.this, R.layout.license_text, rows);
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            return titles.get(position) ? 1 : 0;
        }

        @Override
        public boolean areAllItemsEnabled() {
            return false;
        }

        @Override
        public boolean isEnabled(int position) {
            return false;
        }

        @Override
        public View getView(int position, View old, ViewGroup parent) {
            View row = old != null ? old : getLayoutInflater().inflate(
                    titles.get(position) ? R.layout.old_settings_category : R.layout.license_text, parent, false);
            ((TextView) row.findViewById(android.R.id.title)).setText(getItem(position));
            return row;
        }
    }
}
