package com.liskovsoft.smartyoutubetv2.common.vot;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class VotOauthServiceTest {
    @Test
    public void authorizeUrlMatchesYandexAuthSdkFlow() {
        String url = VotOauthService.buildAuthorizeUrl("state-123");
        assertTrue(url.startsWith("https://oauth.yandex.ru/authorize?response_type=token"));
        assertTrue(url.contains("client_id=" + VotOauthService.CLIENT_ID));
        assertTrue(url.contains("redirect_uri=https%3A%2F%2Fyx" + VotOauthService.CLIENT_ID
                + ".oauth.yandex.ru%2Fauth%2Ffinish%3Fplatform%3Dandroid"));
        assertTrue(url.contains("&state=state-123"));
        assertTrue(url.contains("&force_confirm=true"));
        assertTrue(url.contains("&origin=yandex_auth_sdk_android_v3"));
        assertTrue(VotOauthService.buildAuthorizeUrl().contains("&state="));
    }

    @Test
    public void tokenIsReadFromYandexAuthSdkCallbackFragment() {
        String url = "https://yx" + VotOauthService.CLIENT_ID + ".oauth.yandex.ru/auth/finish"
                + "?platform=android#access_token=y0_AgAAAA-sdk_token"
                + "&token_type=bearer&expires_in=31536000&state=state-123";
        assertTrue(VotOauthService.isOauthCallbackUrl(url));
        assertEquals("y0_AgAAAA-sdk_token", VotOauthService.extractAccessToken(url));
        assertNull(VotOauthService.extractErrorDescription(url));

        String customScheme = "yx" + VotOauthService.CLIENT_ID
                + ":///auth/finish?platform=android#access_token=y0_scheme_token&state=s";
        assertTrue(VotOauthService.isOauthCallbackUrl(customScheme));
        assertEquals("y0_scheme_token", VotOauthService.extractAccessToken(customScheme));
    }

    @Test
    public void tokenIsReadFromCallbackFragment() {
        String url = "https://oauth.yandex.ru/verification_code#access_token=y0_AgAAAA-test_token"
                + "&token_type=bearer&expires_in=31536000";
        assertTrue(VotOauthService.isOauthCallbackUrl(url));
        assertEquals("y0_AgAAAA-test_token", VotOauthService.extractAccessToken(url));
        assertNull(VotOauthService.extractErrorDescription(url));
    }

    @Test
    public void tokenIsReadFromCallbackQueryAndPercentDecoded() {
        String url = "https://oauth.yandex.ru:443/verification_code?token_type=bearer"
                + "&access_token=y0%2Btoken%2Fwith%3Dchars";
        assertTrue(VotOauthService.isOauthCallbackUrl(url));
        // '+' must survive percent decoding (tokens are opaque; do not turn '+' into space).
        assertEquals("y0+token/with=chars", VotOauthService.extractAccessToken(url));
    }

    @Test
    public void errorCallbackIsRecognizedWithoutToken() {
        String url = "https://oauth.yandex.ru/verification_code#error=access_denied"
                + "&error_description=User+denied+access";
        assertTrue(VotOauthService.isOauthCallbackUrl(url));
        assertNull(VotOauthService.extractAccessToken(url));
        assertEquals("User+denied+access", VotOauthService.extractErrorDescription(url));

        String shortError = "https://oauth.yandex.ru/verification_code?error=access_denied";
        assertTrue(VotOauthService.isOauthCallbackUrl(shortError));
        assertEquals("access denied", VotOauthService.extractErrorDescription(shortError));
    }

    @Test
    public void foreignOrMalformedUrlsAreRejected() {
        assertFalse(VotOauthService.isOauthCallbackUrl(null));
        assertFalse(VotOauthService.isOauthCallbackUrl(""));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "http://oauth.yandex.ru/verification_code#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://oauth.yandex.ru.evil.example/verification_code#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://oauth.yandex.ru/other#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://oauth.yandex.ru/verification_code/extra#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://user@oauth.yandex.ru/verification_code#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://oauth.yandex.ru:8443/verification_code#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://oauth.yandex.ru/verification_code#token_type=bearer"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "http://yx" + VotOauthService.CLIENT_ID + ".oauth.yandex.ru/auth/finish"
                        + "#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://yx" + VotOauthService.CLIENT_ID + ".oauth.yandex.ru/other"
                        + "#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://yx" + VotOauthService.CLIENT_ID + ".oauth.yandex.ru.evil.example/auth/finish"
                        + "#access_token=abc"));
        assertFalse(VotOauthService.isOauthCallbackUrl(
                "https://user@yx" + VotOauthService.CLIENT_ID + ".oauth.yandex.ru/auth/finish"
                        + "#access_token=abc"));
        assertNull(VotOauthService.extractAccessToken("https://evil.example/#access_token=abc"));
    }

    @Test
    public void onlyYandexHostsAreAllowedInsideTheLoginWebView() {
        assertTrue(VotOauthService.isYandexAuthHost(VotOauthService.buildAuthorizeUrl()));
        assertTrue(VotOauthService.isYandexAuthHost("https://passport.yandex.ru/auth/list"));
        assertTrue(VotOauthService.isYandexAuthHost("https://captcha.yandex.net/check"));
        assertTrue(VotOauthService.isYandexAuthHost("https://ya.ru/"));
        assertFalse(VotOauthService.isYandexAuthHost("https://yandex.ru.evil.example/"));
        assertFalse(VotOauthService.isYandexAuthHost("https://evil.example/yandex.ru"));
        assertFalse(VotOauthService.isYandexAuthHost("intent://scan/#Intent;scheme=zxing;end"));
        assertFalse(VotOauthService.isYandexAuthHost(null));
    }
}
