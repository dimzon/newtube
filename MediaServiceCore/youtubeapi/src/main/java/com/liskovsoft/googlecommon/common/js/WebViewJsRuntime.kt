package com.liskovsoft.googlecommon.common.js

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.liskovsoft.sharedutils.mylogger.Log
import com.liskovsoft.youtubeapi.app.AppService
import org.json.JSONObject
import org.json.JSONTokener
import java.util.ArrayDeque
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal class JsRuntimeException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)

/**
 * Headless system WebView used as the app's JS runtime instead of the removed J2V8 native engine.
 *
 * The WebView is created and evaluated on the main thread; callers on background threads block on
 * a latch. [isolatedScripts] runs each script in a throwaway same-origin iframe (used by the
 * one-shot CPN / player-JS helpers); otherwise scripts run in the page's global scope so the
 * challenge-solver library state persists across calls.
 */
internal class WebViewJsRuntime(
    private val isolatedScripts: Boolean,
    private val tag: String,
    private val timeoutMs: Long = DEFAULT_TIMEOUT_MS
) {
    private val main = Handler(Looper.getMainLooper())
    private var webView: WebView? = null
    private var pageReady = false
    @Volatile private var released = false
    @Volatile private var initError: Throwable? = null
    private val pending = ArrayDeque<() -> Unit>()

    fun evaluate(script: String): String? = evaluateBuilt(buildScript(script))

    /** Calls a global JS function with one string argument without double-escaping the argument. */
    fun evaluateWithStringArg(functionName: String, arg: String): String? =
        evaluateBuilt(buildCallScript(functionName, arg))

    private fun evaluateBuilt(wrappedScript: String): String? {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw JsRuntimeException("$tag: WebView JS cannot block the main thread")
        }
        val latch = CountDownLatch(1)
        val result = arrayOfNulls<String>(1)
        val error = arrayOfNulls<Throwable>(1)
        main.post { dispatch(wrappedScript, latch, result, error) }
        val completed = try {
            latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw JsRuntimeException("$tag: WebView JS interrupted", e)
        }
        if (!completed) {
            throw JsRuntimeException("$tag: WebView JS timed out after $timeoutMs ms")
        }
        error[0]?.let { throw JsRuntimeException(it.message ?: "WebView JS error", it) }
        return result[0]
    }

    fun executeStringScript(script: String): String =
        evaluate(script) ?: throw JsRuntimeException("$tag: WebView JS returned empty response")

    fun executeVoidScript(script: String) {
        evaluate(script)
    }

    private fun dispatch(
        wrappedScript: String,
        latch: CountDownLatch,
        out: Array<String?>,
        err: Array<Throwable?>
    ) {
        if (released) {
            err[0] = JsRuntimeException("$tag: WebView runtime released")
            latch.countDown()
            return
        }
        initError?.let {
            err[0] = JsRuntimeException("$tag: WebView init failed: ${it.message}", it)
            latch.countDown()
            return
        }
        val view = webView
        if (view == null) {
            pending.add { dispatch(wrappedScript, latch, out, err) }
            if (webView == null) {
                try {
                    createWebView()
                } catch (t: Throwable) {
                    initError = t
                    val queued = pending.toList()
                    pending.clear()
                    for (task in queued) task()
                }
            }
            return
        }
        if (!pageReady) {
            pending.add { dispatch(wrappedScript, latch, out, err) }
            return
        }
        try {
            view.evaluateJavascript(wrappedScript) { raw ->
                try {
                    out[0] = parseResult(raw)
                } catch (t: Throwable) {
                    err[0] = t
                } finally {
                    latch.countDown()
                }
            }
        } catch (t: Throwable) {
            err[0] = JsRuntimeException("$tag: evaluate failed: ${t.javaClass.simpleName}: ${t.message}", t)
            latch.countDown()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView() {
        val context = try {
            AppService.instance().context
        } catch (t: Throwable) {
            null
        } ?: throw JsRuntimeException("$tag: app context unavailable")
        val view = WebView(context)
        val settings = view.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = false
        @Suppress("DEPRECATION")
        settings.databaseEnabled = false
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.blockNetworkLoads = true
        settings.cacheMode = WebSettings.LOAD_NO_CACHE
        view.setBackgroundColor(Color.TRANSPARENT)
        view.webChromeClient = object : WebChromeClient() {
            override fun onConsoleMessage(msg: ConsoleMessage?): Boolean = true
        }
        view.webViewClient = object : WebViewClient() {
            @Suppress("DEPRECATION")
            override fun shouldOverrideUrlLoading(v: WebView?, url: String?): Boolean = true

            override fun shouldOverrideUrlLoading(v: WebView?, request: WebResourceRequest?): Boolean = true

            override fun onPageFinished(v: WebView?, url: String?) {
                if (v === webView) {
                    android.util.Log.d("NetPath", "js-wv ready tag=" + tag)
                    pageReady = true
                    val queued = pending.toList()
                    pending.clear()
                    for (task in queued) task()
                }
            }
        }
        webView = view
        view.loadDataWithBaseURL(BASE_URL, HTML, "text/html", "utf-8", null)
    }

    private fun buildScript(script: String): String {
        val quoted = JSONObject.quote(script)
        val body = if (isolatedScripts) {
            """
            var f = document.createElement('iframe');
            f.style.display = 'none';
            document.documentElement.appendChild(f);
            try {
              return f.contentWindow.eval($quoted);
            } finally {
              try { f.parentNode.removeChild(f); } catch (_) {}
            }
            """.trimIndent()
        } else {
            "return (0, eval)($quoted);"
        }
        return wrap(body)
    }

    private fun buildCallScript(functionName: String, arg: String): String {
        val fn = JSONObject.quote(functionName)
        val quotedArg = JSONObject.quote(arg)
        return wrap("return globalThis[$fn]($quotedArg);")
    }

    private fun wrap(body: String): String =
        """
        (function () {
          try {
            $body
          } catch (e) {
            return "$ERROR_PREFIX" + ((e && e.message) ? e.message : String(e));
          }
        })()
        """.trimIndent()

    private fun parseResult(raw: String?): String? {
        if (raw == null || raw == "null") {
            return null
        }
        val parsed = try {
            JSONTokener(raw).nextValue()
        } catch (t: Throwable) {
            throw JsRuntimeException("$tag: cannot parse WebView result", t)
        }
        val value: String? = when (parsed) {
            is String -> parsed
            JSONObject.NULL -> null
            else -> parsed?.toString()
        }
        if (value != null && value.startsWith(ERROR_PREFIX)) {
            throw JsRuntimeException(value.substring(ERROR_PREFIX.length))
        }
        return value
    }

    fun release() {
        released = true
        val cleanup = Runnable {
            val view = webView
            webView = null
            pageReady = false
            if (view != null) {
                try {
                    view.stopLoading()
                    view.loadUrl("about:blank")
                    view.destroy()
                } catch (t: Throwable) {
                    Log.w(tag, "WebView destroy failed: ${t.javaClass.simpleName}")
                }
            }
            val queued = pending.toList()
            pending.clear()
            for (task in queued) task()
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            cleanup.run()
        } else {
            main.post(cleanup)
        }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 60_000L
        private const val BASE_URL = "https://localhost/"
        private const val ERROR_PREFIX = "__NT_JS_ERROR__:"
        private const val HTML =
            "<!DOCTYPE html><html><head><meta charset=\"utf-8\"></head><body></body></html>"
    }
}

/** One-shot JS helper used by the player-JS extractors (CPN, JSInterpret). */
object WebViewRuntime {
    private const val TAG = "WebViewRuntime"
    private val lock = Any()
    private var engine: WebViewJsRuntime? = null
    private val timeoutMs = 15_000L

    private fun engine(): WebViewJsRuntime = synchronized(lock) {
        engine ?: WebViewJsRuntime(
            isolatedScripts = true,
            tag = TAG,
            timeoutMs = timeoutMs
        ).also { engine = it }
    }

    @JvmStatic
    fun instance(): WebViewRuntime = this

    @JvmStatic
    fun unhold() {
        synchronized(lock) {
            engine?.release()
            engine = null
        }
    }

    @JvmStatic
    fun evaluate(source: String): String? {
        return try {
            engine().evaluate(source)
        } catch (e: JsRuntimeException) {
            Log.e(TAG, e.message)
            null
        }
    }

    @JvmStatic
    fun evaluateWithErrors(source: String): String? = engine().evaluate(source)

    @JvmStatic
    fun evaluate(sources: List<String>): String? {
        var result: String? = null
        for (source in sources) {
            result = try {
                engine().evaluate(source)
            } catch (e: JsRuntimeException) {
                Log.e(TAG, e.message)
                null
            }
        }
        return result
    }

    @JvmStatic
    fun evaluateWithErrors(sources: List<String>): String? {
        var result: String? = null
        for (source in sources) {
            result = engine().evaluate(source)
        }
        return result
    }
}
