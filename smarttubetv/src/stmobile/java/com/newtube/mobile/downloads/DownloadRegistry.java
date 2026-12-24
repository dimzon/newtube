package com.newtube.mobile.downloads;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.storage.JsonUtils;
import com.liskovsoft.sharedutils.storage.StoragePaths;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The process-wide list of downloads, persisted in the downloads SQLite registry
 * ({@code files/downloads/registry.db}, outside the backup).
 *
 * <p>Everything the Downloads screen and the notification show comes from here; the service
 * mutates items and calls {@link #notifyChanged}. Listeners are always called on the main
 * thread. Writes are coalesced onto a single background thread.
 *
 * <p>An item found DOWNLOADING or PROCESSING when the registry loads was interrupted by a
 * process death: it is marked failed-retryable, and its part files keep whatever was fetched
 * so a Retry resumes rather than restarts.
 */
public final class DownloadRegistry {
    private static final String TAG = DownloadRegistry.class.getSimpleName();

    public interface Listener {
        void onDownloadsChanged();
    }

    private static volatile DownloadRegistry sInstance;

    private final Context mContext;
    private final DownloadsDatabase mDatabase;
    private final List<DownloadItem> mItems = new ArrayList<>();
    private final List<Listener> mListeners = new CopyOnWriteArrayList<>();
    private final ExecutorService mWriter = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "newtube-downloads-registry");
        t.setDaemon(true);
        return t;
    });
    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final Runnable mNotify = this::dispatchChanged;
    private boolean mNotifyPending;

    public static DownloadRegistry instance(Context context) {
        if (sInstance == null) {
            synchronized (DownloadRegistry.class) {
                if (sInstance == null) {
                    sInstance = new DownloadRegistry(context.getApplicationContext());
                }
            }
        }
        return sInstance;
    }

    private DownloadRegistry(Context context) {
        mContext = context;
        mDatabase = new DownloadsDatabase(context);
        load();
    }

    public static File dir(Context context) {
        File dir = StoragePaths.downloadsDir(context);
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    /** Temporary parts live in the cache dir: the system may reclaim them, a Retry re-fetches. */
    public static File partsDir(Context context) {
        File dir = new File(context.getCacheDir(), "downloads");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    public synchronized List<DownloadItem> items() {
        return new ArrayList<>(mItems);
    }

    /** Newest first, the order the screen shows. */
    public synchronized List<DownloadItem> itemsNewestFirst() {
        List<DownloadItem> result = new ArrayList<>(mItems);
        java.util.Collections.reverse(result);
        return result;
    }

    @Nullable
    public synchronized DownloadItem find(String id) {
        for (DownloadItem item : mItems) {
            if (item.id.equals(id)) {
                return item;
            }
        }
        return null;
    }

    /** A finished download of this video, if any - so the picker can say "already downloaded". */
    @Nullable
    public synchronized DownloadItem findDone(String videoId, int kind) {
        for (DownloadItem item : mItems) {
            if (item.isDone() && item.videoId.equals(videoId) && item.kind == kind) {
                return item;
            }
        }
        return null;
    }

    /** The queued/running download of this video, if any - video file or audio track alike. */
    @Nullable
    public synchronized DownloadItem findActive(String videoId) {
        for (DownloadItem item : mItems) {
            if (item.isActive() && item.videoId.equals(videoId)) {
                return item;
            }
        }
        return null;
    }

    @Nullable
    public synchronized DownloadItem nextQueued() {
        for (DownloadItem item : mItems) {
            if (item.state == DownloadItem.STATE_QUEUED && !item.cancelRequested) {
                return item;
            }
        }
        return null;
    }

    public synchronized boolean hasActive() {
        for (DownloadItem item : mItems) {
            if (item.isActive()) {
                return true;
            }
        }
        return false;
    }

    public void add(DownloadItem item) {
        synchronized (this) {
            mItems.add(item);
        }
        notifyChanged();
    }

    public void remove(DownloadItem item) {
        synchronized (this) {
            mItems.remove(item);
        }
        notifyChanged();
    }

    public void addListener(Listener listener) {
        mListeners.add(listener);
    }

    public void removeListener(Listener listener) {
        mListeners.remove(listener);
    }

    /** Persists and tells listeners; safe from any thread, coalesced per main-loop turn. */
    public void notifyChanged() {
        persist();
        synchronized (mNotify) {
            if (mNotifyPending) {
                return;
            }
            mNotifyPending = true;
        }
        mMain.post(mNotify);
    }

    private void dispatchChanged() {
        synchronized (mNotify) {
            mNotifyPending = false;
        }
        for (Listener listener : mListeners) {
            listener.onDownloadsChanged();
        }
    }

    // ---------------------------------------------------------------------------------
    // Persistence
    // ---------------------------------------------------------------------------------

    private void load() {
        try {
            for (String json : mDatabase.loadAll()) {
                DownloadItem item = JsonUtils.fromJson(json, DownloadItem.class);
                if (item == null || item.id == null || item.videoId == null) {
                    continue;
                }
                if (item.state == DownloadItem.STATE_DOWNLOADING || item.state == DownloadItem.STATE_PROCESSING
                        || item.state == DownloadItem.STATE_QUEUED) {
                    // Interrupted by a process death: nothing is running it any more.
                    item.state = DownloadItem.STATE_FAILED;
                    item.error = null;
                }
                mItems.add(item);
            }
        } catch (RuntimeException e) {
            Log.e(TAG, "registry unreadable, starting empty: " + e);
        }
    }

    private void persist() {
        final List<String> ids = new ArrayList<>();
        final List<String> jsons = new ArrayList<>();
        synchronized (this) {
            try {
                for (DownloadItem item : mItems) {
                    ids.add(item.id);
                    jsons.add(JsonUtils.toJson(item));
                }
            } catch (RuntimeException e) {
                Log.e(TAG, "registry not persisted: " + e);
                return;
            }
        }

        mWriter.execute(() -> mDatabase.replaceAll(ids, jsons));
    }
}
