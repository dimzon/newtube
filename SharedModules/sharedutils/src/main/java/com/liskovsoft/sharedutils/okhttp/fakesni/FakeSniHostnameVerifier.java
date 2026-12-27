package com.liskovsoft.sharedutils.okhttp.fakesni;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.SSLSession;

import okhttp3.internal.tls.OkHostnameVerifier;

/**
 * Hostname verifier for the decoy-SNI client. Everything is checked normally
 * against the real URL host; Google/YouTube frontends are contacted with the
 * {@code accounts.google.com} decoy SNI and return Google's certificate for
 * that name instead of a host-specific one, so those hosts accept a certificate
 * matching accounts.google.com / www.google.com / lh3.googleusercontent.com.
 * The chain is still validated by the platform trust manager, so an untrusted
 * CA cannot impersonate them; GitHub hosts keep normal verification.
 */
public final class FakeSniHostnameVerifier implements HostnameVerifier {

    @Override
    public boolean verify(String hostname, SSLSession session) {
        if (OkHostnameVerifier.INSTANCE.verify(hostname, session)) {
            return true;
        }
        if (FakeSni.isRelaxedHost(hostname)) {
            return OkHostnameVerifier.INSTANCE.verify("accounts.google.com", session)
                    || OkHostnameVerifier.INSTANCE.verify("www.google.com", session)
                    || OkHostnameVerifier.INSTANCE.verify("lh3.googleusercontent.com", session);
        }
        return false;
    }
}
