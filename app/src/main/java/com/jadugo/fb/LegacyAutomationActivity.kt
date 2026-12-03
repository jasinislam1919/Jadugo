package com.jadugo.fb

import android.annotation.SuppressLint
import android.app.Activity
import android.os.Bundle
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

class LegacyAutomationActivity : Activity() {
    private lateinit var dash: WebView
    private lateinit var fb: WebView
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var job: Job? = null
    private var pageLoaded = CompletableDeferred<Unit>()
    private var jsDone: CompletableDeferred<String>? = null
    private val logBuf = StringBuilder()
    private val prefs by lazy { getSharedPreferences("fbx", MODE_PRIVATE) }
    private val engine by lazy { assets.open("engine.js").bufferedReader().readText() }

    // ---------- config ----------
    private fun defaultCfg() = JSONObject("""{
      "base":"https://mbasic.facebook.com","minDelay":4,"maxDelay":10,"interval":60,"keepAwake":true,
      "auto":{"accept":true,"unfollow":false,"like":true,"comment":false,"reply":false,"post":false},
      "max":{"accept":20,"unfollow":10,"like":10,"comment":5,"reply":10},
      "texts":{"accept":"Confirm|কনফার্ম","unfollow":"Unfollow|আনফলো","like":"Like|লাইক","reply":"Reply|উত্তর দিন"},
      "urls":{"requests":"/friends/center/requests/","following":"/me/following"},
      "sel":{"commentBox":"textarea[name=comment_text]","commentSend":"form[action*='/a/comment.php'] input[type=submit]","postBox":"textarea[name=xc_message]","postSend":"input[name=view_post]"},
      "postUrls":[],"comments":["Nice!","Great post 👍"],"replies":["Thanks! 😊"],"posts":[]}""")

    private fun cfg(): JSONObject = try {
        val d = defaultCfg()
        val s = prefs.getString("cfg", null)
        if (s == null) d else JSONObject(s).also { c -> d.keys().forEach { k -> if (!c.has(k)) c.put(k, d.get(k)) } }
    } catch (e: Exception) { defaultCfg() }

    private fun log(s: String) {
        val t = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(java.util.Date())
        synchronized(logBuf) {
            logBuf.append("[$t] $s\n")
            if (logBuf.length > 20000) logBuf.delete(0, 5000)
        }
    }

    // ---------- bridges ----------
    inner class Bridge {
        @JavascriptInterface fun getConfig(): String = cfg().toString()
        @JavascriptInterface fun saveConfig(s: String) { prefs.edit().putString("cfg", s).apply(); runOnUiThread { applyAwake() }; log("Saved") }
        @JavascriptInterface fun run(task: String) { runOnUiThread { start { listOf(task) } } }
        @JavascriptInterface fun runAuto() { runOnUiThread { start(true) { enabledTasks() } } }
        @JavascriptInterface fun stop() { runOnUiThread { job?.cancel(); log("■ Stopped") } }
        @JavascriptInterface fun getLog(): String = synchronized(logBuf) { logBuf.toString() }
        @JavascriptInterface fun copyText(value: String) { runOnUiThread {
            val cm = getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager
            cm.setPrimaryClip(android.content.ClipData.newPlainText("Jadugo FB reply", value))
            log("Reply copied to clipboard")
        } }
        @JavascriptInterface fun openFacebook() { runOnUiThread { show(false) } }
    }

    // only this tiny callback is exposed to facebook.com pages
    inner class Done {
        @JavascriptInterface fun done(r: String) { jsDone?.complete(r) }
    }

    // ---------- helpers ----------
    private fun q(s: String) = JSONObject.quote(s)
    private fun pick(a: JSONArray) = if (a.length() == 0) "" else a.getString(Random.nextInt(a.length()))
    private fun enabledTasks(): List<String> {
        val a = cfg().getJSONObject("auto")
        return listOf("accept", "unfollow", "like", "comment", "reply", "post").filter { a.optBoolean(it) }
    }

    private suspend fun pause() {
        val c = cfg()
        val lo = c.getInt("minDelay") * 1000L
        val hi = maxOf(lo, c.getInt("maxDelay") * 1000L)
        delay(Random.nextLong(lo, hi + 1))
    }

    private suspend fun load(url: String) {
        pageLoaded = CompletableDeferred()
        fb.loadUrl(url)
        withTimeoutOrNull(25000) { pageLoaded.await() }
        delay(1200)
    }

    private suspend fun js(code: String): String {
        val d = CompletableDeferred<String>()
        jsDone = d
        fb.evaluateJavascript(
            "(async()=>{try{$engine;const r=await ($code);FBXDone.done(JSON.stringify(r===undefined?null:r));}catch(e){FBXDone.done(JSON.stringify({error:String(e)}));}})()",
            null
        )
        return withTimeoutOrNull(15000) { d.await() } ?: "timeout"
    }

