package com.liskovsoft.sharedutils.okhttp.fakesni;

import com.liskovsoft.sharedutils.okhttp.OkHttpFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okhttp3.internal.tls.OkHostnameVerifier;

/**
 * Small DNS-over-HTTPS client used to resolve bypass hosts without trusting
 * the system resolver.
 *
 * <p>All DoH traffic uses one HTTP/2 POST transport (ALPN h2); HTTP/1.1 is not
 * used because Yandex DoH rejects it and one transport keeps the code single.
 * Resolver hostnames map to hardcoded bootstrap IPs by {@link DohBootstrapDns};
 * the TLS SNI is replaced by a whitelisted decoy ({@code accounts.google.com}
 * for Cloudflare/Google, {@code yandex.ru} for Yandex) while the certificate
 * and hostname are verified against the real resolver host.</p>
 *
 * <p>The client is built through {@link OkHttpFactory} (DOH profile) so all
 * client construction stays in the factory.</p>
 */
public class DohClient {

    private static final int CONNECT_TIMEOUT_MS = 2500;
    private static final int READ_TIMEOUT_MS = 3500;
    private static final int PROVIDER_TIMEOUT_MS = 2300;
    private static final long TOTAL_TIMEOUT_MS = 7000;
    private static final long CACHE_TTL_MS = 120_000L;
    private static final long UNAVAILABLE_COOLDOWN_MS = 30_000L;

    private static final SecureRandom RANDOM = new SecureRandom();

    private static volatile OkHttpClient sBaseClient;

    private static final class Entry {
        final long expiresAt;
        final List<InetAddress> addresses;

        Entry(long expiresAt, List<InetAddress> addresses) {
            this.expiresAt = expiresAt;
            this.addresses = addresses;
        }
    }

    private final Map<String, Entry> cache = new ConcurrentHashMap<>();
    private volatile long unavailableUntil;

