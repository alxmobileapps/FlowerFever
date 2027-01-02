package com.alxmobileapps.flowerfever.ui

import android.graphics.RectF
import com.alxmobileapps.flowerfever.game.Save
import com.alxmobileapps.flowerfever.garden.Farm
import com.alxmobileapps.flowerfever.social.Fb
import com.alxmobileapps.flowerfever.social.Social
import com.alxmobileapps.flowerfever.social.Social.Companion.pidShow
import com.alxmobileapps.flowerfever.social.Social.Companion.firstName
import com.alxmobileapps.flowerfever.ui.Rich.COIN
import com.alxmobileapps.flowerfever.ui.Rich.b
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Friends' gardens, Profile, the name windows, the Google account box and "Gifts from friends" (showFriends,
 * showProfile, nickWindow, nameWindow, acctBox, showWaterNews of the current game), as popup cards.
 */
/** most letters in a player name (the live apps allow 16; names from there are shown smaller) */
const val NAME_MAX = 12

class SocialUi(val v: GameView, val save: Save, val so: Social, val host: Host) {
    companion object {
    /** The game on this phone already belongs to this account (saved to it before): keep the best of both (merge), so
     *  play done offline on this phone is not lost. Otherwise (a new install, or another account's game) and the account
     *  has progress and is at least as far: the account's game comes back whole — levels, stars, diamonds, garden, Player ID. Only purchases
     *  made on this phone are kept. Saves from before acctUid existed count as this account's if they were ever saved. */
    fun restore(local: JSONObject, cloud: JSONObject, uid: String): JSONObject {
        val linked = if (local.has("acctUid")) local.optString("acctUid") == uid else local.has("acctAt")
        // a phone that got further on its own (played without signing in) is never set back: best of both instead
        if (linked || !hasProgress(cloud) || local.optInt("unlocked", 1) > cloud.optInt("unlocked", 1)) return merge(local, cloud)
        val m = JSONObject(cloud.toString())
        m.put("noAds", local.optBoolean("noAds") || cloud.optBoolean("noAds")); m.put("starterBought", local.optBoolean("starterBought") || cloud.optBoolean("starterBought"))
        if ((local.optBoolean("trained") || local.optInt("trained") != 0) || (cloud.optBoolean("trained") || cloud.optInt("trained") != 0)) m.put("trained", true)   // the Level 1 training was already done on this phone
        m.put("savedAt", maxOf(local.optLong("savedAt"), cloud.optLong("savedAt"))); m.put("acctUid", uid)
        return m
    }
    /** what stays on the phone after signing out: purchases (they belong to the store account) and "training done";
     *  settings live in Save.kv and stay too. Everything else starts again like a new install, with a new Player ID. */
    fun freshAfterSignOut(old: JSONObject): JSONObject = JSONObject().apply {
        for (k in listOf("noAds", "starterBought", "trained")) if (old.has(k)) put(k, old.get(k))
    }
    fun hasProgress(x: JSONObject) = x.optInt("unlocked", 1) > 1 || (x.optJSONObject("stars")?.length() ?: 0) > 0 || (x.optJSONObject("farm")?.optInt("xp") ?: 0) > 0
    /** mergeSaves of the current game */
    fun merge(a: JSONObject, b: JSONObject): JSONObject {
        val m = JSONObject(a.toString()); for (k in b.keys()) m.put(k, b.get(k))
        m.put("unlocked", maxOf(a.optInt("unlocked", 1), b.optInt("unlocked", 1)))
        for (k in listOf("stars", "best", "title", "rewarded", "planted")) { val o = JSONObject((a.optJSONObject(k) ?: JSONObject()).toString()); val bo = b.optJSONObject(k) ?: JSONObject()
            for (i in bo.keys()) { val v = bo.get(i); o.put(i, if (v is Number) maxOf(o.optDouble(i, 0.0), v.toDouble()).let { d -> if (d == Math.floor(d)) d.toLong() else d } else (o.opt(i) ?: v)) }; m.put(k, o) }
        fun prog(x: JSONObject): Int { val f = x.optJSONObject("farm"); return (x.optJSONObject("stars")?.length() ?: 0) + (f?.optInt("xp") ?: 0) + (if (f != null && f.has("coins") && f.optInt("coins") != 100) 1 else 0) }
        val newer = if (prog(a) == 0 && prog(b) > 0) b else if (prog(b) == 0 && prog(a) > 0) a else if (a.optLong("savedAt") >= b.optLong("savedAt")) a else b
        m.put("gems", newer.optInt("gems")); m.put("savedAt", maxOf(a.optLong("savedAt"), b.optLong("savedAt")))
        val fa = a.optJSONObject("farm"); val fb = b.optJSONObject("farm"); val xa = fa?.optInt("xp") ?: 0; val xb = fb?.optInt("xp") ?: 0
        val farm = if (fa == null) fb else if (fb == null) fa else if (xa != xb) (if (xa > xb) fa else fb) else if (newer === a) fa else fb; if (farm != null) m.put("farm", farm)
        m.put("noAds", a.optBoolean("noAds") || b.optBoolean("noAds")); m.put("starterBought", a.optBoolean("starterBought") || b.optBoolean("starterBought"))
        m.put("freeLife", maxOf(a.optInt("freeLife"), b.optInt("freeLife")))
        val fr = org.json.JSONArray(); val seen = HashSet<String>(); val bf = b.optJSONArray("friends"); val af = a.optJSONArray("friends")
        if (bf != null) for (i in 0 until bf.length()) bf.optJSONObject(i)?.let { fr.put(it); seen.add(it.optString("p")) }
        if (af != null) for (i in 0 until af.length()) af.optJSONObject(i)?.let { if (seen.add(it.optString("p"))) fr.put(it) }
        if (fr.length() > 0) m.put("friends", org.json.JSONArray().also { o -> for (i in 0 until minOf(60, fr.length())) o.put(fr.get(i)) })
        return m
    }

    }
    interface Host {
        /** a real text box over the card at [r]; [style] "code" (Player ID) or "name" */
        fun field(r: RectF, text: String, max: Int, hint: String, style: String, onChange: (String) -> Unit, onEnter: () -> Unit)
        fun hideField()
        fun copy(text: String)
        fun shareText(text: String)
        fun visit(pid: String, back: () -> Unit, only: Boolean, fail: (String) -> Unit)
        fun signIn(done: (Exception?) -> Unit)
        fun img(path: String): android.graphics.Bitmap?
        fun privacy() {}
    }
    private val s get() = save.s
    private val INK2 = "#7a3a55"
    private fun show(b: Box) { host.hideField(); v.show(b) }
    private fun cloudbox(init: Box.() -> Unit) = Box { align = "center"; gap = 6f; m(10f, 0f, 2f, 0f); p(10f); radius = 16f; bg = "#fff"; shadow = "inset 0 -1.7px 0 #f3d6e2"; init() }
    private fun nameLine(tap: () -> Unit) = Box { row = true; align = "center"; justify = "center"; gap = 4f
        add(RichBox("Name: ${b(s.optString("nick"))}", Css.Font(Css.NUNITO, 15f, 600), Css.Font(Css.NUNITO, 15f, 900), "#9a6a80", INK2, lh = 18f))
        txt("✏️ Change") { font = Css.Font(Css.NUNITO, 13f, 800); color = INK2; lineH = 15.6f; bg = "#fde3ee"; radius = 999f; p(3f, 10f, 3f, 10f); m(0f, 0f, 0f, 4f); onTap = tap } }
    private fun code(pid: String) = Box { text = pidShow(pid); font = Css.Font("mono", 30f, 800, letterSpacing = 3.6f); color = "#5a2e44"; lineH = 33f; textAlign = "center" }
    private fun avatar(av: Int) = "art/sprite_src_${av.coerceIn(0, 5)}.webp"
    private fun seenTxt(at: Long): String { if (at <= 0) return ""; val m = (System.currentTimeMillis() - at) / 60000.0
        return if (m < 10) " · 🟢 Playing now" else if (m < 60) " · played ${maxOf(1, Math.round(m))} min ago" else if (m < 1440) " · played ${Math.round(m / 60)} h ago" else if (m < 2880) " · played yesterday" else "" }
    private fun inputBox(h: Float) = Box { height = h; radius = 14f; bg = "#fff"; border = 2f; borderColor = "#f3b6cc" }

