package com.liskovsoft.sharedutils.okhttp.fakesni;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Chooses the decoy SNI for a host and which hosts use the SNI-bypass transport.
 *
 * <p>Some networks reset the TLS handshake when the ClientHello carries a blocked
 * name (youtube.com, googlevideo.com, ...), while Google/GitHub frontends route by
 * the HTTP {@code Host}/{@code :authority}. Sending a whitelisted Google name
 * therefore gets the site served without the blocked name appearing in clear text.</p>
 *
 * <p>All bypass hosts (Google/YouTube and GitHub) use the fixed
 * {@code accounts.google.com} decoy: it is allowed by the Russian mobile TSPU
 * rules for the SNI and for the per-connection 16 KB freeze, and works on IPv4
 * where random decoys do not. Google/YouTube frontends return the
 * accounts.google.com certificate (accepted by the relaxed verifier); GitHub and
 * the DoH resolvers still return certificates covering their real hostnames.</p>
 */
public final class FakeSni {
    /** Allowed-by-DPI, universally reachable Google front name. */
    private static final String GOOGLE_DECOY = "accounts.google.com";

    /** Google/YouTube hosts; their frontends return the accounts certificate. */
    private static final Set<String> GOOGLE_HOSTS;

    /** Hosts that use DoH and get the decoy SNI. */
    private static final Set<String> BYPASS_HOSTS;

    static {
        Set<String> google = new LinkedHashSet<>();
        google.add("youtube.com");
        google.add("youtube-nocookie.com");
        google.add("youtu.be");
        google.add("yt.be");
        google.add("googlevideo.com");
        google.add("ytimg.com");
        google.add("ggpht.com");
        google.add("googleapis.com");
        google.add("googleusercontent.com");
        google.add("gstatic.com");
        google.add("google.com");
        GOOGLE_HOSTS = Collections.unmodifiableSet(google);

        Set<String> hosts = new LinkedHashSet<>(google);
        hosts.add("github.com");
        hosts.add("githubusercontent.com");
        BYPASS_HOSTS = Collections.unmodifiableSet(hosts);
    }

    private FakeSni() {
    }

    /** True for hosts resolved via DoH and routed around SNI filtering. */
    public static boolean isBypassHost(String host) {
        return host != null && matches(BYPASS_HOSTS, host);
    }

    /** True when the decoy SNI is required (all bypass hosts use it). */
    public static boolean needsSpoof(String host) {
        return isBypassHost(host);
    }

    /** The SNI to put on the wire for this host. */
    public static String forHost(String host) {
        if (!needsSpoof(host)) {
            return host;
        }
        return GOOGLE_DECOY;
    }

    /** True for Google/YouTube bypass hosts (not GitHub). */
    public static boolean isGoogleBypassHost(String host) {
        return host != null && matches(GOOGLE_HOSTS, host);
    }

    /**
     * True when the certificate may be accepted for the related Google name
     * (all Google/YouTube bypass hosts under the accounts.google.com decoy).
     * GitHub presents host-specific certificates and keeps normal verification.
     */
    public static boolean isRelaxedHost(String host) {
        return isGoogleBypassHost(host);
    }

    /** The fixed Google decoy name; package-private/tests may inspect it. */
    public static String googleDecoy() {
        return GOOGLE_DECOY;
    }

    private static boolean matches(Set<String> suffixes, String host) {
        String lower = host.toLowerCase(Locale.US);
        for (String suffix : suffixes) {
            if (lower.equals(suffix) || lower.endsWith("." + suffix)) {
                return true;
            }
        }
        return false;
    }
}
