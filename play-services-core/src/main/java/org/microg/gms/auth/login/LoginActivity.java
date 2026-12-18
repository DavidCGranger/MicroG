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

package org.microg.gms.auth.login;

import static android.accounts.AccountManager.ERROR_CODE_CANCELED;
import static android.accounts.AccountManager.KEY_ACCOUNT_AUTHENTICATOR_RESPONSE;
import static android.accounts.AccountManager.KEY_ACCOUNT_NAME;
import static android.accounts.AccountManager.KEY_ACCOUNT_TYPE;
import static android.accounts.AccountManager.PACKAGE_NAME_KEY_LEGACY_NOT_VISIBLE;
import static android.accounts.AccountManager.VISIBILITY_USER_MANAGED_VISIBLE;
import static android.os.Build.VERSION.SDK_INT;
import static android.telephony.TelephonyManager.SIM_STATE_UNKNOWN;
import static android.view.View.INVISIBLE;
import static android.view.View.VISIBLE;
import static android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT;
import static org.microg.gms.auth.AuthPrefs.isAuthVisible;
import static org.microg.gms.checkin.CheckinPrefs.hideLauncherIcon;
import static org.microg.gms.checkin.CheckinPrefs.isSpoofingEnabled;
import static org.microg.gms.checkin.CheckinPrefs.setSpoofingEnabled;
import static org.microg.gms.common.Constants.GMS_PACKAGE_NAME;
import static org.microg.gms.common.Constants.GMS_VERSION_CODE;

import android.accounts.Account;
import android.accounts.AccountAuthenticatorResponse;
import android.accounts.AccountManager;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.text.TextUtils;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.CookieSyncManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import android.support.annotation.StringRes;

import com.mgoogle.android.gms.R;

import org.json.JSONArray;
import org.microg.gms.auth.AuthConstants;
import org.microg.gms.auth.AuthManager;
import org.microg.gms.auth.AuthRequest;
import org.microg.gms.auth.AuthResponse;
import org.microg.gms.checkin.CheckinManager;
import org.microg.gms.checkin.LastCheckinInfo;
import org.microg.gms.common.HttpFormClient;
import org.microg.gms.common.Utils;
import org.microg.gms.people.PeopleManager;
import org.microg.gms.profile.Build;
import org.microg.gms.profile.ProfileManager;
import org.microg.gms.ui.BackButton;
import org.microg.gms.ui.UtilsKt;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;

public class LoginActivity extends AssistantActivity {
    public static final String TMPL_NEW_ACCOUNT = "new_account";
    public static final String EXTRA_TMPL = "tmpl";
    public static final String EXTRA_EMAIL = "email";
    public static final String EXTRA_TOKEN = "masterToken";
    /** Boolean: sign in here for another device (SignInTransfer), not to add an account to this one. */
    public static final String EXTRA_FOR_OTHER_DEVICE = "forOtherDevice";
    public static final int STATUS_BAR_DISABLE_BACK = 0x00400000;

    private static final String TAG = "GmsAuthLoginBrowser";
    private static final String EMBEDDED_SETUP_URL = "https://accounts.google.com/v3/signin/identifier?continue=https%3A%2F%2Faccounts.google.com%2Fo%2Foauth2%2Fprogrammatic_auth%3Fclient_id%3D1070009224336-sdh77n7uot3oc99ais00jmuft6sk2fg9.apps.googleusercontent.com%26scope%3Dhttps%3A%2F%2Fwww.google.com%2Faccounts%2FOAuthLogin%26access_type%3Doffline%26set_oauth_token_cookie%3Dtrue&dsh=S1090631583%3A1771014381173582&faa=1&followup=https%3A%2F%2Faccounts.google.com%2Fo%2Foauth2%2Fprogrammatic_auth%3Fclient_id%3D1070009224336-sdh77n7uot3oc99ais00jmuft6sk2fg9.apps.googleusercontent.com%26scope%3Dhttps%3A%2F%2Fwww.google.com%2Faccounts%2FOAuthLogin%26access_type%3Doffline%26set_oauth_token_cookie%3Dtrue&ifkv=ASfE1-qs883MAjI2xgdGywTFc4lGW8JHJNYPjYNIHYwQ_8qa-7olzJvEGjiUr9tWa3eGiRCaF2Lj&passive=1209600&rart=ANgoxcdk1pT3XPNAAwTZ-jaNtKX1iizD43e5Ry8sgwc_avVtZAms-ZvUhOvZXsb1_eyGM8JqWsO4WL2DE4jZIImRsiS1vzTwog&nojavascript=1&flowName=WebLiteSignIn&flowEntry=ServiceLogin";
    private static final String PROGRAMMATIC_AUTH_URL = "https://accounts.google.com/o/oauth2/programmatic_auth";
    private static final String GOOGLE_SUITE_URL = "https://accounts.google.com/signin/continue";
    private static final String MAGIC_USER_AGENT = " MinuteMaid";
    private static final String COOKIE_OAUTH_TOKEN = "oauth_token";

