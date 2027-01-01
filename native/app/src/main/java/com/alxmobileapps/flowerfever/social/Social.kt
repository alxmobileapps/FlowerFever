package com.alxmobileapps.flowerfever.social

import com.alxmobileapps.flowerfever.game.Save
import com.alxmobileapps.flowerfever.garden.Farm
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Calendar

/**
 * Player ID, public profile, water and coin gifts, friends, blocked players and the level Top 3 — the same rules
 * and documents as the current app (socEnsure, socPublish, socWater, socGift, socClaim*, lvTop*), so players on the
 * old and the new app see each other.
 */
class Social(val save: Save, val levelsCount: Int) {
    /** network work: a failed Firebase call (offline, not signed in, refused) never closes the game */
    val scope = MainScope() + CoroutineExceptionHandler { _, e -> android.util.Log.w("FlowerFever", "social: $e") }
    companion object {
        const val INVITE_GEMS = 10; const val INVITE_LEVEL = 5
        const val FRIENDS_MAX = 60; const val WATER_GIVE_MAX = 5; const val WATER_GET_MAX = 10; const val COIN_GIFT = 100; const val COIN_GET_MAX = 300; const val GIFT_XP = 2; const val WATER_XP = 1
        const val SYNC_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"; const val FL_ASK_MS = 24 * 3600 * 1000L; const val TOP_MS = 600000L; const val TOP_MAX = 5e6
        val NICK_BAD = listOf("fuck", "fuk", "fck", "shit", "bitch", "cunt", "asshole", "bastard", "whore", "slut", "nigg", "faggot", "retard", "rapist", "porn", "penis", "vagina", "boob", "puta", "putang", "tangina", "tanginamo", "gago", "ulol", "tarantado", "kantot", "kupal", "pakyu", "pakshet", "burat", "pokpok", "hindot", "punyeta", "pucha", "jakol", "bilat", "kingina", "inamo", "motherf", "dickhead", "pussy")
        val NICK_BAD_WORD = listOf("sex", "dick", "cock", "tanga", "bobo", "titi", "puke", "suso", "tae", "leche", "shet", "inutil", "kiki", "nazi", "hitler", "kill", "die")
        fun looksLikePhone(t: String) = Regex("[0-9OoIl|]{7,}").findAll(t.replace(Regex("[\\s\\-.+()]"), "")).any { it.value.any { c -> c.isDigit() } }
        fun nickProblem(v: String): String {
            val t = v.replace(Regex("\\s+"), " ").trim()
            if (t.length < 2) return "Please use at least 2 letters."
            if (t.length > com.alxmobileapps.flowerfever.ui.NAME_MAX) return "Please use ${com.alxmobileapps.flowerfever.ui.NAME_MAX} letters or fewer."
            if (Regex("https?:|www\\.|\\.com|@", RegexOption.IGNORE_CASE).containsMatchIn(t)) return "Please don't use links or emails in your name."
            if (looksLikePhone(t)) return "Please don't use your phone number. Type your name 🌷"
            val leet = t.lowercase().replace(Regex("[4@]"), "a").replace("3", "e").replace(Regex("[1!|]"), "i").replace("0", "o").replace(Regex("[5$]"), "s").replace("7", "t")
            val joined = leet.replace(Regex("[^a-z]"), ""); val words = leet.split(Regex("[^a-z]+")).filter { it.isNotEmpty() }
            if (NICK_BAD.any { joined.contains(it) } || words.any { it in NICK_BAD_WORD }) return "Please choose a kinder name 🌷"
            return ""
        }
        fun pidShow(p: String) = if (p.length > 2) p.take(2) + "-" + p.drop(2) else p
        fun pidParse(v0: String): String { var v = v0.uppercase().replace(Regex("[^A-Z0-9]"), ""); if (v.length == 6) v = "FF$v"; return if (Regex("^FF[A-Z0-9]{6}$").matches(v)) v else "" }
        fun firstName(s: String) = s.trim().split(Regex("\\s+")).firstOrNull() ?: ""
        fun dayKey(): String { val d = Calendar.getInstance(); return "%d%02d%02d".format(d.get(Calendar.YEAR), d.get(Calendar.MONTH) + 1, d.get(Calendar.DAY_OF_MONTH)) }
    }
    private val s get() = save.s
    val pid get() = s.optString("pid")
    fun pidNew(): String { val r = SecureRandom(); return "FF" + (0 until 6).joinToString("") { SYNC_CHARS[r.nextInt(SYNC_CHARS.length)].toString() } }
    fun ensure() { var ch = false; if (s.optString("pid").isEmpty()) { s.put("pid", pidNew()); ch = true }; if (s.optString("nick").isEmpty()) { s.put("nick", "Gardener " + pid.takeLast(4)); ch = true }; if (ch) save.persist() }
    fun isBlocked(p: String) = s.optJSONArray("blocked")?.let { a -> (0 until a.length()).any { a.optString(it) == p } } ?: false
    private fun dayMap(k: String) = s.optJSONObject(k)
    fun wateredToday(p: String) = dayMap("watered")?.optString(p) == dayKey()
    fun giftedToday(p: String) = dayMap("gifted")?.optString(p) == dayKey()
    fun friends(): JSONArray = s.optJSONArray("friends") ?: JSONArray().also { s.put("friends", it) }
    fun isFriend(p: String) = friends().let { a -> (0 until a.length()).any { a.optJSONObject(it)?.optString("p") == p } }
    fun addFriend(x: JSONObject) {
        val p = x.optString("p"); if (p.isEmpty() || p == pid) return
        val a = friends(); var old = JSONObject(); val keep = JSONArray()
        for (i in 0 until a.length()) { val y = a.optJSONObject(i) ?: continue; if (y.optString("p") == p) old = y else keep.put(y) }
        for (k in x.keys()) old.put(k, x.get(k)); old.put("at", System.currentTimeMillis())
        val out = JSONArray().put(old); for (i in 0 until keep.length()) if (out.length() < FRIENDS_MAX) out.put(keep.get(i)); s.put("friends", out)
    }

