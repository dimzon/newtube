package com.newtube.mobile.downloads;

import androidx.annotation.Keep;
import androidx.annotation.Nullable;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

import java.util.UUID;

/**
 * One entry of the Downloads list, persisted by {@link DownloadRegistry}.
 *
 * <p>The stream URLs are deliberately NOT persisted: googlevideo links expire after a few hours
 * and are bound to the network they were minted on. A job that outlives the process (or a Retry)
 * resolves the itags again from a fresh format info.
 */
@Keep
public final class DownloadItem {
    public static final int STATE_QUEUED = 0;
    public static final int STATE_DOWNLOADING = 1;
    public static final int STATE_PROCESSING = 2;
    public static final int STATE_DONE = 3;
    public static final int STATE_FAILED = 4;

    @Expose @SerializedName("id") public final String id;
    @Expose @SerializedName("videoId") public final String videoId;
    @Expose @SerializedName("title") public final String title;
    @Expose @SerializedName("author") @Nullable public final String author;
    @Expose @SerializedName("thumbUrl") @Nullable public final String thumbUrl;
    /** {@link DownloadOption#KIND_VIDEO} or {@link DownloadOption#KIND_AUDIO}. */
    @Expose @SerializedName("kind") public final int kind;
    @Expose @SerializedName("qualityLabel") @Nullable public final String qualityLabel;
    @Expose @SerializedName("videoItag") @Nullable public final String videoItag;
    @Expose @SerializedName("audioItag") @Nullable public final String audioItag;
    /**
     * Which language variant of {@link #audioItag} was picked ({@link DownloadOptions#audioTrackKey}):
     * every dub shares the itag, so a re-resolve must match this too, and a kept audio part is
     * only resumed when it belongs to the same track. Null = not recorded (items saved before
     * 1.15.1): those re-resolve to the original track and restart their audio part.
     */
    @Expose @SerializedName("audioTrack") @Nullable public volatile String audioTrack;
    @Expose @SerializedName("createdAt") public final long createdAt;

    @Expose @SerializedName("state") public volatile int state = STATE_QUEUED;
    @Expose @SerializedName("bytesDone") public volatile long bytesDone;
    @Expose @SerializedName("bytesTotal") public volatile long bytesTotal = -1;
    @Expose @SerializedName("outputUri") @Nullable public volatile String outputUri;
    @Expose @SerializedName("fileName") @Nullable public volatile String fileName;
    @Expose @SerializedName("thumbPath") @Nullable public volatile String thumbPath;
    @Expose @SerializedName("durationMs") public volatile long durationMs;
    /** Short, user-facing failure reason (already localized) or null. */
    @Expose @SerializedName("error") @Nullable public volatile String error;

    // Transient: the URLs of the enqueue moment, reused while they are fresh.
    @Nullable public transient volatile String videoUrl;
    @Nullable public transient volatile String audioUrl;
    public transient volatile long videoLength = -1;
    public transient volatile long audioLength = -1;
    public transient volatile boolean cancelRequested;

    public DownloadItem(String id, String videoId, String title, @Nullable String author,
                        @Nullable String thumbUrl, int kind, @Nullable String qualityLabel,
                        @Nullable String videoItag, @Nullable String audioItag, long createdAt) {
        this.id = id;
        this.videoId = videoId;
        this.title = title;
        this.author = author;
        this.thumbUrl = thumbUrl;
        this.kind = kind;
        this.qualityLabel = qualityLabel;
        this.videoItag = videoItag;
        this.audioItag = audioItag;
        this.createdAt = createdAt;
    }

    public static DownloadItem create(String videoId, String title, @Nullable String author,
                                      @Nullable String thumbUrl, DownloadOption option) {
        DownloadItem item = new DownloadItem(UUID.randomUUID().toString(), videoId, title, author, thumbUrl,
                option.kind, option.qualityLabel,
                option.video != null ? option.video.getITag() : null,
                option.audio != null ? option.audio.getITag() : null,
                System.currentTimeMillis());
        item.videoUrl = option.video != null ? option.video.getUrl() : null;
        item.audioUrl = option.audio != null ? option.audio.getUrl() : null;
        item.audioTrack = DownloadOptions.audioTrackKey(option.audio);
        item.videoLength = DownloadOptions.lengthOf(option.video);
        item.audioLength = DownloadOptions.lengthOf(option.audio);
        item.bytesTotal = option.totalBytes;
        return item;
    }

    public boolean isAudioOnly() {
        return kind == DownloadOption.KIND_AUDIO;
    }

    public boolean isActive() {
        return state == STATE_QUEUED || state == STATE_DOWNLOADING || state == STATE_PROCESSING;
    }

    public boolean isDone() {
        return state == STATE_DONE;
    }

    public boolean isFailed() {
        return state == STATE_FAILED;
    }

    /** 0..100, or -1 while the total is unknown. */
    public int progressPercent() {
        long total = bytesTotal;
        if (total <= 0) {
            return -1;
        }
        return (int) Math.min(100, bytesDone * 100 / total);
    }
}
