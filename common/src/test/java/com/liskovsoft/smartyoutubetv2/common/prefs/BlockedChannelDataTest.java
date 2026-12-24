package com.liskovsoft.smartyoutubetv2.common.prefs;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;
import android.util.Pair;

import com.liskovsoft.sharedutils.storage.DatabaseRegistry;
import com.liskovsoft.sharedutils.storage.LibraryDatabase;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.util.ReflectionHelpers;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class BlockedChannelDataTest {
    private Context mContext;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.getApplication();
        ReflectionHelpers.setStaticField(BlockedChannelData.class, "sInstance", null);
        LibraryDatabase.resetForTest();
        DatabaseRegistry.resetForTest();
        //noinspection ResultOfMethodCallIgnored
        StoragePaths.userDbFile(mContext, LibraryDatabase.DB_NAME).delete();
    }

    @After
    public void tearDown() {
        ReflectionHelpers.setStaticField(BlockedChannelData.class, "sInstance", null);
        LibraryDatabase.resetForTest();
        DatabaseRegistry.resetForTest();
    }

    @Test
    public void nameOnlyBlockedChannelSurvivesPersistAndReload() {
        BlockedChannelData data = BlockedChannelData.instance(mContext);
        data.addChannel(null, "Name Only");
        data.addChannel("UC123", "With Id");
        assertTrue(data.containsChannel(null, "Name Only"));
        assertEquals(2, data.getChannelCount());

        data.persistNowSync();

        ReflectionHelpers.setStaticField(BlockedChannelData.class, "sInstance", null);
        BlockedChannelData restored = BlockedChannelData.instance(mContext);
        assertEquals(2, restored.getChannelCount());
        assertTrue(restored.containsChannel(null, "Name Only"));
        assertTrue(restored.containsChannel("UC123", "With Id"));

        List<Pair<String, String>> rows = restored.getChannelIdsWithNames();
        assertEquals("UC123", rows.get(0).first);
        assertEquals("With Id", rows.get(0).second);
        assertNull(rows.get(1).first);
        assertEquals("Name Only", rows.get(1).second);
    }
}
