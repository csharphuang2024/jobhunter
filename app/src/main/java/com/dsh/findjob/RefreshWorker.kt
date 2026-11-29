package com.dsh.findjob

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class RefreshWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {

    override fun doWork(): Result {
        val ctx = applicationContext
        val prefs: SharedPreferences = ctx.getSharedPreferences("s", Context.MODE_PRIVATE)
        if (!prefs.getBoolean("autoRefresh", false)) return Result.success()
        val kw = prefs.getString("kw", "") ?: ""
        if (kw.isBlank()) return Result.success()
        val city = prefs.getString("city", "北京") ?: "北京"

        val engine = Engine(ctx)
        val latch = CountDownLatch(1)
        var newCount = 0
        val ids = ArrayList<String>()
        runCatching {
            val chs = engine.channels()
            for (i in 0 until chs.length()) {
                val o = chs.optJSONObject(i) ?: continue
                if (o.optBoolean("enabled", true)) ids.add(o.optString("id"))
            }
        }
        engine.event = { type, json ->
            if (type == "done") {
                newCount = try { JSONObject(json).optInt("newCount") } catch (e: Exception) { 0 }
                latch.countDown()
            }
        }
        Handler(Looper.getMainLooper()).post {
            try { engine.search(kw, city, ids) } catch (e: Exception) { latch.countDown() }
        }
        latch.await(150, TimeUnit.SECONDS)
        if (newCount > 0) {
            Notify.post(ctx, "发现 $newCount 个新岗位", "\"$kw\" · $city · 点开看看")
        }
        return Result.success()
    }
}
