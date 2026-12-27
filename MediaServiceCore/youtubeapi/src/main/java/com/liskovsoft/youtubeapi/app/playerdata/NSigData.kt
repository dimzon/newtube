package com.liskovsoft.youtubeapi.app.playerdata

import androidx.annotation.Keep
import com.google.gson.annotations.Expose
import com.google.gson.annotations.SerializedName

import com.liskovsoft.sharedutils.helpers.Helpers

private const val DELIM: String = "%nsd%"

@Keep
internal data class NSigData(
    @field:Expose @field:SerializedName("nFuncPlayerUrl") val nFuncPlayerUrl: String,
    @field:Expose @field:SerializedName("nFuncParams") val nFuncParams: List<String>,
    @field:Expose @field:SerializedName("nFuncCode") val nFuncCode: String
) {
    private constructor() : this("", emptyList(), "")

    override fun toString(): String {
        return Helpers.merge(DELIM, nFuncPlayerUrl, nFuncParams, nFuncCode)
    }

    companion object {
        @JvmStatic
        fun fromString(spec: String?): NSigData? {
            if (spec == null)
                return null

            val split = Helpers.split(spec, DELIM)

            val nFuncPlayerUrl = Helpers.parseStr(split, 0) ?: return null
            val nFuncParams = Helpers.parseStrList(split, 1).ifEmpty { return null }
            val nFuncCode = Helpers.parseStr(split, 2) ?: return null

            return NSigData(nFuncPlayerUrl, nFuncParams, nFuncCode)
        }
    }
}

