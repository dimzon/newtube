package com.liskovsoft.youtubeapi.app.nsigsolver.impl

import com.google.gson.Gson
import com.liskovsoft.googlecommon.common.js.JsRuntimeException
import com.liskovsoft.googlecommon.common.js.WebViewJsRuntime
import com.liskovsoft.youtubeapi.app.nsigsolver.common.loadScript
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeProviderError
import com.liskovsoft.youtubeapi.app.nsigsolver.provider.JsChallengeRequest
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.JsRuntimeChalBaseJCP
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.Script
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.ScriptSource
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.ScriptType
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.ScriptVariant
import com.liskovsoft.youtubeapi.app.nsigsolver.runtime.SolverOutput

/**
 * Challenge provider backed by the system WebView instead of the removed J2V8 native runtime.
 * The WebView is a persistent JS runtime when keep-alive is on, otherwise it is released after
 * each solve. All JS access is serialized by [lock].
 *
 * The cached preprocessed player is staged into the WebView once and its extracted solvers are
 * kept there, so later solves only send the challenge strings instead of the ~3.7 MB player.
 */
internal object V8ChallengeProvider : JsRuntimeChalBaseJCP() {
    private val v8NpmLibFilename = listOf(
        "${libPrefix}polyfill.js",
        "${libPrefix}meriyah-6.1.4.min.js",
        "${libPrefix}astring-1.9.0.min.js"
    )
    private val lock = Any()
    private var runtime: WebViewJsRuntime? = null
    private var libsLoaded = false
    private var stagedKey: String? = null
    @Volatile
    private var keepAlive = false

    private val stageHelper = """
        if (typeof globalThis.__ntStagePlayer !== 'function') {
          globalThis.__ntStagePlayer = function (code) {
            const resultObj = { n: null, sig: null };
            Function('_result', code)(resultObj);
            globalThis.__ntStagedSolvers = resultObj;
            return 'ok';
          };
          globalThis.__ntSolveStagedJson = function (requestsJson) {
            const requests = JSON.parse(requestsJson);
            const responses = requests.map(function (input) {
              if (input.type !== 'n' && input.type !== 'sig') {
                return { type: 'error', error: 'Unknown request type: ' + input.type };
              }
              const solvers = globalThis.__ntStagedSolvers;
              const solver = solvers && solvers[input.type];
              if (!solver) {
                return { type: 'error', error: 'Failed to extract ' + input.type + ' function' };
              }
              try {
                const data = {};
                for (let i = 0; i < input.challenges.length; i++) {
                  const challenge = input.challenges[i];
                  data[challenge] = solver(challenge);
                }
                return { type: 'result', data: data };
              } catch (error) {
                return {
                  type: 'error',
                  error: error instanceof Error
                    ? (error.message + '\n' + error.stack)
                    : ('' + error)
                };
              }
            });
            return JSON.stringify({ type: 'result', responses: responses });
          };
        }
    """.trimIndent()

    override fun iterScriptSources(): Sequence<Pair<ScriptSource, (ScriptType) -> Script?>> = sequence {
        for ((source, func) in super.iterScriptSources()) {
            if (source == ScriptSource.WEB || source == ScriptSource.BUILTIN)
                yield(Pair(ScriptSource.BUILTIN, ::v8NpmSource))
            yield(Pair(source, func))
        }
    }

    private fun v8NpmSource(scriptType: ScriptType): Script? {
        if (scriptType != ScriptType.LIB)
            return null
        val code = loadScript(v8NpmLibFilename, "Failed to read solver lib script")
        return Script(scriptType, ScriptVariant.V8_NPM, ScriptSource.BUILTIN, scriptVersion, code)
    }

    override fun solvePlayer(playerUrl: String, requests: List<JsChallengeRequest>): SolverOutput =
        synchronized(lock) {
            val cached = ie.cache.load(cacheSection, "player:$playerUrl")?.code
            if (cached == null) {
                solveFull(playerUrl, requests)
            } else {
                solveCached(playerUrl, cached, requests)
            }
        }

    private fun solveCached(playerUrl: String, preprocessedPlayer: String, requests: List<JsChallengeRequest>): SolverOutput {
        android.util.Log.d(
            "NetPath",
            "v8-player cached=y challenges=" + requests.sumOf { it.input.challenges.size }
        )
        val startMs = android.os.SystemClock.elapsedRealtime()
        try {
            val engine = ensureRuntimeReady()
            stagePlayer(engine, playerUrl, preprocessedPlayer)
            val requestsJson = buildRequestsJson(requests)
            val count = requests.sumOf { it.input.challenges.size }
            val stdout = engine.evaluateWithStringArg("__ntSolveStagedJson", requestsJson)
            android.util.Log.d(
                "NetPath",
                "js-run solveMs=" + (android.os.SystemClock.elapsedRealtime() - startMs)
                        + " stdinKb=" + (requestsJson.length / 1024)
                        + " staged=y challenges=" + count
            )
            return parseSolverOutput(stdout)
        } catch (e: JsRuntimeException) {
            if (e.message?.contains("Invalid or unexpected token") ?: false) {
                ie.cache.clear(cacheSection)
            }
            throw JsChallengeProviderError("WebView runtime error: ${e.message}", e)
        } finally {
            if (!keepAlive) {
                disposeRuntime()
            }
        }
    }

