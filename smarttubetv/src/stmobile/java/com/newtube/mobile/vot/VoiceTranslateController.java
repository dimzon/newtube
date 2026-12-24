package com.newtube.mobile.vot;

import android.app.Activity;
import android.content.Context;
import android.os.SystemClock;

import androidx.annotation.Nullable;

import com.liskovsoft.mediaserviceinterfaces.data.MediaItemMetadata;
import com.liskovsoft.sharedutils.helpers.MessageHelpers;
import com.liskovsoft.sharedutils.mylogger.Log;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.BasePlayerController;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.manager.PlayerUI;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.VotData;
import com.liskovsoft.smartyoutubetv2.common.utils.Utils;
import com.liskovsoft.smartyoutubetv2.common.vot.VotAudioTrackHelper;
import com.liskovsoft.smartyoutubetv2.common.vot.VotAudioTrackHelper.TrackInfo;
import com.liskovsoft.smartyoutubetv2.common.vot.VotClient;
import com.liskovsoft.smartyoutubetv2.common.vot.VotConfig;
import com.liskovsoft.smartyoutubetv2.common.vot.VotErrorKind;
import com.liskovsoft.smartyoutubetv2.common.vot.VotException;
import com.liskovsoft.smartyoutubetv2.common.vot.VotLog;
import com.liskovsoft.smartyoutubetv2.common.vot.VotProgress;
import com.liskovsoft.smartyoutubetv2.tv.R;

import java.util.List;

import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.disposables.Disposable;

/**
 * Yandex voice-over translation for the phone player: button states, auto-translation, the
 * secondary media3 translation player kept in sync with the main player, ducking of the original
 * audio (constant or adaptive to translated speech) and the in-player mix sheet.
 *
 * <p>Ported from the MIT SmartTube VOT integration and extended for NewTube: error taxonomy,
 * real-ETA pending status, smooth/adaptive ducking and the phone sheet/dialog UI.</p>
 */
public class VoiceTranslateController extends BasePlayerController {
    private static final String TAG = VoiceTranslateController.class.getSimpleName();

    /** Extra button state (PlayerUI defines OFF=0, ON=1, DISABLED=-1). */
    public static final int BUTTON_PENDING = 2;

    public static final int STATE_OFF = 0;
    public static final int STATE_PENDING = 1;
    public static final int STATE_ACTIVE = 2;
    /** Playing the video's own YouTube Russian dub track instead of Yandex. */
    public static final int STATE_YOUTUBE_DUB = 3;

    private static final long SYNC_INTERVAL_MS = 250;
    private static final long SYNC_THRESHOLD_MS = 800;
    private static final long DUCK_TICK_MS = 50;
    private static final long SPEECH_HOLD_MS = 850;
    private static final long AUTO_TRANSLATE_RETRY_MS = 1000;
    private static final int AUTO_TRANSLATE_MAX_RETRIES = 20;

    private VotData mVotData;
    private VotClient mVotClient;
    @Nullable
    private TranslationAudioPlayer mTranslationPlayer;
    @Nullable
    private Disposable mTranslationDisposable;
    @Nullable
    private FormatItem mSavedAudioFormat;
    private boolean mUserArmed;
    private boolean mArmed;
    private int mState = STATE_OFF;
    private int mPendingEtaSec;
    private boolean mPendingToastShown;
    private int mLastEtaMin;
    @Nullable
    private String mPendingVideoUrl;
    @Nullable
    private String mCurrentVideoId;
    @Nullable
    private String mAutoAttemptedVideoId;
    @Nullable
    private String mAutoFailedVideoId;
    private int mAutoTranslateRetryCount;
    private float mCurrentMix = 1f;
    private long mSpeechUntilMs;
    private boolean mOwnTrackSwitch;

    private static volatile boolean sLogSinkInstalled;

    public VoiceTranslateController() {
        installLogSink();
    }

    private static void installLogSink() {
        if (sLogSinkInstalled) {
            return;
        }
        sLogSinkInstalled = true;
        VotLog.setSink((level, message) ->
                android.util.Log.d("NetPath", "vot [" + level + "] " + message));
    }

    private VotData votData() {
        if (mVotData == null) {
            mVotData = VotData.instance(getContext());
        }
        return mVotData;
    }

    private VotClient votClient() {
        if (mVotClient == null) {
            mVotClient = new VotClient();
        }
        return mVotClient;
    }

