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

package com.google.android.gms.auth;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;

import org.microg.gms.auth.AuthManager;

/**
 * Where the first versions of Google's client library send the user if {@link GetToken} gave no token. There is nothing
 * to ask here, so it gets the token once more. The app then asks the service again: it alone gives tokens out.
 */
public class TokenActivity extends Activity {
    private static final String TAG = "GmsAuthTokenActivity";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        final String app = getCallingPackage();
        final String account = getIntent().getStringExtra("authAccount");
        final String service = getIntent().getStringExtra("service");
        if (app == null || account == null || service == null) {
            finish();
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean got = false;
                try {
                    AuthManager manager = new AuthManager(getApplicationContext(), account, app, service);
                    manager.getAccountType();
                    got = manager.accountExists() && manager.requestAuth(false).auth != null;
                } catch (Exception e) {
                    Log.w(TAG, e);
                }
                final int result = got ? RESULT_OK : RESULT_CANCELED;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        setResult(result);
                        finish();
                    }
                });
            }
        }, TAG).start();
    }
}
