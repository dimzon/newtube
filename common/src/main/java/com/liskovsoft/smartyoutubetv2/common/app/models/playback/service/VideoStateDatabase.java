package com.liskovsoft.smartyoutubetv2.common.app.models.playback.service;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService.State;

import java.util.ArrayList;
import java.util.List;

/**
 * SQLite storage for the local watch history (resume positions, speed, per-video metadata).
 * The database is disposable local data: there is no migration of the old
 * app_prefs/state_updater_data files, and a schema version mismatch resets it.
 */
final class VideoStateDatabase extends SQLiteOpenHelper {
    static final String DB_NAME = "video_history.db";
    private static final int DB_VERSION = 1;

    private static final String TABLE_STATES = "video_states";
    private static final String TABLE_META = "history_meta";

    private static final String COL_PROFILE = "profile";
    private static final String COL_ORD = "ord";
    private static final String COL_IDENTITY = "identity";
    private static final String COL_VIDEO_ID = "video_id";
    private static final String COL_TITLE = "title";
    private static final String COL_SECOND_TITLE = "second_title";
    private static final String COL_METADATA_TITLE = "metadata_title";
    private static final String COL_METADATA_SECOND_TITLE = "metadata_second_title";
    private static final String COL_CHANNEL_ID = "channel_id";
    private static final String COL_PLAYLIST_ID = "playlist_id";
    private static final String COL_PLAYLIST_PARAMS = "playlist_params";
    private static final String COL_RELOAD_PAGE_KEY = "reload_page_key";
    private static final String COL_CARD_IMAGE_URL = "card_image_url";
    private static final String COL_BG_IMAGE_URL = "bg_image_url";
    private static final String COL_PREVIEW_URL = "preview_url";
    private static final String COL_BADGE = "badge";
    private static final String COL_ITEM_TYPE = "item_type";
    private static final String COL_SECTION_ID = "section_id";
    private static final String COL_CHANNEL_GROUP_ID = "channel_group_id";
    private static final String COL_SEARCH_QUERY = "search_query";
    private static final String COL_CATEGORY = "category";
    private static final String COL_VIDEO_REF_ID = "video_ref_id";
    private static final String COL_IS_LIVE = "is_live";
    private static final String COL_POSITION_MS = "position_ms";
    private static final String COL_DURATION_MS = "duration_ms";
    private static final String COL_SPEED = "speed";
    private static final String COL_TIMESTAMP = "timestamp";

    private static final String COL_BROKEN = "is_history_broken";

    private static final String[] STATE_COLUMNS = {
            COL_VIDEO_REF_ID,
            COL_CATEGORY,
            COL_TITLE,
            COL_VIDEO_ID,
            COL_PLAYLIST_ID,
            COL_CHANNEL_ID,
            COL_BG_IMAGE_URL,
            COL_CARD_IMAGE_URL,
            COL_PLAYLIST_PARAMS,
            COL_SECTION_ID,
            COL_RELOAD_PAGE_KEY,
            COL_ITEM_TYPE,
            COL_SECOND_TITLE,
            COL_PREVIEW_URL,
            COL_METADATA_TITLE,
            COL_METADATA_SECOND_TITLE,
            COL_BADGE,
            COL_IS_LIVE,
            COL_CHANNEL_GROUP_ID,
            COL_SEARCH_QUERY,
            COL_POSITION_MS,
            COL_DURATION_MS,
            COL_SPEED,
            COL_TIMESTAMP
    };

    VideoStateDatabase(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE_STATES + " ("
                + COL_PROFILE + " TEXT NOT NULL, "
                + COL_ORD + " INTEGER NOT NULL, "
                + COL_IDENTITY + " TEXT NOT NULL, "
                + COL_VIDEO_REF_ID + " INTEGER NOT NULL, "
                + COL_CATEGORY + " TEXT, "
                + COL_TITLE + " TEXT, "
                + COL_VIDEO_ID + " TEXT, "
                + COL_PLAYLIST_ID + " TEXT, "
                + COL_CHANNEL_ID + " TEXT, "
                + COL_BG_IMAGE_URL + " TEXT, "
                + COL_CARD_IMAGE_URL + " TEXT, "
                + COL_PLAYLIST_PARAMS + " TEXT, "
                + COL_SECTION_ID + " INTEGER NOT NULL, "
                + COL_RELOAD_PAGE_KEY + " TEXT, "
                + COL_ITEM_TYPE + " INTEGER NOT NULL, "
                + COL_SECOND_TITLE + " TEXT, "
                + COL_PREVIEW_URL + " TEXT, "
                + COL_METADATA_TITLE + " TEXT, "
                + COL_METADATA_SECOND_TITLE + " TEXT, "
                + COL_BADGE + " TEXT, "
                + COL_IS_LIVE + " INTEGER NOT NULL, "
                + COL_CHANNEL_GROUP_ID + " TEXT, "
                + COL_SEARCH_QUERY + " TEXT, "
                + COL_POSITION_MS + " INTEGER NOT NULL, "
                + COL_DURATION_MS + " INTEGER NOT NULL, "
                + COL_SPEED + " REAL NOT NULL, "
                + COL_TIMESTAMP + " INTEGER NOT NULL, "
                + "PRIMARY KEY (" + COL_PROFILE + ", " + COL_IDENTITY + "))");

