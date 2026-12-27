package com.liskovsoft.sharedutils.okhttp;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

import java.util.ArrayList;
import java.util.List;

import okhttp3.Interceptor;
import okhttp3.OkHttpClient;

@RunWith(RobolectricTestRunner.class)
public class OkHttpFactoryTest {
    @After
    public void tearDown() {
        OkHttpFactory.clearHooks();
    }

    @Test
    public void sharedProfileGetsCommonSetupAndHooks() {
        List<OkHttpFactory.Profile> seen = new ArrayList<>();
        Interceptor marker = chain -> chain.proceed(chain.request());
        OkHttpFactory.BuilderHook hook = (profile, builder) -> {
            seen.add(profile);
            builder.addInterceptor(marker);
        };
        OkHttpFactory.addHook(hook);

        OkHttpClient client = OkHttpFactory.newBuilder(OkHttpFactory.Profile.SHARED).build();

        assertEquals(OkHttpCommons.CALL_TIMEOUT_MS, client.callTimeoutMillis());
        assertEquals(OkHttpCommons.PING_INTERVAL_MS, client.pingIntervalMillis());
        assertEquals(1, seen.size());
        assertEquals(OkHttpFactory.Profile.SHARED, seen.get(0));
        assertTrue(client.interceptors().contains(marker));
        assertTrue("SHARED setup also installs its own interceptors", client.interceptors().size() >= 2);
    }

    @Test
    public void stockProfileStaysStockButSeesHooks() {
        List<OkHttpFactory.Profile> seen = new ArrayList<>();
        Interceptor marker = chain -> chain.proceed(chain.request());
        OkHttpFactory.addHook((profile, builder) -> {
            seen.add(profile);
            builder.addInterceptor(marker);
        });

        OkHttpClient media = OkHttpFactory.newBuilder(OkHttpFactory.Profile.MEDIA).build();

        assertEquals(0, media.callTimeoutMillis());
        assertEquals(0, media.pingIntervalMillis());
        assertEquals(1, media.interceptors().size());
        assertSame(marker, media.interceptors().get(0));
        assertEquals(1, seen.size());
        assertEquals(OkHttpFactory.Profile.MEDIA, seen.get(0));
    }

    @Test
    public void deriveKeepsTheHookOnceAndSharesThePool() {
        Interceptor marker = chain -> chain.proceed(chain.request());
        OkHttpFactory.addInterceptor(marker);
        OkHttpClient shared = OkHttpFactory.newBuilder(OkHttpFactory.Profile.SHARED).build();

        OkHttpClient derived = OkHttpFactory.derive(shared).build();

        assertEquals(1, shared.interceptors().stream().filter(i -> i == marker).count());
        assertEquals(1, derived.interceptors().stream().filter(i -> i == marker).count());
        assertSame(shared.connectionPool(), derived.connectionPool());
    }

    @Test
    public void convenienceNetworkInterceptorCanBeRemoved() {
        Interceptor network = chain -> chain.proceed(chain.request());
        OkHttpFactory.BuilderHook handle = OkHttpFactory.addNetworkInterceptor(network);

        OkHttpClient withHook = OkHttpFactory.newBuilder(OkHttpFactory.Profile.PROBE).build();
        assertTrue(withHook.networkInterceptors().contains(network));
        assertTrue(withHook.interceptors().isEmpty());

        assertTrue(OkHttpFactory.removeHook(handle));
        OkHttpClient withoutHook = OkHttpFactory.newBuilder(OkHttpFactory.Profile.PROBE).build();
        assertTrue(withoutHook.networkInterceptors().isEmpty());
    }
}
