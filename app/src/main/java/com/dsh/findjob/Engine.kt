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

/** 岗位大类：决定自动启用哪些平台 */
enum class JobType(val key: String, val label: String, val tags: List<String>) {
    WHITE("white", "普通白领", listOf("白领", "综合")),
    TECH("tech", "互联网技术", listOf("互联网", "技术")),
    SENIOR("senior", "中高端/管理", listOf("中高端", "管理")),
    FRESH("fresh", "应届/实习/校招", listOf("应届", "实习", "校招")),
    BLUE("blue", "蓝领/本地服务", listOf("蓝领", "本地", "兼职")),
    MEDICAL("medical", "医疗医护", listOf("医疗")),
    HOTEL("hotel", "酒店/餐饮/文旅", listOf("酒店")),
    GOV("gov", "国企/事业单位", listOf("国企", "事业单位"))
}

object Classifier {
    private val rules: List<Pair<JobType, List<String>>> = listOf(
        JobType.MEDICAL to listOf("护士", "医师", "医生", "药师", "药学", "检验", "影像", "临床", "护理", "康复", "中医", "口腔"),
        JobType.HOTEL to listOf("酒店", "餐饮", "厨师", "后厨", "前厅", "客房", "民宿", "旅游", "景区", "咖啡师", "调酒", "烘焙"),
        JobType.FRESH to listOf("实习", "应届", "校招", "管培", "校园"),
        JobType.BLUE to listOf("普工", "操作工", "店员", "收银", "保洁", "保安", "司机", "快递", "外卖", "骑手",
            "仓库", "分拣", "搬运", "服务员", "美容", "美发", "焊工", "电工", "木工", "叉车", "工地", "装修",
            "技工", "装配", "质检员", "包装", "普工", "小时工", "兼职", "门店"),
        JobType.TECH to listOf("java", "python", "前端", "后端", "android", "安卓", "ios", "算法", "测试", "运维",
            "数据", "产品经理", "ui", "ux", "设计", "全栈", "c++", "golang", "php", "vue", "react", "大数据",
            "人工智能", "ai", "嵌入式", "网络安全", "架构"),
        JobType.SENIOR to listOf("经理", "总监", "主管", "专家", "架构师", "负责人", "head", "lead", "vp", "合伙人"),
        JobType.GOV to listOf("国企", "央企", "事业编", "公务员", "选调", "公益岗", "编内", "国家电网", "银行"),
        JobType.WHITE to listOf("会计", "财务", "行政", "人事", "hr", "文员", "运营", "销售", "客服", "市场",
            "采购", "审计", "法务", "外贸", "教师", "助理", "秘书", "商务")
    )

    fun detect(keyword: String): JobType {
        val kw = keyword.lowercase(Locale.getDefault())
        if (kw.isBlank()) return JobType.WHITE
        var best: JobType = JobType.WHITE
        var bestHit = 0
        rules.forEach { (type, words) ->
            var hit = 0
            words.forEach { w -> if (kw.contains(w)) hit += if (w.length >= 3) 2 else 1 }
            if (hit > bestHit) { bestHit = hit; best = type }
        }
        return best
    }
}

class Channel(val id: String, val name: String, val tpl: String, var enabled: Boolean, val kind: String, val tags: String)

class Engine(private val ctx: Context) {

    val store = Store(ctx)
    private val prefs = ctx.getSharedPreferences("s", Context.MODE_PRIVATE)
    private val main = Handler(Looper.getMainLooper())
    private val extractor by lazy { ctx.assets.open("extractor.js").bufferedReader().use { it.readText() } }

    var event: ((String, String) -> Unit)? = null
    private var resumeCb: (() -> Unit)? = null

    /** 用户在浏览器里完成滑块/验证后，继续之前的采集队列 */
    fun resumeSearch() {
        val cb = resumeCb
        resumeCb = null
        cb?.invoke()
    }
    var host: ViewGroup? = null

    private var web: WebView? = null
    private var doneFlag = false
    private var retried = false
    private var searchToken = 0
    private var pendingCb: ((String) -> Unit)? = null
    private var timeoutRunnable: Runnable? = null