    // ---------------------------------------------------------------------------------------------
    // Timers
    // ---------------------------------------------------------------------------------------------

    private final Runnable mSyncRunnable = new Runnable() {
        @Override
        public void run() {
            if (mState == STATE_ACTIVE && mTranslationPlayer != null) {
                applyMixVolumes();
                syncTranslationPositionIfNeeded();
                Utils.removeCallbacks(this);
                Utils.postDelayed(this, SYNC_INTERVAL_MS);
            }
        }
    };

    private final Runnable mVolumeTick = new Runnable() {
        @Override
        public void run() {
            if (mState != STATE_ACTIVE || mTranslationPlayer == null || getPlayer() == null) {
                return;
            }
            PlaybackView player = getPlayer();
            if (player == null) {
                return;
            }
            VotData data = votData();
            long now = SystemClock.elapsedRealtime();
            boolean speech = player.isPlaying() && mTranslationPlayer.isReady()
                    && VotGainAudioProcessor.isSpeechRms(mTranslationPlayer.getSpeechRms());
            if (speech) {
                mSpeechUntilMs = now + SPEECH_HOLD_MS;
            }
            boolean shouldDuck = !data.isAdaptiveDuckingEnabled() || now < mSpeechUntilMs;
            float target = shouldDuck ? data.getOriginalVolumeMultiplier() : 1f;
            float step = target < mCurrentMix ? 0.45f : 0.083f;
            mCurrentMix += (target - mCurrentMix) * step;
            if (Math.abs(target - mCurrentMix) < 0.002f) {
                mCurrentMix = target;
            }
            // Keep the duck stage "on" for the whole translation so the debug log records only
            // the start and the stop; the ramped multiplier itself reaches 1.0 in speech gaps.
            player.setVoiceOverMix(true, mCurrentMix);
            Utils.removeCallbacks(this);
            Utils.postDelayed(this, DUCK_TICK_MS);
        }
    };

    private final Runnable mAutoTranslateRetryRunnable = this::maybeAutoStart;

    // ---------------------------------------------------------------------------------------------
    // Playback events
    // ---------------------------------------------------------------------------------------------

    @Override
    public void onNewVideo(Video item) {
        Utils.removeCallbacks(mAutoTranslateRetryRunnable);
        mAutoTranslateRetryCount = 0;
        cancelTranslationJob();
        releaseTranslationPlayer();
        restoreMainVolume();
        mSavedAudioFormat = null;
        mPendingToastShown = false;
        mLastEtaMin = 0;
        mPendingEtaSec = 0;
        mPendingVideoUrl = null;
        mAutoAttemptedVideoId = null;
        mAutoFailedVideoId = null;
        mCurrentVideoId = item != null ? item.videoId : null;
        mArmed = false;
        setState(STATE_OFF);
    }

    @Override
    public void onVideoLoaded(Video item) {
        maybeAutoStart();
    }

    @Override
    public void onMetadata(MediaItemMetadata metadata) {
        maybeAutoStart();
    }

    @Override
    public void onTrackChanged(FormatItem track) {
        if (track != null && track.getType() == FormatItem.TYPE_AUDIO) {
            maybeAutoStart();
        }
    }

    @Override
    public void onTrackSelected(FormatItem track) {
        if (mOwnTrackSwitch) {
            return;
        }
        if (track != null && track.getType() == FormatItem.TYPE_AUDIO) {
            if (mState != STATE_OFF) {
                Video video = getVideo();
                if (video != null && video.videoId != null) {
                    mAutoAttemptedVideoId = video.videoId;
                }
                stopTranslation(false, true);
            } else {
                maybeAutoStart();
            }
        }
    }

    @Override
    public void onPlay() {
        if (mState == STATE_ACTIVE && mTranslationPlayer != null) {
            mTranslationPlayer.resume();
            syncTranslationPositionIfNeeded();
        }
    }

    @Override
    public void onPause() {
        if (mState == STATE_ACTIVE && mTranslationPlayer != null) {
            mTranslationPlayer.pause();
        }
    }

    @Override
    public void onSeekEnd() {
        if (mState == STATE_ACTIVE && mTranslationPlayer != null && mTranslationPlayer.isReady()) {
            mTranslationPlayer.seekTo(getPlayer().getPositionMs());
            mCurrentMix = 1f;
        }
    }

    @Override
    public void onSpeedChanged(float speed) {
        if (mState == STATE_ACTIVE && mTranslationPlayer != null) {
            mTranslationPlayer.setPlaybackSpeed(speed);
        }
    }

