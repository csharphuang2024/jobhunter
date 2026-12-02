package com.dsh.findjob

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject

class Store(ctx: Context) : SQLiteOpenHelper(ctx.applicationContext, "pool.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE jobs(id TEXT PRIMARY KEY, title TEXT, company TEXT, salary TEXT, city TEXT, " +
                "exp TEXT, edu TEXT, source TEXT, url TEXT, snippet TEXT, score INTEGER, status INTEGER, " +
                "first_seen INTEGER, last_seen INTEGER, note TEXT, query TEXT DEFAULT '')"
        )
        db.execSQL("CREATE INDEX idx_jobs_status ON jobs(status)")
        db.execSQL("CREATE INDEX idx_jobs_source ON jobs(source)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            try { db.execSQL("ALTER TABLE jobs ADD COLUMN query TEXT DEFAULT ''") } catch (e: Exception) {}
            // 按岗位链接去重（保留最新一条）
            try {
                db.execSQL(
                    "DELETE FROM jobs WHERE rowid NOT IN (SELECT MAX(rowid) FROM jobs GROUP BY " +
                        "CASE WHEN url IS NOT NULL AND url<>'' THEN url ELSE id END)"
                )
            } catch (e: Exception) {}
        }
    }

    /** status: 0 新/未处理, 1 收藏, 2 已投, 3 忽略. returns true when this job is new to the pool. */
    fun upsert(
        id: String, title: String, company: String, salary: String, city: String, exp: String,
        edu: String, source: String, url: String, snippet: String, score: Int, now: Long, query: String = ""
    ): Boolean {
        val db = writableDatabase
        var isNew = true
        var status = 0
        var note = ""
        var firstSeen = now
        var oldQuery = ""
        db.rawQuery("SELECT first_seen,status,note,query FROM jobs WHERE id=?", arrayOf(id)).use { c ->
            if (c.moveToFirst()) {
                isNew = false
                firstSeen = c.getLong(0)
                status = c.getInt(1)
                note = c.getString(2) ?: ""
                oldQuery = try { c.getString(3) ?: "" } catch (e: Exception) { "" }
            }
        }
        val v = ContentValues().apply {
            put("id", id); put("title", title); put("company", company); put("salary", salary)
            put("city", city); put("exp", exp); put("edu", edu); put("source", source)
            put("url", url); put("snippet", snippet); put("score", score)
            put("status", status); put("first_seen", firstSeen); put("last_seen", now); put("note", note)
            put("query", if (query.isNotBlank()) query else oldQuery)
        }
        db.insertWithOnConflict("jobs", null, v, SQLiteDatabase.CONFLICT_REPLACE)
        return isNew
    }

    fun query(status: Int, keyword: String, sort: String, source: String = "", queryKw: String = "", all: Boolean = true, limit: Int = 600): JSONArray {
        val sb = StringBuilder("SELECT * FROM jobs WHERE 1=1")
        val args = ArrayList<String>()
        if (status >= 0) { sb.append(" AND status=?"); args.add(status.toString()) }
        if (source.isNotBlank()) { sb.append(" AND source=?"); args.add(source) }
        if (!all) { sb.append(" AND query=?"); args.add(queryKw) }
        if (keyword.isNotBlank()) {
            sb.append(" AND (title LIKE ? OR company LIKE ? OR snippet LIKE ?)")
            val q = "%$keyword%"
            args.add(q); args.add(q); args.add(q)
        }
        when (sort) {
            "time" -> sb.append(" ORDER BY last_seen DESC, score DESC")
            "salary" -> sb.append(" ORDER BY score DESC, last_seen DESC")
            else -> sb.append(" ORDER BY score DESC, last_seen DESC")
        }
        sb.append(" LIMIT $limit")
        val out = JSONArray()
        readableDatabase.rawQuery(sb.toString(), args.toTypedArray()).use { c ->
            while (c.moveToNext()) {
                out.put(JSONObject().apply {
                    put("id", c.getString(0)); put("title", c.getString(1)); put("company", c.getString(2))
                    put("salary", c.getString(3)); put("city", c.getString(4)); put("exp", c.getString(5))
                    put("edu", c.getString(6)); put("source", c.getString(7)); put("url", c.getString(8))
                    put("snippet", c.getString(9)); put("score", c.getInt(10)); put("status", c.getInt(11))
                    put("first", c.getLong(12)); put("last", c.getLong(13)); put("note", c.getString(14) ?: "")
                    put("q", try { c.getString(15) ?: "" } catch (e: Exception) { "" })
                })
            }
        }
        return out
    }

    fun countAll(): Int = rawQuery("SELECT COUNT(*) FROM jobs") { it.getInt(0) }

    fun countNew(): Int = rawQuery("SELECT COUNT(*) FROM jobs WHERE status=0") { it.getInt(0) }

    fun countQuery(kw: String): Int =
        rawQuery("SELECT COUNT(*) FROM jobs WHERE query=?", arrayOf(kw)) { it.getInt(0) }

    fun countAllJobs(): Int = countAll()

    fun countByStatus(status: Int): Int =
        rawQuery("SELECT COUNT(*) FROM jobs WHERE status=$status") { it.getInt(0) }

    fun setStatus(id: String, status: Int) {
        writableDatabase.execSQL("UPDATE jobs SET status=? WHERE id=?", arrayOf(status, id))
    }

    fun setNote(id: String, note: String) {
        writableDatabase.execSQL("UPDATE jobs SET note=? WHERE id=?", arrayOf(note, id))
    }

    fun delete(id: String) {
        writableDatabase.execSQL("DELETE FROM jobs WHERE id=?", arrayOf(id))
    }

    fun sources(queryKw: String = "", all: Boolean = true): org.json.JSONObject {
        val out = org.json.JSONObject()
        val sql = if (all) "SELECT source, COUNT(*) FROM jobs GROUP BY source ORDER BY COUNT(*) DESC"
        else "SELECT source, COUNT(*) FROM jobs WHERE query=? GROUP BY source ORDER BY COUNT(*) DESC"
        val args = if (all) null else arrayOf(queryKw)
        readableDatabase.rawQuery(sql, args).use { c ->
            while (c.moveToNext()) out.put(c.getString(0) ?: "", c.getInt(1))
        }
        return out
    }

    /** 岗位数据分析：分类热度、平台分布、城市、薪资、近 7 天采集趋势 */
    fun analysis(): JSONObject {
        val cats = HashMap<String, Int>()
        val catSalary = HashMap<String, Double>()
        val catSalaryN = HashMap<String, Int>()
        val srcCount = HashMap<String, Int>()
        val cityCount = HashMap<String, Int>()
        val dayCount = LinkedHashMap<String, Int>()
        val dayFmt = java.text.SimpleDateFormat("MM-dd", java.util.Locale.CHINA)
        var total = 0

        val rules = listOf(
            "移动端" to Regex("(android|安卓|ios|flutter|鸿蒙|harmony|移动端|客户端|app开发)", RegexOption.IGNORE_CASE),
            "前端" to Regex("(前端|web前端|vue|react|h5|小程序)", RegexOption.IGNORE_CASE),
            "后端/服务端" to Regex("(后端|服务端|java|golang|php|python|node|c#|net开发|服务端开发)", RegexOption.IGNORE_CASE),
            "算法/AI" to Regex("(算法|机器学习|深度学习|大模型|ai|人工智能|推荐系统|nlp|cv|图像|语音)", RegexOption.IGNORE_CASE),
            "测试" to Regex("(测试|qa|自动化测试|性能测试)", RegexOption.IGNORE_CASE),
            "运维/网络" to Regex("(运维|sre|网络工程|系统管理|dba|网络安全|安全工程)", RegexOption.IGNORE_CASE),
            "产品/项目管理" to Regex("(产品经理|产品专员|项目管理|项目经理|pm)", RegexOption.IGNORE_CASE),
            "设计/交互" to Regex("(ui|ue|ux|视觉设计|交互设计|平面设计|美术|设计师)", RegexOption.IGNORE_CASE),
            "运营/内容" to Regex("(运营|新媒体|内容|短视频|直播|编辑|文案|社区)", RegexOption.IGNORE_CASE),
            "销售/市场" to Regex("(销售|市场|商务|渠道|客户经理|业务员|招商)", RegexOption.IGNORE_CASE),
            "客服" to Regex("(客服|售后|客户服务|话务)", RegexOption.IGNORE_CASE),
            "财务/会计" to Regex("(财务|会计|出纳|审计|税务|财务分析)", RegexOption.IGNORE_CASE),
            "人力/行政" to Regex("(人事|人力|招聘|薪酬|行政|前台|文员)", RegexOption.IGNORE_CASE),
            "法务/合规" to Regex("(法务|合规|知识产权|律师)", RegexOption.IGNORE_CASE),
            "采购/供应链" to Regex("(采购|供应链|物流|仓储|关务)", RegexOption.IGNORE_CASE),
            "医疗/护理" to Regex("(护士|医生|医师|药师|检验|影像|临床|护理|康复)", RegexOption.IGNORE_CASE),
            "教育/培训" to Regex("(教师|老师|幼师|培训|讲师|教研|助教|教练)", RegexOption.IGNORE_CASE),
            "餐饮/酒店" to Regex("(厨师|后厨|服务员|前厅|客房|餐饮|咖啡|烘焙|酒店)", RegexOption.IGNORE_CASE),
            "蓝领/技工" to Regex("(普工|操作工|装配|焊工|电工|木工|叉车|质检员|维修|钣金|喷涂)", RegexOption.IGNORE_CASE),
            "司机/配送" to Regex("(司机|驾驶员|骑手|配送|快递|分拣)", RegexOption.IGNORE_CASE),
            "建筑/工程" to Regex("(施工|土建|监理|预算员|建筑师|结构工程|暖通|机电)", RegexOption.IGNORE_CASE),
            "安保/保洁" to Regex("(保安|安保|保洁|清洁|秩序维护)", RegexOption.IGNORE_CASE)
        )

        val all = query(-1, "", "time", "", "", true, 3000)
        for (i in 0 until all.length()) {
            val o = all.optJSONObject(i) ?: continue
            total++
            val title = o.optString("title")
            val sn = o.optString("snippet")
            val text = title + " " + sn
            srcCount[o.optString("source")] = (srcCount[o.optString("source")] ?: 0) + 1
            val city = o.optString("city").trim()
            if (city.isNotEmpty()) cityCount[city] = (cityCount[city] ?: 0) + 1
            val day = dayFmt.format(java.util.Date(o.optLong("first", System.currentTimeMillis())))
            dayCount[day] = (dayCount[day] ?: 0) + 1
            var hit = "其他"
            for ((name, re) in rules) { if (re.containsMatchIn(text)) { hit = name; break } }
            cats[hit] = (cats[hit] ?: 0) + 1
            val k = salaryK(o.optString("salary"))
            if (k > 0) {
                catSalary[hit] = (catSalary[hit] ?: 0.0) + k
                catSalaryN[hit] = (catSalaryN[hit] ?: 0) + 1
            }
        }
        // ---- 具体岗位名维度 ----
        val tCount = HashMap<String, Int>()
        val tSal = HashMap<String, Double>()
        val tSalN = HashMap<String, Int>()
        val tNew3 = HashMap<String, Int>()
        val tOld3 = HashMap<String, Int>()
        val nowMs = System.currentTimeMillis()
        val d3 = 3L * 24 * 3600 * 1000
        for (i in 0 until all.length()) {
            val o = all.optJSONObject(i) ?: continue
            val key = titleKey(o.optString("title"))
            if (key.length < 2) continue
            tCount[key] = (tCount[key] ?: 0) + 1
            val k = salaryK(o.optString("salary"))
            if (k > 0) { tSal[key] = (tSal[key] ?: 0.0) + k; tSalN[key] = (tSalN[key] ?: 0) + 1 }
            val last = o.optLong("last", nowMs)
            if (nowMs - last <= d3) tNew3[key] = (tNew3[key] ?: 0) + 1
            else if (nowMs - last <= 2 * d3) tOld3[key] = (tOld3[key] ?: 0) + 1
        }
        fun avgK(key: String): Double {
            val n = tSalN[key] ?: 0
            return if (n > 0) (tSal[key] ?: 0.0) / n else 0.0
        }
        val out = JSONObject()
        out.put("total", total)

        // 1) 热门岗位（按出现次数）
        val hot = JSONArray()
        tCount.entries.sortedByDescending { it.value }.take(5).forEach { e ->
            hot.put(JSONObject().put("name", e.key).put("n", e.value)
                .put("avgK", Math.round(avgK(e.key) * 10) / 10.0))
        }
        out.put("hotTitles", hot)

        // 2) 新兴/潜力岗位（关键词命中 + 热度）
        val emergingRe = Regex(
            "(ai视频|aigc|ai|人工智能|大模型|llm|多模态|算法|数字人|短视频|直播|剪辑|生成式|" +
            "鸿蒙|harmony|智能座舱|自动驾驶|机器人|具身|新能源|储能|芯片|半导体|云原生|k8s|" +
            "数据治理|数据分析|商业化|私域|跨境电商|提示词|出海)", RegexOption.IGNORE_CASE)
        val emerging = JSONArray()
        tCount.entries.filter { emergingRe.containsMatchIn(it.key) }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { avgK(it.key) })
            .take(5).forEach { e ->
                emerging.put(JSONObject().put("name", e.key).put("n", e.value)
                    .put("avgK", Math.round(avgK(e.key) * 10) / 10.0))
            }
        out.put("emergingTitles", emerging)

        // 3) 高薪岗位（平均薪资，需有薪资）
        val highPay = JSONArray()
        tCount.keys.filter { avgK(it) > 0 }
            .sortedByDescending { avgK(it) }.take(5).forEach { key ->
                highPay.put(JSONObject().put("name", key).put("avgK", Math.round(avgK(key) * 10) / 10.0)
                    .put("n", tCount[key] ?: 0))
            }
        out.put("highPayTitles", highPay)

        // 4) 上升最快（近 3 天比前 3 天新增多）
        val rising = JSONArray()
        tCount.keys.map { key ->
            Pair(key, (tNew3[key] ?: 0) - (tOld3[key] ?: 0))
        }.sortedByDescending { it.second }.take(5).forEach { p ->
            rising.put(JSONObject().put("name", p.first).put("delta", p.second)
                .put("n", tCount[p.first] ?: 0).put("new3", tNew3[p.first] ?: 0)
                .put("avgK", Math.round(avgK(p.first) * 10) / 10.0))
        }
        out.put("risingTitles", rising)
        val srcArr = JSONArray()
        srcCount.entries.sortedByDescending { it.value }.take(6).forEach {
            srcArr.put(JSONObject().put("name", it.key).put("n", it.value))
        }
        out.put("sources", srcArr)
        val cityArr = JSONArray()
        cityCount.entries.sortedByDescending { it.value }.take(5).forEach {
            cityArr.put(JSONObject().put("name", it.key).put("n", it.value))
        }
        out.put("cities", cityArr)
        val catArr = JSONArray()
        cats.entries.sortedByDescending { it.value }.take(10).forEach {
            val n = catSalaryN[it.key] ?: 0
            val avg = if (n > 0) (catSalary[it.key] ?: 0.0) / n else 0.0
            catArr.put(JSONObject().put("name", it.key).put("n", it.value)
                .put("avgK", Math.round(avg * 10) / 10.0))
        }
        out.put("cats", catArr)
        val dayArr = JSONArray()
        val fmt = java.text.SimpleDateFormat("MM-dd", java.util.Locale.CHINA)
        for (d in 6 downTo 0) {
            val c = java.util.Calendar.getInstance()
            c.add(java.util.Calendar.DAY_OF_YEAR, -d)
            val key = fmt.format(c.time)
            dayArr.put(JSONObject().put("d", key).put("n", dayCount[key] ?: 0))
        }
        out.put("days", dayArr)
        return out
    }

    /** 把岗位标题归一化成"岗位名"：去括号、去地域、去编码/校招后缀 */
    private fun titleKey(raw: String): String {
        var t = raw.trim()
        t = t.replace(Regex("[（(\\[【][^）)\\]】]{0,24}[）)\\]】]"), " ")
        t = t.replace(Regex("\\s*[-—|·/].*$"), " ")
        t = t.replace(Regex("(?i)(北京|上海|广州|深圳|杭州|成都|南京|武汉|西安|苏州|天津|重庆|长沙|郑州|合肥|厦门|青岛|济南|福州|东莞|佛山|宁波|无锡|珠海|沈阳|大连|昆明|南昌|贵阳|南宁|石家庄|太原|哈尔滨|长春|兰州|海口|全国)"), " ")
        t = t.replace(Regex("[0-9]{1,2}\\s*-\\s*[0-9]{1,2}\\s*[kK千万].*"), " ")
        t = t.replace(Regex("(急招|急聘|高薪|诚聘|双休|包吃住|双休|五险一金|校招|社招|实习|兼职|全职|[0-9]{4}届?[0-9]{0,4})"), " ")
        t = t.replace(Regex("\\s+"), " ").trim()
        return t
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

    fun clear() {
        writableDatabase.execSQL("DELETE FROM jobs")
    }

    private fun rawQuery(sql: String, args: Array<String>? = null, f: (android.database.Cursor) -> Int): Int {
        readableDatabase.rawQuery(sql, args).use { c -> return if (c.moveToFirst()) f(c) else 0 }
    }
}