    companion object {
        const val UA = "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

        val BAD_TITLE_RE = Regex("(许可证|营业执照|意见反馈|隐私|用户协议|客服电话|举报|投诉|关于我们|筛选|排序|区域|类别|查看更多|加载更多|登录|注册|首页|招聘信息发布|Copyright)", RegexOption.IGNORE_CASE)

        private val SYNONYMS = mapOf(
            "android" to listOf("安卓"), "安卓" to listOf("android"),
            "ios" to listOf("苹果", "iOS"), "前端" to listOf("web前端", "h5"),
            "后端" to listOf("服务端", "java开发"), "普工" to listOf("操作工", "生产工", "车间"),
            "护士" to listOf("护理", "护士长"), "会计" to listOf("财务", "出纳"),
            "销售" to listOf("业务员", "销售代表", "业务经理"), "司机" to listOf("驾驶员", "货运司机"),
            "保安" to listOf("安保", "秩序维护"), "店员" to listOf("营业员", "导购"),
            "客服" to listOf("客户服务", "售后"), "厨师" to listOf("后厨", "炒锅"),
            "外卖" to listOf("骑手", "配送员"), "快递" to listOf("派送员", "收派员"),
            "文员" to listOf("行政", "内勤"), "运营" to listOf("新媒体运营", "电商运营"),
            "实习" to listOf("实习生", "intern"), "应届" to listOf("校招", "毕业生")
        )

        val DEFAULT_CHANNELS = listOf(
            Channel("zhipin", "BOSS直聘", "https://m.zhipin.com/job_detail/?query={kw}&city={zhipin}&source=10", true, "builtin", "白领,互联网,中高端,蓝领"),
            Channel("zhaopin", "智联招聘", "https://sou.zhaopin.com/?kw={kw}&jl={jl}", true, "builtin", "白领,国企,应届,医疗"),
            Channel("51job", "前程无忧", "https://we.51job.com/pc/search?keyword={kw}&jobArea={area}", true, "builtin", "白领,应届,互联网"),
            Channel("lagou", "拉勾", "https://www.lagou.com/wn/jobs?kd={kw}&city={lagou}", true, "builtin", "互联网"),
            Channel("58", "58同城", "https://{p58}.58.com/sou/?key={kw}&class=job", true, "builtin", "蓝领,本地"),
            Channel("liepin", "猎聘", "https://m.liepin.com/zhaopin/?key={kw}", true, "builtin", "中高端,管理"),
            Channel("shixiseng", "实习僧", "https://www.shixiseng.com/interns?keyword={kw}", true, "builtin", "实习,应届"),
            Channel("nowcoder", "牛客校招", "https://www.nowcoder.com/jobs/recommend/campus?query={kw}", true, "builtin", "应届,互联网"),
            Channel("ncss", "国家大学生就业平台", "https://www.ncss.cn/student/jobs/index.html?keyword={kw}", true, "builtin", "应届,国企"),
            Channel("mohrss", "中国公共招聘网", "http://job.mohrss.gov.cn/", true, "builtin", "国企,事业单位"),
            Channel("iguopin", "国聘网", "https://www.iguopin.com/", true, "builtin", "国企,中高端"),
            Channel("yupao", "鱼泡网", "https://www.yupao.com/zhaogong/?keyword={kw}", true, "builtin", "蓝领,技工"),
            Channel("veryeast", "最佳东方", "https://www.veryeast.cn/jobs/?keyword={kw}", true, "builtin", "酒店"),
            Channel("jobmd", "丁香人才", "https://www.jobmd.cn/", true, "builtin", "医疗")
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
        put("jobType", prefs.getString("jobType", "auto") ?: "auto")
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
            .putString("jobType", o.optString("jobType", "auto"))
            .apply()
    }

    // ---------------- channels ----------------
    fun channels(): JSONArray {
        val raw = prefs.getString("channels", null)
        if (raw.isNullOrBlank()) return defaultChannelsArray()
        return try { mergeDefaults(JSONArray(raw)) } catch (e: Exception) { defaultChannelsArray() }
    }

    /** 老版本存的渠道表缺新渠道/标签时补齐 */
    private fun mergeDefaults(saved: JSONArray): JSONArray {
        val byId = HashMap<String, JSONObject>()
        for (i in 0 until saved.length()) {
            val o = saved.optJSONObject(i) ?: continue
            byId[o.optString("id")] = o
        }
        val out = JSONArray()
        DEFAULT_CHANNELS.forEach { c ->
            val o = byId[c.id]
            out.put(JSONObject().put("id", c.id).put("name", c.name).put("tpl", c.tpl)
                .put("enabled", o?.optBoolean("enabled", true) ?: true)
                .put("kind", "builtin").put("tags", c.tags))
            byId.remove(c.id)
        }
        byId.values.forEach { out.put(it) }
        prefs.edit().putString("channels", out.toString()).apply()
        return out
    }

    private fun defaultChannelsArray(): JSONArray {
        val a = JSONArray()
        DEFAULT_CHANNELS.forEach { c ->
            a.put(JSONObject().put("id", c.id).put("name", c.name).put("tpl", c.tpl)
                .put("enabled", c.enabled).put("kind", c.kind).put("tags", c.tags))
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
            out.add(Channel(o.optString("id"), o.optString("name"), o.optString("tpl"),
                o.optBoolean("enabled", true), o.optString("kind", "builtin"), o.optString("tags", "")))
        }
        return out
    }

    /** 按岗位类型自动挑选平台，返回 {type,label,ids,reason} */
    fun plan(keyword: String, manualType: String): JSONObject {
        val type = when {
            manualType.isBlank() || manualType == "auto" -> Classifier.detect(keyword)
            else -> JobType.values().firstOrNull { it.key == manualType } ?: Classifier.detect(keyword)
        }
        val wanted = type.tags.toMutableSet().apply { add("白领") }
        val picked = ArrayList<Channel>()
        val skipped = ArrayList<String>()
        loadChannelList().forEach { ch ->
            val tags = ch.tags.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (!ch.enabled) return@forEach
            val hit = tags.any { wanted.contains(it) }
            if (hit) picked.add(ch) else skipped.add(ch.name)
        }
        val ids = JSONArray()
        picked.forEach { ids.put(it.id) }
        val label = type.label
        val reason = "关键词「" + keyword + "」→ 判定为「" + label + "」，优先 " +
            picked.joinToString("、") { it.name } + "（" + picked.size + " 个渠道）"
        return JSONObject().put("type", type.key).put("label", label).put("ids", ids)
            .put("reason", reason).put("count", picked.size)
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
    private fun dbg(msg: String) {
        try {
            val f = java.io.File(ctx.filesDir, "crawl.txt")
            if (f.length() > 200_000) f.delete()
            f.appendText(msg + "\n")
        } catch (e: Exception) {}
    }

    /** 监听页面自己的 XHR/fetch 响应，直接拿平台返回的 JSON（绕过混淆的 DOM） */
    private val HOOK_JS =
        "(function(){if(window.__dshHooked)return 'already';window.__dshHooked=1;window.__dshResp=[];" +
        "function keep(u,t){try{if(!/joblist|search|geek|position|jobs/i.test(u||''))return;" +
        "if(typeof t!=='string'||t.length<80)return;if(t.charAt(0)!=='{'&&t.charAt(0)!=='[')return;" +
        "window.__dshResp.push({u:u,t:t.slice(0,400000)})}catch(e){}}" +
        "var of=window.fetch;if(of){window.fetch=function(){var args=arguments;return of.apply(this,args).then(function(r){try{var u=(r&&r.url)||'';r.clone().text().then(function(t){keep(u,t)}).catch(function(){})}catch(e){}return r})}}" +
        "var XO=window.XMLHttpRequest&&XMLHttpRequest.prototype.open,XS=window.XMLHttpRequest&&XMLHttpRequest.prototype.send;" +
        "if(XO&&XS){XMLHttpRequest.prototype.open=function(m,u){this.__u=u;return XO.apply(this,arguments)};" +
        "XMLHttpRequest.prototype.send=function(){var x=this;try{x.addEventListener('load',function(){keep(x.__u,x.responseText)})}catch(e){}return XS.apply(this,arguments)}}" +
        "return 'hooked'})()"

    private val RESULT_JS =
        "(function(){" +
        "var u=location.href;if(!/query=|kw=|\\/sou\\/|\\/search|\\/jobs\\/|position/.test(u))return 0;" +
        "var a=document.querySelectorAll('a[href*=job_detail],a[href*=/position/],a[href*=/jobs/],a[href*=zhiwei]').length;" +
        "var c=document.querySelectorAll('.job-card,.job-card-wrapper,[class*=job-card],[class*=position-card],.joblist-box__item,.itemlist li').length;" +
        "var t=(document.body&&document.body.innerText)||'';" +
        "var s=/(\\d{1,2}(?:\\.\\d)?\\s*[-~—至]\\s*\\d{1,2}(?:\\.\\d)?\\s*[kK]|\\d{3,6}\\s*元|面议)/.test(t)?1:0;" +
        "return (a+c>=5||(s&&t.length>600))?1:0})()"


    private val DEBUG_JS =
        "(function(){var b=document.body||{};var t=(b.innerText||'');" +
        "var a=document.querySelectorAll('a[href]');var jd=document.querySelectorAll('a[href*=\\\"job_detail\\\"],a[href*=\\\"/job/\\\"]').length;" +
        "var c1=document.querySelectorAll('.job-card-wrapper,.job-card,[class*=\\\"job-card\\\"]').length;" +
        "var c2=document.querySelectorAll('.job-list li,.job-list-box li,ul li').length;" +
        "return JSON.stringify({u:location.href,t:document.title||'',len:t.length,jd:jd,c1:c1,c2:c2," +
        "head:t.slice(0,160),login:/登录|验证码|人机验证|下载APP|安全验证/.test(t.slice(0,3000))})})()"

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

    /** 等搜索框出现→填入关键词→提交→等列表刷新（BOSS 等站点必须搜索后才出结果） */
    private fun injectSearchJs(keyword: String): String {
        val kw = JSONObject.quote(keyword)
        return "(function(kw){" +
            "function find(){" +
            "  var sels=['input.ipt-search','.search-form input','input[name=query]','input[type=search]'," +
            "  'input[placeholder*=搜索]','input[placeholder*=职位]','input[placeholder*=岗位]','.search-input input'," +
            "  '[class*=search] input','header input','input[type=text]'];" +
            "  for(var i=0;i<sels.length;i++){var el=document.querySelector(sels[i]);if(el&&el.offsetParent!==null)return el}" +
            "  return null" +
            "}" +
            "var tries=0;" +
            "function go(){" +
            "  var inp=find();" +
            "  if(!inp){ if(tries++<24) return setTimeout(go,250); return }" +
            "  window.__dshInjected=1;" +
            "  try{ inp.focus(); var d=Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value'); d.set.call(inp,kw); }catch(e){ inp.value=kw }" +
            "  inp.dispatchEvent(new Event('input',{bubbles:true}));" +
            "  inp.dispatchEvent(new Event('change',{bubbles:true}));" +
            "  var form=inp.closest('form');" +
            "  if(form){ try{ form.requestSubmit?form.requestSubmit():form.submit() }catch(e){} }" +
            "  var btns=[].slice.call(document.querySelectorAll('button,.btn,[class*=btn],[class*=search-button],[class*=searchBtn]'));" +
            "  for(var i=0;i<btns.length;i++){" +
            "    var b=btns[i], t=(b.innerText||'').trim();" +
            "    if(t==='搜索'||/search/i.test(b.className||'')){ try{ b.click() }catch(e){} break }" +
            "  }" +
            "  inp.dispatchEvent(new KeyboardEvent('keydown',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}));" +
            "  inp.dispatchEvent(new KeyboardEvent('keyup',{key:'Enter',code:'Enter',keyCode:13,which:13,bubbles:true}));" +
            "}" +
            "go();" +
            "return 'scheduled'" +
            "})(" + kw + ")";
    }

    fun injectSearch(w: WebView, keyword: String, cb: (String) -> Unit) {
        main.post {
            try { w.evaluateJavascript(injectSearchJs(keyword)) { r -> cb(r ?: "") } } catch (e: Exception) { cb("err") }
        }
    }

    private val SCROLL_JS =
        "(function(){var n=0,t=setInterval(function(){window.scrollBy(0,800);n++;if(n>5){clearInterval(t);}},120)})()"

    private val PROBE_JS =
        "(function(){var t=(document.body&&document.body.innerText)||'';" +
        "var a=document.querySelectorAll('a[href*=job_detail],a[href*=/position/],a[href*=/jobs/],a[href*=zhiwei]').length;" +
        "var s=/(\\d{1,2}(?:\\.\\d)?\\s*[-~—至]\\s*\\d{1,2}(?:\\.\\d)?\\s*[kK]|\\d{3,6}\\s*元|面议)/.test(t)&&t.length>800?1:0;" +
        "return (a>=5||s)?10000+Math.min(t.length,9999):Math.min(t.length,9999)})()"


    fun crawl(url: String, autoSearch: Boolean = false, keyword: String = "", timeoutMs: Long = 45000, cb: (String) -> Unit) {
        main.post {
            pendingCb = cb
            doneFlag = false
            retried = false
            autoSearchFlag = autoSearch
            autoSearchKw = keyword
            pageLoads = 0
            probeTries = 0
            injectedOnce = false
            lastUrl = ""
            try {
                val w = ensureWeb()
                val guard = Runnable { failCrawl() }
                timeoutRunnable = guard
                main.postDelayed(guard, timeoutMs)
                w.webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView?, url2: String?, favicon: android.graphics.Bitmap?) {
                        try { view?.evaluateJavascript(HOOK_JS, null) } catch (e: Exception) {}
                    }
                    override fun onPageFinished(view: WebView?, url2: String?) {
                        if (doneFlag) return
                        pageLoads++
                        try { view?.evaluateJavascript(HOOK_JS, null) } catch (e: Exception) {}
                        if (autoSearchFlag && !injectedOnce && autoSearchKw.isNotBlank()) {
                            injectedOnce = true
                            main.postDelayed({
                                try { w.evaluateJavascript(injectSearchJs(autoSearchKw), null) } catch (e: Exception) {}
                                main.postDelayed({ waitResult(w, 0) }, 2200)
                            }, 1200)
                        } else {
                            main.postDelayed({ probeReady(w, 0) }, 1200)
                        }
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
                val u = w.url ?: ""
                val looksResults = u.contains("query=") || u.contains("/sou/") || u.contains("/search") ||
                    u.contains("kw=") || u.contains("/jobs/") || u.contains("job_detail/?")
                if (injectedOnce && !looksResults && tries < 24) {
                    // 注入搜索后还没到结果页（BOSS 会先跳首页），继续等
                    main.postDelayed({ probeReady(w, tries + 1) }, 700)
                    return@evaluateJavascript
                }
                if (n >= 10000) {
                    try { w.evaluateJavascript(DEBUG_JS) { d -> dbg("PAGE " + (d ?: "")) } } catch (e: Exception) {}
                    scrollThenExtract(w)
                } else if (tries >= 10) {
                    if (pageLoads < 6) {
                        dbg("WAIT_NEXT pageLoads=" + pageLoads + " tries=" + tries)
                        lastUrl = w.url ?: ""
                        // 等下一次 onPageFinished 再探测
                    } else {
                        try { w.evaluateJavascript(DEBUG_JS) { d -> dbg("PAGE_FINAL " + (d ?: "")) } } catch (e: Exception) {}
                        scrollThenExtract(w)
                    }
                } else main.postDelayed({ probeReady(w, tries + 1) }, 700)
            }
        } catch (e: Exception) {
            scrollThenExtract(w)
        }
    }

    private var pageLoads = 0
    private var injectedOnce = false
    private var probeTries = 0
    private var lastUrl = ""
    private var autoSearchFlag = false
    private var autoSearchKw = ""

    private fun scrollThenExtract(w: WebView) {
        if (doneFlag) return
        if (autoSearchFlag && autoSearchKw.isNotBlank() && !injectedOnce) {
            autoSearchFlag = false
            injectedOnce = true
            try {
                w.evaluateJavascript(injectSearchJs(autoSearchKw), null)
            } catch (e: Exception) {}
            main.postDelayed({ waitResult(w, 0) }, 3000)
            return
        }
        try { w.evaluateJavascript(SCROLL_JS, null) } catch (e: Exception) {}
        main.postDelayed({ extractNow(w) }, 1200)
    }

    private fun waitResult(w: WebView, tries: Int) {
        if (doneFlag) return
        try {
            w.evaluateJavascript(RESULT_JS) { r ->
                val ok = (r ?: "").trim('"').toIntOrNull() == 1
                if (ok || tries >= 14) {
                    try { w.evaluateJavascript(SCROLL_JS, null) } catch (e: Exception) {}
                    main.postDelayed({ extractNow(w) }, 1200)
                } else {
                    main.postDelayed({ waitResult(w, tries + 1) }, 600)
                }
            }
        } catch (e: Exception) { extractNow(w) }
    }

    private fun extractNow(w: WebView) {
        if (doneFlag) return
        try {
            w.evaluateJavascript("(function(){var __r=" + extractor + ";return __r;})()") { raw ->
                if (doneFlag) return@evaluateJavascript
                val domBody = decodeJs(raw)
                try {
                    w.evaluateJavascript("(function(){return JSON.stringify(window.__dshResp||[])})()") { rawResp ->
                        finishExtract(w, domBody, rawResp)
                    }
                } catch (e: Exception) {
                    finishExtract(w, domBody, null)
                }
            }
        } catch (e: Exception) {
            failCrawl()
        }
    }

    /** DOM 结果 + 页面自己接口返回的 JSON 合并后收尾 */
    private fun finishExtract(w: WebView, domBody: String, rawResp: String?) {
        if (doneFlag) return
        val host = try { android.net.Uri.parse(web?.url ?: "").host ?: "" } catch (e: Exception) { "" }
        val chId = when {
            host.contains("zhipin") -> "zhipin"
            host.contains("zhaopin") -> "zhaopin"
            host.contains("51job") -> "51job"
            host.contains("lagou") -> "lagou"
            else -> ""
        }
        val merged = parse(domBody)
        val arr = merged.optJSONArray("items") ?: JSONArray()
        val seen = HashSet<String>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            seen.add(o.optString("t") + "|" + o.optString("c"))
        }
        var apiHits = 0
        if (chId.isNotEmpty() && !rawResp.isNullOrBlank() && rawResp != "null") {
            val list = try { JSONArray(JSONTokener(rawResp).nextValue() as String) } catch (e: Exception) { JSONArray() }
            for (i in 0 until list.length()) {
                val it = list.optJSONObject(i) ?: continue
                val text = it.optString("t")
                if (text.isBlank()) continue
                parseApi(chId, text).forEach { j ->
                    val key = j.optString("t") + "|" + j.optString("c")
                    if (seen.add(key)) { arr.put(j); apiHits++ }
                }
            }
            merged.put("items", arr)
        }
        dbg("EXTRACT n=" + arr.length() + " apiHits=" + apiHits + " first=" + (arr.optJSONObject(0)?.optString("t") ?: "") +
            " diag=" + merged.optJSONObject("diag"))
        if (arr.length() == 0 && !retried) {
            retried = true
            main.postDelayed({ extractNow(w) }, 2200)
            return
        }
        doneFlag = true
        timeoutRunnable?.let { main.removeCallbacks(it) }
        val cb = pendingCb
        pendingCb = null
        cb?.invoke(merged.toString())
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

    // ---------------- 站点搜索接口（在页面内 fetch，带登录 Cookie） ----------------
    private fun apiUrls(ch: Channel, keyword: String, city: CityRow): List<String>? {
        val kw = try { URLEncoder.encode(keyword, "UTF-8") } catch (e: Exception) { keyword }
        val lagouCity = try { URLEncoder.encode(city.name, "UTF-8") } catch (e: Exception) { city.name }
        return when (ch.id) {
            "zhipin" -> (1..3).map {
                "https://m.zhipin.com/wapi/zpgeek/search/joblist.json?scene=1&query=" + kw +
                    "&city=" + city.zhipin + "&page=" + it + "&pageSize=30"
            }
            "zhaopin" -> listOf(
                "https://fe-api.zhaopin.com/c/i/sou?start=0&pageSize=90&cityId=" + city.jl + "&kw=" + kw + "&kt=3"
            )
            "51job" -> (1..3).map {
                "https://we.51job.com/api/job/search-pc?keyword=" + kw + "&jobArea=" + city.area +
                    "&pageNum=" + it + "&pageSize=20&searchType=2"
            }
            "lagou" -> listOf(
                "https://www.lagou.com/wn/jobs/positionAjax.json?kd=" + kw + "&city=" + lagouCity + "&pn=1&first=false"
            )
            else -> null
        }
    }

    private fun job(t: String, s: String, c: String, l: String, ex: String, ed: String, u: String, sn: String): JSONObject =
        JSONObject().put("t", t).put("s", s).put("c", c).put("l", l).put("e", ex).put("ed", ed).put("u", u).put("sn", sn)

    private fun parseApi(channelId: String, text: String): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        if (text.isBlank() || text.startsWith("ERR:")) return out
        val root = try { JSONObject(text) } catch (e: Exception) { return out }
        when (channelId) {
            "zhipin" -> {
                val data = root.optJSONObject("zpData") ?: return out
                val list = data.optJSONArray("jobList") ?: return out
                for (i in 0 until list.length()) {
                    val o = list.optJSONObject(i) ?: continue
                    val id = o.optString("encryptJobId")
                    val url = if (id.isNotEmpty()) "https://www.zhipin.com/job_detail/" + id + ".html" else ""
                    out.add(job(o.optString("jobName"), o.optString("salaryDesc"), o.optString("brandName"),
                        o.optString("cityName"), o.optString("experienceName"), o.optString("degreeName"),
                        url, o.optString("jobLabels") + " " + o.optString("skills")))
                }
            }
            "zhaopin" -> {
                val data = root.optJSONObject("data") ?: return out
                val list = data.optJSONArray("results") ?: return out
                for (i in 0 until list.length()) {
                    val o = list.optJSONObject(i) ?: continue
                    out.add(job(o.optString("jobName"), o.optString("salary"), o.optString("companyName"),
                        o.optJSONObject("city")?.optString("display") ?: "",
                        o.optJSONObject("workingExp")?.optString("name") ?: "",
                        o.optJSONObject("eduLevel")?.optString("name") ?: "",
                        o.optString("positionURL"), o.optString("companyType") + " " + o.optString("welfare")))
                }
            }
            "51job" -> {
                val items = root.optJSONObject("resultbody")?.optJSONObject("job")?.optJSONArray("items") ?: return out
                for (i in 0 until items.length()) {
                    val o = items.optJSONObject(i) ?: continue
                    val href = o.optString("jobHref").ifBlank { o.optString("jobDetailUrl") }
                    out.add(job(o.optString("jobName"), o.optString("provideSalaryString"), o.optString("fullCompanyName"),
                        o.optString("jobAreaString"), o.optString("workYearString"), o.optString("degreeString"),
                        href, o.optString("jobTags") + " " + o.optString("issueDateString")))
                }
            }
            "lagou" -> {
                val list = root.optJSONObject("content")?.optJSONObject("positionResult")?.optJSONArray("result") ?: return out
                for (i in 0 until list.length()) {
                    val o = list.optJSONObject(i) ?: continue
                    out.add(job(o.optString("positionName"), o.optString("salary"), o.optString("companyFullName"),
                        o.optString("city"), o.optString("workYear"), o.optString("education"),
                        "https://www.lagou.com/jobs/" + o.optString("positionId") + ".html",
                        o.optString("industryField") + " " + o.optString("positionAdvantage")))
                }
            }
        }
        return out
    }

    /** 在刚加载完的页面里调站点接口，拿 JSON 文本后再解析 */
    private fun apiFetch(w: WebView, ch: Channel, urls: List<String>, cb: (List<JSONObject>) -> Unit) {
        val arr = JSONArray()
        urls.forEach { arr.put(it) }
        try {
            w.evaluateJavascript("(function(){return window.__dshStart?window.__dshStart(" + arr.toString() + "):null})()", null)
            var tries = 0
            val poll = object : Runnable {
                override fun run() {
                    if (tries++ > 18) { cb(emptyList()); return }
                    try {
                        w.evaluateJavascript(
                            "(function(){var s=window.__dshState;if(!s||!s.done)return null;return JSON.stringify(s.texts||[])})()"
                        ) { raw ->
                            if (raw == null || raw == "null") {
                                main.postDelayed(this, 400)
                            } else {
                                val texts = try { JSONArray(JSONTokener(raw).nextValue() as String) } catch (e: Exception) { JSONArray() }
                                val out = ArrayList<JSONObject>()
                                for (i in 0 until texts.length()) out.addAll(parseApi(ch.id, texts.optString(i)))
                                cb(out)
                            }
                        }
                    } catch (e: Exception) { cb(emptyList()) }
                }
            }
            main.postDelayed(poll, 700)
        } catch (e: Exception) { cb(emptyList()) }
    }

    // ---------------- relevance ----------------
    private fun norm(s: String): String =
        s.lowercase(Locale.getDefault())
            .replace('\u3000', ' ').replace(" ", "").replace("-", "").replace("_", "")

    private fun tokens(keyword: String): List<String> {
        val base = keyword.lowercase(Locale.getDefault())
            .split(" ", ",", "，", "/", "、", "|").map { it.trim() }.filter { it.length >= 2 }
        val out = LinkedHashSet<String>()
        out.addAll(base)
        base.forEach { b -> SYNONYMS[b]?.forEach { out.add(it.lowercase(Locale.getDefault())) } }
        return out.toList()
    }

    /** 标题/公司/摘要里必须出现关键词或同义词，否则丢弃（防止平台默认推荐页污染） */
    private fun isRelevant(title: String, company: String, snippet: String, keyword: String): Boolean {
        val kw = keyword.trim()
        if (kw.isEmpty()) return true
        val toks = tokens(kw)
        if (toks.isEmpty()) return true
        val t = norm(title)
        if (toks.any { t.contains(norm(it)) }) return true
        // Android/安卓 类关键词：移动端/客户端/App 开发岗也算相关
        val k = norm(keyword)
        if ((k.contains("android") || k.contains("安卓")) &&
            Regex("(客户端|移动端|app|安卓|android|flutter|鸿蒙|harmony)", RegexOption.IGNORE_CASE).containsMatchIn(title)
        ) return true
        return false
    }

    private fun scoreOf(title: String, company: String, snippet: String, salary: String, keyword: String, itemCity: String = ""): Int {
        val minK = prefs.getInt("minK", 0)
        val ex = (prefs.getString("exclude", "") ?: "").split(",", "，").map { it.trim() }.filter { it.isNotEmpty() }
        val toks = tokens(keyword)
        val t = title.lowercase(Locale.getDefault())
        val s = snippet.lowercase(Locale.getDefault())
        val targetCity = prefs.getString("city", "") ?: ""
        var score = 15
        if (toks.any { t.contains(norm(it)) }) score += 45
        if (toks.any { s.contains(norm(it)) }) score += 15
        if (toks.any { norm(company).contains(norm(it)) }) score += 5
        if (targetCity.isNotEmpty() && itemCity.isNotEmpty()) {
            score += if (norm(itemCity).contains(norm(targetCity))) 14 else -6
        }
        val sal = salaryK(salary)
        if (minK > 0 && sal > 0) score += if (sal >= minK) 15 else -20
        ex.forEach { if (it.length > 1 && (t + norm(company) + s).contains(norm(it))) score -= 90 }
        if (BAD_TITLE_RE.containsMatchIn(title)) score -= 200
        return score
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

    /** 岗位链接归一化：同一条链接不同参数视为同一个岗位 */
    private fun urlKey(url: String): String {
        if (url.isBlank()) return ""
        return try {
            val u = android.net.Uri.parse(url)
            val host = (u.host ?: "").lowercase(Locale.getDefault()).replace("www.", "")
            val path = (u.path ?: "").trimEnd('/')
            if (host.isEmpty()) "" else "$host$path"
        } catch (e: Exception) { "" }
    }

    private fun sha1(s: String): String {
        val d = MessageDigest.getInstance("SHA-1").digest(s.toByteArray())
        val sb = StringBuilder()
        d.forEach { sb.append(String.format("%02x", it)) }
        return sb.toString()
    }

    /** 0 = 被判为不相关/噪声丢弃, 1 = 新入库, 2 = 池里已有 */
    private fun insertItem(title: String, company: String, salary: String, city: String, exp: String,
                           edu: String, source: String, url: String, snippet: String, keyword: String): Int {
        if (title.isBlank() || BAD_TITLE_RE.containsMatchIn(title)) return 0
        if (!isRelevant(title, company, snippet, keyword)) return 0
        val key = urlKey(url)
        val id = if (key.isNotEmpty()) sha1("u|" + key) else sha1("t|" + title + "|" + company + "|" + salary)
        val score = scoreOf(title, company, snippet, salary, keyword, city)
        val fresh = store.upsert(id, title, company, salary, city, exp, edu, source, url, snippet, score,
            System.currentTimeMillis(), norm(keyword))
        return if (fresh) 1 else 2
    }

    /** 导出页面结构摘要（类名直方图 + 前几个岗位链接的祖先 HTML），用于按真实 DOM 写解析 */
    fun dumpPage(w: WebView, cb: (Int) -> Unit = {}) {
        val js = "(function(){" +
            "var out={u:location.href,t:document.title||'',items:[]};" +
            "var cls={};var all=document.querySelectorAll('*');" +
            "for(var i=0;i<all.length&&i<4000;i++){var c=(all[i].className||'').toString();if(c&&c.length<60){cls[c]=(cls[c]||0)+1}}" +
            "out.cls=Object.keys(cls).sort(function(a,b){return cls[b]-cls[a]}).slice(0,40).map(function(k){return k+'x'+cls[k]});" +
            "var js_re=/job_detail|\\/job\\/|position|jobs/;" +
            "var as=[].slice.call(document.querySelectorAll('a[href]')).filter(function(a){return js_re.test(a.getAttribute('href')||'')});" +
            "out.anchors=as.length;" +
            "as.slice(0,3).forEach(function(a){" +
            "  var p=a;for(var d=0;d<4&&p&&(p.innerText||'').length<30;d++)p=p.parentElement;" +
            "  out.items.push({href:(a.getAttribute('href')||'').slice(0,120),aText:(a.innerText||'').slice(0,60),up:(p?p.tagName+'.'+(p.className||''):'') ,upHtml:p?p.outerHTML.slice(0,900):''})" +
            "});" +
            "return JSON.stringify(out)})()";
        main.post {
            try {
                w.evaluateJavascript(js) { raw ->
                    val text = try { (JSONTokener(raw ?: "").nextValue() as? String) ?: "{}" } catch (e: Exception) { "{}" }
                    try { java.io.File(ctx.filesDir, "page_dump.json").writeText(text) } catch (e: Exception) {}
                    cb(text.length)
                }
            } catch (e: Exception) { cb(0) }
        }
    }

    fun normalizeQuery(s: String): String = norm(s)

    fun sourcesJson(keyword: String = "", all: Boolean = true): JSONObject =
        store.sources(norm(keyword), all)

    /** 当前搜索 / 历史 的数量 */
    fun listJson(status: Int, kw: String, sort: String, source: String, queryKw: String, all: Boolean): String =
        store.query(status, kw, sort, source, norm(queryKw), all).toString()

    /** 从各站点公开首页抓"热门职位"词条（不依赖本地采集数据） */
    private val HOT_JS =
        "(function(){" +
        "var t=document.body?document.body.innerText:'';" +
        "var lines=t.split('\\n').map(function(s){return s.trim()}).filter(Boolean);" +
        "var i=-1;for(var k=0;k<lines.length;k++){if(/热门职位|热门岗位|热门搜索/.test(lines[k])){i=k;break}}" +
        "var out=[];" +
        "if(i>=0){for(var k=i+1;k<lines.length&&out.length<20;k++){var s=lines[k];" +
        "if(/热门企业|热招企业|推荐企业|热门城市|热门行业/.test(s))break;" +
        "if(s.length>=2&&s.length<=12&&out.indexOf(s)<0)out.push(s)}}" +
        "if(out.length<3){var as=document.querySelectorAll('a[ka],a[href*=\\\"/job_detail\\\"]');" +
        "for(var j=0;j<as.length&&out.length<20;j++){var x=(as[j].innerText||'').trim();" +
        "if(x.length>=2&&x.length<=12&&out.indexOf(x)<0)out.push(x)}}" +
        "return JSON.stringify(out)})()"

    private val EMERGING = Regex(
        "(ai|aigc|大模型|算法|人工智能|数字人|短视频|直播|视频|剪辑|鸿蒙|harmony|智能座舱|自动驾驶|" +
        "机器人|具身|新能源|储能|芯片|半导体|云原生|数据|跨境电商|出海|游戏|三维|动画|虚幻)",
        RegexOption.IGNORE_CASE)

    /** 简单加载一页（等页面完成 + 固定延时），不走岗位解析等待 */
    private fun loadSimple(url: String, waitMs: Long, cb: () -> Unit) {
        main.post {
            try {
                val w = ensureWeb()
                var fired = false
                val guard = Runnable { if (!fired) { fired = true; cb() } }
                main.postDelayed(guard, waitMs + 12000)
                w.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url2: String?) {
                        if (fired) return
                        main.postDelayed({
                            if (!fired) { fired = true; main.removeCallbacks(guard); cb() }
                        }, waitMs)
                    }
                    override fun onReceivedError(view: WebView?, errorCode: Int, description: String?, failingUrl: String?) {
                        if (!fired) { fired = true; main.removeCallbacks(guard); cb() }
                    }
                }
                w.stopLoading()
                w.loadUrl(url)
            } catch (e: Exception) { cb() }
        }
    }