    @Override
    public void onEngineReleased() {
        stopTranslation(false, true);
        mPendingVideoUrl = null;
        mAutoAttemptedVideoId = null;
        mAutoFailedVideoId = null;
    }

    @Override
    public void onTickle() {
        maybeAutoStart();
    }

    // ---------------------------------------------------------------------------------------------
    // UI actions
    // ---------------------------------------------------------------------------------------------

    @Override
    public void onButtonClicked(int buttonId, int buttonState) {
        if (buttonId != R.id.action_voice_translate) {
            return;
        }
        if (buttonState == PlayerUI.BUTTON_OFF) {
            armAndStart();
        } else {
            stopTranslation(true, true);
        }
    }

    @Override
    public void onButtonLongClicked(int buttonId, int buttonState) {
        if (buttonId == R.id.action_voice_translate) {
            showMixSheet();
        }
    }

    /** Called by the in-player sheet / settings page after a preference change. */
    public void onSettingsChanged() {
        applyMixVolumes();
        if (mState == STATE_OFF) {
            maybeAutoStart();
        }
    }

    private void showMixSheet() {
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        VotMixSheet.show(activity, this::onSettingsChanged);
    }

    /** Current state as a short label for the player's gear row. */
    public String stateSummary(Context context) {
        switch (mState) {
            case STATE_PENDING:
                if (mPendingEtaSec > 0) {
                    int minutes = Math.max(1, (mPendingEtaSec + 59) / 60);
                    return context.getString(R.string.vot_state_eta, minutes);
                }
                return context.getString(R.string.vot_state_pending);
            case STATE_ACTIVE:
                return context.getString(R.string.vot_state_on);
            case STATE_YOUTUBE_DUB:
                return context.getString(R.string.vot_state_dub);
            default:
                return context.getString(R.string.vot_state_off);
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Start / auto-start
    // ---------------------------------------------------------------------------------------------

    private void armAndStart() {
        if (getPlayer() == null || getVideo() == null) {
            showMessage(R.string.vot_error_no_video);
            return;
        }
        if (votData().isPreferYoutubeAutoDub() && tryApplyYoutubeAutoDub(true)) {
            mUserArmed = true;
            return;
        }
        TrackInfo info = resolveAudioInfo();
        if (VotAudioTrackHelper.isRussianOriginal(info)) {
            showMessage(R.string.vot_skip_russian);
            return;
        }
        mUserArmed = true;
        mArmed = true;
        startYandexTranslation();
    }

    private void maybeAutoStart() {
        PlaybackView player = getPlayer();
        Video video = getVideo();
        if (player == null || video == null || video.videoId == null) {
            return;
        }
        boolean auto = votData().isAutoTranslateEnabled();
        if (!auto && !mUserArmed) {
            return;
        }
        if (mState != STATE_OFF || mArmed) {
            return;
        }
        if (mTranslationDisposable != null && !mTranslationDisposable.isDisposed()) {
            return;
        }
        if (video.videoId.equals(mAutoFailedVideoId)) {
            return;
        }
        if (auto && !mUserArmed && video.videoId.equals(mAutoAttemptedVideoId)) {
            return;
        }
        boolean myAuto = auto && !mUserArmed;

        if (votData().isPreferYoutubeAutoDub() && tryApplyYoutubeAutoDub(false)) {
            if (myAuto) {
                mAutoAttemptedVideoId = video.videoId;
            }
            return;
        }

        TrackInfo info = resolveAudioInfo();
        if (info.langCode == null && info.acont == null) {
            if (mAutoTranslateRetryCount < AUTO_TRANSLATE_MAX_RETRIES) {
                mAutoTranslateRetryCount++;
                Utils.removeCallbacks(mAutoTranslateRetryRunnable);
                Utils.postDelayed(mAutoTranslateRetryRunnable, AUTO_TRANSLATE_RETRY_MS);
            } else if (auto && VotAudioTrackHelper.isMetadataPoorNonRussianAudio(getAudioFormats())) {
                startAuto(myAuto, video);
            }
            return;
        }
        Utils.removeCallbacks(mAutoTranslateRetryRunnable);
        mAutoTranslateRetryCount = 0;

        if (VotAudioTrackHelper.isRussianOriginal(info)) {
            if (mUserArmed) {
                mUserArmed = false;
                stopTranslation(true, true);
                showMessage(R.string.vot_skip_russian);
            }
            return;
        }
        if (!mUserArmed && !VotConfig.isSupportedSourceLang(info.langCode)) {
            Log.d(TAG, "auto skipped: language not supported by Yandex (%s)", info.langCode);
            return;
        }
        List<FormatItem> formats = getAudioFormats();
        if (VotAudioTrackHelper.shouldAutoStartLikeManual(info, formats)) {
            startAuto(myAuto, video);
        }
    }

    private void startAuto(boolean myAuto, Video video) {
        if (myAuto) {
            mAutoAttemptedVideoId = video.videoId;
        }
        mArmed = true;
        startYandexTranslation();
    }

    /** @return true when a YouTube Russian dub was applied (and Yandex must not run). */
    private boolean tryApplyYoutubeAutoDub(boolean showToast) {
        PlaybackView player = getPlayer();
        if (player == null) {
            return false;
        }
        FormatItem dub = VotAudioTrackHelper.findYoutubeRussianAutoDub(getAudioFormats());
        if (dub == null) {
            return false;
        }
        FormatItem current = player.getAudioFormat();
        if (!VotAudioTrackHelper.isSameFormat(current, dub)) {
            saveCurrentAudioFormatBeforeSwitch(dub);
            switchAudioFormat(dub);
        }
        cancelTranslationJob();
        releaseTranslationPlayer();
        restoreMainVolume();
        mArmed = false;
        setState(STATE_YOUTUBE_DUB);
        if (showToast) {
            showMessage(R.string.vot_using_youtube_dub);
        }
        return true;
    }

    private void startYandexTranslation() {
        PlaybackView player = getPlayer();
        Video video = getVideo();
        if (player == null || video == null || video.videoId == null) {
            showMessage(R.string.vot_error_no_video);
            mArmed = false;
            return;
        }
        ensureOriginalAudioForYandex();
        TrackInfo info = resolveAudioInfo();
        if (VotAudioTrackHelper.isRussianOriginal(info)) {
            mUserArmed = false;
            stopTranslation(true, true);
            showMessage(R.string.vot_skip_russian);
            return;
        }
        String videoUrl = "https://www.youtube.com/watch?v=" + video.videoId;
        if (mTranslationDisposable != null && !mTranslationDisposable.isDisposed()
                && videoUrl.equals(mPendingVideoUrl)) {
            return;
        }
        cancelTranslationJob();
        mPendingToastShown = false;
        mLastEtaMin = 0;
        mPendingEtaSec = 0;
        mPendingVideoUrl = videoUrl;
        setState(STATE_PENDING);

        long durationSec = Math.max(1, player.getDurationMs() / 1000);
        VotData data = votData();
        VotClient.Request request = new VotClient.Request(
                videoUrl,
                durationSec,
                video.getTitle() != null ? video.getTitle() : "",
                info.langCode,
                VotConfig.RESPONSE_LANG,
                data.isLivelyVoiceEnabled(),
                data.getOAuthToken(),
                new VotSabrAudioSource(video.videoId, info.langCode));
        mTranslationDisposable = votClient().observeTranslation(request)
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(this::onVotProgress, this::onVotError);
    }

    private void onVotProgress(VotProgress progress) {
        PlaybackView player = getPlayer();
        if (player == null || getVideo() == null) {
            return;
        }
        String currentUrl = "https://www.youtube.com/watch?v=" + getVideo().videoId;
        if (mPendingVideoUrl != null && !mPendingVideoUrl.equals(currentUrl)) {
            return;
        }
        if (!mArmed || mState == STATE_OFF) {
            return;
        }
        switch (progress.type) {
            case VotProgress.TYPE_WAITING:
                mPendingEtaSec = progress.remainingTimeSec;
                setState(STATE_PENDING);
                if (progress.status == com.liskovsoft.smartyoutubetv2.common.vot.VotTranslationResponse.STATUS_AUDIO_REQUESTED) {
                    if (!mPendingToastShown) {
                        mPendingToastShown = true;
                        showMessage(R.string.vot_uploading_audio);
                    }
                } else if (progress.remainingTimeSec > 0) {
                    int min = Math.max(1, (progress.remainingTimeSec + 59) / 60);
                    if (min != mLastEtaMin) {
                        mLastEtaMin = min;
                        showMessage(R.string.vot_pending_eta, min);
                    }
                } else if (!mPendingToastShown) {
                    mPendingToastShown = true;
                    showMessage(R.string.vot_pending_long);
                }
                break;
            case VotProgress.TYPE_READY:
                if (progress.audioUrl != null) {
                    playTranslation(progress.audioUrl);
                    showMessage(R.string.vot_enabled);
                }
                break;
            case VotProgress.TYPE_FAILED:
                handleTranslationError(progress.message, progress.errorKind);
                break;
            default:
                break;
        }
    }

    private void onVotError(Throwable e) {
        String msg = e != null ? e.getMessage() : null;
        VotErrorKind kind = e instanceof VotException ? ((VotException) e).getKind() : VotErrorKind.UNKNOWN;
        handleTranslationError(msg, kind);
    }

    // ---------------------------------------------------------------------------------------------
    // Translation player
    // ---------------------------------------------------------------------------------------------

    private void playTranslation(String audioUrl) {
        PlaybackView player = getPlayer();
        if (player == null) {
            return;
        }
        releaseTranslationPlayer();
        mCurrentMix = 1f;
        mSpeechUntilMs = 0;
        mTranslationPlayer = new TranslationAudioPlayer(getContext());
        mTranslationPlayer.setOnReadyListener(() -> {
            PlaybackView current = getPlayer();
            if (current != null && mTranslationPlayer != null) {
                mTranslationPlayer.seekTo(current.getPositionMs());
                applyMixVolumes();
                syncTranslationPositionIfNeeded();
            }
        });
        mTranslationPlayer.setOnErrorListener(message ->
                handleTranslationError(message, VotErrorKind.NETWORK));
        float speed = player.getSpeed();
        mTranslationPlayer.play(
                audioUrl,
                player.getPositionMs(),
                votData().getTranslationVolumeMultiplier(),
                speed > 0 ? speed : 1f);
        setState(STATE_ACTIVE);
        Utils.removeCallbacks(mSyncRunnable);
        Utils.removeCallbacks(mVolumeTick);
        Utils.postDelayed(mSyncRunnable, SYNC_INTERVAL_MS);
        Utils.postDelayed(mVolumeTick, DUCK_TICK_MS);
    }

    private void syncTranslationPositionIfNeeded() {
        if (mTranslationPlayer == null || getPlayer() == null || !mTranslationPlayer.isReady()) {
            return;
        }
        PlaybackView player = getPlayer();
        if (player.isPlaying()) {
            mTranslationPlayer.resume();
        } else {
            mTranslationPlayer.pause();
        }
        long mainPos = player.getPositionMs();
        long transPos = mTranslationPlayer.getPositionMs();
        if (Math.abs(mainPos - transPos) > SYNC_THRESHOLD_MS) {
            mTranslationPlayer.seekTo(mainPos);
        }
    }

    private void applyMixVolumes() {
        if (mState != STATE_ACTIVE || mTranslationPlayer == null) {
            return;
        }
        mTranslationPlayer.setVolume(votData().getTranslationVolumeMultiplier());
    }

    private void restoreMainVolume() {
        PlaybackView player = getPlayer();
        if (player != null) {
            player.setVoiceOverMix(false, 1f);
        }
        mCurrentMix = 1f;
        mSpeechUntilMs = 0;
    }

    private void cancelTranslationJob() {
        if (mTranslationDisposable != null && !mTranslationDisposable.isDisposed()) {
            mTranslationDisposable.dispose();
        }
        mTranslationDisposable = null;
    }

    private void releaseTranslationPlayer() {
        Utils.removeCallbacks(mSyncRunnable);
        Utils.removeCallbacks(mVolumeTick);
        if (mTranslationPlayer != null) {
            mTranslationPlayer.release();
            mTranslationPlayer = null;
        }
        mCurrentMix = 1f;
        mSpeechUntilMs = 0;
    }

    // ---------------------------------------------------------------------------------------------
    // Track selection
    // ---------------------------------------------------------------------------------------------

    private void ensureOriginalAudioForYandex() {
        PlaybackView player = getPlayer();
        if (player == null) {
            return;
        }
        TrackInfo current = resolveAudioInfo();
        if (VotAudioTrackHelper.isOriginalTrack(current) && !VotAudioTrackHelper.isYoutubeAutoDub(current)) {
            return;
        }
        FormatItem original = VotAudioTrackHelper.findBestOriginalForYandex(getAudioFormats());
        if (original == null) {
            return;
        }
        FormatItem active = player.getAudioFormat();
        if (!VotAudioTrackHelper.isSameFormat(active, original)) {
            saveCurrentAudioFormatBeforeSwitch(original);
            switchAudioFormat(original);
        }
    }

    private void switchAudioFormat(FormatItem format) {
        PlaybackView player = getPlayer();
        if (player == null) {
            return;
        }
        mOwnTrackSwitch = true;
        try {
            player.setFormat(format);
        } finally {
            mOwnTrackSwitch = false;
        }
    }

    private void saveCurrentAudioFormatBeforeSwitch(FormatItem target) {
        PlaybackView player = getPlayer();
        if (player == null || target == null || mSavedAudioFormat != null) {
            return;
        }
        FormatItem current = player.getAudioFormat();
        if (current != null && !VotAudioTrackHelper.isSameFormat(current, target)) {
            mSavedAudioFormat = current;
        }
    }

    private void restoreSavedAudioFormat() {
        FormatItem saved = mSavedAudioFormat;
        mSavedAudioFormat = null;
        if (saved != null && getPlayer() != null) {
            switchAudioFormat(saved);
        }
    }

    private TrackInfo resolveAudioInfo() {
        PlaybackView player = getPlayer();
        if (player == null) {
            return VotAudioTrackHelper.from(null);
        }
        List<FormatItem> formats = player.getAudioFormats();
        return VotAudioTrackHelper.resolveCurrent(player.getAudioFormat(), formats);
    }

    private List<FormatItem> getAudioFormats() {
        PlaybackView player = getPlayer();
        return player != null ? player.getAudioFormats() : null;
    }

    // ---------------------------------------------------------------------------------------------
    // State / errors
    // ---------------------------------------------------------------------------------------------

    private void stopTranslation(boolean restoreFormat, boolean clearArmed) {
        if (clearArmed) {
            mUserArmed = false;
        }
        mArmed = false;
        Utils.removeCallbacks(mAutoTranslateRetryRunnable);
        cancelTranslationJob();
        releaseTranslationPlayer();
        restoreMainVolume();
        if (restoreFormat) {
            restoreSavedAudioFormat();
        } else {
            mSavedAudioFormat = null;
        }
        setState(STATE_OFF);
        mPendingVideoUrl = null;
    }

    private void handleTranslationError(@Nullable String message, @Nullable VotErrorKind kind) {
        Log.e(TAG, "Translation error: %s (%s)", message, kind);
        boolean wasManual = mUserArmed;
        Video video = getVideo();
        boolean wasAuto = !wasManual && video != null && video.videoId != null;
        if (wasAuto) {
            mAutoFailedVideoId = video.videoId;
        }
        if (message != null && message.contains("YouTube auth required")) {
            showMessage(R.string.vot_youtube_auth_required);
        } else if (wasManual || (kind != null && kind != VotErrorKind.UNSUPPORTED)) {
            showMessage(messageResId(kind));
        }
        stopTranslation(true, true);
    }

    private static int messageResId(@Nullable VotErrorKind kind) {
        if (kind == null) {
            return R.string.vot_error_generic;
        }
        switch (kind) {
            case AUTH:
                return R.string.vot_error_auth_required;
            case RATE_LIMITED:
                return R.string.vot_error_rate_limited;
            case TIMEOUT:
                return R.string.vot_error_timeout;
            case UNSUPPORTED:
                return R.string.vot_error_unsupported;
            case NETWORK:
                return R.string.vot_error_network;
            case SERVER:
                return R.string.vot_error_server;
            default:
                return R.string.vot_error_generic;
        }
    }

    private void showMessage(int resId, Object... args) {
        Context context = getContext();
        if (context == null) {
            return;
        }
        if (args != null && args.length > 0) {
            MessageHelpers.showMessage(context, context.getString(resId, args));
        } else {
            MessageHelpers.showMessage(context, resId);
        }
    }

    private void setState(int state) {
        mState = state;
        PlaybackView player = getPlayer();
        if (player == null) {
            return;
        }
        int buttonState;
        switch (state) {
            case STATE_PENDING:
                buttonState = BUTTON_PENDING;
                break;
            case STATE_ACTIVE:
            case STATE_YOUTUBE_DUB:
                buttonState = PlayerUI.BUTTON_ON;
                break;
            default:
                buttonState = PlayerUI.BUTTON_OFF;
                break;
        }
        player.setButtonState(R.id.action_voice_translate, buttonState);
    }
}
