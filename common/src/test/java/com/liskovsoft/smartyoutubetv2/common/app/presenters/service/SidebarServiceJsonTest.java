package com.liskovsoft.smartyoutubetv2.common.app.presenters.service;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Application;
import android.content.Context;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import org.robolectric.util.ReflectionHelpers;

import java.io.File;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class SidebarServiceJsonTest {
    private Context mContext;
    private File mFile;

    @Before
    public void setUp() {
        mContext = RuntimeEnvironment.getApplication();
        mFile = StoragePaths.settingsFile(mContext, "sidebar.json");
        //noinspection ResultOfMethodCallIgnored
        mFile.delete();
        resetSingleton();
        SidebarService.setNotificationsSectionHidden(false);
    }

    @After
    public void tearDown() {
        resetSingleton();
        //noinspection ResultOfMethodCallIgnored
        mFile.delete();
    }

    private static void resetSingleton() {
        ReflectionHelpers.setStaticField(SidebarService.class, "sInstance", null);
    }

    @Test
    public void defaultsPinDefaultSections() {
        SidebarService sidebar = SidebarService.instance(mContext);

        assertTrue(sidebar.isSectionPinned(MediaGroup.TYPE_HOME));
        assertTrue(sidebar.isSectionPinned(MediaGroup.TYPE_SETTINGS));
        assertEquals(MediaGroup.TYPE_HOME, sidebar.getBootSectionId());
        assertTrue(sidebar.isSettingsSectionEnabled());
    }

    @Test
    public void pinnedItemsAndBootSectionSurviveReload() {
        SidebarService first = SidebarService.instance(mContext);
        Video pinned = new Video();
        pinned.playlistId = "PL1";
        pinned.title = "My playlist";
        pinned.playlistParams = "params";
        pinned.channelId = "channel";
        pinned.cardImageUrl = "http://img";
        pinned.itemType = 3;
        first.addPinnedItem(pinned);
        first.setBootSectionId(MediaGroup.TYPE_SUBSCRIPTIONS);
        first.renameSection(MediaGroup.TYPE_HOME, "Start");

        resetSingleton();
        SidebarService restored = SidebarService.instance(mContext);

        assertEquals(MediaGroup.TYPE_SUBSCRIPTIONS, restored.getBootSectionId());
        assertTrue(restored.isSectionPinned(MediaGroup.TYPE_HOME));

        Video restoredPinned = null;
        Video restoredHome = null;
        for (Video item : restored.getPinnedItems()) {
            if ("PL1".equals(item.playlistId)) {
                restoredPinned = item;
            }
            if (item.sectionId == MediaGroup.TYPE_HOME) {
                restoredHome = item;
            }
        }

        assertNotNull(restoredPinned);
        assertEquals("My playlist", restoredPinned.title);
        assertEquals("params", restoredPinned.playlistParams);
        assertEquals("channel", restoredPinned.channelId);
        assertEquals("http://img", restoredPinned.cardImageUrl);
        assertNotNull(restoredHome);
        assertEquals("Start", restoredHome.title);
    }

    @Test
    public void brokenJsonFallsBackToDefaults() {
        JsonStore.write(mFile, "{ not json");

        SidebarService sidebar = SidebarService.instance(mContext);

        assertTrue(sidebar.isSectionPinned(MediaGroup.TYPE_HOME));
        assertEquals(MediaGroup.TYPE_HOME, sidebar.getBootSectionId());
    }
}
