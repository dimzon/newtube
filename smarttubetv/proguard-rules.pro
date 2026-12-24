# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in /usr/local/google/home/cartland/android-sdk/tools/proguard/proguard-android.txt
# You can edit the include path and properties by changing the build.gradle file.
#
# R8 release rules (minifyEnabled true). Keep the comments close to each block:
# reflection targets in this app cannot be discovered by R8's static analysis.

# Begin Enable minification

# Keep line numbers for crash reports; keep attributes read by Gson/Retrofit and
# our JsonPath/RegExp adapters.
-keepattributes SourceFile,LineNumberTable
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

# ---------------------------------------------------------------------------
# JSON / DTO models (Gson, Retrofit converter, custom JsonPath/RegExp adapters)
# ---------------------------------------------------------------------------
# Gson/Retrofit consumer rules keep interfaces and TypeTokens, but our model
# classes have no @SerializedName annotations: preserve their fields, names
# and constructors by package. New DTOs must live in one of these packages or
# carry @Keep + @SerializedName (see CLAUDE.md / AGENTS.md).
-keep class com.liskovsoft.googlecommon.common.models.** { *; }
-keep class com.liskovsoft.googlecommon.common.constants.data.** { *; }
-keep class com.liskovsoft.googlecommon.common.api.** { *; }
-keep class com.liskovsoft.googleapi.drive3.data.** { *; }
-keep class com.liskovsoft.googleapi.youtubedata3.data.** { *; }

-keep class com.liskovsoft.youtubeapi.**.models.** { *; }
-keep class com.liskovsoft.youtubeapi.models.** { *; }
-keep class com.liskovsoft.youtubeapi.**.gen.** { *; }
-keep class com.liskovsoft.youtubeapi.**.data.** { *; }
-keep class com.liskovsoft.youtubeapi.**.result.** { *; }
-keep class com.liskovsoft.youtubeapi.app.potokencloud.** { *; }
-keep class com.liskovsoft.youtubeapi.app.potokencloud2.** { *; }

# Models outside the package patterns above.
-keep class com.liskovsoft.youtubeapi.innertube.ytcfg.YtCfgResult { *; }
-keep class com.liskovsoft.youtubeapi.app.nsigsolver.runtime.SolverOutput { *; }
-keep class com.liskovsoft.youtubeapi.app.nsigsolver.runtime.ResponseData { *; }
-keep class com.liskovsoft.youtubeapi.utils.ChannelId { *; }
# Gson-persisted settings / models (fields carry @Expose + @SerializedName, classes @Keep).
-keep class com.liskovsoft.smartyoutubetv2.common.prefs.** { *; }
-keep class com.liskovsoft.smartyoutubetv2.common.app.presenters.service.SidebarService { *; }
-keep class com.liskovsoft.smartyoutubetv2.common.app.models.data.Video { *; }
-keep class com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem { *; }
-keep class com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.ExoFormatItem { *; }
-keep class com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItemAdapter { *; }
-keep class com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers.SponsorBlockController$SegmentAction { *; }
-keepclassmembers class * extends com.google.gson.TypeAdapter { *; }

# Storage infrastructure / secure JSON envelope.
-keep class com.liskovsoft.sharedutils.storage.** { *; }
-keep class com.liskovsoft.sharedutils.prefs.GlobalPreferences { *; }

# Accounts / service caches persisted as JSON.
-keep class com.liskovsoft.youtubeapi.channelgroups.models.** { *; }
-keep class com.liskovsoft.youtubeapi.service.internal.MediaServiceData { *; }
-keep class com.liskovsoft.youtubeapi.service.YouTubeSignInService$AuthTokenState { *; }
-keep class com.liskovsoft.youtubeapi.app.models.cached.** { *; }
-keep class com.liskovsoft.youtubeapi.app.playerdata.NSigData { *; }
-keep class com.liskovsoft.youtubeapi.app.playerdata.PlayerExtractorCache { *; }
-keep class com.liskovsoft.youtubeapi.app.potokencloud.PoTokenResponse { *; }
-keep class com.liskovsoft.googlecommon.service.oauth.YouTubeAccount { *; }
-keep class com.liskovsoft.googleapi.oauth2.impl.GoogleAccount { *; }