    fun fetchOnlineHot(cb: (JSONObject) -> Unit) {
        val sites = listOf("https://m.zhipin.com/" to "BOSS直聘", "https://m.zhaopin.com/" to "智联招聘")
        val perSite = ArrayList<Pair<String, List<String>>>()
        fun step(i: Int) {
            if (i >= sites.size) { cb(buildHotJson(perSite)); return }
            loadSimple(sites[i].first, 3500) {
                val w = ensureWeb()
                try {
                    w.evaluateJavascript(HOT_JS) { raw ->
                        val text = try { (JSONTokener(raw ?: "").nextValue() as? String) ?: "[]" } catch (e: Exception) { "[]" }
                        val arr = try { JSONArray(text) } catch (e: Exception) { JSONArray() }
                        val words = ArrayList<String>()
                        for (k in 0 until arr.length()) {
                            val s = arr.optString(k).trim()
                            if (s.length in 2..14 && !s.contains("更多")) words.add(s)
                        }
                        perSite.add(sites[i].second to words)
                        step(i + 1)
                    }
                } catch (e: Exception) { step(i + 1) }
            }
        }
        step(0)
    }

    private fun buildHotJson(perSite: List<Pair<String, List<String>>>): JSONObject {
        val order = LinkedHashMap<String, Int>()
        perSite.forEach { (_, words) -> words.forEach { w -> order[w] = (order[w] ?: 0) + 1 } }
        val ranked = order.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value })
        val out = JSONObject()
        val platforms = JSONArray()
        perSite.forEach { (name, words) ->
            platforms.put(JSONObject().put("name", name).put("n", words.size).put("words", JSONArray(words)))
        }
        out.put("platforms", platforms)
        out.put("updated", java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date()))
        val hot = JSONArray()
        ranked.take(8).forEach { hot.put(JSONObject().put("name", it.key).put("n", it.value)) }
        out.put("hot", hot)
        val emerging = JSONArray()
        ranked.filter { EMERGING.containsMatchIn(it.key) }.take(8)
            .forEach { emerging.put(JSONObject().put("name", it.key).put("n", it.value)) }
        out.put("emerging", emerging)
        return out
    }

    fun analysisJson(): JSONObject = store.analysis()

    fun counts(keyword: String): JSONObject = JSONObject()
        .put("current", store.countQuery(norm(keyword)))
        .put("all", store.countAll())

    // ---------------- search ----------------
    private fun commitItems(ch: Channel, items: List<JSONObject>, keyword: String): IntArray {
        var added = 0
        var dropped = 0
        val seen = HashSet<String>()
        items.forEach { it ->
            val t = it.optString("t").trim()
            if (t.isEmpty()) return@forEach
            val key = t + "|" + it.optString("c")
            if (!seen.add(key)) return@forEach
            when (insertItem(t, it.optString("c"), it.optString("s"), it.optString("l"),
                it.optString("e"), it.optString("ed"), ch.name, it.optString("u"),
                it.optString("sn"), keyword)) {
                1 -> added++
                0 -> dropped++
            }
        }
        return intArrayOf(added, dropped)
    }

    fun search(keyword: String, cityName: String, ids: List<String>, done: (JSONObject) -> Unit = {}) {
        val myToken = ++searchToken
        val firstCity = Cities.byName(cityName)
        val chs = loadChannelList().filter { it.enabled && (ids.isEmpty() || ids.contains(it.id)) }
        val result = JSONObject()
        main.post {
            if (chs.isEmpty()) {
                result.put("error", "没有可用的渠道")
                event?.invoke("done", result.toString())
                done(result); return@post
            }
            val per = JSONObject()
            var newCount = 0
            var total = 0
            var filtered = 0
            var okChannels = 0
            var supplemented = false
            val minTotal = prefs.getInt("minTotal", 12)
            val tasks = ArrayList<Pair<Channel, CityRow>>()
            chs.forEach { tasks.add(it to firstCity) }

            fun finishSearch() {
                result.put("channels", per).put("newCount", newCount)
                    .put("total", total).put("ok", okChannels).put("all", chs.size)
                    .put("filtered", filtered).put("supplemented", supplemented)
                    .put("city", firstCity.name)
                event?.invoke("done", result.toString())
                done(result)
            }

            fun step(i: Int) {
                if (myToken != searchToken) return
                if (i >= tasks.size) {
                    // 本地结果不足：自动补一轮全国
                    if (!supplemented && firstCity.name != "全国" && newCount < minTotal) {
                        supplemented = true
                        event?.invoke("supplement", JSONObject().put("from", firstCity.name).put("need", minTotal).put("got", newCount).toString())
                        chs.forEach { tasks.add(it to Cities.byName("全国")) }
                        main.postDelayed({ step(tasks.size - chs.size) }, 300)
                        return
                    }
                    finishSearch()
                    return
                }
                val pair = tasks[i]
                val ch = pair.first
                val city = pair.second
                val tag = if (supplemented && city.name == "全国") "全国" else city.name
                event?.invoke("progress", JSONObject().put("i", i + 1).put("n", tasks.size).put("name", ch.name + " · " + tag).toString())
                val url = buildUrl(ch, keyword, city)
                crawl(url, autoSearch = ch.kind == "builtin", keyword = keyword) { raw ->
                    if (myToken != searchToken) return@crawl
                    val obj = parse(raw)
                    val dom = obj.optJSONArray("items") ?: JSONArray()
                    val domList = ArrayList<JSONObject>()
                    for (k in 0 until dom.length()) dom.optJSONObject(k)?.let { domList.add(it) }

                    val commit: (List<JSONObject>) -> Unit = { apiList ->
                        val all = ArrayList<JSONObject>(domList)
                        all.addAll(apiList)
                        val r = commitItems(ch, all, keyword)
                        if (all.isNotEmpty()) okChannels++
                        filtered += r[1]
                        newCount += r[0]
                        total += all.size
                        per.put(ch.id + "@" + tag, r[0])
                        dbg("COMMIT " + ch.id + " found=" + all.size + " added=" + r[0] + " dropped=" + r[1] + " first=" + (all.firstOrNull()?.optString("t") ?: ""))
                        val hint = when {
                            all.isEmpty() -> "没取到数据：可能被风控，或需要在这个应用里登录"
                            r[0] <= 2 && ch.id in listOf("zhipin", "zhaopin", "51job", "lagou", "liepin") ->
                                "结果偏少：多数情况下是没在这个应用里登录"
                            else -> ""
                        }
                        val paused = obj.optBoolean("blocked") && resumeCb == null
                        if (paused) {
                            resumeCb = { step(i + 1) }
                            event?.invoke(
                                "captcha",
                                JSONObject().put("url", url).put("name", ch.name).toString()
                            )
                        } else {
                            event?.invoke(
                                "channel",
                                JSONObject().put("id", ch.id).put("name", ch.name + (if (tag == "全国") "（全国补充）" else ""))
                                    .put("count", r[0]).put("found", all.size)
                                    .put("dom", domList.size).put("api", apiList.size).put("dropped", r[1])
                                    .put("hint", hint)
                                    .put("blocked", obj.optBoolean("blocked"))
                                    .put("login", obj.optBoolean("needLogin")).put("url", url).toString()
                            )
                            main.postDelayed({ step(i + 1) }, 200)
                        }
                    }

                    val urls = apiUrls(ch, keyword, city)
                    if (urls != null && urls.isNotEmpty()) {
                        apiFetch(ensureWeb(), ch, urls) { apiList -> commit(apiList) }
                    } else {
                        commit(emptyList())
                    }
                }
            }
            step(0)
        }
    }

    fun extractFrom(w: WebView, keyword: String, cb: (Int) -> Unit) {
        main.post {
            try {
                w.evaluateJavascript("(function(){var __r=" + extractor + ";return __r;})()") { raw ->
                    val obj = parse(decodeJs(raw))
                    val items = obj.optJSONArray("items") ?: JSONArray()
                    var added = 0
                    for (k in 0 until items.length()) {
                        val it = items.optJSONObject(k) ?: continue
                        val hostName = try { android.net.Uri.parse(it.optString("u")).host ?: "本页" } catch (e: Exception) { "本页" }
                        if (insertItem(
                                it.optString("t").trim(), it.optString("c"), it.optString("s"), it.optString("l"),
                                it.optString("e"), it.optString("ed"), hostName, it.optString("u"),
                                it.optString("sn"), keyword
                            ) == 1) added++
                    }
                    event?.invoke("collect", JSONObject().put("count", added).put("found", items.length()).toString())
                    cb(added)
                }
            } catch (e: Exception) { cb(0) }
        }
    }

    /** 清理岗位池里跟当前关键词无关的旧条目 */
    fun purge(keyword: String): Int {
        if (keyword.isBlank()) return 0
        val all = store.query(-1, "", "score", "", "", true, 5000)
        var removed = 0
        for (i in 0 until all.length()) {
            val o = all.optJSONObject(i) ?: continue
            if (!isRelevant(o.optString("title"), o.optString("company"), o.optString("snippet"), keyword)) {
                store.delete(o.optString("id"))
                removed++
            }
        }
        return removed
    }
}