    // ---------- Friends ----------
    /** [at]: how far the list was scrolled, so watering or gifting someone further down does not jump back to the top */
    fun friends(at: Float = 0f, back: () -> Unit) {
        var list: Box? = null; so.ensure(); val again = { friends(list?.scrollY ?: 0f, back) }; val fr = so.friends(); var typed = ""
        lateinit var input: Box; lateinit var msg: Box
        fun go() { val p = Social.pidParse(typed); if (p.isEmpty()) { msg.text = "A Player ID looks like FF-ABC234."; v.overlay.place(); return }
            if (p == so.pid) { msg.text = "That's your own ID 🙂"; v.overlay.place(); return }; msg.text = "Opening garden…"; v.overlay.place(); host.visit(p, again, false) { m -> msg.text = m; v.overlay.place() } }
        show(Cards.card {
            add(Cards.ribbon("Friends"))
            add(cloudbox { gap = 6f
                txt("🌷 Your Player ID") { font = Css.Font(Css.NUNITO, 15f, 800); color = INK2; lineH = 18f }
                add(code(so.pid)); add(nameLine { nick(again) })
                box { row = true; align = "center"; justify = "center"; gap = 8f; m(6f, 0f, 2f, 0f); val on = !s.optBoolean("hideMe")
                    box { width = 22f; height = 22f; radius = 4f; bg = if (on) "#e0457b" else "#fff"; border = if (on) 0f else 2f; borderColor = "#c9a3b5"
                        if (on) paintExtra = { ctx, r, _ -> Css.icon(ctx, listOf(Css.Shape("M5 12.5l4.5 4.5L19 7.5", stroke = "#fff", width = 3f, cap = "round", join = "round")), r.left, r.top, 22f, 22f, 24f, 24f) } }
                    txt("Show me to other players") { font = Css.Font(Css.NUNITO, 14.4f, 800); color = "#6b3a4e"; lineH = 18f }
                    onTap = { s.put("hideMe", !s.optBoolean("hideMe")); save.persist(); so.scope.launch { so.publish(true) }; so.topRename(); again() } }
                box { row = true; gap = 8f; m(6f, 0f, 0f, 0f); self = "stretch"
                    add(Cards.btn("Copy ID", "alt") { host.copy(pidShow(so.pid)) }.also { it.grow = 1f; it.font = Css.Font(Css.BALOO, 16f, 800); it.lineH = 16f; it.p(11f, 8f, 9f, 8f) })
                    add(Cards.btn("📤 Share my garden", "alt") { host.shareText("Visit my garden in Flower Fever! 🌷 My Player ID: ${pidShow(so.pid)}") }.also { it.grow = 1f; it.font = Css.Font(Css.BALOO, 16f, 800); it.lineH = 16f; it.p(11f, 8f, 9f, 8f) }) } })
            add(Box { text = "Visit a friend's garden"; font = Css.Font(Css.BALOO, 17f, 800); color = "#5a2e44"; lineH = 20.4f; textAlign = "center"; m(14f, 0f, 0f, 0f) })
            box { row = true; gap = 8f; align = "center"
                input = inputBox(52f).also { it.grow = 1f; it.m(6f, 0f, 6f, 0f) }; add(input)
                add(Cards.btn("Visit") { go() }.also { it.font = Css.Font(Css.BALOO, 18f, 800); it.lineH = 18f; it.p(13f, 16f, 10f, 16f) }) }
            msg = add(Box { text = ""; font = Css.Font(Css.NUNITO, 13.8f, 700); color = "rgb(138, 94, 110)"; lineH = 20f; textAlign = "center"; opacity = .85f })
            box { gap = 8f; m(8f, 0f, 4f, 0f); maxH = maxOf(160f, v.overlay.H - 520f); scrollY = at; list = this
                if (fr.length() == 0) txt("Share your Player ID with family and friends, then visit each other's gardens and water them every day 💧 You can also send them 🎁 flower coins.") { font = Css.Font(Css.NUNITO, 15f, 700); color = "#8a5e6e"; lineH = 21f; bg = "#fff"; radius = 16f; p(14f); textAlign = "center" }
                for (i in 0 until fr.length()) { val x = fr.optJSONObject(i) ?: continue; val p = x.optString("p"); val nm = x.optString("n").ifEmpty { pidShow(p) }
                    box { row = true; align = "center"; gap = 6f; bg = "#fff"; radius = 16f; p(6f, 8f, 6f, 8f); shadow = "inset 0 -2px 0 #f3d6e2"
                        box { row = true; align = "center"; gap = 10f; grow = 1f; p(2f)
                            add(Box { width = 44f; height = 44f; img = host.img(avatar(x.optInt("av"))); imgFit = "contain" })
                            box { grow = 1f; txt(nm) { font = Css.Font(Css.BALOO, 18f, 800); color = "#5a2e44"; lineH = 20.7f }
                                val info = (if (x.optInt("lv") > 0) "Level ${x.optInt("lv")}" else pidShow(p)) + (if (x.optInt("glv") > 0) " · Garden Lv ${x.optInt("glv")}" else "") + seenTxt(x.optLong("at")) + (if (x.optString("wb") == Social.dayKey()) " · watered you 💧" else "") + (if (x.optString("gb") == Social.dayKey()) " · sent you 🎁" else "")
                                txt(info) { font = Css.Font(Css.NUNITO, 13f, 700); color = "#9a6a80"; lineH = 16.25f } }
                            onTap = { msg.text = "Opening garden…"; v.overlay.place(); host.visit(p, again, false) { m -> msg.text = m; v.overlay.place() } } }
                        fun sq(e: String, g: String, sh: String, tap: () -> Unit) = Box { width = 46f; height = 46f; radius = 14f; bg = g; shadow = sh; text = e; font = Css.Font("system", 24f, 400); lineH = 46f; textAlign = "center"; onTap = tap }
                        fun done(e: String) = Box { width = 44f; text = e; font = Css.Font(Css.NUNITO, 14f, 800); color = "#3a9a3e"; lineH = 14f; textAlign = "center" }
                        if (so.wateredToday(p)) add(done("✓💧")) else add(sq("💧", "linear-gradient(180deg,#8fd3ff,#4aa8e8)", "0 4px 0 #2f7fbf") { so.scope.launch { val r = so.water(p, nm)
                            if (r.ok) { v.sound?.sfx("create"); again() } else { msg.text = r.msg; v.overlay.place() } } })
                        if (so.giftedToday(p)) add(done("✓🎁")) else add(sq("🎁", "linear-gradient(180deg,#ffd77a,#f3a72a)", "0 4px 0 #c27a12") { giftAsk(p, nm, again) })
                        txt("✕") { font = Css.Font("system", 18f, 400); color = "#c9a3b5"; lineH = 22f; p(6f); onTap = { remove(p, nm, again) } } }
                    so.flOpenAsk(x)?.let { a -> val fid = a.optString("f"); val sd = Farm.SEEDS[fid]
                        if (sd != null) box { row = true; align = "center"; gap = 8f; m(-4f, 0f, 0f, 0f); radius = 14f; p(6f, 12f, 6f, 6f); bg = "linear-gradient(180deg,#fff0f6,#ffd9e8)"; shadow = "inset 0 -2px 0 #f3b6cd"
                            add(Box { width = 40f; height = 40f; img = host.img(Farm.brImg(fid)); imgFit = "contain" })
                            add(RichBox("🌷 Send ${b(nm)} a ${sd.n}", Css.Font(Css.NUNITO, 15f, 700), Css.Font(Css.NUNITO, 15f, 900), "#7a3a55", lh = 18.75f, ta = "left").also { it.grow = 1f })
                            onTap = { sendAsk(x, again) } } } } }
            add(Box { text = "Someone bothering you? Tap ✕ next to their name to block & report them. Help: alx.mobileapps@gmail.com"; font = Css.Font(Css.NUNITO, 13.8f, 700); color = "rgb(138, 94, 110)"; lineH = 20f; textAlign = "center"; opacity = .85f })
            add(Cards.btns { add(Cards.btn("Back", "alt") { back() }) })
        })
        v.postDelayed({ if (input.frame.width() > 0) host.field(input.frame, "", 9, "FF-ABC234", "code", { t -> typed = t }) { go() } }, 420)
        refresh(fr)
    }
    private var refAt = 0L
    /** freshen names and levels in the list (quietly) */
    private fun refresh(fr: org.json.JSONArray) { if (System.currentTimeMillis() - refAt < 600000) return; refAt = System.currentTimeMillis()
        so.scope.launch { for (i in 0 until minOf(20, fr.length())) { val x = fr.optJSONObject(i) ?: continue; try { val d = Fb.get("profiles/" + x.optString("p")) ?: continue
            x.put("n", d.optString("name", x.optString("n")).take(16)); x.put("lv", d.opt("lv")); x.put("glv", d.opt("glv")); x.put("av", d.opt("av")); x.put("at", d.opt("at")) } catch (_: Exception) {} }; save.persist() } }
    private fun sendAsk(x: JSONObject, again: () -> Unit) {
        val a = so.flOpenAsk(x) ?: run { again(); return }; val id = a.optString("f"); val sd = Farm.SEEDS[id] ?: return; val who = x.optString("n").ifEmpty { pidShow(x.optString("p")) }
        val have = so.flInv().optInt(id); val kept = have > 0 && have <= so.keptNeed(id); val left = so.FL_GIVE_MAX - so.flGaveToday(); val can = have > 0 && left > 0
        fun pic() = Box { width = 110f; height = 110f; self = "center"; img = host.img(Farm.brImg(id)); imgFit = "contain"; m(0f, 0f, 4f, 0f) }
        show(Cards.card { add(Cards.ribbon("Send a flower")); add(pic()); add(Cards.h2("$who needs a ${sd.n}"))
            if (have < 1) add(RichBox("You don't have a ${b(sd.n)} yet.", Css.Font(Css.NUNITO, 15f, 700), Css.Font(Css.NUNITO, 15f, 900), "rgb(138, 94, 110)", lh = 21.75f).also { it.m(6f, 0f, 14f, 0f) })
            else if (left < 1) add(Cards.p("You've sent ${so.FL_GIVE_MAX} flowers today. You can send more tomorrow."))
            else { add(RichBox("Send 1 ${b(sd.n)} to ${b(who)}?", Css.Font(Css.NUNITO, 15f, 700), Css.Font(Css.NUNITO, 15f, 900), "rgb(138, 94, 110)", lh = 21.75f).also { it.m(6f, 0f, 6f, 0f) })
                if (kept) add(Box { text = "💐 You need this flower for a bouquet."; font = Css.Font(Css.NUNITO, 13.8f, 700); color = "rgb(138, 94, 110)"; lineH = 20f; textAlign = "center"; opacity = .85f })
                add(RichBox("You have ${b(have)} · You get ⭐${b("+${so.FL_XP}")} XP and 💧${b("+1")}", Css.Font(Css.NUNITO, 13.8f, 700), Css.Font(Css.NUNITO, 13.8f, 900), "rgb(138, 94, 110)", lh = 20f).also { it.opacity = .85f; it.m(0f, 0f, 8f, 0f) }) }
            add(Cards.btns { if (can) add(Cards.btn(if (kept) "Send anyway" else "Send") { so.scope.launch { val r = so.flSend(x.optString("p"), who, id)
                    if (!r.ok) { show(Cards.card { add(Cards.ribbon("Send a flower")); add(pic()); add(Cards.h2("$who needs a ${sd.n}")); add(Cards.p(r.msg)); add(Cards.btns { add(Cards.btn("OK", "alt") { again() }) }) }); return@launch }
                    v.sound?.sfx("create"); v.sound?.haptic("swap")
                    show(Cards.card { add(Cards.ribbon("Flower sent")); add(pic()); add(Cards.h2("$who gets your ${sd.n}!")); add(Cards.p("They'll get it next time they play."))
                        add(RichBox("⭐ ${b("+${so.FL_XP}")} XP · 💧 ${b("+1")}", Css.Font(Css.NUNITO, 20f, 700), Css.Font(Css.NUNITO, 20f, 900), "rgb(138, 94, 110)", lh = 28f)); add(Cards.btns { add(Cards.btn("Lovely!") { again() }) }) }) } })
                add(Cards.btn(if (can) "Not now" else "OK", "alt") { again() }) }) })
    }
    private fun giftAsk(p: String, nm: String, again: () -> Unit) {
        val G = Social.COIN_GIFT
        if (!so.gardenStarted()) { show(Cards.card { add(Cards.ribbon("Gift")); add(Cards.h2("🎁 Gift $G")); add(Cards.p(so.GIFT_LOCKED)); add(Cards.btns { add(Cards.btn("OK", "alt") { again() }) }) }); return }
        val have = Farm.farm(save).optInt("coins"); val can = have >= G
        show(Cards.card { add(Cards.ribbon("Gift")); add(RichBox("🎁 Gift $COIN$G", Css.Font(Css.BALOO, 30f, 800), Css.Font(Css.BALOO, 30f, 800), Cards.INK, lh = 31.5f).also { it.m(14f, 0f, 6f, 0f) })
            add(RichBox(if (can) "Send ${b(G)} of your flower coins to ${b(nm)}?" else "You need $COIN${b(G)} to send a gift.", Css.Font(Css.NUNITO, 15f, 700), Css.Font(Css.NUNITO, 15f, 900), "rgb(138, 94, 110)", lh = 21.75f).also { it.m(6f, 0f, 6f, 0f) })
            add(RichBox("You have $COIN${b(have)}" + if (can) " · You get ⭐${b("+${Social.GIFT_XP}")} Garden XP" else "", Css.Font(Css.NUNITO, 13.8f, 700), Css.Font(Css.NUNITO, 13.8f, 900), "rgb(138, 94, 110)", lh = 20f).also { it.opacity = .85f; it.m(0f, 0f, 8f, 0f) })
            add(Cards.btns { if (can) add(Cards.btn("Send gift") { so.scope.launch { val r = so.gift(p, nm)
                    if (r.ok) { v.sound?.sfx("create"); show(Cards.card { add(Cards.ribbon("Gift sent")); add(Box { text = "🎁"; font = Css.Font("system", 44f, 400); lineH = 56f; textAlign = "center" })
                        add(RichBox("$nm gets $COIN$G!", Css.Font(Css.BALOO, 30f, 800), Css.Font(Css.BALOO, 30f, 800), Cards.INK, lh = 31.5f)); add(Cards.p("They'll get it next time they play."))
                        add(RichBox("⭐ ${b("+${Social.GIFT_XP}")} Garden XP for you", Css.Font(Css.NUNITO, 20f, 700), Css.Font(Css.NUNITO, 20f, 900), "rgb(138, 94, 110)", lh = 28f)); add(Cards.btns { add(Cards.btn("Lovely!") { again() }) }) }) }
                    else show(Cards.card { add(Cards.ribbon("Gift")); add(Cards.h2("🎁 Gift $G")); add(Cards.p(r.msg)); add(Cards.btns { add(Cards.btn("OK", "alt") { again() }) }) }) } })
                add(Cards.btn(if (can) "Not now" else "OK", "alt") { again() }) }) })
    }
    private fun remove(p: String, nm: String, again: () -> Unit) {
        show(Cards.card { add(Cards.ribbon("Friends")); add(Cards.h2("Remove $nm?")); add(RichBox("You can add them again any time with their Player ID: ${b(pidShow(p))}", Css.Font(Css.NUNITO, 15f, 700), Css.Font(Css.NUNITO, 15f, 900), "rgb(138, 94, 110)", lh = 21.75f).also { it.m(6f, 0f, 14f, 0f) })
            add(Cards.btns {
                add(Cards.btn("Remove") { val fr = so.friends(); val keep = org.json.JSONArray(); for (i in 0 until fr.length()) fr.optJSONObject(i)?.let { if (it.optString("p") != p) keep.put(it) }; s.put("friends", keep); save.persist(); again() })
                add(Cards.btn("🚫 Block & report", "alt") { so.scope.launch { so.block(p, nm)
                    show(Cards.card { add(Cards.ribbon("Blocked")); add(Cards.h2("$nm is blocked")); add(Cards.p("You won't see their name or gifts again. Thank you for telling us: we check every report within 24 hours."))
                        add(Box { text = "Questions? alx.mobileapps@gmail.com"; font = Css.Font(Css.NUNITO, 13.8f, 700); color = "rgb(138, 94, 110)"; lineH = 20f; textAlign = "center"; opacity = .85f }); add(Cards.btns { add(Cards.btn("OK") { again() }) }) }) } })
                add(Cards.btn("Cancel", "alt") { again() }) }) })
    }

