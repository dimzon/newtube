package com.newtube.mobile.vot;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.ProgressBar;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.prefs.VotData;
import com.liskovsoft.smartyoutubetv2.common.vot.VotAccountService;
import com.liskovsoft.smartyoutubetv2.common.vot.VotOauthService;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.MobileActivity;

import java.io.IOException;

/**
 * NEWTUBE(vot): in-app Yandex OAuth sign-in for the optional lively-voice token.
 *
 * <p>Replicates VTube's flow (reverse-engineered from {@code ru.videos.vtube} 32.80.264):
 * load {@link VotOauthService#buildAuthorizeUrl()} in a mobile-UA WebView, let the user sign
 * in on Yandex, intercept the redirect to {@code https://oauth.yandex.ru/verification_code}
 * (token arrives in the fragment/query) and store it locally. The token is then verified
 * against {@code login.yandex.ru/info} in the background for the account display name; a 401
 * clears it. No token ever leaves the device except to Yandex's own API.</p>
 */
public class VotYandexLoginActivity extends MobileActivity {
    private static final String TAG = VotYandexLoginActivity.class.getSimpleName();
    /**
     * Native Yandex apps load Passport WebView with the device's default mobile WebView UA
     * (plus SDK/app markers); VTube forced a desktop UA for TV. On a phone the mobile page is
     * the right layout, so use a current Android Chrome mobile UA.
     */
    private static final String MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/141.0.0.0 Mobile Safari/537.36";
    private static final long PAGE_TIMEOUT_MS = 20_000L;

    private final Handler mHandler = new Handler(Looper.getMainLooper());
    private final Runnable mPageTimeout = () ->
            fail(R.string.vot_yandex_login_browser_error);
    @Nullable
    private WebView mWebView;
    @Nullable
    private ProgressBar mProgress;
    private boolean mHandled;

    public static Intent intent(@NonNull Context context) {
        return new Intent(context, VotYandexLoginActivity.class);
    }

