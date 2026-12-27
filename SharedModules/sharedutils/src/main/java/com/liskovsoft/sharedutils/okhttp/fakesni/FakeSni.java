package com.liskovsoft.sharedutils.okhttp.fakesni;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Chooses the decoy SNI for a host and which hosts use the SNI-bypass transport.
 *
 * <p>Some networks reset the TLS handshake when the ClientHello carries a blocked
 * name (youtube.com, googlevideo.com, ...), while Google/GitHub frontends route by
 * the HTTP {@code Host}/{@code :authority} and present a certificate that still
 * covers the real host. Sending a random-looking decoy name therefore gets the site
 * served without the blocked name appearing in clear text.</p>
 *
 * <p>Decoy choice (verified against the live frontends and mobile DPI):
 * <ul>
 * <li>Google/YouTube hosts: {@code accounts.google.com}. A fixed, universally
 * reachable Google name (mobile carriers filter unknown/random SNI on Google edge
 * IPs, while {@code accounts.google.com} stays allowed); Google routes by
 * {@code Host}/{@code :authority} and serves its certificate for this name, which
 * the relaxed hostname verifier accepts.</li>
 * <li>GitHub main host: {@code <random>.io} (GitHub's frontend routes by Host
 * and serves the real {@code github.com} certificate for any SNI). GitHub
 * release-asset hosts ({@code githubusercontent.com}) take
 * {@code accounts.google.com}, the only SNI that passes the carrier's filter on
 * their Fastly IPs; GitHub still serves its own certificate valid for
 * {@code *.githubusercontent.com}, so normal hostname verification applies.</li>
 * <li>All other hosts (SponsorBlock, DeArrow, Return YouTube Dislike, DoH
 * resolvers, ...) keep their real SNI untouched.</li>
 * </ul>
 */
public final class FakeSni {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int LABEL_LENGTH = 20;
    /** Allowed-by-DPI, universally reachable Google front name. */
    private static final String GOOGLE_DECOY = "accounts.google.com";

    /** Hosts that use DoH and may get a decoy SNI. */
    private static final Set<String> BYPASS_HOSTS;

    /** Hosts whose real SNI is replaced by the decoy. */
    private static final Set<String> SPOOFED;

    /** GitHub main host: takes a random non-Google <random>.io decoy. */
    private static final Set<String> GITHUB_HOSTS;

    /** GitHub release-asset hosts: MTS allows them only under accounts.google.com. */
    private static final Set<String> GITHUB_CONTENT_HOSTS;

    static {
        Set<String> hosts = new LinkedHashSet<>();
        hosts.add("youtube.com");
        hosts.add("youtube-nocookie.com");
        hosts.add("youtu.be");
        hosts.add("yt.be");
        hosts.add("googlevideo.com");
        hosts.add("ytimg.com");
        hosts.add("ggpht.com");
        hosts.add("googleapis.com");
        hosts.add("googleusercontent.com");
        hosts.add("gstatic.com");
        hosts.add("google.com");
        hosts.add("github.com");
        hosts.add("githubusercontent.com");
        BYPASS_HOSTS = Collections.unmodifiableSet(hosts);

        Set<String> spoofed = new LinkedHashSet<>(hosts);
        // gstatic.com is not requested by the app's OkHttp stack; keep its real SNI.
        spoofed.remove("gstatic.com");
        SPOOFED = Collections.unmodifiableSet(spoofed);

        Set<String> github = new LinkedHashSet<>();
        github.add("github.com");
        GITHUB_HOSTS = Collections.unmodifiableSet(github);

        Set<String> githubContent = new LinkedHashSet<>();
        githubContent.add("githubusercontent.com");
        GITHUB_CONTENT_HOSTS = Collections.unmodifiableSet(githubContent);
    }

    private FakeSni() {
    }

    /** True for hosts resolved via DoH and routed around SNI filtering. */
    public static boolean isBypassHost(String host) {
        return host != null && matches(BYPASS_HOSTS, host);
    }

    /** True when the decoy SNI is required (real one may be filtered). */
    public static boolean needsSpoof(String host) {
        return host != null && matches(SPOOFED, host);
    }

    /** The SNI to put on the wire for this host. */
    public static String forHost(String host) {
        if (!needsSpoof(host)) {
            return host;
        }
        if (matches(GITHUB_HOSTS, host)) {
            return randomLabel() + ".io";
        }
        if (matches(GITHUB_CONTENT_HOSTS, host)) {
            // GitHub's own certificate (valid for *.githubusercontent.com) is served;
            // only this SNI passes the carrier's filter for the Fastly asset IPs.
            return GOOGLE_DECOY;
        }
        return GOOGLE_DECOY;
    }

    /** True for Google/YouTube bypass hosts (not GitHub). */
    public static boolean isGoogleBypassHost(String host) {
        return isBypassHost(host) && (host == null
                || (!matches(GITHUB_HOSTS, host) && !matches(GITHUB_CONTENT_HOSTS, host)));
    }

    /**
     * True when the certificate may be accepted for the related Google name
     * (all Google/YouTube bypass hosts under the accounts.google.com decoy, plus
     * legacy direct decoys for googlevideo/ggpht).
     */
    public static boolean isRelaxedHost(String host) {
        if (isGoogleBypassHost(host)) {
            return true;
        }
        if (host == null) {
            return false;
        }
        String lower = host.toLowerCase(Locale.US);
        return lower.equals("googlevideo.com")
                || lower.endsWith(".googlevideo.com")
                || lower.equals("ggpht.com")
                || lower.endsWith(".ggpht.com");
    }

    /** The fixed Google decoy name; package-private/tests may inspect it. */
    public static String googleDecoy() {
        return GOOGLE_DECOY;
    }

    /** 20 lowercase letters: a plausible random subdomain label. */
    public static String randomLabel() {
        StringBuilder out = new StringBuilder(LABEL_LENGTH);
        for (int i = 0; i < LABEL_LENGTH; i++) {
            out.append((char) ('a' + RANDOM.nextInt(26)));
        }
        return out.toString();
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