    // ---------- names ----------
    fun nick(back: () -> Unit) {
        var typed = s.optString("nick"); lateinit var input: Box; lateinit var msg: Box
        fun ok() { val t = typed.replace(Regex("[<>&\"]"), "").replace(Regex("\\s+"), " ").trim(); val bad = Social.nickProblem(t); if (bad.isNotEmpty()) { msg.text = bad; v.overlay.place(); return }
            s.put("nick", t); s.put("nickOk", 1); save.persist(); so.scope.launch { so.publish(true) }; so.topRename(); back() }
        show(Cards.card { add(Cards.ribbon("Your name")); add(Cards.h2("What should friends call you?")); add(Cards.p("Friends see this name when they visit your garden."))
            input = add(inputBox(50f).also { it.m(8f, 0f, 2f, 0f) }); msg = add(Box { text = ""; font = Css.Font(Css.NUNITO, 13.8f, 700); color = "rgb(138, 94, 110)"; lineH = 20f; textAlign = "center"; opacity = .85f })
            add(Cards.btns { add(Cards.btn("Save") { ok() }); add(Cards.btn("Cancel", "alt") { back() }) }) })
        v.postDelayed({ if (input.frame.width() > 0) host.field(input.frame, typed, NAME_MAX, "", "name", { t -> typed = t }) { ok() } }, 420)
    }
    private val defaultNick = Regex("^Gardener [A-Z0-9]{4}$", RegexOption.IGNORE_CASE)
    /** after Level 10 everyone picks a name once (signed-in players get their Google first name) */
    fun nameDue(): Boolean = s.optInt("unlocked", 1) > 10 && s.optInt("nickOk") == 0 && !autoName()
    private fun autoName(): Boolean { if (s.optInt("nickOk") == 1) return true
        val fn = firstName(Fb.user?.name ?: "").replace(Regex("[<>&\"]"), "").take(NAME_MAX)
        if (fn.isEmpty() || Social.nickProblem(fn).isNotEmpty() || defaultNick.matches(fn)) return false
        s.put("nick", fn); s.put("nickOk", 1); save.persist(); so.scope.launch { so.publish(true) }; so.topRename(); return true }
    fun nameWindow(then: () -> Unit) {
        so.ensure(); val fn = firstName(Fb.user?.name ?: "").replace(Regex("[<>&\"]"), "").take(NAME_MAX); val mine = if (defaultNick.matches(s.optString("nick"))) "" else s.optString("nick")
        var typed = fn.ifEmpty { mine }; lateinit var input: Box; lateinit var msg: Box
        fun ok() { val t = typed.replace(Regex("[<>&\"]"), "").replace(Regex("\\s+"), " ").trim(); val bad = Social.nickProblem(t)
            if (bad.isNotEmpty()) { msg.text = bad; v.overlay.place(); return }; if (defaultNick.matches(t)) { msg.text = "Please type your own name 🌷"; v.overlay.place(); return }
            s.put("nick", t); s.put("nickOk", 1); save.persist(); so.scope.launch { so.publish(true) }; so.topRename(); host.hideField(); v.hide(); then() }
        show(Cards.card { add(Cards.ribbon("Your name")); add(Cards.h2("What's your name?")); add(Cards.p("Friends and other players will see this name."))
            input = add(inputBox(50f).also { it.m(8f, 0f, 2f, 0f) }); msg = add(Box { text = ""; font = Css.Font(Css.NUNITO, 13.8f, 700); color = "rgb(138, 94, 110)"; lineH = 20f; textAlign = "center"; opacity = .85f })
            add(Cards.btns { add(Cards.btn("OK") { ok() }) })
            if (Fb.user == null) add(acctBox { if (nameDue()) nameWindow(then) else { v.hide(); then() } }) })
        v.postDelayed({ if (input.frame.width() > 0) host.field(input.frame, typed, NAME_MAX, "", "name", { t -> typed = t }) { ok() } }, 420)
    }