    /**
     * The first Android where Google's page is tried in the WebView (4.1): it works as long as Google asks for no
     * check for robots: that wants a browser of these years. On Android 4.0 it did not even show, and
     * the sign-in ended at "rejected".
     */
    private static final int FIRST_WITH_BROWSER = 16;
    /**
     * Whether the WebView is new enough for that check too: not those up to Android 4.4, which cannot be
     * updated, nor those of 5 and 6 as long as they never were (Chromium 37 to 44; this asks for 49).
     */
    private static final String BROWSER_CHECK = "<html><head><title></title></head><body><script>document.title ="
            + " window.Promise && window.MessageChannel && window.Symbol && window.Proxy ? 'good' : 'old'</script></body></html>";

    private WebView webView;
    private String accountType;
    private AccountManager accountManager;
    private InputMethodManager inputMethodManager;
    private ViewGroup authContent;
    private int state = 0;
    /** Waits for the sign-in made on another device: chosen, or as Google's page does not work here. */
    private SignInTransfer transfer;
    private boolean onOtherDevice;
    /** Whether the page to choose how to sign in is shown. */
    private boolean choosing;
    private boolean goodForRobotCheck;
    private boolean forOtherDevice;
    /** Who asked the system to add an account, until it is told how that went. */
    private AccountAuthenticatorResponse authenticatorResponse;
    private Account addedAccount;