        db.execSQL("CREATE TABLE " + TABLE_META + " ("
                + COL_PROFILE + " TEXT PRIMARY KEY NOT NULL, "
                + COL_BROKEN + " INTEGER NOT NULL)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // No migrations: local watch history is disposable.
        dropAndRecreate(db);
    }

    @Override
    public void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        dropAndRecreate(db);
    }

    private void dropAndRecreate(SQLiteDatabase db) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_STATES);
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_META);
        onCreate(db);
    }

    synchronized List<State> loadStates(String profile) {
        List<State> states = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor c = db.query(TABLE_STATES, STATE_COLUMNS, COL_PROFILE + "=?",
                new String[]{profile}, null, null, COL_ORD + " ASC")) {
            while (c.moveToNext()) {
                long positionMs = c.getLong(20);
                long durationMs = c.getLong(21);
                float speed = c.getFloat(22);
                long timestamp = c.getLong(23);

                Video video = readVideo(c);
                // Matches the old State.from restore: progress comes from the saved position.
                video.percentWatched = (positionMs * 100f) / durationMs;

                states.add(new State(video, positionMs, durationMs, speed, timestamp));
            }
        }

        return states;
    }

    private static Video readVideo(Cursor c) {
        Video video = new Video();
        video.id = c.getInt(0);
        video.category = c.getString(1);
        video.title = c.getString(2);
        video.videoId = c.getString(3);
        video.playlistId = c.getString(4);
        video.channelId = c.getString(5);
        video.bgImageUrl = c.getString(6);
        video.cardImageUrl = c.getString(7);
        video.playlistParams = c.getString(8);
        video.sectionId = c.getInt(9);
        video.reloadPageKey = c.getString(10);
        video.itemType = c.getInt(11);
        video.secondTitle = c.getString(12);
        video.previewUrl = c.getString(13);
        video.setMetadataTitle(c.getString(14));
        video.setMetadataSecondTitle(c.getString(15));
        video.badge = c.getString(16);
        video.isLive = c.getInt(17) != 0;
        video.channelGroupId = c.getString(18);
        video.searchQuery = c.getString(19);
        return video;
    }

    synchronized boolean loadHistoryBroken(String profile) {
        SQLiteDatabase db = getReadableDatabase();

        try (Cursor c = db.query(TABLE_META, new String[]{COL_BROKEN}, COL_PROFILE + "=?",
                new String[]{profile}, null, null, null)) {
            return c.moveToFirst() && c.getInt(0) != 0;
        }
    }

    synchronized void save(String profile, List<State> states, boolean historyBroken) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete(TABLE_STATES, COL_PROFILE + "=?", new String[]{profile});

            ContentValues values = new ContentValues();
            int ord = 0;
            for (State state : states) {
                if (state == null || state.video == null) {
                    continue;
                }

                values.clear();
                values.put(COL_PROFILE, profile);
                values.put(COL_ORD, ord++);
                values.put(COL_IDENTITY, identityOf(state.video));
                writeVideo(values, state.video);
                values.put(COL_POSITION_MS, state.positionMs);
                values.put(COL_DURATION_MS, state.durationMs);
                values.put(COL_SPEED, state.speed);
                values.put(COL_TIMESTAMP, state.timestamp);

                db.insertWithOnConflict(TABLE_STATES, null, values, SQLiteDatabase.CONFLICT_REPLACE);
            }

            ContentValues meta = new ContentValues();
            meta.put(COL_PROFILE, profile);
            meta.put(COL_BROKEN, historyBroken ? 1 : 0);
            db.insertWithOnConflict(TABLE_META, null, meta, SQLiteDatabase.CONFLICT_REPLACE);

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void writeVideo(ContentValues values, Video video) {
        values.put(COL_VIDEO_REF_ID, video.id);
        values.put(COL_CATEGORY, video.category);
        values.put(COL_TITLE, video.title);
        values.put(COL_VIDEO_ID, video.videoId);
        values.put(COL_PLAYLIST_ID, video.playlistId);
        values.put(COL_CHANNEL_ID, video.channelId);
        values.put(COL_BG_IMAGE_URL, video.bgImageUrl);
        values.put(COL_CARD_IMAGE_URL, video.cardImageUrl);
        values.put(COL_PLAYLIST_PARAMS, video.playlistParams);
        values.put(COL_SECTION_ID, video.sectionId);
        values.put(COL_RELOAD_PAGE_KEY, video.getReloadPageKey());
        values.put(COL_ITEM_TYPE, video.itemType);
        values.put(COL_SECOND_TITLE, charSequenceToString(video.secondTitle));
        values.put(COL_PREVIEW_URL, video.previewUrl);
        values.put(COL_METADATA_TITLE, video.getMetadataTitle());
        values.put(COL_METADATA_SECOND_TITLE, charSequenceToString(video.getMetadataSecondTitle()));
        values.put(COL_BADGE, video.badge);
        values.put(COL_IS_LIVE, video.isLive ? 1 : 0);
        values.put(COL_CHANNEL_GROUP_ID, video.channelGroupId);
        values.put(COL_SEARCH_QUERY, video.searchQuery);
    }

    @Nullable
    private static String charSequenceToString(@Nullable CharSequence value) {
        return value != null ? value.toString() : null;
    }

    /** Same identity as {@link State#equals}: Video.hashCode plus the isMix bit. */
    private static String identityOf(Video video) {
        long hash = ((long) video.hashCode() << 1) | (video.isMix() ? 1 : 0);
        return Long.toString(hash);
    }
}
