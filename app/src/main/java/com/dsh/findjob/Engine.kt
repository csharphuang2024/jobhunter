package com.dsh.findjob

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

data class CityRow(val name: String, val zhipin: String, val jl: String, val p58: String, val area: String)

object Cities {
    val list = listOf(
        CityRow("北京", "101010100", "530", "bj", "010000"),
        CityRow("上海", "101020100", "538", "sh", "020000"),
        CityRow("广州", "101280100", "763", "gz", "030200"),
        CityRow("深圳", "101280600", "765", "sz", "040000"),
        CityRow("杭州", "101210100", "653", "hz", "080200"),
        CityRow("成都", "101270100", "801", "cd", "090200"),
        CityRow("南京", "101190100", "635", "nj", "070200"),
        CityRow("武汉", "101200100", "736", "wh", "180200"),
        CityRow("西安", "101110100", "854", "xa", "200200"),
        CityRow("苏州", "101190400", "639", "su", "070300"),
        CityRow("天津", "101030100", "531", "tj", "050000"),
        CityRow("重庆", "101040100", "551", "cq", "060000"),
        CityRow("长沙", "101250100", "749", "cs", "190200"),
        CityRow("郑州", "101180100", "719", "zz", "170200"),
        CityRow("合肥", "101220100", "664", "hf", "150200"),
        CityRow("厦门", "101230200", "682", "xm", "110300"),
        CityRow("青岛", "101120200", "702", "qd", "120300"),
        CityRow("济南", "101120100", "700", "jn", "120200"),
        CityRow("福州", "101230100", "681", "fz", "110200"),
        CityRow("东莞", "101281600", "768", "dg", "030800"),
        CityRow("佛山", "101280800", "757", "fs", "030600"),
        CityRow("宁波", "101210400", "654", "nb", "080300"),
        CityRow("无锡", "101190200", "636", "wx", "070400"),
        CityRow("珠海", "101280700", "766", "zh", "030500"),
        CityRow("沈阳", "101070100", "599", "sy", "230100"),
        CityRow("大连", "101070200", "600", "dl", "230200"),
        CityRow("昆明", "101290100", "831", "km", "250200"),
        CityRow("南昌", "101240100", "691", "nc", "130200"),
        CityRow("贵阳", "101260100", "821", "gy", "240200"),
        CityRow("南宁", "101300100", "804", "nn", "210300"),
        CityRow("石家庄", "101090100", "570", "sjz", "130100"),
        CityRow("太原", "101100100", "585", "ty", "140100"),
        CityRow("哈尔滨", "101050100", "575", "heb", "220100"),
        CityRow("长春", "101060100", "574", "cc", "220200"),
        CityRow("兰州", "101160100", "595", "lz", "280100"),
        CityRow("海口", "101310100", "832", "hk", "200300"),
        CityRow("乌鲁木齐", "101130100", "847", "wlmq", "310100"),
        CityRow("全国", "", "", "www", "")
    )

    fun byName(n: String): CityRow = list.firstOrNull { it.name == n } ?: list[0]
    fun names(): JSONArray {
        val a = JSONArray()
        list.forEach { a.put(it.name) }
        return a
    }
}

class Channel(val id: String, val name: String, val tpl: String, var enabled: Boolean, val kind: String)

class Engine(private val ctx: Context) {

