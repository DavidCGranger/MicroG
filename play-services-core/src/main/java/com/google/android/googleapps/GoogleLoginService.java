/*
 * SPDX-FileCopyrightText: 2026 DavidCGranger
 * SPDX-License-Identifier: Apache-2.0
 */

package com.google.android.googleapps;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import android.os.Parcel;
import android.os.RemoteException;
import android.util.Log;

import org.microg.gms.auth.AuthConstants;
import org.microg.gms.auth.AuthManager;
import org.microg.gms.auth.AuthPrefs;
import org.microg.gms.auth.login.LoginActivity;
import org.microg.gms.auth.login.OldLoginActivity;
import org.microg.gms.checkin.LastCheckinInfo;
import org.microg.gms.common.PackageUtils;

import java.io.IOException;

/**
 * The service Android had for Google accounts before its account manager (Android 2.0), for apps from
 * then (YouTube 1.4). They look for this class name.
 */
public class GoogleLoginService extends Service {
    private static final String TAG = "GmsGoogleLogin";

    @Override
    public IBinder onBind(Intent intent) {
        return new Login(this);
    }

    /** IGoogleLoginService. (By hand, as most of it takes or sets passwords, which nothing here has.) */
    private static final class Login extends Binder {
        private static final String DESCRIPTOR = "com.google.android.googleapps.IGoogleLoginService";
        private static final int GET_ACCOUNTS = 1, GET_PRIMARY_ACCOUNT = 2, GET_ACCOUNT = 3, PEEK_CREDENTIALS = 4,
                BLOCKING_GET_CREDENTIALS = 5, INVALIDATE_AUTH_TOKEN = 6, GET_ANDROID_ID = 7,
                // tryNewAccount, saveNewAccount, saveAuthToken, updatePassword, verifyStoredPassword,
                // saveUsernameAndPassword, deleteOneAccount, deleteAllAccounts
                LAST = 15;

        private final Context context;

        Login(Context context) {
            this.context = context;
            attachInterface(null, DESCRIPTOR);
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code < GET_ACCOUNTS || code > LAST) return super.onTransact(code, data, reply, flags);
            data.enforceInterface(DESCRIPTOR);
            try {
                String app = PackageUtils.getAndCheckCallingPackage(context, null);
                switch (code) {
                    case GET_ACCOUNTS:
                        String[] accounts = accounts(app);
                        reply.writeNoException();
                        reply.writeStringArray(accounts);
                        return true;
                    case GET_PRIMARY_ACCOUNT:
                    case GET_ACCOUNT: // (Its parameter, whether a Google Apps account will not do, says nothing here.)
                        String account = first(app);
                        reply.writeNoException();
                        reply.writeString(account);
                        return true;
                    case PEEK_CREDENTIALS:
                        String known = peek(app, data.readString(), data.readString());
                        reply.writeNoException();
                        reply.writeString(known);
                        return true;
                    case BLOCKING_GET_CREDENTIALS:
                        getCredentials(app, data.readString(), data.readString(), reply);
                        return true;
                    case INVALIDATE_AUTH_TOKEN:
                        AccountManager.get(context).invalidateAuthToken(AuthConstants.DEFAULT_ACCOUNT_TYPE, data.readString());
                        reply.writeNoException();
                        return true;
                    case GET_ANDROID_ID:
                        long androidId = LastCheckinInfo.read(context).getAndroidId();
                        reply.writeNoException();
                        reply.writeLong(androidId);
                        return true;
                    default:
                        throw new SecurityException("Only microG changes its accounts");
                }
            } catch (SecurityException e) {
                Log.w(TAG, e);
                reply.setDataPosition(0);
                reply.writeException(e);
                return true;
            }
        }

        private String[] accounts(String app) {
            if (!AuthPrefs.isAuthVisible(context) && !PackageUtils.isGooglePackage(context, app)) return new String[0];
            Account[] accounts = AccountManager.get(context).getAccountsByType(AuthConstants.DEFAULT_ACCOUNT_TYPE);
            String[] names = new String[accounts.length];
            for (int i = 0; i < names.length; i++) names[i] = accounts[i].name;
            return names;
        }

        private String first(String app) {
            String[] accounts = accounts(app);
            return accounts.length == 0 ? null : accounts[0];
        }

        /** The manager of an account's token; null if there is no such account. */
        private AuthManager manager(String app, String account, String service) {
            if (account == null || service == null) return null;
            for (String existing : accounts(app)) {
                if (existing.equalsIgnoreCase(account)) return new AuthManager(context, existing, app, service);
            }
            return null;
        }

        private String peek(String app, String account, String service) {
            AuthManager manager = manager(app, account, service);
            return manager == null ? null : manager.getAuthToken();
        }

        /** A GoogleLoginCredentialsResult: the account, and its token or the page to sign in with. */
        private void getCredentials(String app, String account, String service, Parcel reply) {
            if (account == null) account = first(app);
            String token = null;
            AuthManager manager = manager(app, account, service);
            if (manager != null) {
                try {
                    token = manager.requestAuth(true).auth;
                } catch (IOException e) {
                    Log.w(TAG, "No token for " + app + ": " + e);
                }
            }
            reply.writeNoException();
            reply.writeInt(1);
            reply.writeString(account);
            reply.writeString(token);
            reply.writeInt(token == null ? 1 : 0);
            if (token == null) signIn().writeToParcel(reply, 0);
        }

        private Intent signIn() {
            return new Intent(context, Build.VERSION.SDK_INT < 5 ? OldLoginActivity.class : LoginActivity.class);
        }
    }
}
