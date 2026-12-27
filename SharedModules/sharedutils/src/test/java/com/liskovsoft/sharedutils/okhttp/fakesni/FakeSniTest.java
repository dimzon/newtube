package com.liskovsoft.sharedutils.okhttp.fakesni;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class FakeSniTest {

    @Test
    public void bypassHostsMatchExpectedDomains() {
        assertTrue(FakeSni.isBypassHost("www.youtube.com"));
        assertTrue(FakeSni.isBypassHost("m.youtube.com"));
        assertTrue(FakeSni.isBypassHost("music.youtube.com"));
        assertTrue(FakeSni.isBypassHost("youtu.be"));
        assertTrue(FakeSni.isBypassHost("rr5---sn-25glenes.googlevideo.com"));
        assertTrue(FakeSni.isBypassHost("manifest.googlevideo.com"));
        assertTrue(FakeSni.isBypassHost("i.ytimg.com"));
        assertTrue(FakeSni.isBypassHost("yt3.ggpht.com"));
        assertTrue(FakeSni.isBypassHost("youtubei.googleapis.com"));
        assertTrue(FakeSni.isBypassHost("yt3.googleusercontent.com"));
        assertTrue(FakeSni.isBypassHost("clients1.google.com"));
        assertTrue(FakeSni.isBypassHost("github.com"));
        assertTrue(FakeSni.isBypassHost("release-assets.githubusercontent.com"));

        assertFalse(FakeSni.isBypassHost("sponsor.ajay.app"));
        assertFalse(FakeSni.isBypassHost("api.sponsor.ajay.app"));
        assertFalse(FakeSni.isBypassHost("dearrow-thumb.ajay.app"));
        assertFalse(FakeSni.isBypassHost("returnyoutubedislikeapi.com"));
        assertFalse(FakeSni.isBypassHost("dns.cloudflare.com"));
        assertFalse(FakeSni.isBypassHost("cloudflare-dns.com"));
        assertFalse(FakeSni.isBypassHost("dns.google"));
        assertFalse(FakeSni.isBypassHost("api.qrserver.com"));
        assertFalse(FakeSni.isBypassHost("flagcdn.com"));
        assertFalse(FakeSni.isBypassHost("example.com"));
        assertFalse(FakeSni.isBypassHost(null));
    }

    @Test
    public void decoyChoiceMatchesFrontendBehaviour() {
        assertTrue(FakeSni.needsSpoof("google.com"));
        assertTrue(FakeSni.needsSpoof("www.google.com"));
        assertFalse(FakeSni.needsSpoof("gstatic.com"));
        assertTrue(FakeSni.needsSpoof("www.youtube.com"));
        assertTrue(FakeSni.needsSpoof("redirector.googlevideo.com"));
        assertTrue(FakeSni.needsSpoof("i.ytimg.com"));
        assertTrue(FakeSni.needsSpoof("github.com"));
        assertTrue(FakeSni.needsSpoof("yt3.ggpht.com"));

        // Google/YouTube hosts use the universally reachable accounts.google.com name.
        assertEquals("accounts.google.com", FakeSni.forHost("www.youtube.com"));
        assertEquals("accounts.google.com", FakeSni.forHost("youtubei.googleapis.com"));
        assertEquals("accounts.google.com", FakeSni.forHost("yt3.googleusercontent.com"));
        assertEquals("accounts.google.com", FakeSni.forHost("yt3.ggpht.com"));
        assertEquals("accounts.google.com", FakeSni.forHost("www.google.com"));
        assertEquals("accounts.google.com", FakeSni.forHost("clients1.google.com"));
        assertEquals("accounts.google.com", FakeSni.forHost("rr5---sn-25glenes.googlevideo.com"));

        // GitHub main uses a random non-Google .io decoy (GitHub serves its own cert).
        assertTrue(FakeSni.forHost("github.com").endsWith(".io"));
        assertEquals("accounts.google.com", FakeSni.forHost("release-assets.githubusercontent.com"));
        assertEquals("accounts.google.com", FakeSni.forHost("objects.githubusercontent.com"));
        assertNotEquals(FakeSni.forHost("github.com"), FakeSni.forHost("github.com"));

        // Non-bypass hosts keep their real SNI untouched.
        assertSame("sponsor.ajay.app", same("sponsor.ajay.app"));
        assertSame("gstatic.com", same("gstatic.com"));
        assertSame("example.com", same("example.com"));
    }

    @Test
    public void relaxedHostsCoverGoogleBypassHostsButNotGithubOrThirdParties() {
        assertTrue(FakeSni.isRelaxedHost("www.youtube.com"));
        assertTrue(FakeSni.isRelaxedHost("youtubei.googleapis.com"));
        assertTrue(FakeSni.isRelaxedHost("yt3.googleusercontent.com"));
        assertTrue(FakeSni.isRelaxedHost("redirector.googlevideo.com"));
        assertTrue(FakeSni.isRelaxedHost("manifest.googlevideo.com"));
        assertTrue(FakeSni.isRelaxedHost("yt3.ggpht.com"));
        assertTrue(FakeSni.isRelaxedHost("www.google.com"));
        // GitHub presents a host-specific certificate, so no relaxation there.
        assertFalse(FakeSni.isRelaxedHost("github.com"));
        assertFalse(FakeSni.isRelaxedHost("release-assets.githubusercontent.com"));
        assertFalse(FakeSni.isRelaxedHost("sponsor.ajay.app"));
        assertFalse(FakeSni.isRelaxedHost("dns.google"));
        assertFalse(FakeSni.isRelaxedHost(null));
    }

    private static String same(String value) {
        return FakeSni.forHost(value);
    }
}
