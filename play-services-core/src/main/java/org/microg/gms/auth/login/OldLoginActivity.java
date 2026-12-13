/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.auth.login;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.TextView;

import com.mgoogle.android.gms.R;

import org.microg.gms.auth.AuthConstants;
import org.microg.gms.auth.AuthManager;
import org.microg.gms.auth.AuthRequest;
import org.microg.gms.auth.AuthResponse;
import org.microg.gms.checkin.CheckinManager;
import org.microg.gms.checkin.LastCheckinInfo;
import org.microg.gms.common.Constants;
import org.microg.gms.common.Utils;
import org.microg.gms.people.PeopleManager;

import java.io.IOException;

/**
 * Signing in on Android 1.5 and 1.6, always on another device: their WebView cannot show Google's page.
 * (LoginActivity names too much of newer versions for them to load it.)
 */
public class OldLoginActivity extends AssistantActivity {
    private static final String TAG = "GmsOldLogin";
    /** The name of the added account in the result, for apps that ask for it. */
    private static final String RESULT_ACCOUNT = "authAccount";

    private SignInTransfer transfer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ViewGroup content = (ViewGroup) findViewById(R.id.auth_content);
        content.removeAllViews();
        content.addView(getLayoutInflater().inflate(R.layout.login_assistant_loading, content, false));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setLowTitle();
        setBackButtonText(android.R.string.cancel);
        show(R.string.just_a_sec, getText(R.string.auth_connecting));
        new Thread(this::connect, TAG).start();
    }

    private void connect() {
        try {
            if (LastCheckinInfo.read(this).getAndroidId() == 0) CheckinManager.checkin(this, false);
            SignInTransfer waiting = new SignInTransfer(Utils.readStreamToEnd(getResources().openRawResource(R.raw.sign_in)), this::finishSignIn);
            synchronized (this) {
                transfer = waiting;
            }
            if (isFinishing()) waiting.close();
            String address = waiting.getAddress();
            if (address == null) {
                showError(R.string.auth_no_local_network);
            } else {
                runOnUiThread(() -> show(R.string.auth_other_device_title,
                        getString(R.string.auth_other_device_desc, address, waiting.getCode())));
            }
        } catch (IOException e) {
            Log.w(TAG, e);
            showError(R.string.auth_general_error_desc);
        }
    }

    /** With the token of the sign-in made on the other device. */
    private void finishSignIn(String token) {
        runOnUiThread(() -> {
            findViewById(R.id.progress_bar).setVisibility(View.VISIBLE);
            show(R.string.just_a_sec, getText(R.string.auth_finalize));
        });
        try {
            Account account = addAccount(token);
            runOnUiThread(() -> {
                setResult(RESULT_OK, new Intent().putExtra(RESULT_ACCOUNT, account.name));
                finish();
            });
        } catch (IOException e) {
            Log.w(TAG, e);
            showError(R.string.auth_general_error_desc);
        }
    }

    private Account addAccount(String token) throws IOException {
        AuthResponse response = new AuthRequest().fromContext(this)
                .appIsGms()
                .callerIsGms()
                .service("ac2dm")
                .token(token).isAccessToken()
                .addAccount()
                .getAccountId()
                .droidguardResults("null")
                .getResponse();
        if (TextUtils.isEmpty(response.email) || TextUtils.isEmpty(response.token)) throw new IOException("No account in the answer");
        AccountManager accounts = AccountManager.get(this);
        Account account = new Account(response.email, AuthConstants.DEFAULT_ACCOUNT_TYPE);
        // Signing in again renews the sign-in.
        if (!accounts.addAccountExplicitly(account, response.token, null)) accounts.setPassword(account, response.token);
        accounts.setUserData(account, "flags", "1");
        accounts.setUserData(account, "services", response.services);
        accounts.setUserData(account, "oauthAccessToken", "1");
        accounts.setUserData(account, "firstName", response.firstName);
        accounts.setUserData(account, "lastName", response.lastName);
        if (!TextUtils.isEmpty(response.accountId)) accounts.setUserData(account, "GoogleUserId", response.accountId);

        // From here on it can only lack what is fetched again later.
        try {
            AuthManager manager = new AuthManager(this, account.name, Constants.GMS_PACKAGE_NAME, "ac2dm");
            manager.setPermitted(true);
            manager.storeResponse(new AuthRequest().fromContext(this)
                    .appIsGms()
                    .callerIsGms()
                    .service(manager.getService())
                    .email(account.name)
                    .token(response.token)
                    .systemPartition()
                    .hasPermission()
                    .addAccount()
                    .getAccountId()
                    .droidguardResults("null")
                    .getResponse());
            String accountId = PeopleManager.loadUserInfo(this, account);
            if (!TextUtils.isEmpty(accountId)) accounts.setUserData(account, "GoogleUserId", accountId);
            CheckinManager.checkin(this, true);
        } catch (IOException e) {
            Log.w(TAG, e);
        }
        return account;
    }

    private void show(int title, CharSequence text) {
        setTitle(title);
        ((TextView) findViewById(R.id.description_text)).setText(text);
    }

    private void showError(int text) {
        runOnUiThread(() -> {
            findViewById(R.id.progress_bar).setVisibility(View.INVISIBLE);
            show(R.string.sorry, getText(text));
        });
    }

    @Override
    protected void onBackButtonClicked() {
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        synchronized (this) {
            if (transfer != null) transfer.close();
        }
    }
}
