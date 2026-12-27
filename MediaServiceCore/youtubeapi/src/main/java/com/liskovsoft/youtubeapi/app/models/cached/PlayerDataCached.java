package com.liskovsoft.youtubeapi.app.models.cached;

import androidx.annotation.Keep;
import androidx.annotation.NonNull;

import com.google.gson.annotations.Expose;
import com.google.gson.annotations.SerializedName;

import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.youtubeapi.app.models.PlayerData;

@Keep
public class PlayerDataCached extends PlayerData {
    private static final String DELIM = "%pdc%";
    @Expose @SerializedName("playerUrl") private final String mPlayerUrl;
    @Expose @SerializedName("clientPlaybackNonceFunction") private final String mClientPlaybackNonceFunction;
    @Expose @SerializedName("rawClientPlaybackNonceFunction") private final String mRawClientPlaybackNonceFunction;
    @Expose @SerializedName("decipherFunction") private final String mDecipherFunction;
    @Expose @SerializedName("signatureTimestamp") private final String mSignatureTimestamp;

    private PlayerDataCached() {
        this(null, null, null, null, null);
    }

    public PlayerDataCached(String playerUrl,
                             String clientPlaybackNonceFunction,
                             String rawClientPlaybackNonceFunction,
                             String decipherFunction,
                             String signatureTimestamp) {
        mPlayerUrl = playerUrl;
        mClientPlaybackNonceFunction = clientPlaybackNonceFunction;
        mRawClientPlaybackNonceFunction = rawClientPlaybackNonceFunction;
        mDecipherFunction = decipherFunction;
        mSignatureTimestamp = signatureTimestamp;
    }

    public static PlayerDataCached fromString(String spec) {
        if (spec == null) {
            return null;
        }

        String[] split = Helpers.split(spec, DELIM);

        return new PlayerDataCached(
                Helpers.parseStr(split, 0),
                Helpers.parseStr(split, 1),
                Helpers.parseStr(split, 2),
                Helpers.parseStr(split, 3),
                Helpers.parseStr(split, 4));
    }

    public static PlayerDataCached from(String playerUrl, PlayerData playerData) {
        if (playerData == null) {
            return null;
        }

        return new PlayerDataCached(playerUrl,
                playerData.getClientPlaybackNonceFunction(),
                playerData.getRawClientPlaybackNonceFunction(),
                playerData.getDecipherFunction(),
                playerData.getSignatureTimestamp());
    }

    @NonNull
    @Override
    public String toString() {
        return Helpers.merge(DELIM, mPlayerUrl, mClientPlaybackNonceFunction, mRawClientPlaybackNonceFunction, mDecipherFunction, mSignatureTimestamp);
    }

    @Override
    public String getClientPlaybackNonceFunction() {
        return mClientPlaybackNonceFunction;
    }

    @Override
    public String getRawClientPlaybackNonceFunction() {
        return mRawClientPlaybackNonceFunction;
    }

    @Override
    public String getDecipherFunction() {
        return mDecipherFunction;
    }

    @Override
    public String getSignatureTimestamp() {
        return mSignatureTimestamp;
    }

    public String getPlayerUrl() {
        return mPlayerUrl;
    }

    public boolean validate() {
        return mClientPlaybackNonceFunction != null && mRawClientPlaybackNonceFunction != null && mDecipherFunction != null && mSignatureTimestamp != null;
    }
}
