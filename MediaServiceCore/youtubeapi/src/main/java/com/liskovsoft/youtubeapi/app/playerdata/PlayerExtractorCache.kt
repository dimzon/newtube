package com.liskovsoft.youtubeapi.app.playerdata

import androidx.annotation.Keep
import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName

import com.liskovsoft.sharedutils.helpers.Helpers

@Keep
internal data class PlayerExtractorCache(
    @field:Expose @field:SerializedName("playerUrl") val playerUrl: String?,
    @field:Expose @field:SerializedName("cpnCode") val cpnCode: String?,
    @field:Expose @field:SerializedName("signatureTimestamp") val signatureTimestamp: String?
) {
    private constructor() : this(null, null, null)

    override fun toString(): String {
        return Helpers.merge(FIELD_DELIM, playerUrl, cpnCode, signatureTimestamp)
    }

    companion object {
        private const val FIELD_DELIM = "%FIELD%"

        @JvmStatic
        fun fromString(data: String): PlayerExtractorCache {
            val split = Helpers.split(data, FIELD_DELIM)

            val playerUrl = Helpers.parseStr(split, 0)
            val cpnCode = Helpers.parseStr(split, 1)
            val signatureTimestamp = Helpers.parseStr(split, 2)

            return PlayerExtractorCache(playerUrl, cpnCode, signatureTimestamp)
        }
    }
}