    // ---------- my public profile ----------
    private fun gardenPublic(): String {
        val f = Farm.farm(save)
        fun pl(p: JSONObject?): Any = if (p != null && Farm.SEEDS.containsKey(p.optString("b"))) JSONArray().put(p.optString("b")).put(Math.round(p.optDouble("at"))).put(Math.round(p.optDouble("ms"))) else 0
        fun arr(st: JSONObject) = JSONArray().put(if (st.optInt("open") == 1) 1 else 0).put(JSONArray().also { a -> val pls = st.optJSONArray("plots") ?: JSONArray(); for (i in 0 until pls.length()) a.put(pl(pls.optJSONObject(i))) })
        val a = JSONObject(); val areas = f.optJSONObject("areas") ?: JSONObject(); for (k in areas.keys()) a.put(k, arr(areas.getJSONObject(k)))
        val b = JSONArray(); val beds = f.getJSONArray("beds"); for (i in 0 until beds.length()) b.put(arr(beds.getJSONObject(i)))
        return JSONObject().put("h", f.optString("house")).put("x", f.optInt("xp")).put("pt", f.optJSONObject("pets") ?: JSONObject()).put("b", b).put("a", a).toString()
    }
    private fun stars(): Int { val st = s.optJSONObject("stars") ?: return 0; return st.keys().asSequence().sumOf { st.optInt(it) } }
    private fun profileData(uid: String): JSONObject {
        val d = JSONObject().put("uid", uid).put("name", s.optString("nick")).put("av", s.optString("avatar", "0").toIntOrNull() ?: 0).put("lv", s.optInt("unlocked", 1)).put("stars", stars())
            .put("glv", Farm.level(Farm.farm(save).optInt("xp")).lv).put("g", gardenPublic()).put("at", System.currentTimeMillis())
        if (s.optBoolean("hideMe")) d.put("hide", true)
        s.optJSONObject("flAsk")?.let { a -> val sd = Farm.SEEDS[a.optString("f")]; val at = a.optLong("at"); val now = System.currentTimeMillis()
            if (sd != null && (sd.r == "Common" || sd.r == "Uncommon") && at > 0 && now - at < FL_ASK_MS && at < now + 3600000) d.put("ask", JSONObject().put("f", a.optString("f")).put("at", at)) }
        return d
    }
    private var last = ""; private var lastAt = 0L; private var busy: Deferred<Boolean>? = null; var lastErr: Exception? = null
    private fun isDenied(e: Exception?) = e != null && Regex("permission|denied|insufficient", RegexOption.IGNORE_CASE).containsMatchIn("${e.javaClass.simpleName} ${e.message}")
    fun why(e: Exception?): String { val t = "${e?.javaClass?.simpleName} ${e?.message}"
        if (Regex("not signed in|anonymous|operation-not-allowed|admin-restricted", RegexOption.IGNORE_CASE).containsMatchIn(t)) return "Friends' gardens can't sign in yet. (Firebase: turn on Anonymous sign-in.)"
        if (isDenied(e)) return "Friends' gardens are switched off on the server. (Firebase: publish the Firestore rules.)"
        return "Couldn't reach the garden. Check your internet and try again." }
    suspend fun publish(force: Boolean = false): Boolean {
        busy?.let { return it.await() }
        val job = scope.async {
            ensure()
            val uid = Fb.uid() ?: run { lastErr = Exception("not signed in"); return@async false }
            val d = profileData(uid); val sig = JSONObject(d.toString()).put("at", 0).toString()
            if (!force && sig == last && System.currentTimeMillis() - lastAt < 270000) return@async true
            try { Fb.set("profiles/$pid", d); last = sig; lastAt = System.currentTimeMillis(); lastErr = null; true }
            catch (e: Exception) { lastErr = e
                if (!isDenied(e)) return@async false
                val other = try { Fb.get("profiles/$pid") } catch (e2: Exception) { return@async false }
                if (other == null || other.optString("uid") == uid) return@async false
                s.put("pid", pidNew()); if (Regex("^Gardener [A-Z0-9]{4}$").matches(s.optString("nick"))) s.put("nick", "Gardener " + pid.takeLast(4)); save.persist()
                try { Fb.set("profiles/$pid", d.put("name", s.optString("nick"))); last = sig; lastAt = System.currentTimeMillis(); true } catch (e4: Exception) { false } }
        }
        busy = job; return try { job.await() } finally { busy = null }
    }
    private var soonJob: Job? = null
    fun soon() { soonJob?.cancel(); soonJob = scope.launch { delay(if (System.currentTimeMillis() - lastAt > 120000) 8000 else 60000); publish() } }
    suspend fun forget() { if (pid.isEmpty()) return; try { Fb.del("profiles/$pid") } catch (_: Exception) {}; last = "" }