    private suspend fun fillSubmit(box: String, send: String, text: String): Boolean {
        if (text.isBlank()) { log("no text templates"); return false }
        if (js("FBX.fill(${q(box)}, ${q(text)})") != "true") return false
        delay(1000)
        pageLoaded = CompletableDeferred()
        if (js("FBX.submit(${q(send)})") != "true") return false
        withTimeoutOrNull(15000) { pageLoaded.await() }
        delay(1000)
        return true
    }

    private suspend fun collect(texts: String, max: Int): JSONArray =
        try { JSONArray(js("FBX.collect(${q(texts)}, $max)")) } catch (e: Exception) { JSONArray() }

    private suspend fun visitLinks(name: String, listUrl: String) {
        val c = cfg()
        load(listUrl)
        val links = collect(c.getJSONObject("texts").getString(name), c.getJSONObject("max").getInt(name))
        log("$name: ${links.length()} found")
        for (i in 0 until links.length()) {
            load(links.getString(i))
            log("$name ${i + 1}/${links.length()} ✓")
            pause()
        }
    }

    private suspend fun runTask(t: String) {
        val c = cfg()
        val b = c.getString("base").trimEnd('/')
        val u = c.getJSONObject("urls")
        val s = c.getJSONObject("sel")
        val mx = c.getJSONObject("max")
        log("▶ $t")
        when (t) {
            "accept" -> visitLinks("accept", b + u.getString("requests"))
            "unfollow" -> visitLinks("unfollow", b + u.getString("following"))
            "like" -> visitLinks("like", "$b/")
            "comment" -> {
                val posts = c.getJSONArray("postUrls")
                val tx = c.getJSONArray("comments")
                val n = minOf(posts.length(), mx.getInt("comment"))
                if (n == 0) log("comment: add post URLs first")
                for (i in 0 until n) {
                    load(posts.getString(i))
                    val ok = fillSubmit(s.getString("commentBox"), s.getString("commentSend"), pick(tx))
                    log("comment ${i + 1}/$n ${if (ok) "✓" else "✗ selector?"}")
                    pause()
                }
            }
            "reply" -> {
                val posts = c.getJSONArray("postUrls")
                val tx = c.getJSONArray("replies")
                if (posts.length() == 0) log("reply: add post URLs first")
                for (i in 0 until posts.length()) {
                    load(posts.getString(i))
                    val links = collect(c.getJSONObject("texts").getString("reply"), mx.getInt("reply"))
                    for (j in 0 until links.length()) {
                        load(links.getString(j))
                        val ok = fillSubmit(s.getString("commentBox"), s.getString("commentSend"), pick(tx))
                        log("reply ${j + 1}/${links.length()} ${if (ok) "✓" else "✗ selector?"}")
                        pause()
                    }
                }
            }
            "post" -> {
                val posts = c.getJSONArray("posts")
                if (posts.length() == 0) { log("post: add post texts first"); return }
                load("$b/")
                val ok = fillSubmit(s.getString("postBox"), s.getString("postSend"), pick(posts))
                log("post ${if (ok) "✓" else "✗ selector?"}")
            }
        }
    }

    private fun start(loop: Boolean = false, tasks: () -> List<String>) {
        job?.cancel()
        job = scope.launch {
            try {
                do {
                    for (t in tasks()) {
                        try { runTask(t) }
                        catch (e: CancellationException) { throw e }
                        catch (e: Exception) { log("✗ $t: ${e.message}") }
                    }
                    if (loop) {
                        val m = cfg().getInt("interval")
                        log("⏳ next run in $m min")
                        delay(m * 60_000L)
                    }
                } while (loop)
                log("✔ Done")
            } catch (e: CancellationException) { /* stopped */ }
        }
    }

    private fun applyAwake() {
        if (cfg().optBoolean("keepAwake", true)) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setup(w: WebView) {
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        CookieManager.getInstance().setAcceptCookie(true)
    }

    private fun show(dashboard: Boolean) {
        dash.visibility = if (dashboard) View.VISIBLE else View.INVISIBLE
        fb.visibility = if (dashboard) View.INVISIBLE else View.VISIBLE
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dash = WebView(this); fb = WebView(this)
        setup(dash); setup(fb)
        CookieManager.getInstance().setAcceptThirdPartyCookies(fb, true)
        dash.webViewClient = WebViewClient()
        fb.webViewClient = object : WebViewClient() {
            override fun onPageFinished(v: WebView?, u: String?) { pageLoaded.complete(Unit) }
        }
        dash.addJavascriptInterface(Bridge(), "Android")
        fb.addJavascriptInterface(Done(), "FBXDone")

        val frame = FrameLayout(this)
        frame.addView(fb, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        frame.addView(dash, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val bar = LinearLayout(this)
        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }
        bar.addView(btn("📊 Dashboard") { show(true) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        bar.addView(btn("📘 Facebook") { show(false) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(frame, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        root.addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        setContentView(root)

        dash.loadUrl("file:///android_asset/dashboard.html")
        fb.loadUrl(cfg().getString("base"))
        show(true)
        applyAwake()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (fb.visibility == View.VISIBLE && fb.canGoBack()) fb.goBack() else super.onBackPressed()
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}