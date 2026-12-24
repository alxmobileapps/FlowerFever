package com.alxmobileapps.flowerfever.game

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * The player's progress: the same JSON object the current app keeps in localStorage "petalpop.v1" (stars, unlocked,
 * gems, lives, farm, friends, …), plus the other "petalpop.*" settings. Nothing is renamed, so cloud saves and the old
 * app's data stay compatible both ways.
 *
 * Moving over from the current app: on the first start, a hidden WebView opens the old app's own address
 * (https://localhost, the Capacitor origin) and reads its localStorage. The old data is only read, never deleted.
 */
class Save(private val ctx: Context) {
    private val file = File(ctx.filesDir, "petalpop.v1.json")
    private val kvFile = File(ctx.filesDir, "petalpop.local.json")
    var s: JSONObject = JSONObject(); private set
    /** Level 1000 is won and the night film hasn't been watched yet / the night gardens are open (nightDue, nightOpen) */
    fun nightDue() = stars(999) > 0 && s.optInt("nightSeen") == 0
    fun nightOpen() = s.optInt("nightSeen") == 1 || (unlocked > 1000 && !nightDue())
    /** takes a whole save (a cloud copy merged with this one) */
    fun replaceAll(o: JSONObject) { s = o; persist() }
    /** other localStorage keys of the old app (petalpop.sound, petalpop.music, petalpop.quality, …) */
    var kv: JSONObject = JSONObject(); private set
    val migrated get() = kv.optBoolean("__migrated")

    init { load() }
    private fun load() {
        s = try { JSONObject(file.readText()) } catch (e: Exception) { JSONObject() }
        kv = try { JSONObject(kvFile.readText()) } catch (e: Exception) { JSONObject() }
        defaults()
    }
    /** the start values of the current app (let save = { unlocked: 1, stars: {}, boost: {...}, adOnly: true }) */
    private fun defaults() {
        if (!s.has("unlocked")) s.put("unlocked", 1)
        if (!s.has("stars")) s.put("stars", JSONObject())
        if (!s.has("boost")) s.put("boost", JSONObject().put("shovel", 0).put("swap", 0).put("shuffle", 0))
        if (!s.has("adOnly")) s.put("adOnly", true)
        if (s.optInt("gemsV") != 2) { s.put("gems", 2); s.put("gemsV", 2); s.remove("gemsAt") }   // everyone starts with 2
    }
    private val main = Handler(Looper.getMainLooper())
    private var pending = false
    /** told after every change (the public profile is refreshed a little later) */
    var onPersist: (() -> Unit)? = null
    fun persist() {
        s.put("savedAt", System.currentTimeMillis()); onPersist?.invoke()
        if (pending) return; pending = true
        main.postDelayed({ pending = false; writeNow() }, 300)
    }
    fun writeNow() { try { val tmp = File(file.path + ".tmp"); tmp.writeText(s.toString()); tmp.renameTo(file) } catch (_: Exception) {} }
    fun setKv(k: String, v: String?) { if (v == null) kv.remove(k) else kv.put(k, v); try { kvFile.writeText(kv.toString()) } catch (_: Exception) {} }
    fun getKv(k: String): String? = if (kv.has(k)) kv.optString(k) else null
    fun replace(o: JSONObject) { s = o; defaults(); persist() }

    // ---------- moving over from the current app ----------
    /** reads the old app's localStorage once; [done] gets true if a save was found */
    @SuppressLint("SetJavaScriptEnabled")
    fun migrate(done: (Boolean) -> Unit) {
        if (migrated) { done(false); return }
        val wv = WebView(ctx); wv.settings.javaScriptEnabled = true; wv.settings.domStorageEnabled = true
        var finished = false
        fun finish(found: Boolean) { if (finished) return; finished = true; main.post { try { wv.destroy() } catch (_: Exception) {} }; done(found) }
        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (request.url.host == "localhost") return WebResourceResponse("text/html", "utf-8", "<!doctype html><title>.</title>".byteInputStream())
                return null
            }
            override fun onPageFinished(view: WebView, url: String) {
                view.evaluateJavascript("(function(){var o={};for(var i=0;i<localStorage.length;i++){var k=localStorage.key(i);o[k]=localStorage.getItem(k);}return JSON.stringify(o);})()") { res ->
                    var found = false
                    try {
                        val all = JSONObject(JSONArray("[$res]").getString(0))
                        val old = all.optString("petalpop.v1", "")
                        if (old.isNotEmpty()) {
                            val o = JSONObject(old)
                            // keep whichever is further along if this phone already has a native save (never lose progress)
                            if (!file.exists() || o.optInt("unlocked") >= s.optInt("unlocked")) { s = o; defaults(); writeNow() }
                            found = true
                        }
                        for (k in all.keys()) if (k != "petalpop.v1") kv.put(k, all.getString(k))
                    } catch (_: Exception) {}
                    kv.put("__migrated", true); try { kvFile.writeText(kv.toString()) } catch (_: Exception) {}
                    finish(found)
                }
            }
        }
        main.postDelayed({ finish(false) }, 15000)
        wv.loadUrl("https://localhost/")
    }

    // ---------- helpers used everywhere (same names as the original) ----------
    fun obj(k: String): JSONObject = s.optJSONObject(k) ?: JSONObject().also { s.put(k, it) }
    var unlocked: Int get() = s.optInt("unlocked", 1); set(v) { s.put("unlocked", v) }
    var gems: Int get() = s.optInt("gems", 0); set(v) { s.put("gems", v) }
    fun stars(i: Int) = obj("stars").optInt(i.toString(), 0)
    fun setStars(i: Int, v: Int) { obj("stars").put(i.toString(), v) }

    /** the phone's clock went backwards (more than 5 min before the latest time seen): hold time-based rewards */
    fun clockOK(): Boolean { val now = System.currentTimeMillis(); val mx = s.optLong("maxT", 0); if (now + 300_000 < mx) return false; if (now > mx) s.put("maxT", now); return true }
    fun todayKey(): String { val d = Calendar.getInstance(); return "${d.get(Calendar.YEAR)}-${d.get(Calendar.MONTH) + 1}-${d.get(Calendar.DAY_OF_MONTH)}" }
    fun weekKey(): String {
        val d = Calendar.getInstance(); val j = Calendar.getInstance().apply { set(d.get(Calendar.YEAR), 0, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0) }
        val days = (d.timeInMillis - j.timeInMillis) / 864e5; val jDay = j.get(Calendar.DAY_OF_WEEK) - 1
        return "${d.get(Calendar.YEAR)}w${kotlin.math.ceil((days + jDay + 1) / 7).toInt()}"
    }

    // lives: 5 max, one comes back every 30 minutes
    val MAX_LIVES = 5; val LIFE_MS = 30 * 60 * 1000L; val REFILL_GEMS = 12
    fun lives(): Int {
        if (!s.has("lives") || s.isNull("lives")) { s.put("lives", MAX_LIVES); s.put("lifeT", System.currentTimeMillis()) }
        val n = s.optInt("lives")
        if (n >= MAX_LIVES) { s.put("lifeT", System.currentTimeMillis()); return MAX_LIVES }
        val lifeT = s.optLong("lifeT", System.currentTimeMillis())
        val gained = if (clockOK()) floor((System.currentTimeMillis() - lifeT).toDouble() / LIFE_MS).toInt() else 0
        if (gained > 0) { val nn = min(MAX_LIVES, n + gained); s.put("lives", nn); s.put("lifeT", if (nn >= MAX_LIVES) System.currentTimeMillis() else lifeT + gained * LIFE_MS); persist() }
        return s.optInt("lives")
    }
    fun nextLifeMs(): Long = if (lives() >= MAX_LIVES) 0 else LIFE_MS - (System.currentTimeMillis() - s.optLong("lifeT"))
    fun addLives(n: Int) { val was = lives(); s.put("lives", max(0, min(MAX_LIVES, was + n))); if (was >= MAX_LIVES && s.optInt("lives") < MAX_LIVES) s.put("lifeT", System.currentTimeMillis()); persist() }
    fun freeLives(): Int { if (s.opt("freeLife") == true) s.put("freeLife", 1); return s.optInt("freeLife", 0) }
    fun addGems(n: Int) { gems = max(0, gems + n); persist() }

    // rewarded ads: each kind has its own daily limit
    val AD_CAPS = mapOf("gems" to 3, "life" to 5, "x2" to 5, "lifeline" to 10)
    fun adLeft(k: String): Int { if (!clockOK()) return 0; val d = todayKey(); var a = s.optJSONObject("ads"); if (a == null || a.optString("d") != d) { a = JSONObject().put("d", d); s.put("ads", a) }; return max(0, (AD_CAPS[k] ?: 0) - a.optInt(k, 0)) }
    fun adUsed(k: String) { adLeft(k); val a = s.getJSONObject("ads"); a.put(k, a.optInt(k, 0) + 1); persist() }

    // the garden's coins and water (farm() of the original: only the parts the rewards need; the garden screen fills the rest)
    fun farm(): JSONObject {
        val f = obj("farm")
        if (!f.has("coins") || f.isNull("coins")) { f.put("coins", 100); f.put("water", 5); f.put("xp", 0); f.put("house", "h1"); f.put("houses", JSONArray().put("h1")); f.put("beds", JSONArray().put(JSONObject().put("open", 1))) }
        return f
    }
    fun addWater(n: Int): Int { val f = farm(); var wq = f.optInt("wq", 0) + n; val whole = wq / 3; wq -= whole * 3; f.put("wq", wq); f.put("water", f.optInt("water") + whole); return whole }
    fun farmReward(coins: Int, water: Int): Int { val f = farm(); f.put("coins", f.optInt("coins") + coins); val got = addWater(water); persist(); return got }
}
