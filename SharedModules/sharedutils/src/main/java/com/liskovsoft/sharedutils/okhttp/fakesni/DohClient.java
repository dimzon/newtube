package com.liskovsoft.sharedutils.okhttp.fakesni;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;

import okhttp3.internal.tls.OkHostnameVerifier;

/**
 * Small DNS-over-HTTPS client used to resolve bypass hosts without trusting
 * the system resolver. Like the rest of the bypass path, the DoH request
 * itself goes out with a decoy SNI (the real resolver name stays in TLS as
 * Host/:authority), so a network that resets DoH by SNI cannot see it.
 *
 * <p>Bootstrap addresses are hardcoded: Cloudflare's DoH anycast set first
 * (using {@code cloudflare-dns.com}, whose frontend accepts any SNI and still
 * serves its own certificate), Google's 8.8.8.8/8.8.4.4 second (using
 * {@code dns.google}, which also serves its own certificate under a decoy SNI).
 * {@code dns.cloudflare.com} is deliberately not used here: that hostname
 * rejects unknown SNI. The certificate chain is validated by the platform trust
 * manager during the handshake and the hostname is checked against the real
 * resolver name, not the decoy.
 */
public class DohClient {

    private static final String CLOUDFLARE_HOST = "cloudflare-dns.com";
    private static final String GOOGLE_HOST = "dns.google";
    private static final String[] CLOUDFLARE_IPS = {
            "1.1.1.1", "1.0.0.1", "104.16.248.249", "104.16.249.249",
            "162.159.36.1", "162.159.46.1"
    };
    private static final String[] GOOGLE_IPS = {"8.8.8.8", "8.8.4.4"};

    private static final int CONNECT_TIMEOUT_MS = 2500;
    private static final int READ_TIMEOUT_MS = 3500;
    private static final long TOTAL_TIMEOUT_MS = 7000;
    private static final long CACHE_TTL_MS = 120_000L;
    private static final long UNAVAILABLE_COOLDOWN_MS = 30_000L;

    private static final SecureRandom RANDOM = new SecureRandom();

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

