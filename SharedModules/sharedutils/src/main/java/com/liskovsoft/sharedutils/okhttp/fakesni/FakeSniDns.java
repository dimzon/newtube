package com.liskovsoft.sharedutils.okhttp.fakesni;

import androidx.annotation.NonNull;

import java.io.IOException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

import okhttp3.Dns;

/**
 * OkHttp DNS for the SNI-bypass mode: bypass hosts (Google/YouTube/GitHub) are
 * resolved through DoH; everything else and any DoH failure fall back to the
 * configured upstream resolver (system / IPv4-first / Google DNS). A broken DoH
 * path therefore degrades instead of killing traffic.
 */
public final class FakeSniDns implements Dns {

    private final Dns upstream;
    private final DohClient doh;

    public FakeSniDns(Dns upstream) {
        this(upstream, new DohClient());
    }

    public FakeSniDns(Dns upstream, DohClient doh) {
        this.upstream = upstream;
        this.doh = doh;
    }

    @NonNull
    @Override
    public List<InetAddress> lookup(@NonNull String hostname) throws UnknownHostException {
        if (FakeSni.isBypassHost(hostname)) {
            try {
                List<InetAddress> found = doh.resolve(hostname);
                if (found != null && !found.isEmpty()) {
                    return found;
                }
            } catch (IOException | RuntimeException ignored) {
                // fall through to the upstream resolver
            }
        }
        return upstream.lookup(hostname);
    }
}
