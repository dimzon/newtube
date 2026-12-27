package com.liskovsoft.sharedutils.storage;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.util.Arrays;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
public class LibraryDatabaseTest {
    private LibraryDatabase mDb;

    @Before
    public void setUp() {
        DatabaseRegistry.resetForTest();
        LibraryDatabase.resetForTest();
        Context context = RuntimeEnvironment.getApplication();
        StoragePaths.userDbFile(context, LibraryDatabase.DB_NAME).delete();
        mDb = LibraryDatabase.instance(context);
    }

    @After
    public void tearDown() {
        LibraryDatabase.resetForTest();
        DatabaseRegistry.resetForTest();
    }

    @Test
    public void searchTagsAreNewestFirstAndTrimmed() {
        mDb.saveSearchTag("one", 100);
        mDb.saveSearchTag("two", 200);
        mDb.saveSearchTag("three", 300);
        mDb.saveSearchTag("two", 400); // re-saved newer

        List<String> tags = mDb.loadSearchTags(50);
        assertEquals(Arrays.asList("two", "three", "one"), tags);

        mDb.trimSearchTags(2);
        assertEquals(Arrays.asList("two", "three"), mDb.loadSearchTags(50));

        mDb.deleteSearchTag("two");
        assertEquals(Arrays.asList("three"), mDb.loadSearchTags(50));

        mDb.clearSearchTags();
        assertTrue(mDb.loadSearchTags(50).isEmpty());
    }

    @Test
    public void blockedChannelsRoundTrip() {
        mDb.addBlockedChannel("UC1", "One", 10);
        mDb.addBlockedChannel("UC2", "Two", 20);

        List<String[]> rows = mDb.loadBlockedChannels();
        assertEquals(2, rows.size());
        assertEquals("UC2", rows.get(0)[0]);
        assertEquals("Two", rows.get(0)[1]);

        mDb.removeBlockedChannel("UC1", null);
        assertEquals(1, mDb.loadBlockedChannels().size());

        mDb.clearBlockedChannels();
        assertTrue(mDb.loadBlockedChannels().isEmpty());
    }

    @Test
    public void nameOnlyBlockedChannelsRoundTripAndCoexist() {
        mDb.replaceBlockedChannels(Arrays.asList(
                new String[]{null, "Name Only One"},
                new String[]{"UC1", "With Id"},
                new String[]{null, "Name Only Two"}));

        List<String[]> rows = mDb.loadBlockedChannels();
        assertEquals(3, rows.size());
        assertEquals(null, rows.get(0)[0]);
        assertEquals("Name Only One", rows.get(0)[1]);
        assertEquals("UC1", rows.get(1)[0]);
        assertEquals("With Id", rows.get(1)[1]);
        assertEquals(null, rows.get(2)[0]);
        assertEquals("Name Only Two", rows.get(2)[1]);

        mDb.addBlockedChannel(null, "Added By Name", 1);
        assertEquals(4, mDb.loadBlockedChannels().size());
    }

    @Test
    public void groupsReplaceByKindKeepingOrder() {
        LibraryDatabase.GroupRow g1 = new LibraryDatabase.GroupRow();
        g1.id = "g1";
        g1.title = "First";
        g1.itemsJson = "[]";
        LibraryDatabase.GroupRow g2 = new LibraryDatabase.GroupRow();
        g2.id = "g2";
        g2.title = "Second";
        g2.itemsJson = "[1]";

        mDb.replaceGroups("channels", Arrays.asList(g1, g2));
        mDb.replaceGroups("playlists", Arrays.asList(g1));

        List<LibraryDatabase.GroupRow> channels = mDb.loadGroups("channels");
        assertEquals(2, channels.size());
        assertEquals("g1", channels.get(0).id);
        assertEquals("First", channels.get(0).title);
        assertEquals("g2", channels.get(1).id);
        assertEquals("[1]", channels.get(1).itemsJson);
        assertEquals(1, mDb.loadGroups("playlists").size());

        mDb.replaceGroups("channels", Arrays.asList(g2));
        List<LibraryDatabase.GroupRow> replaced = mDb.loadGroups("channels");
        assertEquals(1, replaced.size());
        assertEquals("g2", replaced.get(0).id);
    }
}