        for (String ip : CLOUDFLARE_IPS) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                break;
            }
            try {
                List<InetAddress> found = query(ip, CLOUDFLARE_HOST,
                        FakeSni.randomLabel() + ".io", host, remaining);
                if (!found.isEmpty()) {
                    cache.put(host, new Entry(System.currentTimeMillis() + CACHE_TTL_MS, found));
                    return found;
                }
            } catch (IOException e) {
                last = e;
            }
        }
        for (String ip : GOOGLE_IPS) {
            long remaining = deadline - System.currentTimeMillis();
            if (remaining <= 0) {
                break;
            }
            try {
                List<InetAddress> found = query(ip, GOOGLE_HOST,
                        FakeSni.randomLabel() + ".google.com", host, remaining);
                if (!found.isEmpty()) {
                    cache.put(host, new Entry(System.currentTimeMillis() + CACHE_TTL_MS, found));
                    return found;
                }
            } catch (IOException e) {
                last = e;
            }
        }

        // Do not pay the full DoH timeout on every DNS lookup while the resolvers
        // are unreachable; the caller falls back to the system resolver meanwhile.
        unavailableUntil = System.currentTimeMillis() + UNAVAILABLE_COOLDOWN_MS;
        throw last != null ? last : new IOException("DoH returned no A records for " + host);
    }

    private List<InetAddress> query(String ip, String dohHost, String sni,
                                    String target, long remainingMs) throws IOException {
        int id = RANDOM.nextInt(0xFFFF);
        byte[] request = buildQuery(target, id);
        Socket raw = new Socket();
        SSLSocket ssl = null;
        try {
            int connectTimeout = (int) Math.max(1, Math.min(CONNECT_TIMEOUT_MS, remainingMs));
            raw.connect(new InetSocketAddress(ip, 443), connectTimeout);
            int readTimeout = (int) Math.max(1, Math.min(READ_TIMEOUT_MS, remainingMs));
            raw.setSoTimeout(readTimeout);

            SSLContext context = SSLContext.getInstance("TLS");
            context.init(null, null, null);
            ssl = (SSLSocket) context.getSocketFactory()
                    .createSocket(raw, dohHost, 443, true);
            ssl.setSoTimeout(readTimeout);
            SSLParameters parameters = ssl.getSSLParameters();
            parameters.setServerNames(Collections.singletonList(new SNIHostName(sni)));
            ssl.setSSLParameters(parameters);
            ssl.startHandshake();
            if (!OkHostnameVerifier.INSTANCE.verify(dohHost, ssl.getSession())) {
                throw new IOException("DoH certificate does not cover " + dohHost);
            }

            StringBuilder head = new StringBuilder();
            head.append("POST /dns-query HTTP/1.1\r\n")
                    .append("Host: ").append(dohHost).append("\r\n")
                    .append("Accept: application/dns-message\r\n")
                    .append("Content-Type: application/dns-message\r\n")
                    .append("Content-Length: ").append(request.length).append("\r\n")
                    .append("Connection: close\r\n\r\n");
            OutputStream out = ssl.getOutputStream();
            out.write(head.toString().getBytes(StandardCharsets.UTF_8));
            out.write(request);
            out.flush();

            HttpResponse response = readHttpResponse(ssl.getInputStream());
            if (response.status != 200) {
                throw new IOException("DoH HTTP status " + response.status);
            }
            return parseA(response.body, target, id);
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("DoH request failed", e);
        } finally {
            try {
                if (ssl != null) {
                    ssl.close();
                }
            } catch (IOException ignored) {
            }
            try {
                raw.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static final class HttpResponse {
        final int status;
        final byte[] body;

        HttpResponse(int status, byte[] body) {
            this.status = status;
            this.body = body;
        }
    }

    /** Reads headers and body (Content-Length, chunked or until EOF). */
    private static HttpResponse readHttpResponse(InputStream in) throws IOException {
        ByteArrayOutputStream headBytes = new ByteArrayOutputStream();
        int matching = 0;
        while (matching < 4) {
            int b = in.read();
            if (b < 0) {
                throw new IOException("DoH response ended before headers");
            }
            headBytes.write(b);
            matching = (b == '\r' || b == '\n') ? matching + 1 : 0;
            if (headBytes.size() > 64 * 1024) {
                throw new IOException("DoH headers too large");
            }
        }
        String headers = new String(headBytes.toByteArray(), StandardCharsets.ISO_8859_1);
        String[] lines = headers.split("\r\n");
        String[] parts = lines[0].split(" ");
        if (parts.length < 2) {
            throw new IOException("Malformed DoH status line");
        }
        int status;
        try {
            status = Integer.parseInt(parts[1].trim());
        } catch (NumberFormatException e) {
            throw new IOException("Malformed DoH status line", e);
        }
        int length = -1;
        boolean chunked = false;
        for (int i = 1; i < lines.length; i++) {
            String lower = lines[i].toLowerCase(Locale.US);
            if (lower.startsWith("content-length:")) {
                try {
                    length = Integer.parseInt(lines[i].substring(15).trim());
                } catch (NumberFormatException e) {
                    throw new IOException("Bad DoH Content-Length", e);
                }
            } else if (lower.startsWith("transfer-encoding:") && lower.contains("chunked")) {
                chunked = true;
            }
        }
        byte[] body;
        if (chunked) {
            body = readChunked(in);
        } else if (length >= 0) {
            if (length > 1024 * 1024) {
                throw new IOException("DoH response too large");
            }
            body = readExactly(in, length);
        } else {
            body = readAll(in);
        }
        return new HttpResponse(status, body);
    }

    private static byte[] readChunked(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        while (true) {
            StringBuilder sizeLine = new StringBuilder();
            int b;
            while ((b = in.read()) >= 0 && b != '\n') {
                if (b != '\r') {
                    sizeLine.append((char) b);
                }
            }
            if (b < 0) {
                break;
            }
            String hex = sizeLine.toString().trim();
            int semicolon = hex.indexOf(';');
            if (semicolon >= 0) {
                hex = hex.substring(0, semicolon);
            }
            int size;
            try {
                size = Integer.parseInt(hex, 16);
            } catch (NumberFormatException e) {
                throw new IOException("Bad chunk size", e);
            }
            if (size == 0) {
                // Consume trailers until the empty line.
                int cr = 0;
                while (cr < 4) {
                    int c = in.read();
                    if (c < 0) {
                        break;
                    }
                    if (c == '\r' || c == '\n') {
                        cr++;
                    } else {
                        cr = 0;
                    }
                }
                break;
            }
            if (out.size() + size > 1024 * 1024) {
                throw new IOException("DoH response too large");
            }
            byte[] chunk = readExactly(in, size);
            out.write(chunk, 0, chunk.length);
            // trailing CRLF
            in.read();
            in.read();
        }
        return out.toByteArray();
    }

    private static byte[] readExactly(InputStream in, int length) throws IOException {
        byte[] out = new byte[length];
        int read = 0;
        while (read < length) {
            int n = in.read(out, read, length - read);
            if (n < 0) {
                break;
            }
            read += n;
        }
        return out;
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int n;
        int total = 0;
        while ((n = in.read(buffer)) >= 0) {
            out.write(buffer, 0, n);
            total += n;
            if (total > 1024 * 1024) {
                throw new IOException("DoH response too large");
            }
        }
        return out.toByteArray();
    }

    // ------------------------------------------------------------ DNS wire

    /** Builds a recursive A query for {@code host}. Package-private for tests. */
    static byte[] buildQuery(String host, int id) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write((id >> 8) & 0xFF);
        out.write(id & 0xFF);
        out.write(0x01); // RD
        out.write(0x00);
        out.write(0x00); // QDCOUNT = 1
        out.write(0x01);
        out.write(0x00); // ANCOUNT
        out.write(0x00);
        out.write(0x00); // NSCOUNT
        out.write(0x00);
        out.write(0x00); // ARCOUNT
        out.write(0x00);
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