    val store = Store(ctx)
    private val prefs = ctx.getSharedPreferences("s", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val extractor by lazy { ctx.assets.open("extractor.js").bufferedReader().use { it.readText() } }

    var event: ((String, String) -> Unit)? = null
    var host: ViewGroup? = null

    private var web: WebView? = null
    private var doneFlag = false
    private var retried = false
    private var searchToken = 0

    companion object {
        private val BAD_TITLE_RE = Regex("(许可证|营业执照|意见反馈|隐私|用户协议|客服|举报|投诉|关于我们|筛选|排序|区域|类别|查看更多|加载更多|登录|注册|首页|招聘信息发布)", RegexOption.IGNORE_CASE)
        const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        val DEFAULT_CHANNELS = listOf(
            Channel("zhipin", "BOSS直聘", "https://www.zhipin.com/web/geek/job?query={kw}&city={zhipin}", true, "builtin"),
            Channel("zhaopin", "智联招聘", "https://sou.zhaopin.com/?kw={kw}&jl={jl}", true, "builtin"),
            Channel("58", "58同城", "https://{p58}.58.com/job/?key={kw}", true, "builtin"),
            Channel("lagou", "拉勾", "https://www.lagou.com/wn/jobs?kd={kw}&city={lagou}", true, "builtin"),
            Channel("51job", "前程无忧", "https://we.51job.com/pc/search?keyword={kw}&jobArea={area}", true, "builtin")
        )
    }

    // ---------------- settings ----------------
    fun settings(): JSONObject = JSONObject().apply {
        put("kw", prefs.getString("kw", "") ?: "")
        put("city", prefs.getString("city", "北京") ?: "北京")
        put("minK", prefs.getInt("minK", 0))
        put("exclude", prefs.getString("exclude", "外包,中介,劳务派遣,猎头,保险,贷款") ?: "")
        put("greet", prefs.getString("greet", "您好，我看了贵司的岗位，非常感兴趣，方便聊聊吗？") ?: "")
        put("autoRefresh", prefs.getBoolean("autoRefresh", false))
        put("cities", Cities.names())
    }

    fun saveSettings(o: JSONObject) {
        prefs.edit()
            .putString("kw", o.optString("kw", ""))
            .putString("city", o.optString("city", "北京"))
            .putInt("minK", o.optInt("minK", 0))
            .putString("exclude", o.optString("exclude", ""))
            .putString("greet", o.optString("greet", ""))
            .putBoolean("autoRefresh", o.optBoolean("autoRefresh", false))
            .apply()
    }

    // ---------------- channels ----------------
    fun channels(): JSONArray {
        val raw = prefs.getString("channels", null)
        if (raw.isNullOrBlank()) return defaultChannelsArray()
        return try { JSONArray(raw) } catch (e: Exception) { defaultChannelsArray() }
    }

    private fun defaultChannelsArray(): JSONArray {
        val a = JSONArray()
        DEFAULT_CHANNELS.forEach { c ->
            a.put(JSONObject().put("id", c.id).put("name", c.name).put("tpl", c.tpl)
                .put("enabled", c.enabled).put("kind", c.kind))
        }
        prefs.edit().putString("channels", a.toString()).apply()
        return a
    }

    fun saveChannels(a: JSONArray) {
        prefs.edit().putString("channels", a.toString()).apply()
    }

    fun loadChannelList(): List<Channel> {
        val a = channels()
        val out = ArrayList<Channel>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            out.add(Channel(o.optString("id"), o.optString("name"), o.optString("tpl"), o.optBoolean("enabled", true), o.optString("kind", "builtin")))
        }
        return out
    }

    fun buildUrl(ch: Channel, keyword: String, city: CityRow): String {
        val kw = URLEncoder.encode(keyword, "UTF-8")
        var u = ch.tpl
        u = u.replace("{kw}", kw)
            .replace("{zhipin}", city.zhipin)
            .replace("{jl}", city.jl)
            .replace("{p58}", city.p58)
            .replace("{area}", city.area)
            .replace("{lagou}", URLEncoder.encode(city.name, "UTF-8"))
            .replace("{city}", URLEncoder.encode(city.name, "UTF-8"))
        if (ch.kind == "custom" && !ch.tpl.contains("{kw}")) {
            u = if (u.contains("?")) "$u&q=" + kw else "$u?q=" + kw
        }
        return u
    }

