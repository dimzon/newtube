package com.liskovsoft.sharedutils.okhttp.fakesni;

import android.os.Build;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;

import java.net.Proxy;
import java.security.KeyStore;
import java.security.cert.X509Certificate;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.Dns;
import okhttp3.OkHttpClient;

/**
 * Installs the Fake-SNI transport (decoy SNI socket factory, hostname verifier,
 * DoH DNS and the loopback ClientHello rewriter) into an OkHttp builder when the
 * "SNI bypass" mode is enabled.
 *
 * <p>The mode is on by default and is the app's only network choice: off means the
 * stock Android path (system DNS, system VPN/Private DNS).</p>
 */
public final class FakeSniIntegration {
    private static final FakeSniSocketFactory SOCKET_FACTORY = new FakeSniSocketFactory();
    private static final FakeSniHostnameVerifier HOSTNAME_VERIFIER = new FakeSniHostnameVerifier();
    private static volatile LocalClientHelloProxy sProxy;

    private FakeSniIntegration() {
    }

    /** True when the bypass should be installed on newly built clients. */
    public static boolean isEnabled() {
        GlobalPreferences prefs = GlobalPreferences.sInstance;
        return prefs != null && prefs.isFakeSniEnabled();
    }

    /** Wraps the configured DNS with the DoH-first bypass resolver. */
    public static Dns wrapDns(Dns upstream) {
        return new FakeSniDns(upstream);
    }

    /** Installs the decoy-SNI socket factory and hostname verifier. */
    public static void installTls(OkHttpClient.Builder builder) {
        builder.sslSocketFactory(SOCKET_FACTORY, trustManager());
        builder.hostnameVerifier(HOSTNAME_VERIFIER);
    }

    /**
     * Routes the client through the process-wide loopback HTTP CONNECT proxy,
     * which splits the first TLS ClientHello record and sends one urgent byte
     * (Vela Mirel {@code -o1 -r-5+se}). The proxy resolves targets with the
     * IPv4-preferred Fake-SNI DNS (DoH for bypass hosts, bootstrap addresses
     * for the DoH resolvers themselves).
     */
    public static void installProxy(OkHttpClient.Builder builder) {
        builder.proxy(localProxy());
    }

    /** Installs DNS + TLS + proxy bypass for a client whose base DNS is the system resolver. */
    public static void apply(OkHttpClient.Builder builder) {
        apply(builder, Dns.SYSTEM);
    }

    /** Installs DNS + TLS + proxy bypass wrapping {@code upstreamDns}. */
    public static void apply(OkHttpClient.Builder builder, Dns upstreamDns) {
        builder.dns(wrapDns(upstreamDns));
        installProxy(builder);
        installTls(builder);
    }

    /**
     * Returns the local HTTP proxy, starting its accept loop on first use. The
     * singleton lives for the process (the Fake-SNI toggle needs a restart).
     */
    static Proxy localProxy() {
        LocalClientHelloProxy proxy = sProxy;
        if (proxy == null) {
            synchronized (FakeSniIntegration.class) {
                proxy = sProxy;
                if (proxy == null) {
                    proxy = new LocalClientHelloProxy(new FakeSniDns(Dns.SYSTEM));
                    proxy.start();
                    sProxy = proxy;
                }
            }
        }
        return proxy.asProxy();
    }

    private static X509TrustManager trustManager() {
        // Mirror OkHttpCommons#configureToIgnoreCertificate: on Android 7.0 and older
        // the old GitHub certificate workaround used a trust-all manager. Keep that
        // behavior there; modern devices use the platform roots.
        if (Build.VERSION.SDK_INT <= 24) {
            return TRUST_ALL;
        }
        try {
            TrustManagerFactory factory = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            factory.init((KeyStore) null);
            for (TrustManager manager : factory.getTrustManagers()) {
                if (manager instanceof X509TrustManager) {
                    return (X509TrustManager) manager;
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("platform trust manager unavailable", e);
        }
        throw new IllegalStateException("platform trust manager unavailable");
    }

    private static final X509TrustManager TRUST_ALL = new X509TrustManager() {
        @Override
        public void checkClientTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public void checkServerTrusted(X509Certificate[] chain, String authType) {
        }

        @Override
        public X509Certificate[] getAcceptedIssuers() {
            return new X509Certificate[0];
        }
    };
}