# Mobile JSON settings / downloads.
-keep class com.newtube.mobile.ui.common.ThemeMode$* { *; }
-keep class com.newtube.mobile.ui.common.FontMode$* { *; }
-keep class com.newtube.mobile.ui.playback.PlayerGesturePrefs$* { *; }
-keep class com.newtube.mobile.player.SabrSourcePreference$* { *; }
-keep class com.newtube.mobile.casting.CastPrefs$* { *; }
-keep class com.newtube.mobile.downloads.DownloadItem { *; }

# JsonPathTypeAdapter / RegExpTypeAdapter read field annotations reflectively.
# Model packages above are already kept; this protects annotated fields in any
# future DTO added outside them.
-keepclassmembers class * {
    @com.liskovsoft.googlecommon.common.converters.jsonpath.JsonPath <fields>;
    @com.liskovsoft.googlecommon.common.converters.regexp.RegExp <fields>;
    @com.liskovsoft.googlecommon.common.converters.FieldNullable <fields>;
}

# ---------------------------------------------------------------------------
# Reflection over library internals / platform entry points
# ---------------------------------------------------------------------------
# LiveDashManifestParser uses Helpers.getField/setField on Media3 DASH manifest
# classes (field names are part of the reflection contract with media3 1.10.1).
-keepclassmembers class androidx.media3.exoplayer.dash.manifest.DashManifest { <fields>; }
-keepclassmembers class androidx.media3.exoplayer.dash.manifest.Period { <fields>; }
-keepclassmembers class androidx.media3.exoplayer.dash.manifest.Representation { <fields>; }
-keepclassmembers class androidx.media3.exoplayer.dash.manifest.Representation$MultiSegmentRepresentation { <fields>; }
-keepclassmembers class androidx.media3.exoplayer.dash.manifest.SegmentBase { <fields>; }
-keepclassmembers class androidx.media3.exoplayer.dash.manifest.SegmentBase$MultiSegmentBase { <fields>; }
-keepclassmembers class androidx.media3.exoplayer.dash.manifest.SegmentBase$SegmentList { <fields>; }
-keepclassmembers class androidx.media3.exoplayer.dash.manifest.SegmentBase$SegmentTimelineElement { <fields>; }

# HapticSwipeRefreshLayout reads SwipeRefreshLayout private drag state.
-keepclassmembers class androidx.swiperefreshlayout.widget.SwipeRefreshLayout { <fields>; }

# filepicker-lib FilePickerActivity reads Toolbar title views by field name.
-keepclassmembers class androidx.appcompat.widget.Toolbar { <fields>; }

# PoTokenWebView* expose JavaScript bridges via WebView.addJavascriptInterface.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# RetrofitOkHttpHelper.brotliStream loads this class by name (debug logging path).
-keep class org.brotli.dec.BrotliInputStream { *; }

# Utils.restartTheApp resolves the bootstrap activity by class name.
-keep class com.liskovsoft.smartyoutubetv2.tv.ui.main.SplashActivity { *; }

# R8 enum unboxing drops constant-specific toString() overrides: in the
# minified build Separator.AMPERSAND.toString() folded to "AMPERSAND", so
# PARSE_PARAMETER_SEPARATORS became "AMPERSANDSEMICOLON" and every query lookup
# (IntentExtractor, stream URLs) failed. Keep the enum + its constant bodies.
-keep class com.liskovsoft.sharedutils.querystringparser.UrlEncodedQueryStringBase$Separator* { *; }

# Legacy project warnings retained from the original TV configuration.
-dontwarn org.codehaus.mojo.animal_sniffer.IgnoreJRERequirement
-dontwarn com.jayway.jsonpath.**
-dontwarn retrofit2.**
-dontwarn org.slf4j.**

# End Enable minification