    // ---------- gifts ----------
    class Result(val ok: Boolean = false, val msg: String = "", val got: Int = 0, val short: Boolean = false)
    private fun putDay(k: String, p: String) { val today = dayKey(); val o = JSONObject(); dayMap(k)?.let { m -> for (x in m.keys()) if (m.optString(x) == today) o.put(x, today) }; o.put(p, today); s.put(k, o) }
    suspend fun water(p: String, name: String): Result {
        if (wateredToday(p)) return Result(msg = "You already watered this garden today.")
        if (!publish()) return Result(msg = why(lastErr))
        val today = dayKey()
        try { Fb.set("profiles/$p/water/${pid}_$today", JSONObject().put("from", pid).put("name", s.optString("nick")).put("day", today).put("at", System.currentTimeMillis())) }
        catch (e: Exception) { if (!isDenied(e)) return Result(msg = why(e)); putDay("watered", p); save.persist(); return Result(msg = "You already watered this garden today.") }
        putDay("watered", p)
        var g = s.optJSONObject("waterGave"); if (g == null || g.optString("d") != today) { g = JSONObject().put("d", today).put("n", 0); s.put("waterGave", g) }
        var got = 0; if (g.optInt("n") < WATER_GIVE_MAX) { g.put("n", g.optInt("n") + 1); got = 1; val f = Farm.farm(save); f.put("water", f.optInt("water") + 1); f.put("xp", f.optInt("xp") + WATER_XP) }
        addFriend(JSONObject().put("p", p).put("n", name)); save.persist(); return Result(ok = true, got = got)
    }
    fun gardenStarted(): Boolean { val f = s.optJSONObject("farm") ?: return false; if (f.optInt("tut") == 1 || f.optInt("xp") > 0) return true
        return Farm.farm(save).let { ff -> val l = ArrayList<JSONObject>(); val b = ff.getJSONArray("beds"); for (i in 0 until b.length()) l.add(b.getJSONObject(i)); ff.optJSONObject("areas")?.let { a -> for (k in a.keys()) l.add(a.getJSONObject(k)) }
            l.any { st -> val pl = st.optJSONArray("plots") ?: JSONArray(); (0 until pl.length()).any { pl.optJSONObject(it) != null } } } }
    val GIFT_LOCKED = "Plant your first flower in My Garden first. Then you can send coin gifts to friends."
    suspend fun gift(p: String, name: String): Result {
        if (!gardenStarted()) return Result(msg = GIFT_LOCKED)
        if (giftedToday(p)) return Result(msg = "You already sent a gift to this friend today.")
        val f = Farm.farm(save); if (f.optInt("coins") < COIN_GIFT) return Result(msg = "You need $COIN_GIFT flower coins to send a gift.", short = true)
        if (!publish()) return Result(msg = why(lastErr))
        val today = dayKey()
        try { Fb.set("profiles/$p/coins/${pid}_$today", JSONObject().put("from", pid).put("name", s.optString("nick")).put("day", today).put("n", COIN_GIFT).put("at", System.currentTimeMillis())) }
        catch (e: Exception) { if (!isDenied(e)) return Result(msg = why(e)); putDay("gifted", p); save.persist(); return Result(msg = "You already sent a gift to this friend today.") }
        f.put("coins", f.optInt("coins") - COIN_GIFT); f.put("xp", f.optInt("xp") + GIFT_XP); putDay("gifted", p)
        addFriend(JSONObject().put("p", p).put("n", name)); save.persist(); return Result(ok = true)
    }
    /** what friends sent since last time, for the "Gifts from friends" window */
    class News(val names: MutableList<String> = ArrayList(), var gain: Int = 0, val cnames: MutableList<String> = ArrayList(), var coins: Int = 0, val fl: MutableList<Pair<String, String>> = ArrayList(), var flMax: Boolean = false, val inv: MutableList<String> = ArrayList())
    var news: News? = null
    suspend fun claimCoins() {
        if (pid.isEmpty()) return
        val docs = try { Fb.list("profiles/$pid/coins") } catch (e: Exception) { return }; if (docs.isEmpty()) return
        val today = dayKey(); var cg = s.optJSONObject("coinGot"); if (cg == null || cg.optString("d") != today) { cg = JSONObject().put("d", today).put("n", 0); s.put("coinGot", cg) }
        val names = ArrayList<String>(); var gain = 0
        for ((id, d) in docs.sortedBy { it.second.optLong("at") }) {
            if (cg.optInt("n") + COIN_GIFT > COIN_GET_MAX) break
            try { Fb.del("profiles/$pid/coins/$id") } catch (e: Exception) { continue }
            val from = d.optString("from"); if (from.isNotEmpty() && isBlocked(from)) continue
            val nm = d.optString("name").take(16); if (nm.isNotEmpty() && nm !in names) names.add(nm)
            if (from.isNotEmpty()) addFriend(JSONObject().put("p", from).put("n", nm).put("gb", today))
            cg.put("n", cg.optInt("n") + COIN_GIFT); gain += COIN_GIFT }
        if (gain > 0) { val f = Farm.farm(save); f.put("coins", f.optInt("coins") + gain); save.persist() }
        if (names.isNotEmpty()) { val n = news ?: News().also { news = it }; n.cnames.addAll(names); n.coins += gain }
    }
    // ---------- Invite friends: 10 💎 for every friend who installs and reaches Level 5 (one count per phone) ----------
    fun inviteLink() = "https://play.google.com/store/apps/details?id=com.alxmobileapps.flowerfever&referrer=" + java.net.URLEncoder.encode("ref=$pid", "UTF-8")
    /** this phone, as a one-way code (the same for every account on it); the raw id never leaves the phone */
    fun deviceKey(ctx: android.content.Context): String {
        val id = android.provider.Settings.Secure.getString(ctx.contentResolver, android.provider.Settings.Secure.ANDROID_ID) ?: "none"
        return java.security.MessageDigest.getInstance("SHA-256").digest("ff-device-v1:$id".toByteArray()).joinToString("") { "%02x".format(it) }.take(32)
    }
    /** a new player who came through an invite link (Play Store install referrer): who invited them */
    fun readReferrer(ctx: android.content.Context) {
        if (s.has("refChecked") || s.optString("refBy").isNotEmpty()) return
        val c = com.android.installreferrer.api.InstallReferrerClient.newBuilder(ctx).build()
        try { c.startConnection(object : com.android.installreferrer.api.InstallReferrerStateListener {
            override fun onInstallReferrerSetupFinished(code: Int) {
                try { if (code == com.android.installreferrer.api.InstallReferrerClient.InstallReferrerResponse.OK) {
                    val ref = c.installReferrer.installReferrer ?: ""; val m = Regex("ref=([A-Za-z0-9-]+)").find(java.net.URLDecoder.decode(ref, "UTF-8"))
                    val by = m?.let { pidParse(it.groupValues[1]) } ?: ""
                    if (by.isNotEmpty() && by != pid && s.optInt("unlocked", 1) <= INVITE_LEVEL) s.put("refBy", by) }
                    s.put("refChecked", 1); save.persist() } catch (_: Exception) {} finally { try { c.endConnection() } catch (_: Exception) {} } }
            override fun onInstallReferrerServiceDisconnected() {} }) } catch (_: Exception) {}
    }
    /** typed in Profile ("Who invited you?"): "" when fine, else what is wrong */
    suspend fun setInviter(code: String): String {
        val by = pidParse(code); if (by.isEmpty()) return "That doesn't look like a Player ID."
        if (by == pid) return "That's your own Player ID."
        if (s.optInt("unlocked", 1) > INVITE_LEVEL + 1) return "This is only for new players."
        val p = try { Fb.get("profiles/$by") } catch (e: Exception) { return "No connection. Try again." } ?: return "No player with that ID."
        s.put("refBy", by); s.put("refByName", p.optString("name").take(16)); save.persist(); return ""
    }
    /** after Level 5: tell the inviter (once per phone; a second account on the same phone does not count) */
    suspend fun inviteReport(ctx: android.content.Context) {
        val by = s.optString("refBy"); if (by.isEmpty() || s.optInt("refDone") == 1 || pid.isEmpty() || s.optInt("unlocked", 1) <= INVITE_LEVEL) return
        val dev = deviceKey(ctx)
        // after a refusal, try again at most every 6 hours (the rules may not be live yet); give up after 60 days
        val now = System.currentTimeMillis()
        if (now - s.optLong("refTry") < 6 * 3600_000L) return
        if (s.optLong("refFirst") == 0L) { s.put("refFirst", now); save.persist() }
        fun denied(e: Exception) = (e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code == com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
        // the phone record may already be ours from an earlier try that lost its connection before the invite was written:
        // a refusal here is not the end — the invite write below decides (the rules accept it only if the record is ours)
        try { Fb.set("devices/$dev", JSONObject().put("by", by).put("p", pid).put("at", System.currentTimeMillis())) }
        catch (e: Exception) { if (!denied(e)) return }
        try { Fb.set("profiles/$by/invites/$pid", JSONObject().put("from", pid).put("name", s.optString("nick").take(16)).put("dev", dev).put("at", System.currentTimeMillis())); s.put("refDone", 1); save.persist() }
        catch (e: Exception) { if (denied(e)) { s.put("refTry", now); if (now - s.optLong("refFirst") > 60 * 86400_000L) s.put("refDone", 1); save.persist() } }
    }
    /** the inviter: 10 💎 for each friend who reached Level 5 */
    suspend fun claimInvites() {
        if (pid.isEmpty()) return
        val docs = try { Fb.list("profiles/$pid/invites") } catch (e: Exception) { return }; if (docs.isEmpty()) return
        val names = ArrayList<String>()
        for ((id, d) in docs) { try { Fb.del("profiles/$pid/invites/$id") } catch (e: Exception) { continue }
            save.addGems(INVITE_GEMS); names.add(d.optString("name").take(16).ifEmpty { "A friend" })
            addFriend(JSONObject().put("p", d.optString("from")).put("n", d.optString("name").take(16))) }
        if (names.isNotEmpty()) { val n = news ?: News().also { news = it }; n.inv.addAll(names) }
    }
    suspend fun claimWater() {
        if (pid.isEmpty()) return
        val docs = try { Fb.list("profiles/$pid/water") } catch (e: Exception) { return }; if (docs.isEmpty()) return
        val today = dayKey(); var wg = s.optJSONObject("waterGot"); if (wg == null || wg.optString("d") != today) { wg = JSONObject().put("d", today).put("n", 0); s.put("waterGot", wg) }
        val names = ArrayList<String>(); var gain = 0
        for ((id, d) in docs) {
            try { Fb.del("profiles/$pid/water/$id") } catch (e: Exception) { continue }
            val from = d.optString("from"); if (from.isNotEmpty() && isBlocked(from)) continue
            val nm = d.optString("name").take(16); if (nm.isNotEmpty() && nm !in names) names.add(nm)
            if (from.isNotEmpty()) addFriend(JSONObject().put("p", from).put("n", nm).put("wb", today))
            if (wg.optInt("n") < WATER_GET_MAX) { wg.put("n", wg.optInt("n") + 1); gain++ } }
        if (gain > 0) { val f = Farm.farm(save); f.put("water", f.optInt("water") + gain) }
        save.persist()
        if (names.isNotEmpty()) { val n = news ?: News().also { news = it }; n.names.addAll(names); n.gain += gain }
    }
    suspend fun block(p: String, name: String) {
        val b = s.optJSONArray("blocked") ?: JSONArray(); val set = LinkedHashSet<String>(); for (i in 0 until b.length()) set.add(b.optString(i)); set.add(p)
        s.put("blocked", JSONArray(set.toList().takeLast(200)))
        val fr = friends(); val keep = JSONArray(); for (i in 0 until fr.length()) fr.optJSONObject(i)?.let { if (it.optString("p") != p) keep.put(it) }; s.put("friends", keep); save.persist()
        if (pid.isEmpty()) return
        try { Fb.set("reports/${pid}_$p", JSONObject().put("pid", p).put("name", name.take(16)).put("by", pid).put("why", "blocked").put("at", System.currentTimeMillis())) } catch (_: Exception) {}
    }

    // ---------- flowers: ask friends for one, send one to a friend who asks (FLOWER_ASK_PATCH) ----------
    val FL_GIVE_MAX = 5; val FL_GET_MAX = 5; val FL_XP = 2
    fun flAskable(id: String) = Farm.SEEDS[id]?.let { it.r == "Common" || it.r == "Uncommon" } ?: false
    fun flAskLive(a: JSONObject?): Boolean { if (a == null) return false; val at = a.optLong("at"); val now = System.currentTimeMillis(); return flAskable(a.optString("f")) && at > 0 && now - at < FL_ASK_MS && at < now + 3600000 }
    fun flSentToday(p: String) = dayMap("flSent")?.optString(p) == dayKey()
    fun flGaveToday() = s.optJSONObject("flGave")?.takeIf { it.optString("d") == dayKey() }?.optInt("n") ?: 0
    fun flInv(): JSONObject { val f = Farm.farm(save); return f.optJSONObject("inv") ?: JSONObject().also { f.put("inv", it) } }
    var keptNeed: (String) -> Int = { 0 }
    fun flOpenAsk(x: JSONObject?): JSONObject? { if (x == null) return null; val p = x.optString("p"); if (p.isEmpty() || isBlocked(p)) return null; val a = x.optJSONObject("ask"); return if (flAskLive(a) && !flSentToday(p)) a else null }
    fun flFriendAsks(): Boolean { val fr = friends(); return (0 until fr.length()).any { i -> val a = flOpenAsk(fr.optJSONObject(i)); a != null && flInv().optInt(a.optString("f")) > 0 } }
    /** the small note on the Home "Friends' Gardens" row */
    fun badge(): String { val n = news; if (n != null) { val k = n.names.size + n.cnames.size + n.fl.size; if (k > 0) return (if (n.fl.isNotEmpty()) "🌷" else if (n.cnames.isNotEmpty()) "🎁" else "💧") + k }; return if (flFriendAsks()) "🌷" else "" }
    suspend fun flAsk(id: String): Boolean { if (!flAskable(id)) return false; s.put("flAsk", JSONObject().put("f", id).put("at", System.currentTimeMillis())); save.persist(); return publish(true) }
    suspend fun flSend(p: String, name: String, id: String): Result {
        if (!gardenStarted()) return Result(msg = "Plant your first flower in My Garden first. Then you can send flowers to friends.")
        if (!flAskable(id)) return Result(msg = "Only Common and Uncommon flowers can be sent.")
        if (flSentToday(p)) return Result(msg = "You already sent a flower to this friend today.")
        if (flGaveToday() >= FL_GIVE_MAX) return Result(msg = "You've sent $FL_GIVE_MAX flowers today. You can send more tomorrow.")
        if (flInv().optInt(id) < 1) return Result(msg = "You don't have a ${Farm.SEEDS[id]?.n} yet.")
        if (!publish()) return Result(msg = why(lastErr))
        val today = dayKey()
        try { Fb.set("profiles/$p/flowers/${pid}_$today", JSONObject().put("from", pid).put("name", s.optString("nick")).put("day", today).put("f", id).put("at", System.currentTimeMillis())) }
        catch (e: Exception) { if (!isDenied(e)) return Result(msg = why(e)); putDay("flSent", p); save.persist(); return Result(msg = "You already sent a flower to this friend today.") }
        val f = Farm.farm(save); flInv().put(id, flInv().optInt(id) - 1); f.put("xp", f.optInt("xp") + FL_XP); f.put("water", f.optInt("water") + 1)
        putDay("flSent", p); s.put("flGave", JSONObject().put("d", today).put("n", flGaveToday() + 1))
        addFriend(JSONObject().put("p", p).put("n", name)); save.persist(); return Result(ok = true)
    }
    suspend fun claimFlowers() {
        if (pid.isEmpty()) return
        val docs = try { Fb.list("profiles/$pid/flowers") } catch (e: Exception) { return }; if (docs.isEmpty()) return
        val today = dayKey(); var fg = s.optJSONObject("flGot"); if (fg == null || fg.optString("d") != today) { fg = JSONObject().put("d", today).put("n", 0); s.put("flGot", fg) }
        val got = ArrayList<Pair<String, String>>(); var full = false; var askDone = false
        for ((id, d) in docs.sortedBy { it.second.optLong("at") }) {
            val from = d.optString("from"); val bad = !flAskable(d.optString("f")) || (from.isNotEmpty() && isBlocked(from))
            if (!bad && fg.optInt("n") >= FL_GET_MAX) { full = true; break }
            try { Fb.del("profiles/$pid/flowers/$id") } catch (e: Exception) { continue }
            if (bad) continue
            val name = d.optString("name", "A friend").take(16); val fl = d.optString("f")
            flInv().put(fl, flInv().optInt(fl) + 1); fg.put("n", fg.optInt("n") + 1); got.add(name to fl)
            if (from.isNotEmpty()) addFriend(JSONObject().put("p", from).put("n", name).put("gb", today))
            if (flAskLive(s.optJSONObject("flAsk")) && s.optJSONObject("flAsk")?.optString("f") == fl) askDone = true }
        if (askDone) s.remove("flAsk")
        save.persist(); if (askDone) publish(true)
        if (got.isNotEmpty()) { val n = news ?: News().also { news = it }; n.fl.addAll(got); if (full) n.flMax = true }
    }
    suspend fun refreshAsks() { val fr = friends(); for (i in 0 until minOf(20, fr.length())) { val x = fr.optJSONObject(i) ?: continue; try { val d = Fb.get("profiles/" + x.optString("p")) ?: continue; if (d.has("ask")) x.put("ask", d.get("ask")) else x.remove("ask") } catch (_: Exception) {} } }

    // ---------- other players (PLAYERS_PATCH): the most recent players and friends, kept 10 minutes ----------
    private val PL_MS = 600000L
    private fun cacheGet(k: String): JSONArray? = try { val o = JSONObject(save.getKv(k) ?: return null); if (System.currentTimeMillis() - o.optLong("t") < PL_MS) o.optJSONArray("list") else null } catch (e: Exception) { null }
    private fun cachePut(k: String, a: JSONArray) = save.setKv(k, JSONObject().put("t", System.currentTimeMillis()).put("list", a).toString())
    suspend fun playersNow(force: Boolean = false): JSONArray {
        if (!force) cacheGet("ff.plc")?.let { return it }
        val out = JSONArray()
        try { for ((id, d) in Fb.recent(30)) { d.put("p", id); if (id != pid && !d.optBoolean("hide") && d.optLong("at") > 0 && d.optString("name").isNotEmpty() && System.currentTimeMillis() - d.optLong("at") < 86400000L) out.put(d) } } catch (e: Exception) { return cacheGet("ff.plc") ?: out }
        cachePut("ff.plc", out); return out
    }
    /** the Home "🟢 N playing now" line (homeNow): real numbers only, and only from 50 up */
    fun nowLine(): String { val list = try { JSONObject(save.getKv("ff.plc") ?: return "").optJSONArray("list") } catch (e: Exception) { null } ?: return ""
        var n = 1; for (i in 0 until list.length()) if (System.currentTimeMillis() - list.optJSONObject(i).optLong("at") < 600000L) n++
        return if (n >= 50) "🟢 ${if (n >= 100) "100+" else n.toString()} playing now" else "" }
    // live gifts (socWatch): a friend's water, coins or flowers are claimed within a second
    private var watchPid = ""; private val unwatch = ArrayList<() -> Unit>(); private var pingJob: Job? = null
    suspend fun watchGifts(claim: suspend () -> Unit) {
        if (pid.isEmpty() || watchPid == pid) return
        unwatch.forEach { it() }; unwatch.clear(); watchPid = pid
        for (k in listOf("water", "coins", "flowers", "invites")) try { unwatch.add(Fb.watch("profiles/$pid/$k") { n -> if (n > 0) { pingJob?.cancel(); pingJob = scope.launch { delay(600); claim() } } }) } catch (e: Exception) { watchPid = "" }
    }
    suspend fun friendsNow(): JSONArray {
        cacheGet("ff.frc")?.let { return it }
        val out = JSONArray(); val fr = friends()
        for (i in 0 until minOf(20, fr.length())) { val x = fr.optJSONObject(i) ?: continue
            try { val d = Fb.get("profiles/" + x.optString("p")) ?: continue
                x.put("n", d.optString("name", x.optString("n")).take(16)); x.put("lv", d.opt("lv")); x.put("glv", d.opt("glv")); x.put("av", d.opt("av")); x.put("at", d.opt("at"))
                d.put("p", x.optString("p")); d.put("friend", 1); out.put(d) } catch (_: Exception) {} }
        cachePut("ff.frc", out); return out
    }
    fun dropFriendsCache() = save.setKv("ff.frc", null)

    // ---------- level Top 3 ----------
    class Top(val p: String, val n: String, val sc: Long)
    private val topCache: JSONObject by lazy { try { JSONObject(save.getKv("ff.top") ?: "{}") } catch (e: Exception) { JSONObject() } }
    private fun topKeep() = save.setKv("ff.top", topCache.toString())
    private fun topName(n0: String): String { val n = n0.trim().take(16); return if (n.isEmpty() || looksLikePhone(n) || Regex("https?:|www\\.|\\.com|@", RegexOption.IGNORE_CASE).containsMatchIn(n)) "Player" else n }
    fun topClean(a: Any?): List<Top> { val arr = a as? JSONArray ?: return emptyList(); val out = ArrayList<Top>()
        for (i in 0 until arr.length()) { val x = arr.optJSONObject(i) ?: continue; val p = x.opt("p") as? String ?: continue; val sc = x.opt("s") as? Number ?: continue
            if (!Regex("^FF[A-Z0-9]{6}$").matches(p) || sc.toDouble() <= 0 || sc.toDouble() > TOP_MAX) continue; out.add(Top(p, topName(x.optString("n")), Math.round(sc.toDouble()))) }
        return out.take(3) }
    suspend fun topChapter(ch: Int, fresh: Boolean = false): JSONObject {
        val c = topCache.optJSONObject(ch.toString())
        if (!fresh && c != null && System.currentTimeMillis() - c.optLong("t") < TOP_MS) return c.getJSONObject("d")
        val d = Fb.get("lvtop/c$ch") ?: JSONObject(); topCache.put(ch.toString(), JSONObject().put("t", System.currentTimeMillis()).put("d", d)); topKeep(); return d
    }
    /** after a name change: the player's entries in every level's Top 3 show the new name (only chapters the player has reached) */
    fun topRename() { scope.launch {
        if (pid.isEmpty()) return@launch; val nick = s.optString("nick", "Player").take(16)
        for (ch in 0..((s.optInt("unlocked", 1) - 1) / 25).coerceAtMost(39)) {
            val d = try { topChapter(ch, true) } catch (_: Exception) { continue }; val changed = JSONObject()
            for (k in d.keys()) { val a = d.optJSONArray(k) ?: continue; var hit = false
                for (i in 0 until a.length()) { val e = a.optJSONObject(i) ?: continue; if (e.optString("p") == pid && e.optString("n") != nick) { e.put("n", nick); hit = true } }
                if (hit) changed.put(k, a) }
            if (changed.length() > 0) try { Fb.merge("lvtop/c$ch", changed); topKeep() } catch (_: Exception) {}
        }
    } }
    private fun topMerge(list: Any?, sc: Long): JSONArray? {
        val cur = topClean(list); val me = pid; val old = cur.find { it.p == me }
        if (old != null && old.sc >= sc) return null
        val out = (cur.filter { it.p != me } + Top(me, s.optString("nick", "Player").take(16), sc)).sortedByDescending { it.sc }.take(3)
        if (out.none { it.p == me }) return null
        return JSONArray().also { a -> out.forEach { a.put(JSONObject().put("p", it.p).put("n", it.n).put("s", it.sc)) } }
    }
    /** [onRank]: where this score stands in the level's Top 3 (1, 2 or 3), called only when it made it */
    fun topSubmit(i: Int, score: Long, onRank: ((Int) -> Unit)? = null) { scope.launch {
        if (pid.isEmpty() || s.optBoolean("hideMe") || score <= 0 || score > TOP_MAX) return@launch
        val ch = i / 25; val k = "a${i % 25}"; val c = topCache.optJSONObject(ch.toString())
        if (c != null && System.currentTimeMillis() - c.optLong("t") < TOP_MS) { val l = topClean(c.getJSONObject("d").opt(k)); if (l.size >= 3 && l[2].sc >= score && l.none { it.p == pid }) return@launch }
        fun rank(a: Any?) { val l = topClean(a); val r = l.count { it.p != pid && it.sc > score } + 1; if (r <= 3 && l.any { it.p == pid && it.sc >= score }) onRank?.invoke(r) }
        try { val d = topChapter(ch, true); val out = topMerge(d.opt(k), score)
            if (out == null) { rank(d.opt(k)); return@launch }
            Fb.merge("lvtop/c$ch", JSONObject().put(k, out)); d.put(k, out); topKeep(); rank(out) } catch (_: Exception) {}
    } }
    /** once per Player ID: the best scores already on this phone. Tied to the Player ID ("topUpP"), because signing in
     *  brings back another save (another Player ID, hundreds of levels) after a new install already did it for a few. */
    private var backfilling = false
    fun topBackfill(wait: Long = 20000 + (Math.random() * 60000).toLong()) { scope.launch {
        delay(wait)
        if (backfilling || s.optString("topUpP") == pid || pid.isEmpty() || s.optBoolean("hideMe")) return@launch
        backfilling = true; try { topBackfillNow() } finally { backfilling = false } } }
    private suspend fun topBackfillNow() { run {
        val me = pid
        val best = s.optJSONObject("best") ?: JSONObject(); val byCh = HashMap<Int, MutableList<Int>>()
        for (k in best.keys()) { val i = k.toIntOrNull() ?: continue; if (best.optDouble(k) > 0 && i < levelsCount) byCh.getOrPut(i / 25) { ArrayList() }.add(i) }
        for ((ch, list) in byCh) {
            try { val d = topChapter(ch, true); val upd = JSONObject()
                for (i in list) { val k = "a${i % 25}"; val out = topMerge(d.opt(k), minOf(TOP_MAX, best.optDouble(i.toString())).let { Math.round(it) }); if (out != null) { upd.put(k, out); d.put(k, out) } }
                if (upd.length() > 0) Fb.merge("lvtop/c$ch", upd); topKeep()
            } catch (e: Exception) { return }
            delay(1500); if (pid != me) return }   // signed in to another save meanwhile: that one gets its own run
        s.put("topUp", 1); s.put("topUpP", me); save.persist()
    } }
    // ---------- leaderboard: medals from every level's Top 3, ranked like the Olympics ----------
    val BOARD_MIN = 100
    class BoardRow(val p: String, val n: String, val g: Int, val s: Int, val b: Int, var lv: Int = 0, var rank: Int = 0)
    /** The Leaderboard (Jan 2027): every player at Max Level 100 or more, with their gold/silver/bronze levels (1st/2nd/3rd
     *  in a level's Top 3), sorted gold, then silver, then bronze (ties share a rank; Max Level breaks the order, not the
     *  rank). The second value is this player's own row when they are not on it yet (below Level 100). */
    suspend fun board(): Pair<List<BoardRow>, BoardRow?> = coroutineScope {
        val chs = (0 until (levelsCount + 24) / 25).map { ch -> async { try { topChapter(ch) } catch (_: Exception) { null } } }
        val profs = async { Fb.profilesFrom(BOARD_MIN) }
        val med = HashMap<String, IntArray>()
        for (d in chs.awaitAll()) { d ?: continue; for (k in d.keys()) topClean(d.opt(k)).forEachIndexed { i, t -> med.getOrPut(t.p) { IntArray(3) }[i]++ } }
        val blocked = s.optJSONArray("blocked")?.let { b -> (0 until b.length()).map { b.optString(it) }.toSet() } ?: emptySet()
        val rows = profs.await().filter { (p, o) -> p != pid && p !in blocked && !(o.optBoolean("hide") && !isFriend(p)) }
            .map { (p, o) -> val m = med[p] ?: IntArray(3); BoardRow(p, o.optString("name", "Player").take(16), m[0], m[1], m[2], o.optDouble("lv", 0.0).toInt()) }.toMutableList()
        val myLv = s.optInt("unlocked", 1); val mm = med[pid] ?: IntArray(3)
        val mine = BoardRow(pid, s.optString("nick", "Player").take(16), mm[0], mm[1], mm[2], myLv)
        if (myLv >= BOARD_MIN) rows.add(mine)
        rows.sortWith(compareByDescending<BoardRow> { it.g }.thenByDescending { it.s }.thenByDescending { it.b }.thenByDescending { it.lv })
        rows.forEachIndexed { i, r -> val prev = rows.getOrNull(i - 1); r.rank = if (prev != null && prev.g == r.g && prev.s == r.s && prev.b == r.b) prev.rank else i + 1 }
        rows to (if (myLv >= BOARD_MIN) null else mine)
    }
    /** a friend's public garden, as a farm the garden screen can draw (farmFromPublic) */
    fun farmFromPublic(o: JSONObject): JSONObject {
        fun pl(a: Any?): Any = (a as? JSONArray)?.takeIf { Farm.SEEDS.containsKey(it.optString(0)) }?.let { JSONObject().put("b", it.optString(0)).put("at", it.optDouble(1, 0.0).toLong()).put("ms", it.optDouble(2, 1.0).takeIf { v -> v != 0.0 } ?: 1.0) } ?: JSONObject.NULL
        val f = JSONObject().put("coins", 0).put("water", 0).put("xp", o.optInt("x")).put("house", if (Farm.HOUSES.any { it.k == o.optString("h") }) o.optString("h") else "h1").put("seen", 1).put("lvSeen", 1e9.toInt()).put("houses", JSONArray().put("h1"))
        val pets = JSONObject(); val pt = o.optJSONObject("pt") ?: JSONObject(); for (p in Farm.PETS) { val n = minOf(p.max, maxOf(0, pt.optDouble(p.k, 0.0).toInt())); if (n > 0) pets.put(p.k, n) }; f.put("pets", pets)
        val beds = JSONArray(); val ob = o.optJSONArray("b") ?: JSONArray()
        for (i in Farm.BEDS.indices) { val st = ob.optJSONArray(i); beds.put(JSONObject().put("open", if (st != null && st.optInt(0) != 0) 1 else 0).put("plots", JSONArray().also { a -> repeat(9) { j -> a.put(st?.optJSONArray(1)?.let { pl(it.opt(j)) } ?: JSONObject.NULL) } })) }
        f.put("beds", beds)
        val areas = JSONObject(); val oa = o.optJSONObject("a") ?: JSONObject()
        for ((k, a) in Farm.XAREAS) { val st = oa.optJSONArray(k); areas.put(k, JSONObject().put("open", if (st != null && st.optInt(0) != 0) 1 else 0).put("plots", JSONArray().also { x -> repeat(a.cells.size) { j -> x.put(st?.optJSONArray(1)?.let { pl(it.opt(j)) } ?: JSONObject.NULL) } })) }
        f.put("areas", areas); return f
    }
}