    @SuppressLint("AddJavascriptInterface")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        BackButton.callsOnBackPressed(this);
        accountType = AuthConstants.DEFAULT_ACCOUNT_TYPE;
        accountManager = AccountManager.get(LoginActivity.this);
        inputMethodManager = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        authContent = (ViewGroup) findViewById(R.id.auth_content);
        authenticatorResponse = getIntent().getParcelableExtra(KEY_ACCOUNT_AUTHENTICATOR_RESPONSE);
        if (authenticatorResponse != null) authenticatorResponse.onRequestContinued();
        forOtherDevice = getIntent().getBooleanExtra(EXTRA_FOR_OTHER_DEVICE, false);
        if (getIntent().hasExtra(EXTRA_TOKEN)) {
            if (getIntent().hasExtra(EXTRA_EMAIL)) {
                AccountManager accountManager = AccountManager.get(this);
                Account account = new Account(getIntent().getStringExtra(EXTRA_EMAIL), accountType);
                if (accountManager.addAccountExplicitly(account, getIntent().getStringExtra(EXTRA_TOKEN), null)) addedAccount = account;
                if (isAuthVisible(this) && SDK_INT >= 26) {
                    accountManager.setAccountVisibility(account, PACKAGE_NAME_KEY_LEGACY_NOT_VISIBLE, VISIBILITY_USER_MANAGED_VISIBLE);
                }
                retrieveGmsToken(account);
            } else {
                retrieveRtToken(getIntent().getStringExtra(EXTRA_TOKEN));
            }
        } else {
            if (forOtherDevice) {
                signInHere(isSpoofingEnabled(this));
            } else {
                showChooser();
            }
        }
    }

    private void showWebView() {
        webView = createWebView(this);
        webView.addJavascriptInterface(new JsBridge(), "mm");
        ((ViewGroup) findViewById(R.id.auth_root)).addView(webView);
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                leavePageIfStuck(view, url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                Uri uri = Uri.parse(view.getUrl());
                // (Not what follows the path, which can hold tokens.)
                Log.d(TAG, "pageFinished: " + uri.getHost() + uri.getPath());

                leavePageIfStuck(view, view.getUrl());

                // Begin login.
                // Only required if client code does not invoke showView() via JSBridge
                if ("identifier".equals(uri.getFragment()) || uri.getPath().endsWith("/identifier"))
                    runOnUiThread(() -> webView.setVisibility(VISIBLE));

                // Normal login.
                if ("close".equals(uri.getFragment()))
                    closeWeb(false);

                // Google Suite login.
                if (url.startsWith(GOOGLE_SUITE_URL))
                    closeWeb(false);

                // IDK when this is called.
                if (url.startsWith(PROGRAMMATIC_AUTH_URL))
                    closeWeb(true);
            }
        });
    }

    /** Lets the user choose how to sign in. */
    private void showChooser() {
        View chooser = getLayoutInflater().inflate(R.layout.login_chooser, authContent, false);
        authContent.removeAllViews();
        authContent.addView(chooser);
        choosing = true;
        setTitle(R.string.auth_sign_in);
        setMessage(R.string.auth_before_connect);
        setBackButtonText(android.R.string.cancel);
        setMiddleButtonText(getText(R.string.brand_spoof_button));
        setNextButtonText(R.string.auth_sign_in);
        // (Where there is no other way, the buttons for signing in lead there.)
        if (SDK_INT < FIRST_WITH_BROWSER) findViewById(R.id.other_device_button).setVisibility(View.GONE);
        findViewById(R.id.other_device_button).setOnClickListener(v -> {
            onOtherDevice = true;
            state++;
            init();
        });
    }

    private void signInAsHuawei() {
        if (SDK_INT >= 23) {
            hideLauncherIcon(this, false);
            UtilsKt.hideIcon(this, false);
        }
        signInHere(true);
    }

    @Override
    protected void onMiddleButtonClicked() {
        super.onMiddleButtonClicked();
        if (choosing) signInAsHuawei();
    }

    private void signInHere(boolean spoof) {
        if (isSpoofingEnabled(this) != spoof) {
            LastCheckinInfo.clear(this);
            setSpoofingEnabled(this, spoof);
        }
        state++;
        init();
    }

    /** There in the chooser, and after an error. */
    @Override
    protected void onNextButtonClicked() {
        super.onNextButtonClicked();
        if (choosing) {
            signInHere(false);
            return;
        }
        state++;
        if (state == -1) {
            setResult(RESULT_CANCELED);
            finish();
        }
    }

    @Override
    protected void onBackButtonClicked() {
        super.onBackButtonClicked();
        state--;
        if (state == -1) {
            finish();
        }
    }

    private void init() {
        setTitle(R.string.just_a_sec);
        choosing = false;
        setBackButtonText(null);
        setMiddleButtonText(null);
        setNextButtonText(null);
        View loading = getLayoutInflater().inflate(R.layout.login_assistant_loading, authContent, false);
        authContent.removeAllViews();
        authContent.addView(loading);
        setMessage(R.string.auth_connecting);
        if (SDK_INT < 21) CookieSyncManager.createInstance(this);
        CookieManager.getInstance().setAcceptCookie(true);
        if (SDK_INT >= 21) {
            CookieManager.getInstance().removeAllCookies(value -> start());
        } else {
            //noinspection deprecation
            CookieManager.getInstance().removeAllCookie();
            start();
        }
    }

    private static WebView createWebView(Context context) {
        WebView webView = new WebView(context);
        if (SDK_INT < 21) {
            webView.setVisibility(VISIBLE);
        } else {
            webView.setVisibility(INVISIBLE);
        }
        webView.setLayoutParams(new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        webView.setBackgroundColor(Color.TRANSPARENT);
        prepareWebViewSettings(context, webView.getSettings());
        return webView;
    }

    @SuppressLint("SetJavaScriptEnabled")
    private static void prepareWebViewSettings(Context context, WebSettings settings) {
        ProfileManager.ensureInitialized(context);
        settings.setUserAgentString(Build.INSTANCE.generateWebViewUserAgentString(settings.getUserAgentString()) + MAGIC_USER_AGENT);
        settings.setJavaScriptEnabled(true);
        settings.setSupportMultipleWindows(false);
        settings.setSaveFormData(false);
        settings.setAllowFileAccess(false);
        settings.setDatabaseEnabled(false);
        settings.setNeedInitialFocus(false);
        settings.setUseWideViewPort(false);
        settings.setSupportZoom(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        // No X-Requested-With header with this app's package (com.mgoogle.android.gms, not the
        // com.google.android.gms every other request names): sent to no origin, as a browser
        // sends none (WebView 110 on; an older one adds it whatever the app says).
        RequestedWithHeader.sendToNone(settings);
    }

    private void start() {
        ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo networkInfo = cm.getActiveNetworkInfo();
        if (networkInfo != null && networkInfo.isConnected()) {
            if (LastCheckinInfo.read(this).getAndroidId() == 0) {
                new Thread(() -> {
                    Runnable next;
                    next = checkin(false) ? this::signIn : () -> showError(R.string.auth_general_error_desc);
                    LoginActivity.this.runOnUiThread(next);
                }).start();
            } else {
                signIn();
            }
        } else {
            showError(R.string.no_network_error_desc);
        }
    }

    private void showError(int errorRes) {
        setTitle(R.string.sorry);
        findViewById(R.id.progress_bar).setVisibility(View.INVISIBLE);
        setMessage(errorRes);
    }

    private void setMessage(@StringRes int res) {
        setMessage(getText(res));
    }

    private void setMessage(CharSequence text) {
        ((TextView) findViewById(R.id.description_text)).setText(text);
    }

    private void signIn() {
        if (onOtherDevice || SDK_INT < FIRST_WITH_BROWSER) {
            waitForOtherDevice();
            return;
        }
        if (webView != null) {
            loadLoginPage();
            return;
        }
        checkBrowser(good -> {
            if (isFinishing()) return;
            goodForRobotCheck = good;
            showWebView();
            loadLoginPage();
        });
    }

    /** Goes on with another device where this one's browser gets no further. */
    private void leavePageIfStuck(WebView view, String url) {
        String path = url == null ? null : Uri.parse(url).getPath();
        if (path == null) return;
        if (path.endsWith("/signin/rejected") || path.endsWith("/challenge/recaptcha") && !goodForRobotCheck) {
            // (Not from within the WebView's own callback.)
            view.post(this::useOtherDevice);
        }
    }

    private void useOtherDevice() {
        if (isFinishing() || onOtherDevice || forOtherDevice) return;
        Log.d(TAG, "This WebView gets no further, going on with another device");
        ((ViewGroup) findViewById(R.id.auth_root)).removeView(webView);
        onOtherDevice = true;
        init();
    }

    private interface BrowserChecked {
        void onResult(boolean good);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void checkBrowser(BrowserChecked checked) {
        WebView browser = new WebView(this);
        Handler handler = new Handler();
        boolean[] done = new boolean[1];
        BrowserChecked once = good -> {
            if (done[0]) return;
            done[0] = true;
            Log.d(TAG, "WebView good enough for the robot check: " + good);
            // (Not from within its own callback.)
            handler.post(browser::destroy);
            checked.onResult(good);
        };
        browser.getSettings().setJavaScriptEnabled(true);
        browser.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onReceivedTitle(WebView view, String title) {
                if ("good".equals(title) || "old".equals(title)) once.onResult("good".equals(title));
            }
        });
        browser.loadDataWithBaseURL(null, BROWSER_CHECK, "text/html", "utf-8", null);
        handler.postDelayed(() -> once.onResult(false), 10000);
    }

    private void waitForOtherDevice() {
        if (isFinishing() || transfer != null) return;
        try {
            transfer = new SignInTransfer(readRaw(R.raw.sign_in), token -> runOnUiThread(() -> {
                if (isFinishing()) return;
                setTitle(R.string.just_a_sec);
                setMessage(R.string.auth_finalize);
                retrieveRtToken(token);
            }));
        } catch (IOException e) {
            Log.w(TAG, e);
            showError(R.string.auth_no_local_network);
            return;
        }
        SignInTransfer waiting = transfer;
        new Thread(() -> {
            String address = waiting.getAddress();
            runOnUiThread(() -> showOtherDevice(address));
        }).start();
    }

    private void showOtherDevice(String address) {
        if (isFinishing()) return;
        if (address == null) {
            showError(R.string.auth_no_local_network);
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setLowTitle();
        TextView title = (TextView) findViewById(R.id.title);
        title.setTextSize(18);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        setTitle(R.string.auth_other_device_title);
        setMessage(getString(R.string.auth_other_device_desc, address, transfer.getCode()));
    }

    private byte[] readRaw(int id) throws IOException {
        InputStream in = getResources().openRawResource(id);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    /** Asks for the other device's address and code, then sends it the token of the sign-in made here. */
    private void sendToOtherDevice(String token) {
        View form = getLayoutInflater().inflate(R.layout.login_other_device, null);
        TextView address = (TextView) form.findViewById(R.id.address);
        TextView code = (TextView) form.findViewById(R.id.code);
        new AlertDialog.Builder(this)
                .setTitle(R.string.auth_for_other_device_title)
                .setView(form)
                .setCancelable(false)
                .setNegativeButton(android.R.string.cancel, (dialog, which) -> finish())
                .setPositiveButton(R.string.auth_send, (dialog, which) -> {
                    String to = address.getText().toString(), key = code.getText().toString();
                    new Thread(() -> {
                        int problem = 0;
                        try {
                            if (!SignInTransfer.send(to, key, token)) problem = R.string.auth_wrong_code;
                        } catch (IOException | RuntimeException e) {
                            Log.w(TAG, e);
                            problem = R.string.auth_other_device_unreachable;
                        }
                        int message = problem;
                        runOnUiThread(() -> {
                            if (isFinishing()) return;
                            Toast.makeText(this, message == 0 ? R.string.auth_sent : message, Toast.LENGTH_LONG).show();
                            if (message == 0) {
                                finish();
                            } else {
                                sendToOtherDevice(token);
                            }
                        });
                    }).start();
                })
                .show();
    }

    @Override
    public void finish() {
        AccountAuthenticatorResponse response;
        synchronized (this) {
            response = authenticatorResponse;
            authenticatorResponse = null;
        }
        if (response != null) {
            if (addedAccount != null) {
                Bundle result = new Bundle();
                result.putString(KEY_ACCOUNT_NAME, addedAccount.name);
                result.putString(KEY_ACCOUNT_TYPE, addedAccount.type);
                response.onResult(result);
            } else {
                response.onError(ERROR_CODE_CANCELED, "canceled");
            }
        }
        super.finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (transfer != null) transfer.close();
    }

    private void loadLoginPage() {
        if (SDK_INT < 21) webView.setVisibility(VISIBLE);
        String tmpl = getIntent().hasExtra(EXTRA_TMPL) ? getIntent().getStringExtra(EXTRA_TMPL) : TMPL_NEW_ACCOUNT;
        webView.loadUrl(buildUrl(tmpl, Utils.getLocale(this)));
    }

    private void closeWeb(boolean programmaticAuth) {
        setMessage(R.string.auth_finalize);
        runOnUiThread(() -> webView.setVisibility(INVISIBLE));
        String cookies = CookieManager.getInstance().getCookie(programmaticAuth ? PROGRAMMATIC_AUTH_URL : EMBEDDED_SETUP_URL);
        String[] temp = cookies.split(";");
        for (String ar1 : temp) {
            if (ar1.trim().startsWith(COOKIE_OAUTH_TOKEN + "=")) {
                String[] temp1 = ar1.split("=");
                if (forOtherDevice) {
                    runOnUiThread(() -> sendToOtherDevice(temp1[1]));
                } else {
                    retrieveRtToken(temp1[1]);
                }
                return;
            }
        }
        showError(R.string.auth_general_error_desc);
    }

    private void retrieveRtToken(String oAuthToken) {
        new AuthRequest().fromContext(this)
                .appIsGms()
                .callerIsGms()
                .service("ac2dm")
                .token(oAuthToken).isAccessToken()
                .addAccount()
                .getAccountId()
                .droidguardResults("null")
                .getResponseAsync(new HttpFormClient.Callback<AuthResponse>() {
                    @Override
                    public void onResponse(AuthResponse response) {
                        Account account = new Account(response.email, accountType);
                        boolean added = accountManager.addAccountExplicitly(account, response.token, null);
                        if (!added && hasAccount(account)) {
                            // Signing in again renews the sign-in.
                            accountManager.setPassword(account, response.token);
                            added = true;
                        }
                        if (added) {
                            addedAccount = account;
                            accountManager.setAuthToken(account, "SID", response.Sid);
                            accountManager.setAuthToken(account, "LSID", response.LSid);
                            accountManager.setUserData(account, "flags", "1");
                            accountManager.setUserData(account, "services", response.services);
                            accountManager.setUserData(account, "oauthAccessToken", "1");
                            accountManager.setUserData(account, "firstName", response.firstName);
                            accountManager.setUserData(account, "lastName", response.lastName);
                            if (!TextUtils.isEmpty(response.accountId))
                                accountManager.setUserData(account, "GoogleUserId", response.accountId);

                            retrieveGmsToken(account);
                            setResult(RESULT_OK, new Intent().putExtra(KEY_ACCOUNT_NAME, account.name));
                        } else {
                            Log.w(TAG, "Account NOT created!");
                            runOnUiThread(() -> {
                                showError(R.string.auth_general_error_desc);
                                setNextButtonText(android.R.string.ok);
                            });
                            state = -2;
                        }
                    }

                    @Override
                    public void onException(Exception exception) {
                        Log.w(TAG, "onException", exception);
                        runOnUiThread(() -> {
                            showError(R.string.auth_general_error_desc);
                            setNextButtonText(android.R.string.ok);
                        });
                        state = -2;
                    }
                });
    }

    @SuppressWarnings("MissingPermission")
    private boolean hasAccount(Account account) {
        for (Account existing : accountManager.getAccountsByType(account.type)) {
            if (existing.equals(account)) return true;
        }
        return false;
    }

    private void retrieveGmsToken(final Account account) {
        final AuthManager authManager = new AuthManager(this, account.name, GMS_PACKAGE_NAME, "ac2dm");
        authManager.setPermitted(true);
        new AuthRequest().fromContext(this)
                .appIsGms()
                .callerIsGms()
                .service(authManager.getService())
                .email(account.name)
                .token(AccountManager.get(this).getPassword(account))
                .systemPartition()
                .hasPermission()
                .addAccount()
                .getAccountId()
                .droidguardResults("null")
                .getResponseAsync(new HttpFormClient.Callback<AuthResponse>() {
                    @Override
                    public void onResponse(AuthResponse response) {
                        authManager.storeResponse(response);
                        String accountId = PeopleManager.loadUserInfo(LoginActivity.this, account);
                        if (!TextUtils.isEmpty(accountId))
                            accountManager.setUserData(account, "GoogleUserId", accountId);
                        checkin(true);
                        finish();
                    }
                    @Override
                    public void onException(Exception exception) {
                        Log.w(TAG, "onException", exception);
                        runOnUiThread(() -> {
                            showError(R.string.auth_general_error_desc);
                            setNextButtonText(android.R.string.ok);
                        });
                        state = -2;
                    }
                });
    }

    private boolean checkin(boolean force) {
        try {
            CheckinManager.checkin(LoginActivity.this, force);
            return true;
        } catch (IOException e) {
            Log.w(TAG, "Checkin failed", e);
        }
        return false;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack() && webView.getVisibility() == VISIBLE) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    private static String buildUrl(String tmpl, Locale locale) {
        return Uri.parse(EMBEDDED_SETUP_URL).buildUpon()
                .appendQueryParameter("source", "android")
                .appendQueryParameter("xoauth_display_name", "Android Device")
                .appendQueryParameter("lang", locale.getLanguage())
                .appendQueryParameter("cc", locale.getCountry().toLowerCase(Locale.US))
                .appendQueryParameter("langCountry", locale.toString().toLowerCase(Locale.US))
                .appendQueryParameter("hl", locale.toString().replace("_", "-"))
                .appendQueryParameter("tmpl", tmpl)
                .build().toString();
    }

    private class JsBridge {

        @JavascriptInterface
        public final void addAccount(String json) {
            Log.d(TAG, "JSBridge: addAccount");
        }

        @JavascriptInterface
        public final void closeView() {
            Log.d(TAG, "JSBridge: closeView");
            closeWeb(false);
        }

        @JavascriptInterface
        public final String fetchVerifiedPhoneNumber() {
            Log.d(TAG, "JSBridge: fetchVerifiedPhoneNumber");
            return null;
        }

        @SuppressWarnings("MissingPermission")
        @JavascriptInterface
        public final String getAccounts() {
            Log.d(TAG, "JSBridge: getAccounts");
            Account[] accountsByType = accountManager.getAccountsByType(accountType);
            JSONArray json = new JSONArray();
            for (Account account : accountsByType) {
                json.put(account.name);
            }
            return json.toString();
        }

        @JavascriptInterface
        public final String getAllowedDomains() {
            Log.d(TAG, "JSBridge: getAllowedDomains");
            return new JSONArray().toString();
        }

        @JavascriptInterface
        public final String getAndroidId() {
            long androidId = LastCheckinInfo.read(LoginActivity.this).getAndroidId();
            Log.d(TAG, "JSBridge: getAndroidId");
            if (androidId == 0 || androidId == -1) return null;
            return Long.toHexString(androidId);
        }

        @JavascriptInterface
        public final int getAuthModuleVersionCode() {
            return 1;
        }

        @JavascriptInterface
        public final int getBuildVersionSdk() {
            return SDK_INT;
        }

        @JavascriptInterface
        public final int getDeviceDataVersionInfo() {
            return 1;
        }

        @JavascriptInterface
        public final String getFactoryResetChallenges() {
            return new JSONArray().toString();
        }

        @JavascriptInterface
        public final String getPhoneNumber() {
            return null;
        }

        @JavascriptInterface
        public final int getPlayServicesVersionCode() {
            return GMS_VERSION_CODE;
        }

        @JavascriptInterface
        public final String getSimSerial() {
            return null;
        }

        @JavascriptInterface
        public final int getSimState() {
            return SIM_STATE_UNKNOWN;
        }

        @JavascriptInterface
        public final void goBack() {
            Log.d(TAG, "JSBridge: goBack");
        }

        @JavascriptInterface
        public final boolean hasPhoneNumber() {
            return false;
        }

        @JavascriptInterface
        public final boolean hasTelephony() {
            return false;
        }

        @JavascriptInterface
        public final void hideKeyboard() {
            inputMethodManager.hideSoftInputFromWindow(webView.getWindowToken(), 0);
        }

        @JavascriptInterface
        public final boolean isUserOwner() {
            return true;
        }

        @JavascriptInterface
        public final void launchEmergencyDialer() {
            Log.d(TAG, "JSBridge: launchEmergencyDialer");
        }

        @JavascriptInterface
        public final void log(String s) {
            Log.d(TAG, "JSBridge: log");
        }

        @JavascriptInterface
        public final void notifyOnTermsOfServiceAccepted() {
            Log.d(TAG, "JSBridge: notifyOnTermsOfServiceAccepted");
        }

        @JavascriptInterface
        public final void setAccountIdentifier(String accountIdentifier) {
            Log.d(TAG, "JSBridge: setAccountIdentifier");
        }

        @JavascriptInterface
        public final void setBackButtonEnabled(boolean backButtonEnabled) {
            int visibility = getWindow().getDecorView().getSystemUiVisibility();
            if (backButtonEnabled)
                visibility &= -STATUS_BAR_DISABLE_BACK;
            else
                visibility |= STATUS_BAR_DISABLE_BACK;
            getWindow().getDecorView().setSystemUiVisibility(visibility);
        }


        @JavascriptInterface
        public final void setNewAccountCreated() {
            Log.d(TAG, "JSBridge: setNewAccountCreated");
        }

        @JavascriptInterface
        public final void showKeyboard() {
            inputMethodManager.showSoftInput(webView, SHOW_IMPLICIT);
        }

        @JavascriptInterface
        public final void showView() {
            runOnUiThread(() -> webView.setVisibility(VISIBLE));
        }

        @JavascriptInterface
        public final void skipLogin() {
            Log.d(TAG, "JSBridge: skipLogin");
            finish();
        }

        @JavascriptInterface
        public final void startAfw() {
            Log.d(TAG, "JSBridge: startAfw");
        }

    }
}