    private fun stagePlayer(engine: WebViewJsRuntime, playerUrl: String, preprocessedPlayer: String) {
        val key = playerUrl + ":" + preprocessedPlayer.length + ":" + preprocessedPlayer.hashCode()
        if (stagedKey == key) {
            return
        }
        val startMs = android.os.SystemClock.elapsedRealtime()
        try {
            engine.executeStringArgResult("__ntStagePlayer", preprocessedPlayer)
            stagedKey = key
            android.util.Log.d(
                "NetPath",
                "js-stage load=y ms=" + (android.os.SystemClock.elapsedRealtime() - startMs)
                        + " kb=" + (preprocessedPlayer.length / 1024)
            )
        } catch (e: JsRuntimeException) {
            stagedKey = null
            throw e
        }
    }

    private fun buildRequestsJson(requests: List<JsChallengeRequest>): String {
        val jsonRequests = requests.map { request ->
            mapOf(
                "type" to request.type.value,
                "challenges" to request.input.challenges
            )
        }
        return Gson().toJson(jsonRequests)
    }

    private fun WebViewJsRuntime.executeStringArgResult(functionName: String, arg: String): String {
        return evaluateWithStringArg(functionName, arg)
            ?: throw JsRuntimeException("WebView $functionName returned empty response")
    }

    override fun runJsRuntime(stdin: String, playerUrl: String): String = synchronized(lock) {
        val startMs = android.os.SystemClock.elapsedRealtime()
        try {
            val engine = ensureRuntimeReady()
            val result = engine.executeStringScript(stdin)
            android.util.Log.d(
                "NetPath",
                "js-run solveMs=" + (android.os.SystemClock.elapsedRealtime() - startMs)
                        + " stdinKb=" + (stdin.length / 1024)
            )
            result
        } catch (e: JsRuntimeException) {
            if (e.message?.contains("Invalid or unexpected token") ?: false) {
                ie.cache.clear(cacheSection)
            }
            throw JsChallengeProviderError("WebView runtime error: ${e.message}", e)
        } finally {
            if (!keepAlive) {
                disposeRuntime()
            }
        }
    }

    private fun ensureRuntime(): WebViewJsRuntime {
        runtime?.let { return it }
        stagedKey = null
        return WebViewJsRuntime(
            isolatedScripts = false,
            tag = "nsigsolver",
            timeoutMs = 60_000L
        ).also {
            runtime = it
            libsLoaded = false
        }
    }

    private fun ensureRuntimeReady(): WebViewJsRuntime {
        val engine = ensureRuntime()
        if (!libsLoaded) {
            val t0 = android.os.SystemClock.elapsedRealtime()
            engine.executeVoidScript(constructCommonStdin() + "\n" + stageHelper)
            libsLoaded = true
            android.util.Log.d("NetPath", "js-lib load done ms=" + (android.os.SystemClock.elapsedRealtime() - t0))
        }
        return engine
    }

    private fun disposeRuntime() {
        runtime?.release()
        runtime = null
        libsLoaded = false
        stagedKey = null
    }

    fun warmup() {
        synchronized(lock) {
            ensureRuntimeReady()
        }
    }

    /** Stages the cached preprocessed player in the retained runtime while idle. */
    fun warmup(playerUrl: String) {
        if (!keepAlive) {
            return
        }
        synchronized(lock) {
            try {
                val cached = ie.cache.load(cacheSection, "player:$playerUrl")?.code ?: return
                val engine = ensureRuntimeReady()
                stagePlayer(engine, playerUrl, cached)
            } catch (e: Throwable) {
                android.util.Log.w("NetPath", "js-stage warmup failed: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
    }

    @JvmStatic
    fun setKeepRuntimeAlive(enabled: Boolean) {
        keepAlive = enabled
        if (!enabled) {
            releaseRuntime()
        }
    }

    @JvmStatic
    fun releaseRuntime() {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            // Memory trim calls this on the main thread; a solve/ warm-up may hold the lock for
            // seconds on an old device, so dispose on a worker instead of blocking the UI.
            Thread({ synchronized(lock) { disposeRuntime() } }, "SigRuntimeRelease").start()
        } else {
            synchronized(lock) {
                disposeRuntime()
            }
        }
    }

    fun forceRecreate() {
        synchronized(lock) {
            disposeRuntime()
            ensureRuntime()
        }
    }
}
