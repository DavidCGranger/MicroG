/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.ui;

import android.content.Context;

import com.mgoogle.android.gms.R;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

/** What this app is made of, and under which licenses. (The build makes the list of NOTICE.) */
final class Licenses {
    static final class Library {
        final String name;
        final String copyright;
        final String license;
        /** Titles and resources, by turns. */
        final String[] texts;

        private Library(String[] line) {
            name = line[0];
            copyright = line[1];
            license = line[2];
            texts = line[3].split("[:,]");
        }
    }

    private Licenses() {
    }

    /** This app (without a name) first, then its libraries. */
    static List<Library> read(Context context) throws IOException {
        List<Library> libraries = new ArrayList<>();
        BufferedReader in = open(context, R.raw.libraries);
        try {
            for (String line; (line = in.readLine()) != null; ) libraries.add(new Library(line.split("\t")));
        } finally {
            in.close();
        }
        return libraries;
    }

    static BufferedReader text(Context context, String resource) throws IOException {
        return open(context, context.getResources().getIdentifier(resource, "raw", context.getPackageName()));
    }

    private static BufferedReader open(Context context, int resource) throws IOException {
        return new BufferedReader(new InputStreamReader(context.getResources().openRawResource(resource), "UTF-8"), 8192);
    }
}
