package com.liskovsoft.smartyoutubetv2.common.vot;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

import okhttp3.OkHttpClient;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class VotAccountServiceTest {
    private static okhttp3.OkHttpClient client() {
        return new OkHttpClient.Builder().build();
    }

    private static VotAccountService service(VotTestServer server) {
        return new VotAccountService(server.url() + "/info?format=json", client());
    }

    @Test
    public void profileFetchesDisplayNameWithOauthHeader() throws Exception {
        try (VotTestServer server = new VotTestServer(request ->
                VotTestServer.Response.ok(("{\"login\":\"alice\",\"id\":\"123456\","
                        + "\"display_name\":\"Alice \\\"A\\\"\",\"real_name\":\"Alice A\"}")
                        .getBytes(StandardCharsets.UTF_8)))) {
            VotAccountService.Profile profile = service(server).fetchProfile("y0_token");
            assertEquals(200, profile.code);
            assertEquals("123456", profile.id);
            assertEquals("Alice \"A\"", profile.name);

            assertEquals(1, server.requests().size());
            VotTestServer.Request request = server.requests().get(0);
            assertEquals("GET", request.method);
            assertEquals("OAuth y0_token", request.headers.get("Authorization"));
            assertTrue(request.path.startsWith("/info"));
        }
    }

    @Test
    public void profileFallsBackToLoginThenRealName() throws Exception {
        try (VotTestServer server = new VotTestServer(request ->
                VotTestServer.Response.ok(("{\"login\":\"bob\",\"id\":\"42\","
                        + "\"display_name\":\"\",\"real_name\":\"Bob B\"}")
                        .getBytes(StandardCharsets.UTF_8)))) {
            VotAccountService.Profile profile = service(server).fetchProfile("token");
            assertEquals(200, profile.code);
            assertEquals("42", profile.id);
            assertEquals("bob", profile.name);
        }
    }

    @Test
    public void unauthorizedTokenReports401WithoutProfile() throws Exception {
        try (VotTestServer server = new VotTestServer(request ->
                VotTestServer.Response.status(401, "unauthorized".getBytes(StandardCharsets.UTF_8)))) {
            VotAccountService.Profile profile = service(server).fetchProfile("expired");
            assertEquals(401, profile.code);
            assertNull(profile.id);
            assertNull(profile.name);
        }
    }
}
