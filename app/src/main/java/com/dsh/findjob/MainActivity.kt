package com.dsh.findjob

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : Activity() {

    private lateinit var ui: WebView
    private lateinit var browser: WebView
    private lateinit var bar: LinearLayout
    private lateinit var host: FrameLayout
    private lateinit var engine: Engine
    private val main = Handler(Looper.getMainLooper())
    private var browserShown = false
    private var evalWatcher: android.os.FileObserver? = null
    private var resumeBtn: TextView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        if (BuildConfig.DEBUG && savedInstanceState == null) watchEval();
        super.onCreate(savedInstanceState)
        engine = Engine(this)

        val root = FrameLayout(this)
        root.setBackgroundColor(0xFFF5F6F8.toInt())

        host = FrameLayout(this)
        host.alpha = 0f
        root.addView(host, FrameLayout.LayoutParams(1, 1))
        engine.host = host

        ui = WebView(this)
        ui.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        ui.setBackgroundColor(0xFFF5F6F8.toInt())
        ui.addJavascriptInterface(Bridge(), "JH")
        ui.webChromeClient = WebChromeClient()
        ui.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?): Boolean {
                val u = request?.url?.toString() ?: return true
                if (u.startsWith("file:///android_asset/")) return false
                openBrowser(u)
                return true
            }
        }
        root.addView(ui, FrameLayout.LayoutParams(-1, -1))

        bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.setBackgroundColor(0xFFFFFFFF.toInt())
        bar.visibility = View.GONE
        bar.setPadding(dp(8), dp(6), dp(8), dp(6))
        bar.addView(barButton("← 返回") { hideBrowser() }, LinearLayout.LayoutParams(-2, -2))
        bar.addView(barButton("采集本页") { collectPage() }, LinearLayout.LayoutParams(-2, -2))
        val rb = barButton("继续采集") {
            engine.resumeSearch()
            resumeBtn?.visibility = View.GONE
            hideBrowser()                              // 回到采集首页，方便看进度
            Toast.makeText(this, "已继续采集，进度显示在「找活」页", Toast.LENGTH_SHORT).show()
        }
        rb.visibility = View.GONE
        resumeBtn = rb
        bar.addView(rb, LinearLayout.LayoutParams(-2, -2))
        bar.addView(barButton("搜索并采集") { searchAndCollect() }, LinearLayout.LayoutParams(-2, -2))
        bar.addView(barButton("填搜索词") {
            val kw = engine.settings().optString("kw", "")
            if (kw.isBlank()) Toast.makeText(this, "先在「找活」填关键词", Toast.LENGTH_SHORT).show()
            else engine.injectSearch(browser, kw) { r ->
                main.post { Toast.makeText(this@MainActivity, if (r.contains("typed")) "已把「" + kw + "」填进站点搜索框" else "这个页面没找到搜索框，手动输入一下", Toast.LENGTH_SHORT).show() }
            }
        }, LinearLayout.LayoutParams(-2, -2))
        bar.addView(barButton("重载") { browser.reload() }, LinearLayout.LayoutParams(-2, -2))
        val barLp = FrameLayout.LayoutParams(-1, -2)
        barLp.gravity = Gravity.TOP
        root.addView(bar, barLp)

        browser = WebView(this)
        browser.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            userAgentString = Engine.UA
            loadWithOverviewMode = true
            useWideViewPort = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        }
        browser.setBackgroundColor(Color.WHITE)
        browser.webChromeClient = WebChromeClient()
        browser.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                bar.visibility = if (browserShown) View.VISIBLE else View.GONE
            }
        }
        browser.visibility = View.GONE
        val brLp = FrameLayout.LayoutParams(-1, -1)
        brLp.topMargin = dp(44)
        root.addView(browser, brLp)

        setContentView(root)

        engine.event = { type, json ->
            pushEvent(type, json)
            if (type == "captcha") handleCaptcha(json)
        }
        ui.loadUrl("file:///android_asset/app.html")

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 11)
        }
        Notify.ensureChannel(this)
    }

    private fun appendDiag(s: String) {
        try {
            val f = java.io.File(filesDir, "diag.txt")
            if (f.length() > 300_000) f.delete()
            f.appendText(s + "\n")
        } catch (e: Exception) {}
    }

    // debug builds only: write JS into files/eval.js and it runs in the UI WebView
    private fun watchEval() {
        try {
            val dir = filesDir
            val f = java.io.File(dir, "eval.js")
            if (f.exists()) f.delete()
            val obs = object : android.os.FileObserver(dir.absolutePath, android.os.FileObserver.CLOSE_WRITE) {
                override fun onEvent(event: Int, path: String?) {
                    if (path != "eval.js") return
                    val code = try { f.readText() } catch (e: Exception) { return }
                    try { f.delete() } catch (e: Exception) {}
                    main.post {
                        try {
                            ui.evaluateJavascript(code) { r -> appendDiag("EVAL_RESULT " + r) }
                        } catch (e: Exception) {
                            appendDiag("EVAL_ERR " + e)
                        }
                    }
                }
            }
            obs.startWatching()
            evalWatcher = obs
        } catch (e: Exception) {}
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun barButton(text: String, onClick: () -> Unit): TextView {
        val tv = TextView(this)
        tv.text = text
        tv.textSize = 14f
        tv.setTextColor(0xFF1A73E8.toInt())
        tv.setTypeface(Typeface.DEFAULT_BOLD)
        tv.gravity = Gravity.CENTER
        tv.setPadding(dp(10), dp(8), dp(10), dp(8))
        tv.setOnClickListener { onClick() }
        return tv
    }

    /** 检测到滑块：把页面给用户操作，完成后自动继续采集 */
    private fun handleCaptcha(json: String) {
        val o = try { JSONObject(json) } catch (e: Exception) { JSONObject() }
        val url = o.optString("url")
        val name = o.optString("name")
        main.post {
            resumeBtn?.visibility = View.VISIBLE
            Toast.makeText(this, name + " 可能需要验证：完成验证，或点顶部「继续采集」跳过", Toast.LENGTH_LONG).show()
            if (url.isNotBlank()) openBrowser(url)
            var tries = 0
            val poll = object : Runnable {
                override fun run() {
                    if (!browserShown) return
                    engine.extractFrom(browser, engine.settings().optString("kw", "")) { n ->
                        if (n > 0) {
                            hideBrowser()
                            engine.resumeSearch()
                            Toast.makeText(this@MainActivity, "验证已通过，继续采集", Toast.LENGTH_SHORT).show()
                        } else if (tries++ < 40) {
                            main.postDelayed(this, 4000)
                        } else {
                            Toast.makeText(this@MainActivity, "验证超时：在页面里完成后点「采集本页」也可以", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            main.postDelayed(poll, 4000)
        }
    }

    private fun pushEvent(type: String, json: String) {
        main.post {
            val js = "window.__dsh && window.__dsh(" + JSONObject.quote(type) + "," + json + ");"
            try { ui.evaluateJavascript(js, null) } catch (e: Exception) {}
        }
    }

    inner class Bridge {
        @JavascriptInterface
        fun api(method: String, args: String): String = call(method, args)

        @JavascriptInterface
        fun diag(s: String) {
            appendDiag(s)
        }
    }

    private fun ok(): String = "{\"ok\":true}"

    private fun call(method: String, args: String): String {
        val a = if (args.isBlank()) JSONObject() else try { JSONObject(args) } catch (e: Exception) { JSONObject() }
        return try {
            when (method) {
                "boot" -> JSONObject()
                    .put("ok", true)
                    .put("settings", engine.settings())
                    .put("channels", engine.channels())
                    .put("countAll", engine.store.countAll())
                    .put("countNew", engine.store.countNew())
                    .toString()

                "plan" -> engine.plan(a.optString("kw"), a.optString("type", "auto")).toString()

                "search" -> {
                    val ids = ArrayList<String>()
                    val arr = a.optJSONArray("ids")
                    if (arr != null) for (i in 0 until arr.length()) ids.add(arr.optString(i))
                    engine.search(a.optString("kw"), a.optString("city", "北京"), ids)
                    ok()
                }

                "list" -> engine.listJson(
                    a.optInt("status", -1), a.optString("kw"), a.optString("sort", "score"),
                    a.optString("source", ""), a.optString("queryKw", ""), a.optBoolean("all", true)
                )

                "counts" -> engine.counts(a.optString("queryKw", "")).toString()

                "analysis" -> engine.analysisJson().toString()

                "hot" -> {
                    engine.fetchOnlineHot { result ->
                        pushEvent("hotdata", result.toString())
                    }
                    ok()
                }

                "sources" -> engine.sourcesJson(a.optString("queryKw", ""), a.optBoolean("all", true)).toString()

                "dump" -> {
                    val n = intArrayOf(0)
                    engine.dumpPage(if (browserShown) browser else ui) { len -> n[0] = len }
                    JSONObject().put("ok", true).toString()
                }

                "act" -> {
                    val id = a.optString("id")
                    when (a.optString("action")) {
                        "status" -> engine.store.setStatus(id, a.optInt("status", 0))
                        "note" -> engine.store.setNote(id, a.optString("note"))
                        "open" -> openBrowser(a.optString("url"))
                        "copy" -> copy(a.optString("text"))
                    }
                    ok()
                }

                "open" -> { openBrowser(a.optString("url")); ok() }
                "browse" -> { openBrowser(a.optString("url")); ok() }
                "collect" -> { collectPage(); ok() }
                "purge" -> {
                    val n = engine.purge(a.optString("kw", engine.settings().optString("kw")))
                    JSONObject().put("ok", true).put("removed", n).toString()
                }
                "copy" -> { copy(a.optString("text")); ok() }
                "share" -> { shareText(a.optString("text")); ok() }
                "settings" -> engine.settings().toString()
                "saveSettings" -> {
                    engine.saveSettings(a)
                    if (a.optBoolean("autoRefresh", false)) Scheduler.schedule(this) else Scheduler.cancel(this)
                    ok()
                }
                "channels" -> engine.channels().toString()
                "saveChannel" -> {
                    val arr = engine.channels()
                    var found = false
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        if (o.optString("id") == a.optString("id")) {
                            o.put("name", a.optString("name", o.optString("name")))
                            o.put("tpl", a.optString("tpl", o.optString("tpl")))
                            o.put("enabled", a.optBoolean("enabled", o.optBoolean("enabled")))
                            found = true
                        }
                    }
                    if (!found && a.optString("id").isNotEmpty()) arr.put(a)
                    engine.saveChannels(arr)
                    ok()
                }
                "delChannel" -> {
                    val arr = engine.channels()
                    val out = JSONArray()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        if (o.optString("id") != a.optString("id")) out.put(o)
                    }
                    engine.saveChannels(out)
                    ok()
                }
                "clear" -> { engine.store.clear(); ok() }
                "back" -> { hideBrowser(); ok() }
                "ping" -> ok()
                else -> ok()
            }
        } catch (e: Exception) {
            JSONObject().put("ok", false).put("error", e.message ?: "err").toString()
        }
    }

    /** 在可见浏览器里：填关键词→提交→等结果页→采集入库 */
    private fun searchAndCollect() {
        val kw = engine.settings().optString("kw", "")
        if (kw.isBlank()) { Toast.makeText(this, "先在「找活」填关键词", Toast.LENGTH_SHORT).show(); return }
        engine.injectSearch(browser, kw) { }
        var tries = 0
        val poll = object : Runnable {
            override fun run() {
                val u = browser.url ?: ""
                val onResults = u.contains("query=") || u.contains("kw=") || u.contains("/sou/") || u.contains("/search") || u.contains("/jobs/")
                if (onResults || tries >= 18) {
                    main.postDelayed({
                        collectPage()
                    }, if (onResults) 2500 else 500)
                } else {
                    tries++
                    main.postDelayed(this, 700)
                }
            }
        }
        main.postDelayed(poll, 2500)
    }

    private fun collectPage() {
        val w = if (browserShown) browser else ui
        val kw = engine.settings().optString("kw", "")
        var attempt = 0
        fun run() {
            engine.extractFrom(w, kw) { n ->
                if (n > 0) {
                    main.post { Toast.makeText(this, "已采集 $n 个新岗位", Toast.LENGTH_SHORT).show() }
                    return@extractFrom
                }
                attempt++
                if (attempt <= 2) {
                    main.postDelayed({ run() }, 2500)
                } else {
                    main.post { Toast.makeText(this, "本页没有解析到岗位：等页面加载完再点一次", Toast.LENGTH_SHORT).show() }
                }
            }
        }
        run()
    }

    private fun openBrowser(url: String) {
        if (url.isBlank()) return
        main.post {
            browserShown = true
            browser.visibility = View.VISIBLE
            bar.visibility = View.VISIBLE
            try { browser.loadUrl(url) } catch (e: Exception) {}
        }
    }

    private fun hideBrowser() {
        main.post {
            browserShown = false
            browser.visibility = View.GONE
            bar.visibility = View.GONE
        }
    }

    private fun copy(text: String) {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("job", text))
            main.post { Toast.makeText(this, "已复制", Toast.LENGTH_SHORT).show() }
        } catch (e: Exception) {}
    }

    private fun shareText(text: String) {
        main.post {
            try {
                val i = android.content.Intent(android.content.Intent.ACTION_SEND)
                i.type = "text/plain"
                i.putExtra(android.content.Intent.EXTRA_TEXT, text)
                startActivity(android.content.Intent.createChooser(i, "分享岗位"))
            } catch (e: Exception) {}
        }
    }

    override fun onBackPressed() {
        when {
            browserShown -> hideBrowser()
            ui.canGoBack() -> ui.goBack()
            else -> super.onBackPressed()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
    }
}