    // ---------- Google account ----------
    private val G_LOGO = listOf(Css.Shape("M23.5 12.3c0-.8-.1-1.6-.2-2.3H12v4.4h6.5c-.3 1.5-1.1 2.7-2.4 3.6v3h3.9c2.3-2.1 3.5-5.2 3.5-8.7z", fill = "#4285F4"), Css.Shape("M12 24c3.2 0 6-1.1 7.9-2.9l-3.9-3c-1.1.7-2.4 1.2-4 1.2-3.1 0-5.7-2.1-6.6-4.9H1.4v3.1C3.4 21.4 7.4 24 12 24z", fill = "#34A853"),
        Css.Shape("M5.4 14.4c-.2-.7-.4-1.5-.4-2.4s.1-1.6.4-2.4V6.5h-4C.5 8.2 0 10 0 12s.5 3.8 1.4 5.5l4-3.1z", fill = "#FBBC05"), Css.Shape("M12 4.8c1.8 0 3.3.6 4.6 1.8l3.4-3.4C18 1.2 15.2 0 12 0 7.4 0 3.4 2.6 1.4 6.5l4 3.1c.9-2.8 3.5-4.8 6.6-4.8z", fill = "#EA4335"))
    fun acctBox(again: () -> Unit): Box {
        val u = Fb.user
        return Box { align = "center"; gap = 6f; bg = "#fff"; radius = 16f; p(12f, 14f, 12f, 14f); m(10f, 0f, 10f, 0f); shadow = "inset 0 -2px 0 #f3d6e2"
            if (u != null) {
                txt("✅ Signed in with Google") { font = Css.Font(Css.BALOO, 16f, 800); color = "#5a2e44"; lineH = 19.2f; textAlign = "center" }
                txt(u.name) { font = Css.Font(Css.NUNITO, 14f, 600); color = "#8a5e6e"; lineH = 18.9f; textAlign = "center" }
                if (u.email.isNotEmpty()) txt(u.email) { font = Css.Font(Css.NUNITO, 12f, 600); color = "#a88a96"; lineH = 15.6f; textAlign = "center" }
                val at = s.optLong("acctAt"); txt(if (at > 0) "Last saved " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(at)) else "Saving soon…") { font = Css.Font(Css.NUNITO, 12f, 600); color = "#a88a96"; lineH = 15.6f; textAlign = "center" }
                add(Cards.btn("Sign out", "alt") { signOutAsk(again) }.also { it.self = "stretch"; it.m(4f, 0f, 0f, 0f) })
                txt("Delete my account") { font = Css.Font(Css.NUNITO, 13f, 700); color = "#a0566e"; lineH = 16.9f; m(2f, 0f, 0f, 0f); paintExtra = { ctx, r, _ -> ctx.fillStyle = "#a0566e"; ctx.fillRect(r.left, r.bottom - 2f, r.width(), 1f) }; onTap = { deleteAsk(again) } }
            } else {
                txt("☁ Save your progress") { font = Css.Font(Css.BALOO, 16f, 800); color = "#5a2e44"; lineH = 19.2f; textAlign = "center" }
                txt("Sign in with Google to keep your levels, diamonds and garden safe, and play on any phone. (Optional)") { font = Css.Font(Css.NUNITO, 14f, 600); color = "#8a5e6e"; lineH = 18.9f; textAlign = "center" }
                box { row = true; align = "center"; justify = "center"; gap = 10f; self = "stretch"; m(4f, 0f, 0f, 0f); p(14f, 18f, 11f, 18f); radius = 18f; bg = "#fff"; shadow = "0 0 0 2px #dadce0,0 3px 0 #c8cacd"
                    add(Box { width = 20f; height = 20f; paintExtra = { ctx, r, _ -> Css.icon(ctx, G_LOGO, r.left, r.top, 20f, 20f, 24f, 24f) } })
                    txt("Sign in with Google") { font = Css.Font(Css.BALOO, 17f, 800); color = "#3c4043"; lineH = 17f }
                    onTap = { signIn(again) } }
            } }
    }
    fun signIn(after: () -> Unit) {
        show(Cards.card { add(Cards.ribbon("Google account")); add(Cards.h2("Signing in…")); add(Cards.p("Choose your Google account in the window that opens.")) })
        host.signIn { e ->
            if (e != null || Fb.user == null) { val why = (e?.message ?: "").replace(Regex("[<>&]"), "").take(160)
                show(Cards.card { add(Cards.ribbon("Google account")); add(Cards.h2("Not signed in")); add(Cards.p("Signing in didn't finish. You can try again any time from Settings."))
                    if (why.isNotEmpty()) add(Box { text = why; font = Css.Font(Css.NUNITO, 13.8f, 700); color = "rgb(138, 94, 110)"; lineH = 20f; textAlign = "center"; opacity = .85f }); add(Cards.btns { add(Cards.btn("OK") { after() }) }) }); return@signIn }
            so.scope.launch { val had = sync()
                val u = Fb.user!!; show(Cards.card { add(Cards.ribbon("Google account")); add(Cards.h2("Welcome, ${u.name.ifEmpty { "friend" }.split(" ")[0]}! 🌷"))
                    add(Cards.p(if (had) "Your progress is back: Level ${s.optInt("unlocked", 1)}, ${save.gems} diamonds." else "Your progress now saves to your Google account. Sign in on any phone to keep playing."))
                    add(Cards.btns { add(Cards.btn("OK") { after() }) }) }) } }
    }
    /** Signing out removes the game from this phone (Dec 30, user's rule): otherwise the next account signed in on this
     *  phone would take it over. It is saved to the account first; if that fails nothing is signed out or removed. */
    private fun signOutAsk(again: () -> Unit) = show(Cards.card { add(Cards.ribbon("Google account")); add(Cards.h2("Sign out?")); add(Cards.p("Your progress is saved to your Google account and will be removed from this phone. Sign in again to get it back."))
        add(Cards.btns { add(Cards.btn("Sign out") { so.scope.launch {
            while (writing) kotlinx.coroutines.delay(100)
            val ok = ready && Fb.user != null && try { Fb.saveCloud(copyOf()) } catch (e: Exception) { false }
            if (!ok) { show(Cards.card { add(Cards.ribbon("Google account")); add(Cards.h2("Can't reach your account")); add(Cards.p("Connect to the internet and try again. Nothing was removed."))
                add(Cards.btns { add(Cards.btn("OK") { again() }) }) }); return@launch }
            ready = false; Fb.signOut()
            save.replace(freshAfterSignOut(s)); save.writeNow()
            (v.context as? android.app.Activity)?.recreate() ?: again()
        } }); add(Cards.btn("Cancel", "alt") { again() }) }) })
    private fun deleteAsk(again: () -> Unit) = show(Cards.card { add(Cards.ribbon("Google account")); add(Cards.h2("Delete your account?")); add(Cards.p("This deletes your Flower Fever account and the progress saved in the cloud. Your game stays on this phone. This can't be undone."))
        add(Cards.btns { add(Cards.btn("Delete") { so.scope.launch { so.forget(); Fb.deleteData(); s.remove("acctAt"); save.persist(); again() } }); add(Cards.btn("Cancel", "alt") { again() }) }) })

    // ---------- cloud save (acctSync / acctSave) ----------
    private var ready = false; private var busy = false; private var writing = false; private var writeAgain = false
    var onRestored: (() -> Unit)? = null
    private fun copyOf() = JSONObject(s.toString()).also { it.remove("maxT") }
    suspend fun saveNow(): Boolean { if (Fb.user == null || !ready) return false
        if (writing) { writeAgain = true; return true }; writing = true
        try { val ok = Fb.saveCloud(copyOf()); if (ok) { s.put("acctAt", System.currentTimeMillis()); save.writeNow() }; return ok }
        finally { writing = false; if (writeAgain) { writeAgain = false; saveNow() } } }
    private var soonJob: kotlinx.coroutines.Job? = null
    fun soon() { if (Fb.user == null) return; soonJob?.cancel(); soonJob = so.scope.launch { kotlinx.coroutines.delay(5000); saveNow() } }
    /** after signing in (or opening the app signed in): bring the cloud copy in, keep the best of both, then save */
    suspend fun sync(): Boolean {
        if (Fb.user == null || busy) return false; busy = true
        try {
            val cloud = try { Fb.loadCloud() } catch (e: Exception) { ready = false; so.scope.launch { kotlinx.coroutines.delay(30000); sync() }; return false }
            ready = true
            val uid = Fb.user?.uid ?: return false
            if (cloud != null) { save.replaceAll(restore(s, cloud, uid)); save.writeNow(); onRestored?.invoke(); so.topBackfill(3000) }   // the restored Player ID's best scores go to the Top 3 lists
            if (s.optString("acctUid") != uid) { s.put("acctUid", uid); save.writeNow() }
            saveNow(); return cloud != null
        } finally { busy = false }
    }
    // ---------- Profile ----------
    fun profile(back: () -> Unit) {
        val st = s.optJSONObject("stars") ?: JSONObject(); val stars = st.keys().asSequence().sumOf { st.optInt(it) }; val cleared = st.length(); val av = s.optString("avatar", "0").toIntOrNull() ?: 0
        val again = { profile(back) }
        show(Cards.card {
            add(Cards.ribbon("Profile"))
            box { align = "center"; box { width = 84f; height = 84f; radius = 42f; p(10f); bg = "radial-gradient(circle at 40% 30%,#fff,#ffe3ee)"; shadow = "0 0 0 4px #fff,0 6px 14px rgba(160,40,90,.2)"; add(Box { width = 64f; height = 64f; img = host.img(avatar(av)); imgFit = "contain" }) } }
            add(Cards.focus("Pick your flower").also { it.m(10f, 0f, 10f, 0f) })
            box { row = true; justify = "center"; gap = 6f; m(0f, 0f, 14f, 0f)
                for (i in 0..5) box { width = 44f; height = 44f; radius = 22f; bg = "#fff"; p(5f); shadow = if (i == av) "0 0 0 3px #e8467e" else "inset 0 -2px 0 #f3d6e2"
                    add(Box { width = 34f; height = 34f; img = host.img(avatar(i)); imgFit = "contain" }); onTap = { s.put("avatar", i); save.persist(); again() } } }
            fun stat(n: Any, l: String) = Box { grow = 1f; bg = "#fff"; radius = 14f; p(10f); shadow = "inset 0 -2px 0 #f3d6e2"; txt(n.toString()) { font = Css.Font(Css.BALOO, 24f, 800); color = Cards.INK; lineH = 26.4f; textAlign = "center" }; txt(l) { font = Css.Font(Css.NUNITO, 12f, 700); color = "#8a5e6e"; lineH = 14.4f; textAlign = "center" } }
            box { gap = 8f; m(0f, 0f, 14f, 0f); box { row = true; gap = 8f; add(stat(cleared, "Levels cleared")); add(stat(stars, "Stars")) }; box { row = true; gap = 8f; add(stat(Farm.level(Farm.farm(save).optInt("xp")).lv, "Garden Level")); add(stat(save.gems, "Diamonds")) } }
            so.ensure()
            add(cloudbox { txt("🌷 Player ID") { font = Css.Font(Css.NUNITO, 15f, 800); color = INK2; lineH = 18f }; add(code(so.pid)); add(nameLine { nick(again) })
                box { row = true; self = "stretch"; m(6f, 0f, 0f, 0f); add(Cards.btn("👥 Friends' gardens", "alt") { friends(back = again) }.also { it.grow = 1f; it.font = Css.Font(Css.BALOO, 16f, 800); it.lineH = 16f; it.p(11f, 8f, 9f, 8f) }) } })
            // new players: who invited you (counts once they reach Level 5)
            if (s.optInt("unlocked", 1) <= Social.INVITE_LEVEL + 1) {
                val by = s.optString("refBy")
                if (by.isNotEmpty()) add(Box { text = "🎁 Invited by ${s.optString("refByName").ifEmpty { pidShow(by) }}"; font = Css.Font(Css.BALOO, 16f, 800); color = "#5a2e44"; lineH = 20f; textAlign = "center"; bg = "#fff"; radius = 16f; p(12f); m(8f, 0f, 0f, 0f) })
                else box { bg = "#fff"; radius = 16f; p(12f, 12f, 12f, 12f); gap = 8f; m(8f, 0f, 0f, 0f)
                    txt("🎁 Who invited you?") { font = Css.Font(Css.BALOO, 17f, 800); color = "#5a2e44"; lineH = 20f; textAlign = "center" }
                    var typed = ""; lateinit var inp: Box; lateinit var msg: Box
                    fun ok() { so.scope.launch { val m = so.setInviter(typed); if (m.isEmpty()) { host.hideField(); again() } else { msg.text = m; v.overlay.place() } } }
                    box { row = true; gap = 8f; align = "center"
                        inp = inputBox(48f).also { it.grow = 1f; it.onTap = { host.field(it.frame, typed, 9, "FF-ABC234", "code!", { t -> typed = t }) { ok() } } }; add(inp)
                        add(Cards.btn("OK") { ok() }.also { it.font = Css.Font(Css.BALOO, 18f, 800); it.lineH = 18f; it.p(12f, 16f, 9f, 16f) }) }
                    msg = add(Box { text = "Enter your friend's Player ID"; font = Css.Font(Css.NUNITO, 13f, 700); color = "#8a5e6e"; lineH = 17f; textAlign = "center" }) }
            }
            add(acctBox(again))
            add(Cards.btns { add(Cards.btn("Done") { back() }) })
        })
    }

    // ---------- Gifts from friends ----------
    fun waterNews(back: () -> Unit, toFriends: () -> Unit): Boolean {
        val n = so.news ?: return false
        if (n.inv.isNotEmpty()) { val l = n.inv.toList(); n.inv.clear(); v.sound?.sfx("create")   // friends who came through an invite reached Level 5
            val who = if (l.size == 1) b(l[0]) else "${b(l.size)} friends"
            show(Cards.card { add(Cards.ribbon("Invite reward")); add(Box { text = "🎉"; font = Css.Font("system", 52f, 400); lineH = 60f; textAlign = "center" })
                add(RichBox("$who reached Level 5!", Css.Font(Css.BALOO, 24f, 800), Css.Font(Css.BALOO, 24f, 800), Cards.INK, Cards.INK, 28f, "center"))
                add(RichBox("You got ${Rich.GEM}${b(Social.INVITE_GEMS * l.size)} for inviting them.", Css.Font(Css.NUNITO, 17f, 700), Css.Font(Css.NUNITO, 17f, 900), "rgb(138, 94, 110)", Cards.INK, 23f, "center").also { it.m(8f, 0f, 8f, 0f) })
                add(Cards.btns { add(Cards.btn("Yay!") { if (!waterNews(back, toFriends)) back() }) }) })
            return true }
        if (n.names.isEmpty() && n.cnames.isEmpty() && n.fl.isEmpty()) { so.news = null; return false }; so.news = null
        fun who(l: List<String>) = if (l.size == 1) b(l[0]) else if (l.size == 2) "${b(l[0])} and ${b(l[1])}" else "${b(l[0])} and ${l.size - 1} friends"
        val w = n.names; val c = n.cnames; v.sound?.sfx("create")
        fun big(t: String, h2: Boolean) = RichBox(t, if (h2) Css.Font(Css.BALOO, 30f, 800) else Css.Font(Css.NUNITO, 20f, 700), if (h2) Css.Font(Css.BALOO, 30f, 800) else Css.Font(Css.NUNITO, 20f, 900), if (h2) Cards.INK else "rgb(138, 94, 110)", lh = if (h2) 31.5f else 28f).also { it.m(if (h2) 14f else 6f, 0f, 6f, 0f) }
        show(Cards.card { add(Cards.ribbon("Gifts from friends"))
            add(Box { text = (if (c.isNotEmpty()) "🎁" else "💧") + "🌷" + (if (w.isNotEmpty()) "💧" else "🎁"); font = Css.Font("system", 34f, 400); lineH = 44f; textAlign = "center" })
            n.fl.forEachIndexed { j, (nm, fid) -> box { row = true; align = "center"; justify = "center"; gap = 8f; m(if (j == 0) 14f else 6f, 0f, 6f, 0f)
                add(Box { width = 56f; height = 56f; img = host.img(Farm.brImg(fid)); imgFit = "contain" })
                add(RichBox("${b(nm)} sent you a ${Farm.SEEDS[fid]?.n ?: ""}!", if (j == 0) Css.Font(Css.BALOO, 30f, 800) else Css.Font(Css.NUNITO, 20f, 700), if (j == 0) Css.Font(Css.BALOO, 30f, 800) else Css.Font(Css.NUNITO, 20f, 900), if (j == 0) Cards.INK else "rgb(138, 94, 110)", lh = if (j == 0) 31.5f else 28f).also { it.grow = 1f }) } }
            if (n.fl.isNotEmpty()) add(Box { text = "It's in your 🧺 Basket." + if (n.flMax) " You can get ${so.FL_GET_MAX} flowers a day. More arrive tomorrow." else ""; font = Css.Font(Css.NUNITO, 13.8f, 700); color = "rgb(138, 94, 110)"; lineH = 20f; textAlign = "center"; opacity = .85f })
            if (c.isNotEmpty()) add(big("${who(c)} sent you $COIN${n.coins}!", n.fl.isEmpty()))
            if (w.isNotEmpty()) { add(big("${who(w)} watered your garden!", c.isEmpty())); if (n.gain > 0) add(big("💧 ${b("+${n.gain}")} water for you", false)) else add(Cards.p("You've had today's ${Social.WATER_GET_MAX} water gifts.")) }
            if (c.isNotEmpty() && n.coins >= Social.COIN_GET_MAX) add(RichBox("You can get up to $COIN${Social.COIN_GET_MAX} a day. More gifts arrive tomorrow.", Css.Font(Css.NUNITO, 13.8f, 700), Css.Font(Css.NUNITO, 13.8f, 700), "rgb(138, 94, 110)", lh = 20f).also { it.opacity = .85f })
            add(Cards.btns { add(Cards.btn(if ((c.isNotEmpty() || n.fl.isNotEmpty()) && w.isEmpty()) "🎁 Say thank you" else "💧 Water back") { toFriends() }); add(Cards.btn("Lovely!", "alt") { back() }) }) })
        return true
    }
}
