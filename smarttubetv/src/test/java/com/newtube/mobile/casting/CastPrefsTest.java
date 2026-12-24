package com.newtube.mobile.casting;

import android.app.Application;
import android.content.Context;
import com.liskovsoft.mediaserviceinterfaces.data.CastScreen;
import com.liskovsoft.sharedutils.storage.JsonStore;
import com.liskovsoft.sharedutils.storage.StoragePaths;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.ConscryptMode;
import java.io.File;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE, application = Application.class)
@ConscryptMode(ConscryptMode.Mode.OFF)
public class CastPrefsTest {
    private Context context;
    private File castFile;

    @Before public void setUp() {
        context = RuntimeEnvironment.getApplication();
        castFile = StoragePaths.settingsFile(context, "cast.json");
        //noinspection ResultOfMethodCallIgnored
        castFile.delete();
    }

    @Test public void pairedScreenWithoutReceiverAppIsUnknown() {
        JsonStore.write(castFile,
                "{\"screens\":[{\"screenId\":\"legacy\",\"name\":\"SmartTube\"}]}");
        CastTarget target = CastPrefs.getPairedTargets(context).get(0);
        assertEquals("legacy", target.getScreen().getScreenId());
        assertEquals(CastTarget.ReceiverApp.UNKNOWN, target.getReceiverApp());
        assertFalse(target.isAdFree());
    }

    @Test public void youtubePairingAndNameRefreshDoNotOverwriteSmarttubeIdentity() {
        CastPrefs.addPairedScreen(context, new CastScreen("smart", "TV"), CastTarget.ReceiverApp.SMARTTUBE);
        CastPrefs.addPairedScreen(context, new CastScreen("yt", "TV"), CastTarget.ReceiverApp.YOUTUBE);
        CastPrefs.addPairedScreen(context, new CastScreen("smart", "Renamed"));
        assertEquals(2, CastPrefs.getPairedTargets(context).size());
        CastTarget smart = CastPrefs.getPairedTargets(context).get(1);
        assertTrue(smart.isAdFree());
        assertEquals("Renamed", smart.getName());
    }

    @Test public void removingAPairingRemovesItsAppIdentityToo() {
        CastPrefs.addPairedScreen(context, new CastScreen("id", "TV"), CastTarget.ReceiverApp.SMARTTUBE);
        CastPrefs.removePairedScreen(context, "id");
        CastPrefs.addPairedScreen(context, new CastScreen("id", "TV"));
        assertEquals(CastTarget.ReceiverApp.UNKNOWN, CastPrefs.getPairedTargets(context).get(0).getReceiverApp());
    }

    @Test public void brokenJsonStartsEmpty() {
        JsonStore.write(castFile, "{ not json");
        assertTrue(CastPrefs.getPairedScreens(context).isEmpty());
    }
}
