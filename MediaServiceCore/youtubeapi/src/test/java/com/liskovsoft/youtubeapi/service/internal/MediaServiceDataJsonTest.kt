package com.liskovsoft.youtubeapi.service.internal

import com.liskovsoft.sharedutils.storage.JsonUtils
import com.liskovsoft.youtubeapi.app.models.cached.AppInfoCached
import com.liskovsoft.youtubeapi.app.models.cached.ClientDataCached
import com.liskovsoft.youtubeapi.app.models.cached.PlayerDataCached
import com.liskovsoft.youtubeapi.app.playerdata.NSigData
import com.liskovsoft.youtubeapi.app.playerdata.PlayerExtractorCache
import com.liskovsoft.youtubeapi.app.potokencloud.PoTokenResponse
import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** Gson round-trips for media_service.json (previously positional %aic%/%pdc%/... blobs). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE, application = Application::class)
@ConscryptMode(ConscryptMode.Mode.OFF)
class MediaServiceDataJsonTest {
    @Test
    fun cachedModelsRoundTripThroughJson() {
        val info = JsonUtils.fromJson(
            "{\"playerUrl\":\"p\",\"clientUrl\":\"c\",\"visitorData\":\"v\",\"timestampMs\":123}",
            AppInfoCached::class.java
        )
        assertEquals("p", info.playerUrl)
        assertEquals("c", info.clientUrl)
        assertEquals("v", info.visitorData)
        assertEquals(123L, info.timestampMs)
        assertTrue(info.validate())

        val client = JsonUtils.fromJson(
            "{\"clientId\":\"id\",\"clientSecret\":\"secret\",\"clientUrl\":\"url\"}",
            ClientDataCached::class.java
        )
        assertEquals("id", client.clientId)
        assertEquals("secret", client.clientSecret)
        assertEquals("url", client.clientUrl)
        assertTrue(client.validate())

        val player = JsonUtils.fromJson(
            "{\"playerUrl\":\"p\",\"clientPlaybackNonceFunction\":\"cpn\",\"rawClientPlaybackNonceFunction\":\"raw\",\"decipherFunction\":\"dec\",\"signatureTimestamp\":\"42\"}",
            PlayerDataCached::class.java
        )
        assertEquals("p", player.playerUrl)
        assertEquals("cpn", player.clientPlaybackNonceFunction)
        assertEquals("raw", player.rawClientPlaybackNonceFunction)
        assertEquals("dec", player.decipherFunction)
        assertEquals("42", player.signatureTimestamp)
        assertTrue(player.validate())

        val nSig = JsonUtils.fromJson(
            "{\"nFuncPlayerUrl\":\"url\",\"nFuncParams\":[\"a\",\"b\"],\"nFuncCode\":\"code\"}",
            NSigData::class.java
        )
        assertEquals("url", nSig.nFuncPlayerUrl)
        assertEquals(listOf("a", "b"), nSig.nFuncParams)
        assertEquals("code", nSig.nFuncCode)

        val extractor = JsonUtils.fromJson(
            "{\"playerUrl\":\"p\",\"cpnCode\":\"cpn\",\"signatureTimestamp\":\"42\"}",
            PlayerExtractorCache::class.java
        )
        assertEquals("p", extractor.playerUrl)
        assertEquals("cpn", extractor.cpnCode)
        assertEquals("42", extractor.signatureTimestamp)

        val token = JsonUtils.fromJson(
            "{\"visitorData\":\"v\",\"placeholderPoToken\":\"ph\",\"poToken\":\"pot\",\"mintRefreshDate\":\"date\",\"timestamp\":99}",
            PoTokenResponse::class.java
        )
        assertEquals("v", token.visitorData)
        assertEquals("ph", token.placeholderPoToken)
        assertEquals("pot", token.poToken)
        assertEquals("date", token.mintRefreshDate)
        assertEquals(99L, token.timestamp)
    }