    /**
     * A transient WebView over Settings/player: never joins ViewManager's back stack (otherwise
     * MobileActivity.finish would treat it as a root screen and close the whole app instead of
     * returning to the screen that opened it).
     */
    @Override
    protected boolean isBackStackScreen() {
        return false;
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_vot_yandex_login);
        findViewById(R.id.vot_login_back).setOnClickListener(v -> handleBack());
        registerBackHandler(this::handleBack);
        mProgress = findViewById(R.id.vot_login_progress);
        mWebView = findViewById(R.id.vot_login_webview);
        configureWebView();
        mHandler.postDelayed(mPageTimeout, PAGE_TIMEOUT_MS);
        mWebView.loadUrl(VotOauthService.buildAuthorizeUrl());
    }

    private void configureWebView() {
        WebView webView = mWebView;
        if (webView == null) {
            return;
        }
        webView.setBackgroundColor(0);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUserAgentString(MOBILE_USER_AGENT);
        settings.setCacheMode(WebSettings.LOAD_NO_CACHE);
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);
        webView.setWebViewClient(new LoginClient());
    }

    private void handleBack() {
        WebView webView = mWebView;
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            finish();
        }
    }

    private boolean handleVisitedUrl(@Nullable String url) {
        if (mHandled || TextUtils.isEmpty(url) || !VotOauthService.isOauthCallbackUrl(url)) {
            return false;
        }
        mHandled = true;
        mHandler.removeCallbacks(mPageTimeout);
        String token = VotOauthService.extractAccessToken(url);
        if (token != null && !token.trim().isEmpty()) {
            completeLogin(token.trim());
        } else {
            Log.w(TAG, "Yandex OAuth callback without a token: %s",
                    VotOauthService.extractErrorDescription(url));
            MessageHelpers.showMessage(this, R.string.vot_yandex_login_error);
            finish();
        }
        return true;
    }

    private boolean handleNavigation(@Nullable String url) {
        if (handleVisitedUrl(url)) {
            return true;
        }
        // Keep the sign-in page inside Yandex: ignore external links and custom schemes.
        return url != null && !VotOauthService.isYandexAuthHost(url);
    }

    private void completeLogin(String token) {
        VotData data = VotData.instance(this);
        data.setOAuthToken(token);
        MessageHelpers.showMessage(this, R.string.vot_yandex_signed_in);
        verifyAccountAsync(token);
        setResult(RESULT_OK);
        finish();
    }

    /** Background check against login.yandex.ru/info; never blocks closing the login screen. */
    private void verifyAccountAsync(String token) {
        Context app = getApplicationContext();
        new Thread(() -> {
            VotAccountService.Profile profile;
            try {
                profile = new VotAccountService().fetchProfile(token);
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "Yandex account check failed: %s", e.getMessage());
                return;
            }
            VotData data = VotData.instance(app);
            if (profile.code == 401) {
                if (data.clearOAuthTokenIfMatches(token)) {
                    Log.w(TAG, "Yandex rejected the stored token (401); token cleared");
                }
            } else if (profile.code == 200 && profile.id != null && profile.name != null) {
                data.setOAuthAccountIfTokenMatches(token, profile.id, profile.name);
                Log.d(TAG, "Yandex account verified");
            }
        }, "Vot-Yandex-account").start();
    }

    private void fail(int messageRes) {
        if (mHandled || isFinishing() || isDestroyed()) {
            return;
        }
        mHandled = true;
        mHandler.removeCallbacks(mPageTimeout);
        MessageHelpers.showMessage(this, messageRes);
        finish();
    }

    private void updateProgress(boolean visible) {
        if (mProgress != null) {
            mProgress.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    @Override
    protected void onDestroy() {
        mHandler.removeCallbacks(mPageTimeout);
        WebView webView = mWebView;
        mWebView = null;
        mProgress = null;
        if (webView != null) {
            try {
                webView.stopLoading();
                webView.setWebViewClient(new WebViewClient());
                webView.destroy();
            } catch (RuntimeException ignored) {
            }
        }
        super.onDestroy();
    }

    private final class LoginClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            if (request == null) {
                return false;
            }
            if (request.isForMainFrame()) {
                String url = request.getUrl() != null ? request.getUrl().toString() : null;
                return handleNavigation(url);
            }
            return false;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleNavigation(url);
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            super.onPageStarted(view, url, favicon);
            if (handleVisitedUrl(url)) {
                return;
            }
            updateProgress(true);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            mHandler.removeCallbacks(mPageTimeout);
            if (handleVisitedUrl(url)) {
                return;
            }
            updateProgress(false);
            // Redirects that only change the fragment are not always delivered to the client;
            // check the final location once the page settles (same as VTube's browser).
            try {
                view.evaluateJavascript(
                        "(function(){ return window.location.href; })();",
                        (ValueCallback<String>) value -> handleVisitedUrl(unpackJsString(value)));
            } catch (RuntimeException ignored) {
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request,
                                    WebResourceError error) {
            if (request != null && request.isForMainFrame()) {
                fail(R.string.vot_yandex_login_browser_error);
            }
        }

        @SuppressWarnings("deprecation")
        @Override
        public void onReceivedError(WebView view, int errorCode, String description,
                                    String failingUrl) {
            fail(R.string.vot_yandex_login_browser_error);
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request,
                                        WebResourceResponse errorResponse) {
            if (request != null && request.isForMainFrame() && errorResponse != null
                    && errorResponse.getStatusCode() >= 500) {
                fail(R.string.vot_yandex_login_browser_error);
            }
        }
    }

    /** evaluateJavascript returns a JSON-encoded string; decode it back to the URL. */
    @Nullable
    private static String unpackJsString(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.length() >= 2 && text.startsWith("\"") && text.endsWith("\"")) {
            String inner = text.substring(1, text.length() - 1);
            StringBuilder out = new StringBuilder(inner.length());
            for (int i = 0; i < inner.length(); i++) {
                char c = inner.charAt(i);
                if (c != '\\' || i + 1 >= inner.length()) {
                    out.append(c);
                    continue;
                }
                char esc = inner.charAt(++i);
                switch (esc) {
                    case 'u':
                        if (i + 4 < inner.length()) {
                            try {
                                out.append((char) Integer.parseInt(
                                        inner.substring(i + 1, i + 5), 16));
                                i += 4;
                                break;
                            } catch (NumberFormatException ignored) {
                            }
                        }
                        out.append("\\u");
                        break;
                    case 'n':
                        out.append('\n');
                        break;
                    case 'r':
                        out.append('\r');
                        break;
                    case 't':
                        out.append('\t');
                        break;
                    default:
                        out.append(esc);
                        break;
                }
            }
            text = out.toString();
        }
        return text;
    }
}