    // ---------------- crawling ----------------
    @SuppressLint("SetJavaScriptEnabled")
    private fun ensureWeb(): WebView {
        web?.let { return it }
        val w = WebView(ctx.applicationContext)
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            userAgentString = UA
            loadWithOverviewMode = true
            useWideViewPort = true
            javaScriptCanOpenWindowsAutomatically = true
            mediaPlaybackRequiresUserGesture = false
        }
        w.setBackgroundColor(0x00000000)
        w.layoutParams = ViewGroup.LayoutParams(1, 1)
        try { host?.addView(w) } catch (e: Exception) {}
        web = w
        return w
    }

    private var pendingCb: ((String) -> Unit)? = null
    private var timeoutRunnable: Runnable? = null

    private val SCROLL_JS =
        "(function(){var n=0,t=setInterval(function(){window.scrollBy(0,800);n++;if(n>5){clearInterval(t);}},120)})()"

    private val PROBE_JS =
        "(function(){var t=(document.body&&document.body.innerText)||'';" +
        "var sig=/(\\d{1,2}(?:\\.\\d)?\\s*[-~—至]\\s*\\d{1,2}(?:\\.\\d)?\\s*[kK]|面议|薪资)/.test(t)?1:0;" +
        "return (sig?10000:0)+t.length})()"

    fun crawl(url: String, timeoutMs: Long = 35000, cb: (String) -> Unit) {
        main.post {
            pendingCb = cb
            doneFlag = false
            retried = false
            try {
                val w = ensureWeb()
                val guard = Runnable { failCrawl() }
                timeoutRunnable = guard
                main.postDelayed(guard, timeoutMs)
                w.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url2: String?) {
                        if (doneFlag) return
                        main.postDelayed({ probeReady(w, 0) }, 1500)
                    }
                    override fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) {
                        failCrawl()
                    }
                }
                w.stopLoading()
                w.loadUrl(url)
            } catch (e: Exception) {
                failCrawl()
            }
        }
    }

    private fun failCrawl() {
        if (doneFlag) return
        doneFlag = true
        timeoutRunnable?.let { main.removeCallbacks(it) }
        val cb = pendingCb
        pendingCb = null
        cb?.invoke("")
    }

    private fun probeReady(w: WebView, tries: Int) {
        if (doneFlag) return
        try {
            w.evaluateJavascript(PROBE_JS) { raw ->
                if (doneFlag) return@evaluateJavascript
                val n = raw.trim('"').toDoubleOrNull()?.toInt() ?: 0
                if (n >= 10000 || tries >= 12) scrollThenExtract(w)
                else main.postDelayed({ probeReady(w, tries + 1) }, 800)
            }
        } catch (e: Exception) {
            scrollThenExtract(w)
        }
    }

    private fun scrollThenExtract(w: WebView) {
        if (doneFlag) return
        try { w.evaluateJavascript(SCROLL_JS, null) } catch (e: Exception) {}
        main.postDelayed({ extractNow(w) }, 1500)
    }

    private fun extractNow(w: WebView) {
        if (doneFlag) return
        try {
            w.evaluateJavascript("(function(){var __r=" + extractor + ";return __r;})()") { raw ->
                if (doneFlag) return@evaluateJavascript
                val body = decodeJs(raw)
                if (body.contains("\"items\":[]") && !retried) {
                    retried = true
                    main.postDelayed({ extractNow(w) }, 2500)
                } else {
                    doneFlag = true
                    timeoutRunnable?.let { main.removeCallbacks(it) }
                    val cb = pendingCb
                    pendingCb = null
                    cb?.invoke(body)
                }
            }
        } catch (e: Exception) {
            failCrawl()
        }
    }

    private fun decodeJs(raw: String?): String {
        if (raw == null || raw == "null") return ""
        return try {
            when (val v = JSONTokener(raw).nextValue()) {
                is String -> v
                is JSONObject -> v.toString()
                else -> ""
            }
        } catch (e: Exception) { "" }
    }

    private fun parse(raw: String): JSONObject {
        if (raw.isBlank()) return JSONObject()
        return try { JSONObject(raw) } catch (e: Exception) { JSONObject() }
    }

    // ---------------- search ----------------
    fun search(keyword: String, cityName: String, ids: List<String>, done: (JSONObject) -> Unit = {}) {
        val myToken = ++searchToken
        val city = Cities.byName(cityName)
        val chs = loadChannelList().filter { it.enabled && (ids.isEmpty() || ids.contains(it.id)) }
        val result = JSONObject()
        main.post {
            if (chs.isEmpty()) {
                result.put("error", "没有启用的渠道")
                event?.invoke("done", result.toString())
                done(result); return@post
            }
            val per = JSONObject()
            var newCount = 0
            var total = 0
            var okChannels = 0

            fun step(i: Int) {
                if (myToken != searchToken) return
                if (i >= chs.size) {
                    result.put("channels", per).put("newCount", newCount)
                        .put("total", total).put("ok", okChannels).put("all", chs.size)
                    event?.invoke("done", result.toString())
                    done(result)
                    return
                }
                val ch = chs[i]
                event?.invoke("progress", JSONObject().put("i", i + 1).put("n", chs.size).put("name", ch.name).toString())
                val url = buildUrl(ch, keyword, city)
                crawl(url) { raw ->
                    if (myToken != searchToken) return@crawl
                    val obj = parse(raw)
                    val items = obj.optJSONArray("items") ?: JSONArray()
                    var added = 0
                    for (k in 0 until items.length()) {
                        val it = items.optJSONObject(k) ?: continue
                        val title = it.optString("t").trim()
                        if (title.isBlank()) continue
                        if (BAD_TITLE_RE.containsMatchIn(title)) continue
                        val source = ch.name
                        val id = sha1(ch.id + "|" + title + "|" + it.optString("c") + "|" + it.optString("s"))
                        val score = scoreOf(it.optString("t"), it.optString("c"), it.optString("sn"), it.optString("s"))
                        val isNew = store.upsert(
                            id, title, it.optString("c"), it.optString("s"), it.optString("l"),
                            it.optString("e"), it.optString("ed"), source, it.optString("u"),
                            it.optString("sn"), score, System.currentTimeMillis()
                        )
                        if (isNew) added++
                        total++
                    }
                    if (items.length() > 0) okChannels++
                    newCount += added
                    per.put(ch.id, added)
                    event?.invoke(
                        "channel",
                        JSONObject().put("id", ch.id).put("name", ch.name).put("count", added)
                            .put("found", items.length()).put("blocked", obj.optBoolean("blocked"))
                            .put("login", obj.optBoolean("needLogin")).put("url", url).toString()
                    )
                    main.postDelayed({ step(i + 1) }, 300)
                }
            }
            step(0)
        }
    }

    fun extractFrom(w: WebView, cb: (Int) -> Unit) {
        main.post {
            try {
                w.evaluateJavascript("(function(){var __r=" + extractor + ";return __r;})()") { raw ->
                    val obj = parse(decodeJs(raw))
                    val items = obj.optJSONArray("items") ?: JSONArray()
                    var added = 0
                    for (k in 0 until items.length()) {
                        val it = items.optJSONObject(k) ?: continue
                        val title = it.optString("t").trim()
                        if (title.isBlank()) continue
                        val hostName = try { android.net.Uri.parse(it.optString("u")).host ?: "本页" } catch (e: Exception) { "本页" }
                        val id = sha1("page|" + title + "|" + it.optString("c") + "|" + it.optString("s"))
                        val score = scoreOf(it.optString("t"), it.optString("c"), it.optString("sn"), it.optString("s"))
                        val isNew = store.upsert(
                            id, title, it.optString("c"), it.optString("s"), it.optString("l"),
                            it.optString("e"), it.optString("ed"), hostName, it.optString("u"),
                            it.optString("sn"), score, System.currentTimeMillis()
                        )
                        if (isNew) added++
                    }
                    event?.invoke("collect", JSONObject().put("count", added).put("found", items.length()).toString())
                    cb(added)
                }
            } catch (e: Exception) { cb(0) }
        }
    }

    // ---------------- scoring ----------------
    private fun scoreOf(title: String, company: String, snippet: String, salary: String): Int {
        val kw = (prefs.getString("kw", "") ?: "").lowercase(Locale.getDefault())
        val minK = prefs.getInt("minK", 0)
        val ex = (prefs.getString("exclude", "") ?: "").split(",", "，").map { it.trim() }.filter { it.isNotEmpty() }
        val text = "$title $company $snippet".lowercase(Locale.getDefault())
        var s = 30
        kw.split(" ", "，", ",").map { it.trim() }.filter { it.length > 1 }.forEach { t ->
            if (title.lowercase(Locale.getDefault()).contains(t)) s += 25
            else if (text.contains(t)) s += 6
        }
        val sal = salaryK(salary)
        if (minK > 0 && sal > 0) s += if (sal >= minK) 18 else -22
        if (sal <= 0) s -= 4
        ex.forEach { if (it.length > 1 && text.contains(it.lowercase(Locale.getDefault()))) s -= 70 }
        if (text.contains("外包") || text.contains("派遣")) s -= 25
        return s
    }

    private fun salaryK(s: String): Double {
        val m = Regex("(\\d+(?:\\.\\d+)?)\\s*[-~—至]\\s*(\\d+(?:\\.\\d+)?)\\s*[kK千]").find(s)
        if (m != null) return (m.groupValues[1].toDoubleOrNull() ?: 0.0) + (m.groupValues[2].toDoubleOrNull() ?: 0.0) / 2.0
        val one = Regex("(\\d+(?:\\.\\d+)?)\\s*[kK]").find(s)
        if (one != null) return one.groupValues[1].toDoubleOrNull() ?: 0.0
        val wan = Regex("(\\d+(?:\\.\\d+)?)\\s*万").find(s)
        if (wan != null) return (wan.groupValues[1].toDoubleOrNull() ?: 0.0) * 10
        return 0.0
    }

    private fun sha1(s: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
        val sb = StringBuilder()
        d.forEach { sb.append(String.format("%02x", it)) }
        return sb.toString()
    }
}