    @Test
    fun mediaServiceDataPersistsExposedFields() {
        val data = MediaServiceData.instance()
        data.setScreenId("screen")
        data.setDeviceId("device")
        data.setVideoInfoType(7)
        data.setVisitorCookie("cookie")
        data.setMoreSubtitlesUnlocked(true)
        data.setLegacyUIEnabled(true)
        data.setPoToken(JsonUtils.fromJson(
            "{\"visitorData\":\"v\",\"placeholderPoToken\":\"ph\",\"poToken\":\"token\",\"mintRefreshDate\":\"date\",\"timestamp\":123}",
            PoTokenResponse::class.java
        ))
        data.setAppInfo(JsonUtils.fromJson(
            "{\"playerUrl\":\"p\",\"clientUrl\":\"c\",\"visitorData\":\"v\",\"timestampMs\":456}",
            AppInfoCached::class.java
        ))
        data.setClientData(JsonUtils.fromJson(
            "{\"clientId\":\"id\",\"clientSecret\":\"secret\",\"clientUrl\":\"url\"}",
            ClientDataCached::class.java
        ))
        data.setPlayerExtractorData(
            JsonUtils.fromJson(
                "{\"nFuncPlayerUrl\":\"url\",\"nFuncParams\":[\"one\"],\"nFuncCode\":\"code\"}",
                NSigData::class.java
            ),
            JsonUtils.fromJson(
                "{\"nFuncPlayerUrl\":\"url2\",\"nFuncParams\":[\"x\"],\"nFuncCode\":\"code2\"}",
                NSigData::class.java
            ),
            JsonUtils.fromJson(
                "{\"playerUrl\":\"p\",\"clientPlaybackNonceFunction\":\"cpn\",\"rawClientPlaybackNonceFunction\":\"raw\",\"decipherFunction\":\"dec\",\"signatureTimestamp\":\"42\"}",
                PlayerDataCached::class.java
            )
        )
        data.setPlayerExtractorCache(JsonUtils.fromJson(
            "{\"playerUrl\":\"p\",\"cpnCode\":\"cpn\",\"signatureTimestamp\":\"42\"}",
            PlayerExtractorCache::class.java
        ))

        val json = JsonUtils.toJson(data)
        assertTrue(json, json.contains("\"screenId\":\"screen\""))
        assertTrue(json, json.contains("\"visitorData\":\"v\""))
        assertTrue(json, json.contains("\"poToken\":\"token\""))
        assertTrue(json, json.contains("\"nFuncCode\":\"code\""))

        val restored = JsonUtils.fromJson(json, MediaServiceData::class.java)
        assertNotNull(restored)
        assertEquals("screen", restored.screenId)
        assertEquals("device", restored.deviceId)
        assertEquals(7, restored.videoInfoType)
        assertEquals("cookie", restored.visitorCookie)
        assertTrue(restored.isMoreSubtitlesUnlocked)
        assertTrue(restored.isLegacyUIEnabled)
        assertEquals("token", restored.poToken.poToken)
        assertEquals("v", restored.appInfo.visitorData)
        assertEquals("id", restored.clientData.clientId)
        assertEquals("cpn", restored.playerExtractorCache!!.cpnCode)
        val extractorData = restored.playerExtractorData
        assertEquals("code", extractorData.first!!.nFuncCode)
        assertEquals("code2", extractorData.second!!.nFuncCode)
        assertEquals("dec", extractorData.third!!.decipherFunction)
    }

    @Test
    fun youtubeAccountRoundTripsThroughJson() {
        val account = JsonUtils.fromJson(
            "{\"id\":3,\"name\":\"Name\",\"email\":\"e@x\",\"imageUrl\":\"img\",\"selected\":true,\"refreshToken\":\"refresh\",\"hasChannel\":true,\"pageIdToken\":\"page\",\"channelName\":\"Chan\"}",
            com.liskovsoft.googlecommon.service.oauth.YouTubeAccount::class.java
        )
        val json = JsonUtils.toJson(account)
        assertTrue(json.contains("\"refreshToken\":\"refresh\""))
        assertTrue(json.contains("\"pageIdToken\":\"page\""))
        val restored = JsonUtils.fromJson(json, com.liskovsoft.googlecommon.service.oauth.YouTubeAccount::class.java)
        assertEquals(3, restored.id)
        assertEquals("Name", restored.name)
        assertEquals("e@x", restored.email)
        assertEquals("img", restored.avatarImageUrl)
        assertTrue(restored.isSelected)
        assertEquals("refresh", restored.refreshToken)
        assertTrue(restored.hasChannel())
        assertEquals("page", restored.pageIdToken)
        assertEquals("Chan", restored.channelName)
    }
}
