package com.newtube.mobile.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.sharedutils.storage.StoragePaths;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class CacheDatabaseTest {
    private Context mContext;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.getApplication();
        CacheDatabase.resetForTest();
        //noinspection ResultOfMethodCallIgnored
        StoragePaths.cacheDbFile(mContext, "cache.db").delete();
    }

    @After
    public void tearDown() {
        CacheDatabase.resetForTest();
    }

    @Test
    public void keyValueStateSurvivesReopen() {
        CacheDatabase db = CacheDatabase.instance(mContext);
        assertNull(db.getValue("route_verdicts"));
        assertEquals(7L, db.getLongValue("missing", 7L));

        db.putValue("route_verdicts", "v1");
        db.putLongValue("bw_estimate_bps_net_1", 1_500_000L);

        CacheDatabase.resetForTest();
        CacheDatabase reopened = CacheDatabase.instance(mContext);
        assertEquals("v1", reopened.getValue("route_verdicts"));
        assertEquals(1_500_000L, reopened.getLongValue("bw_estimate_bps_net_1", 0L));

        reopened.removeValue("route_verdicts");
        assertNull(reopened.getValue("route_verdicts"));
    }

    @Test
    public void feedSnapshotsRoundTrip() {
        CacheDatabase db = CacheDatabase.instance(mContext);
        db.saveFeedSnapshot(12, "[{\"videoId\":\"v1\"}]");

        CacheDatabase.resetForTest();
        CacheDatabase reopened = CacheDatabase.instance(mContext);
        assertEquals("[{\"videoId\":\"v1\"}]", reopened.loadFeedSnapshot(12));
        assertNull(reopened.loadFeedSnapshot(13));

        reopened.clearFeedSnapshots();
        assertNull(reopened.loadFeedSnapshot(12));
    }

    @Test
    public void channelAvatarsAndVideoChannelsRoundTrip() {
        CacheDatabase db = CacheDatabase.instance(mContext);
        db.replaceChannelAvatars(
                java.util.Collections.singletonList(new String[]{"UC1", "http://avatar", "1234"}),
                java.util.Collections.singletonList(new String[]{"vid1", "UC1"}));

        java.util.List<String[]> avatars = db.loadChannelAvatars();
        assertEquals(1, avatars.size());
        assertEquals("UC1", avatars.get(0)[0]);
        assertEquals("http://avatar", avatars.get(0)[1]);
        assertEquals("1234", avatars.get(0)[2]);

        java.util.List<String[]> videos = db.loadVideoChannels();
        assertEquals(1, videos.size());
        assertEquals("vid1", videos.get(0)[0]);
        assertEquals("UC1", videos.get(0)[1]);

        db.replaceChannelAvatars(null, null);
        assertEquals(0, db.loadChannelAvatars().size());
        assertEquals(0, db.loadVideoChannels().size());
    }
}
