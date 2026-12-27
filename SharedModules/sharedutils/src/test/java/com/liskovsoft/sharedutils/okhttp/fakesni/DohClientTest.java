package com.liskovsoft.sharedutils.okhttp.fakesni;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.Dns;

public class DohClientTest {

    @Test
    public void buildQueryProducesWireFormatAQuestion() {
        byte[] query = DohClient.buildQuery("www.youtube.com", 0x1234);
        assertArrayEquals(new byte[]{
                0x12, 0x34, // id
                0x01, 0x00, // RD
                0x00, 0x01, // QDCOUNT
                0x00, 0x00, 0x00, 0x00, 0x00, 0x00
        }, Arrays.copyOfRange(query, 0, 12));
        String tail = new String(query, 12, query.length - 12, StandardCharsets.ISO_8859_1);
        byte[] expectedTail = new byte[]{
                3, 'w', 'w', 'w', 7, 'y', 'o', 'u', 't', 'u', 'b', 'e', 3, 'c', 'o', 'm', 0,
                0, 1, 0, 1
        };
        assertEquals(new String(expectedTail, StandardCharsets.ISO_8859_1), tail);
    }

    @Test
    public void dohProvidersUseWhitelistedDecoySniAndBootstrapAddresses() {
        assertEquals("accounts.google.com", DohSocketFactory.sniFor("cloudflare-dns.com"));
        assertEquals("accounts.google.com", DohSocketFactory.sniFor("dns.google"));
        assertEquals("yandex.ru", DohSocketFactory.sniFor("common.dot.dns.yandex.net"));
        assertEquals(3, DohBootstrapDns.PROVIDER_HOSTS.length);
        assertEquals(6, DohBootstrapDns.addressesFor("cloudflare-dns.com").length);
        assertEquals(2, DohBootstrapDns.addressesFor("dns.google").length);
        assertEquals(2, DohBootstrapDns.addressesFor("common.dot.dns.yandex.net").length);
    }

    @Test
    public void parseAExtractsIpv4AnswersAndCompressedNames() throws Exception {
        byte[] response = dnsResponse(0x1234, 0x8180, new byte[][]{
                new byte[]{(byte) 93, (byte) 184, (byte) 216, 34},
                new byte[]{(byte) 142, (byte) 250, (byte) 70, 14},
        });
        List<InetAddress> addresses = DohClient.parseA(response, "rr1---sn.example.googlevideo.com", 0x1234);
        assertEquals(2, addresses.size());
        assertEquals("93.184.216.34", addresses.get(0).getHostAddress());
        assertEquals("142.250.70.14", addresses.get(1).getHostAddress());
    }

    @Test
    public void parseARejectsBadPackets() {
        assertFails(() -> DohClient.parseA(new byte[]{1, 2, 3}, "example.com", 1));
        assertFails(() -> DohClient.parseA(dnsResponse(0x1234, 0x8183, new byte[][]{}), "example.com", 0x1234));
        assertFails(() -> DohClient.parseA(dnsResponse(0x1234, 0x8180, new byte[][]{}), "example.com", 0x9999));
    }

    @Test
    public void dnsUsesDohForBypassHostsAndFallsBackToUpstreamOnFailure() throws Exception {
        InetAddress fallback = InetAddress.getByAddress("rr1.example", new byte[]{10, 0, 0, 1});
        InetAddress dohAddress = InetAddress.getByAddress("rr1.example", new byte[]{10, 0, 0, 2});
        AtomicInteger upstreamCalls = new AtomicInteger();
        Dns upstream = hostname -> {
            upstreamCalls.incrementAndGet();
            return Collections.singletonList(fallback);
        };

        FakeSniDns good = new FakeSniDns(upstream, new DohClient() {
            @Override
            public List<InetAddress> resolve(String host) {
                return Collections.singletonList(dohAddress);
            }
        });
        assertEquals(dohAddress, good.lookup("www.youtube.com").get(0));
        assertEquals(0, upstreamCalls.get());

        FakeSniDns broken = new FakeSniDns(upstream, new DohClient() {
            @Override
            public List<InetAddress> resolve(String host) throws IOException {
                throw new IOException("doh down");
            }
        });
        assertEquals(fallback, broken.lookup("www.youtube.com").get(0));
        assertEquals(1, upstreamCalls.get());

        // Third-party hosts never go through DoH.
        AtomicInteger dohCalls = new AtomicInteger();
        FakeSniDns aux = new FakeSniDns(upstream, new DohClient() {
            @Override
            public List<InetAddress> resolve(String host) {
                dohCalls.incrementAndGet();
                return Collections.singletonList(dohAddress);
            }
        });
        assertEquals(fallback, aux.lookup("sponsor.ajay.app").get(0));
        assertEquals(0, dohCalls.get());
    }

    private static void assertFails(ThrowingRunnable runnable) {
        try {
            runnable.run();
            fail("expected IOException");
        } catch (IOException expected) {
        } catch (Exception other) {
            fail("unexpected " + other);
        }
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }

    /** Minimal DNS response: one question for example.com and N A answers (pointer to offset 12). */
    private static byte[] dnsResponse(int id, int flags, byte[][] ips) {
        byte[] question = new byte[]{
                7, 'e', 'x', 'a', 'm', 'p', 'l', 'e', 3, 'c', 'o', 'm', 0,
                0, 1, // QTYPE A
                0, 1  // QCLASS IN
        };
        int answerCount = ips.length;
        byte[] out = new byte[12 + question.length + answerCount * 16];
        out[0] = (byte) (id >> 8);
        out[1] = (byte) id;
        out[2] = (byte) (flags >> 8);
        out[3] = (byte) flags;
        out[4] = 0;
        out[5] = 1; // QDCOUNT
        out[6] = (byte) (answerCount >> 8);
        out[7] = (byte) answerCount;
        System.arraycopy(question, 0, out, 12, question.length);
        int pos = 12 + question.length;
        for (byte[] ip : ips) {
            out[pos++] = (byte) 0xC0; // pointer to example.com
            out[pos++] = 12;
            out[pos++] = 0;
            out[pos++] = 1; // A
            out[pos++] = 0;
            out[pos++] = 1; // IN
            out[pos++] = 0;
            out[pos++] = 0;
            out[pos++] = 0;
            out[pos++] = 60; // TTL
            out[pos++] = 0;
            out[pos++] = 4; // RDLENGTH
            System.arraycopy(ip, 0, out, pos, 4);
            pos += 4;
        }
        return out;
    }
}
