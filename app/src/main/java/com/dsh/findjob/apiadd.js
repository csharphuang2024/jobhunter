const fs = require("fs");
let e = fs.readFileSync("Engine.kt", "utf8");
if (e.includes("private fun apiUrls")) { console.log("already"); process.exit(0); }

// 1) 站点搜索接口（页面内 fetch，带 Cookie）
e = e.replace("    // ---------------- relevance ----------------",
`    // ---------------- 站点搜索接口（在页面内 fetch，带登录 Cookie） ----------------
    private fun apiUrls(ch: Channel, keyword: String, city: CityRow): List<String>? {
        val kw = try { URLEncoder.encode(keyword, "UTF-8") } catch (e: Exception) { keyword }
        return when (ch.id) {
            "zhipin" -> (1..3).map {
                "https://www.zhipin.com/wapi/zpgeek/search/joblist.json?scene=1&query=$kw&city=${city.zhipin}&page=$it&pageSize=30"
            }
            "zhaopin" -> listOf(
                "https://fe-api.zhaopin.com/c/i/sou?start=0&pageSize=90&cityId=${city.jl}&kw=$kw&kt=3"
            )
            "51job" -> (1..2).map {
                "https://we.51job.com/api/job/search-pc?keyword=$kw&jobArea=${city.area}&pageNum=$it&pageSize=20&searchType=2"
            }
            "lagou" -> listOf(
                "https://www.lagou.com/wn/jobs/positionAjax.json?kd=$kw&city=${URLEncoder.encode(city.name, "UTF-8")}&pn=1&first=false"
            )
            else -> null
        }
    }

    private fun job(t: String, s: String, c: String, l: String, ex: String, ed: String, u: String, sn: String): JSONObject =
        JSONObject().put("t", t).put("s", s).put("c", c).put("l", l).put("e", ex).put("ed", ed).put("u", u).put("sn", sn)

    private fun parseApi(ch: Channel, text: String): List<JSONObject> {
        val out = ArrayList<JSONObject>()
        if (text.isBlank() || text.startsWith("ERR:")) return out
        val root = try { JSONObject(text) } catch (e: Exception) { return out }
        when (ch.id) {
            "zhipin" -> {
                val data = root.optJSONObject("zpData") ?: return out
                val list = data.optJSONArray("jobList") ?: return out
                for (i in 0 until list.length()) {
                    val o = list.optJSONObject(i) ?: continue
                    val id = o.optString("encryptJobId")
                    val url = if (id.isNotEmpty()) "https://www.zhipin.com/job_detail/$id.html" else ""
                    val skills = o.optJSONArray("skills")?.join(" ") ?: ""
                    out.add(job(o.optString("jobName"), o.optString("salaryDesc"), o.optString("brandName"),
                        o.optString("cityName"), o.optString("experienceName"), o.optString("degreeName"),
                        url, skills + " " + o.optString("jobLabels")))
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

    /** 在刚加载完的页面里调站点接口，拿 JSON 文本 */
    private fun apiFetch(w: WebView, urls: List<String>, cb: (List<JSONObject>) -> Unit) {
        val arr = JSONArray()
        urls.forEach { arr.put(it) }
        try {
            w.evaluateJavascript("(function(){return window.__dshStart?" + arr.toString() + ":null})()", null)
            var tries = 0
            val poll = object : Runnable {
                override fun run() {
                    if (tries++ > 20) { cb(emptyList()); return }
                    try {
                        w.evaluateJavascript("(function(){var s=window.__dshState;if(!s||!s.done)return null;return JSON.stringify(s.texts||[])})()") { raw ->
                            if (raw == null || raw == "null") main.postDelayed(this, 400)
                            else {
                                val texts = try { JSONArray(JSONTokener(raw).nextValue() as String) } catch (e: Exception) { JSONArray() }
                                val out = ArrayList<JSONObject>()
                                for (i in 0 until texts.length()) out.addAll(parseApi(channelOf(texts.optString(i)), texts.optString(i)))
                                cb(out)
                            }
                        }
                    } catch (e: Exception) { cb(emptyList()) }
                }
            }
            main.postDelayed(poll, 600)
        } catch (e: Exception) { cb(emptyList()) }
    }

    // ---------------- relevance ----------------`);
fs.writeFileSync("Engine.kt", e);
console.log("inserted api block");
