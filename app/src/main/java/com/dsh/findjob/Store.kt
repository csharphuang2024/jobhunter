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

    fun clear() {
        writableDatabase.execSQL("DELETE FROM jobs")
    }

    private fun rawQuery(sql: String, args: Array<String>? = null, f: (android.database.Cursor) -> Int): Int {
        readableDatabase.rawQuery(sql, args).use { c -> return if (c.moveToFirst()) f(c) else 0 }
    }
}
