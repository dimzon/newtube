package com.liskovsoft.smartyoutubetv2.common.vot;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class VotOauthServiceTest {
    @Test
    public void authorizeUrlMatchesVTubeFlow() {
        String url = VotOauthService.buildAuthorizeUrl();
        assertEquals("https://oauth.yandex.ru/authorize?client_id=" + VotOauthService.CLIENT_ID
                + "&response_type=token", url);
        assertTrue(url.contains("client_id=b5c2bbbcfe6747b5873a93caf436f820"));
        assertTrue(url.endsWith("response_type=token"));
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