    /** Resolves A records through DoH; throws when every resolver failed. */
    public List<InetAddress> resolve(String host) throws IOException {
        Entry cached = cache.get(host);
        long now = System.currentTimeMillis();
        if (cached != null && cached.expiresAt > now) {
            return cached.addresses;
        }
        if (now < unavailableUntil) {
            throw new IOException("DoH temporarily unavailable");
        }

        IOException last = null;
        long deadline = now + TOTAL_TIMEOUT_MS;

        for (String dohHost : DohBootstrapDns.PROVIDER_HOSTS) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                break;
            }
            long timeout = Math.min(remaining, PROVIDER_TIMEOUT_MS);
            try {
                List<InetAddress> found = query(dohHost, host, timeout);
                if (!found.isEmpty()) {
                    cache.put(host, new Entry(System.currentTimeMillis() + CACHE_TTL_MS, found));
                    return found;
                }
            } catch (IOException e) {
                last = e;
            }
        }

        // Do not pay the full DoH timeout on every DNS lookup while the resolvers
        // are unreachable; the caller falls back to the upstream resolver meanwhile.
        unavailableUntil = System.currentTimeMillis() + UNAVAILABLE_COOLDOWN_MS;
        throw last != null ? last : new IOException("DoH returned no A records for " + host);
    }

    private static OkHttpClient baseClient() {
        OkHttpClient client = sBaseClient;
        if (client == null) {
            synchronized (DohClient.class) {
                client = sBaseClient;
                if (client == null) {
                    OkHttpClient.Builder builder = OkHttpFactory.newBuilder(OkHttpFactory.Profile.DOH)
                            .connectTimeout(CONNECT_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                            .readTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                            .writeTimeout(READ_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                            // OkHttp requires HTTP/1.1 alongside h2 for ALPN;
                            // HTTP/2 is preferred and responses other than h2
                            // are rejected below, so DoH stays H2-only.
                            .protocols(Arrays.asList(
                                    Protocol.HTTP_2, Protocol.HTTP_1_1))
                            .dns(new DohBootstrapDns())
                            .sslSocketFactory(new DohSocketFactory(), platformTrustManager())
                            .hostnameVerifier(OkHostnameVerifier.INSTANCE)
                            .retryOnConnectionFailure(true);
                    if (FakeSniIntegration.isEnabled()) {
                        // DoH rides the same loopback ClientHello rewriter as
                        // the bypass clients (bootstrap hosts are resolved
                        // without recursing into DoH by the proxy).
                        FakeSniIntegration.installProxy(builder);
                    }
                    client = builder.build();
                    sBaseClient = client;
                }
            }
        }
        return client;
    }

    private static X509TrustManager platformTrustManager() {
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

    private List<InetAddress> query(String dohHost, String target, long timeoutMs)
            throws IOException {
        int id = RANDOM.nextInt(0xFFFF);
        byte[] wire = buildQuery(target, id);
        Request request = new Request.Builder()
                .url("https://" + dohHost + "/dns-query")
                .header("Accept", "application/dns-message")
                .header("Content-Type", "application/dns-message")
                .header("Accept-Encoding", "identity")
                .post(RequestBody.create(MediaType.parse("application/dns-message"), wire))
                .build();
        OkHttpClient client = OkHttpFactory.derive(baseClient())
                .callTimeout(Math.max(1, timeoutMs), TimeUnit.MILLISECONDS)
                .build();
        try (Response response = client.newCall(request).execute()) {
            if (response.protocol() != Protocol.HTTP_2) {
                throw new IOException("DoH requires HTTP/2, got " + response.protocol());
            }
            if (!response.isSuccessful()) {
                throw new IOException("DoH HTTP status " + response.code());
            }
            ResponseBody body = response.body();
            if (body == null) {
                throw new IOException("DoH response has no body");
            }
            List<InetAddress> found = parseA(body.bytes(), target, id);
            if (found.isEmpty()) {
                throw new IOException("DoH returned no A records for " + target);
            }
            return found;
        }
    }

    // ------------------------------------------------------------ DNS wire

    /** Builds a recursive A query for {@code host}. Package-private for tests. */
    static byte[] buildQuery(String host, int id) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write((id >> 8) & 0xFF);
        out.write(id & 0xFF);
        out.write(0x01); // RD
        out.write(0x00);
        out.write(0x00); // QDCOUNT high
        out.write(0x01); // QDCOUNT low
        out.write(0x00); // ANCOUNT high
        out.write(0x00); // ANCOUNT low
        out.write(0x00); // NSCOUNT high
        out.write(0x00); // NSCOUNT low
        out.write(0x00); // ARCOUNT high
        out.write(0x00); // ARCOUNT low
        for (String label : host.split("\\.")) {
            byte[] bytes = label.getBytes(StandardCharsets.US_ASCII);
            out.write(bytes.length);
            out.write(bytes, 0, bytes.length);
        }
        out.write(0);
        out.write(0x00); // A
        out.write(0x01);
        out.write(0x00); // IN
        out.write(0x01);
        return out.toByteArray();
    }

    /** Extracts A records. Package-private for tests. */
    static List<InetAddress> parseA(byte[] data, String host, int expectedId)
            throws IOException {
        if (data == null || data.length < 12) {
            throw new IOException("short DNS response");
        }
        int id = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
        int flags = ((data[2] & 0xFF) << 8) | (data[3] & 0xFF);
        if (id != expectedId) {
            throw new IOException("DNS id mismatch");
        }
        if ((flags & 0x8000) == 0) {
            throw new IOException("DNS packet is not a response");
        }
        if ((flags & 0x000F) != 0) {
            throw new IOException("DNS rcode " + (flags & 0x000F));
        }
        int qd = ((data[4] & 0xFF) << 8) | (data[5] & 0xFF);
        int an = ((data[6] & 0xFF) << 8) | (data[7] & 0xFF);
        int pos = 12;
        for (int i = 0; i < qd; i++) {
            pos = skipName(data, pos) + 4;
            if (pos > data.length) {
                throw new IOException("truncated DNS question");
            }
        }
        List<InetAddress> out = new ArrayList<>();
        for (int i = 0; i < an; i++) {
            pos = skipName(data, pos);
            if (pos + 10 > data.length) {
                break;
            }
            int type = ((data[pos] & 0xFF) << 8) | (data[pos + 1] & 0xFF);
            int rdLength = ((data[pos + 8] & 0xFF) << 8) | (data[pos + 9] & 0xFF);
            pos += 10;
            if (pos + rdLength > data.length) {
                break;
            }
            if (type == 1 && rdLength == 4) {
                byte[] ip = new byte[]{data[pos], data[pos + 1], data[pos + 2], data[pos + 3]};
                out.add(InetAddress.getByAddress(host, ip));
            }
            pos += rdLength;
        }
        return out;
    }

    private static int skipName(byte[] data, int pos) throws IOException {
        while (true) {
            if (pos >= data.length) {
                throw new IOException("truncated DNS name");
            }
            int length = data[pos] & 0xFF;
            if (length == 0) {
                return pos + 1;
            }
            if ((length & 0xC0) == 0xC0) {
                return pos + 2;
            }
            pos += 1 + length;
        }
    }
}
