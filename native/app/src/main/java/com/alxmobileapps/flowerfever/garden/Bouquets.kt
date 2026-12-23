package com.alxmobileapps.flowerfever.garden

import android.graphics.RectF
import com.alxmobileapps.flowerfever.ui.*
import com.alxmobileapps.flowerfever.ui.Rich.COIN
import com.alxmobileapps.flowerfever.ui.Rich.GEM
import com.alxmobileapps.flowerfever.ui.Rich.b
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

/** The basket (picked flowers) and the bouquet sticker album (BOUQUETS_PATCH of the current game). */
class Bouquets(val g: GardenScreen) {
    class Bq(val no: Int, val album: Int, val n: String, val occ: String, val ing: List<Pair<Int, String>>, val img: String)
    companion object { var BQ: List<Bq> = emptyList(); var BQA: List<String> = emptyList()
        fun load(am: android.content.res.AssetManager) { if (BQ.isNotEmpty()) return
            val o = JSONObject(am.open("bouquets/bouquets.json").bufferedReader().readText()); val a = o.getJSONArray("bouquets")
            BQ = (0 until a.length()).map { val q = a.getJSONObject(it); val ing = q.getJSONArray("ing"); Bq(q.getInt("no"), q.getInt("album"), q.getString("n"), q.getString("occ"), (0 until ing.length()).map { j -> ing.getJSONArray(j).getInt(0) to ing.getJSONArray(j).getString(1) }, q.getString("img")) }
            val al = o.getJSONArray("albums"); BQA = (0 until al.length()).map { al.getJSONObject(it).getString("n") } } }
    private val ALBUM_GIFT = listOf(intArrayOf(5, 5, 300), intArrayOf(10, 10, 1000), intArrayOf(25, 20, 3000))
    private val PLACE = mapOf("ground" to "🌱 Bed", "water" to "💧 Pond", "hanging" to "🌿 Pergola", "tree" to "🌳 Tree")
    private val f get() = g.f
    private fun obj(k: String) = f.optJSONObject(k) ?: JSONObject().also { f.put(k, it) }
    val inv get() = obj("inv"); val stk get() = obj("stk"); val albDone get() = obj("albDone")
    fun invCount() = inv.keys().asSequence().filter { Farm.SEEDS.containsKey(it) }.sumOf { inv.optInt(it) }
    fun needFor(): Map<String, Int> { val n = HashMap<String, Int>(); for (b in BQ) if (stk.optInt(b.no.toString()) == 0) for ((q, id) in b.ing) n[id] = max(n[id] ?: 0, q); return n }
    fun canMake(b: Bq) = stk.optInt(b.no.toString()) == 0 && b.ing.all { (q, id) -> inv.optInt(id) >= q }
    fun anyMake() = BQ.any { canMake(it) }
    fun sellPrice(id: String) = Farm.jsRound(Farm.SEEDS[id]!!.gain * Farm.beeBonus(f))

    fun pickPlot(i: Int, at: RectF) {
        val s = g.holder(); val p = Farm.plot(s, i) ?: return; if (Farm.plotState(p) != "ready") return
        val id = p.optString("b"); val sd = Farm.SEEDS[id] ?: return; val xp = Farm.sellXP(sd); val wb = if (sd.t == "water") 1 else 0
        Farm.plots(s).put(i, JSONObject.NULL); inv.put(id, inv.optInt(id) + 1); val wGot = g.save.addWater(wb); g.persist(); g.sound?.sfx("pick")
        g.floatAt(at, "🧺 +1${if (wGot > 0) " 💧+$wGot" else ""}\n+$xp XP")
        val reopen = g.area?.takeIf { g.sheet != null && Farm.plots(f.getJSONObject("areas").getJSONObject(it)).length() > 1 }
        g.render(); if (reopen != null) g.areaSheet(reopen); g.gainXP(xp)
    }
    fun pickAll(at: RectF) {
        var n = 0; var xp = 0; var w = 0
        for (s in g.bedsAndAreas()) if (s.optInt("open") == 1) { val pl = Farm.plots(s); for (i in 0 until pl.length()) { val p = pl.optJSONObject(i); if (p != null && Farm.plotState(p) == "ready") { val id = p.optString("b"); val sd = Farm.SEEDS[id] ?: continue
            inv.put(id, inv.optInt(id) + 1); xp += Farm.sellXP(sd); if (sd.t == "water") w++; pl.put(i, JSONObject.NULL); n++ } } }
        if (n == 0) return
        w = g.save.addWater(w); g.persist(); g.sound?.sfx("create"); g.floatAt(at, "🧺 +$n${if (w > 0) " 💧+$w" else ""}\n+$xp XP"); g.render(); g.gainXP(xp)
    }
    fun basketSheet() {
        g.area = null
        val need = needFor(); val ids = inv.keys().asSequence().filter { inv.optInt(it) > 0 && Farm.SEEDS.containsKey(it) }.toList().sortedBy { if ((need[it] ?: 0) > 0) 0 else 1 }
        var extra = 0; for (k in ids) extra += max(0, inv.optInt(k) - (need[k] ?: 0)) * sellPrice(k)
        g.sheetShow { with(g) { h3("🧺 Basket")
            if (ids.isNotEmpty()) grid(3, ids.map { k -> val keep = min(inv.optInt(k), need[k] ?: 0); val more = inv.optInt(k) - keep
                Box { align = "center"; p(6f, 4f, 6f, 4f); radius = 14f; bg = if (more > 0) "#fff6ea" else "#fdeef4"; shadow = if (more > 0) "0 0 0 2px #f0d9b8" else "0 0 0 2px #f5c2d6"
                    add(Box { width = 54f; height = 54f; img = g.img(Farm.brImg(k)); imgFit = "contain" })
                    txt(Farm.SEEDS[k]!!.n) { font = Css.Font(Css.NUNITO, 12f, 900); color = "#5a3a20"; lineH = 13.8f; textAlign = "center"; m(2f, 0f, 1f, 0f) }
                    txt("×${inv.optInt(k)}") { font = Css.Font(Css.BALOO, 15f, 800); color = "#5a3a20"; lineH = 16.5f }
                    add(RichBox(if (more > 0) "$COIN${sellPrice(k)}" else "💐", Css.Font(Css.NUNITO, 12f, 900), Css.Font(Css.NUNITO, 12f, 900), "#8a6a50", lh = 14.4f))
                    if (keep > 0) txt("💐$keep") { font = Css.Font(Css.NUNITO, 11f, 900); color = "#5a3a20"; lineH = 11f; bg = "#fff"; radius = 999f; p(3f, 5f, 3f, 5f); shadow = "0 1px 3px rgba(0,0,0,.2)"; absAt(r = 3f, t = 3f) }
                    onTap = { sellOne(k) } } }, 8f, g.H * .46f).also { it.p(3f) }
            else add(Box { text = "🌸 → 🧺"; font = Css.Font("system", 40f, 400); lineH = 48f; textAlign = "center"; m(18f, 0f, 18f, 0f) })
            btns(col = true) { if (extra > 0) btn("$COIN Sell extras · +$extra") { sellExtras() }; btn("💐 Album", "alt") { albumSheet() }; btn("Close", "alt") { closeSheet() } } } }
    }
    fun sellOne(k: String, sure: Boolean = false) {
        if (!sure && inv.optInt(k) <= (needFor()[k] ?: 0)) {
            g.sheetShow { with(g) { h3("💐 For a bouquet"); add(Box { width = 96f; height = 96f; self = "center"; img = g.img(Farm.brImg(k)); imgFit = "contain"; m(4f, 0f, 4f, 0f) })
                p("${b(Farm.SEEDS[k]!!.n)} is for a bouquet.\nSell it anyway?")
                btns(col = true) { btn("$COIN Sell · +${sellPrice(k)}") { basketSheet(); sellOne(k, true) }; btn("Keep", "alt") { basketSheet() } } } }
            return }
        if (inv.optInt(k) <= 0) return
        val gn = sellPrice(k); inv.put(k, inv.optInt(k) - 1); g.addCoins(gn); g.persist(); g.sound?.sfx("create"); g.render(); basketSheet()
        g.floatAt(g.sheet?.frame ?: RectF(0f, 0f, g.W, g.H / 2), "+$gn $COIN")
    }
    fun sellExtras() {
        val need = needFor(); var gn = 0
        for (k in inv.keys().asSequence().toList()) { val x = if (Farm.SEEDS.containsKey(k)) max(0, inv.optInt(k) - (need[k] ?: 0)) else 0; if (x > 0) { gn += x * sellPrice(k); inv.put(k, inv.optInt(k) - x) } }
        if (gn == 0) return; g.addCoins(gn); g.persist(); g.sound?.sfx("create"); g.render(); basketSheet(); g.floatAt(RectF(60f, 10f, 160f, 44f), "+$gn $COIN")
    }
    var albPage = 0
    fun albumSheet(pg: Int? = null) {
        g.area = null; if (pg != null) albPage = pg.coerceIn(0, BQA.size - 1)
        val list = BQ.filter { it.album == albPage }; val done = list.count { stk.optInt(it.no.toString()) > 0 }
        g.sheetShow { with(g) {
            box { row = true; align = "center"; justify = "between"; gap = 8f
                fun pgBtn(s: String, on: Boolean, tap: () -> Unit) = Box { width = 44f; height = 44f; radius = 22f; bg = "#fde3ee"; text = s; font = Css.Font("system", 18f, 400); color = "#e8467e"; lineH = 44f; textAlign = "center"; if (!on) opacity = .3f else onTap = tap }
                add(pgBtn("◀", albPage > 0) { albumSheet(albPage - 1) })
                box { grow = 1f; align = "center"; txt(BQA.getOrElse(albPage) { "" }) { font = Css.Font(Css.BALOO, 23f, 800); color = "#5a2e44"; lineH = 26.45f; textAlign = "center" }; txt("💐 $done / ${list.size}") { font = Css.Font(Css.NUNITO, 16f, 900); color = "#8a6a50"; lineH = 20f } }
                add(pgBtn("▶", albPage < BQA.size - 1) { albumSheet(albPage + 1) }) }
            grid(3, list.map { bq -> val made = stk.optInt(bq.no.toString()) > 0; val ok = canMake(bq)
                Box { align = "center"; gap = 3f; p(6f, 4f, 5f, 4f); radius = 16f; bg = if (made) "#fff" else "#fff6ea"; shadow = if (ok) "0 0 0 3px #ffb81f,0 0 14px rgba(255,184,31,.7)" else "0 0 0 2px #f0d9b8"
                    add(Box { img = g.img(bq.img); imgFit = "contain"; aspect = 1f; if (!made && !ok) { opacity = .45f; grey = 1.15f } })
                    if (!made) box { row = true; wrap = true; justify = "center"; gap = 2f
                        for ((q, id) in bq.ing) { val have = inv.optInt(id); box { align = "center"; if (have < q) opacity = .55f
                            add(Box { width = 20f; height = 20f; img = g.img(Farm.brImg(id)); imgFit = "contain" })
                            txt("${min(have, q)}/$q") { font = Css.Font(Css.NUNITO, 10f, 900); color = if (have >= q) "#2f8a3e" else "#6b4a2e"; lineH = 10f } } } }
                    if (ok) txt("Make") { font = Css.Font(Css.BALOO, 15f, 800); color = "#fff"; lineH = 15f; bg = "linear-gradient(180deg,#ff8ab4,#e8467e)"; radius = 999f; p(7f, 12f, 7f, 12f); shadow = "0 3px 0 #b8325f"; absAt(t = 30f) }
                    onTap = { stickerTap(bq.no) } } }, 8f, g.H * .56f).also { it.p(3f) }
            btns { btn("Close", "alt") { closeSheet() } } } }
    }
    fun stickerTap(no: Int) {
        val bq = BQ.find { it.no == no } ?: return
        if (canMake(bq)) { makeBouquet(bq); return }
        if (stk.optInt(no.toString()) > 0) { bouquetCard(bq); return }
        g.sheetShow { with(g) { add(Box { width = 150f; height = 150f; self = "center"; img = g.img(bq.img); imgFit = "contain"; opacity = .5f; grey = 1f }); h3(bq.n); sub(bq.occ)
            box { gap = 6f; m(10f, 0f, 10f, 0f)
                for ((q, id) in bq.ing) { val h = inv.optInt(id); val sd = Farm.SEEDS[id] ?: continue
                    box { row = true; align = "center"; gap = 8f; bg = "#fff6ea"; radius = 12f; p(4f, 10f, 4f, 4f)
                        add(Box { width = 44f; height = 44f; img = g.img(Farm.brImg(id)); imgFit = "contain" })
                        box { grow = 1f; txt(sd.n) { font = Css.Font(Css.BALOO, 14f, 800); color = "#5a3a20"; lineH = 16.8f }; txt(PLACE[sd.t] ?: "") { font = Css.Font(Css.NUNITO, 12f, 700); color = "#8a6a50"; lineH = 14.4f } }
                        txt("${min(h, q)}/$q") { font = Css.Font(Css.BALOO, 16f, 800); color = if (h >= q) "#2f8a3e" else "#b8325f"; lineH = 16f } } } }
            btns(col = true) { if (plantNeed(bq).isNotEmpty()) btn("🌱 Plant all I need") { plantAll(no) }; btn("Back", "alt") { albumSheet() } } } }
    }
    private fun plantNeed(bq: Bq): List<Pair<String, Int>> {
        val growing = HashMap<String, Int>(); for (s in g.bedsAndAreas()) if (s.optInt("open") == 1) { val pl = Farm.plots(s); for (i in 0 until pl.length()) pl.optJSONObject(i)?.optString("b")?.let { growing[it] = (growing[it] ?: 0) + 1 } }
        return bq.ing.map { (q, id) -> id to q - inv.optInt(id) - (growing[id] ?: 0) }.filter { (id, n) -> n > 0 && Farm.SEEDS.containsKey(id) }
    }
    private fun freeSpots(kind: String): ArrayList<Pair<JSONObject, Int>> { val out = ArrayList<Pair<JSONObject, Int>>()
        if (kind == "ground") { val beds = f.getJSONArray("beds"); for (bi in Farm.BEDS.indices) { val s = beds.getJSONObject(bi); if (s.optInt("open") == 1) for (i in 0 until 9) if (Farm.plot(s, i) == null) out.add(s to i) } }
        else for ((k, a) in Farm.XAREAS) { val s = f.getJSONObject("areas").getJSONObject(k); if (a.kind == kind && s.optInt("open") == 1) for (i in 0 until Farm.plots(s).length()) if (Farm.plot(s, i) == null) out.add(s to i) }
        return out }
    private val PLACE_NAME = mapOf("ground" to "Bed", "water" to "Pond", "hanging" to "Pergola", "tree" to "Tree")
    private class Plan(val plan: List<Triple<JSONObject, Int, String>>, val why: List<String>, val cost: Int, val wcost: Int)
    private fun plantPlan(bq: Bq): Plan {
        val lv = g.lv(); val done = Farm.chaptersDone(g.save, g.chapters); val spots = HashMap<String, ArrayList<Pair<JSONObject, Int>>>(); val plan = ArrayList<Triple<JSONObject, Int, String>>(); val why = ArrayList<String>()
        var coins = g.coins; var water = g.water; var cost = 0; var wcost = 0
        for ((id, n) in plantNeed(bq)) { val sd = Farm.SEEDS[id]!!; val kind = sd.t ?: "ground"
            if (sd.ch > done) { why.add("🔒 ${b(sd.n)} ×$n: finish puzzle chapter ${sd.ch} to unlock these seeds."); continue }
            if (sd.lv > lv) { why.add("🔒 ${b(sd.n)} ×$n: unlocks at Garden Level ${sd.lv} (you are Level $lv)."); continue }
            val sp = spots.getOrPut(kind) { freeSpots(kind) }; var noSpot = 0; var noCoin = 0; var noWater = 0
            repeat(n) { if (sp.isEmpty()) noSpot++ else if (coins < sd.cost) noCoin++ else if (water < sd.w) noWater++ else { val (s, i) = sp.removeAt(0); coins -= sd.cost; water -= sd.w; cost += sd.cost; wcost += sd.w; plan.add(Triple(s, i, id)) } }
            val place = PLACE_NAME[kind] ?: "spot"
            if (noSpot > 0) why.add("🪴 ${b(sd.n)} ×$noSpot: no free $place spot. " + if (kind == "ground") "Pick ready flowers or open another bed." else if (Farm.XAREAS.values.any { it.kind == kind }) "Pick ready flowers or open a $place." else "You don't have a $place yet.")
            if (noCoin > 0) why.add("$COIN ${b(sd.n)} ×$noCoin: not enough coins ($COIN${sd.cost} each).")
            if (noWater > 0) why.add("💧 ${b(sd.n)} ×$noWater: not enough water (💧${sd.w} each).") }
        return Plan(plan, why, cost, wcost)
    }
    private fun Box.whyBox(title: String, why: List<String>) { if (why.isEmpty()) return
        add(Box { bg = "#fff6ea"; radius = 12f; p(8f, 10f, 8f, 10f); m(8f, 0f, 8f, 0f); txt(title) { font = Css.Font(Css.NUNITO, 14f, 900); color = "#5a2e44"; lineH = 18f }
            for (w in why) add(RichBox(w, Css.Font(Css.NUNITO, 14f, 700), Css.Font(Css.NUNITO, 14f, 900), "#6b4a2e", lh = 18.2f, ta = "left").also { it.m(4f, 0f, 0f, 0f) }) }) }
    fun plantAll(no: Int) {
        val bq = BQ.find { it.no == no } ?: return; val pl = plantPlan(bq)
        if (pl.plan.isEmpty()) { val poor = pl.why.any { "not enough coins" in it || "not enough water" in it }
            g.sheetShow { with(g) { h3("🌱 ${bq.n}"); whyBox("Nothing can be planted right now:", pl.why); btns(col = true) { if (poor) btn("▶ Play a level") { closeSheet(); close() }; btn("Back", "alt") { stickerTap(no) } } } }; return }
        val count = LinkedHashMap<String, Int>(); pl.plan.forEach { count[it.third] = (count[it.third] ?: 0) + 1 }
        g.sheetShow { with(g) { h3("🌱 Plant ${pl.plan.size} seed${if (pl.plan.size > 1) "s" else ""}?"); sub("For ${bq.n}")
            box { gap = 6f; m(10f, 0f, 10f, 0f); for ((id, n) in count) box { row = true; align = "center"; gap = 8f; bg = "#fff6ea"; radius = 12f; p(4f, 10f, 4f, 4f)
                add(Box { width = 44f; height = 44f; img = g.img(Farm.brImg(id)); imgFit = "contain" }); txt(Farm.SEEDS[id]!!.n) { grow = 1f; font = Css.Font(Css.BALOO, 14f, 800); color = "#5a3a20"; lineH = 16.8f }; txt("×$n") { font = Css.Font(Css.BALOO, 16f, 800); color = "#b8325f"; lineH = 16f } } }
            p("Cost: $COIN${b(pl.cost)}" + if (pl.wcost > 0) " · 💧${b(pl.wcost)}" else "", big = true); whyBox("Not planted:", pl.why)
            btns(col = true) { btn("🌱 Plant") { val again = plantPlan(bq); if (again.plan.isEmpty()) { plantAll(no); return@btn }
                    for ((s, i, id) in again.plan) { val sd = Farm.SEEDS[id]!!; if (Farm.plot(s, i) != null) continue; addCoins(-sd.cost); addWaterRaw(-sd.w)
                        Farm.plots(s).put(i, JSONObject().put("b", id).put("at", System.currentTimeMillis()).put("ms", Farm.jsRound(sd.min * 60000 * Farm.growMul(f)))) }
                    persist(); sound?.sfx("dirt"); render()
                    g.sheetShow { h3("🌱 Planted ${again.plan.size} seed${if (again.plan.size > 1) "s" else ""}!"); p("They are growing in your garden. Come back when they bloom."); whyBox("Not planted:", again.why); btns { btn("OK") { closeSheet() } } } }
                btn("Back", "alt") { stickerTap(no) } } } }
    }
    fun makeBouquet(bq: Bq) {
        for ((q, id) in bq.ing) inv.put(id, inv.optInt(id) - q); stk.put(bq.no.toString(), 1); val w = g.save.addWater(1); g.persist(); g.sound?.sfx("win")
        val full = BQ.filter { it.album == bq.album }.all { stk.optInt(it.no.toString()) > 0 } && albDone.optInt(bq.album.toString()) == 0
        g.render()
        g.sheetShow { with(g) { add(Box { width = 150f; height = 150f; self = "center"; img = g.img(bq.img); imgFit = "contain" }); h3(bq.n); p("💐 +5 XP" + if (w > 0) " · 💧+$w" else "", big = true)
            btns { btn("Lovely!") { if (full) albumGift(bq.album) else albumSheet(bq.album) } } } }
        g.gainXP(5)
    }
    fun albumGift(a: Int) {
        val gift = ALBUM_GIFT.getOrElse(a) { intArrayOf(0, 0, 0) }; albDone.put(a.toString(), 1); val w = g.save.addWater(gift[1]); g.addCoins(gift[2]); g.persist(); if (gift[0] > 0) g.save.addGems(gift[0]); g.sound?.sfx("win"); g.render()
        g.sheetShow { with(g) { h3("🎉 ${BQA.getOrElse(a) { "" }}"); p("Album complete!"); p("$GEM${b("+${gift[0]}")} · " + (if (w > 0) "💧${b("+$w")} · " else "") + "$COIN${b("+${gift[2]}")}", big = true); btns { btn("Thank you!") { closeSheet() } } } }
    }
    fun bouquetCard(bq: Bq) {
        val today = java.util.Date().toString().substring(0, 10); val bonus = f.optString("shareDay") != today
        g.sheetShow { with(g) { add(Box { width = 210f; height = 210f; self = "center"; img = g.img(bq.img); imgFit = "contain" }); h3(bq.n); sub(bq.occ)
            btns(col = true) {
                btn("📤 Share" + if (bonus) " · $GEM+1" else "") { val png = card(bq); g.host.share(png, file(bq), "${bq.n} 💐 ${bq.occ} — made in Flower Fever") { ok ->
                    if (ok && f.optString("shareDay") != today) { f.put("shareDay", today); persist(); g.save.addGems(1); sound?.sfx("create"); bouquetCard(bq) } } }
                btn("⬇ Save", "alt") { g.host.savePic(card(bq), file(bq)) { } }
                btn("Back", "alt") { albumSheet() } } } }
    }
    private fun file(bq: Bq) = "flower-fever-" + bq.n.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') + ".png"
    /** the 1080 x 1080 picture of a made bouquet */
    fun card(bq: Bq): android.graphics.Bitmap {
        val S = 1080; val bm = android.graphics.Bitmap.createBitmap(S, S, android.graphics.Bitmap.Config.ARGB_8888); val c = Ctx(android.graphics.Canvas(bm))
        c.fillStyle = c.createLinearGradient(0, 0, 0, S).also { it.addColorStop(0, "#fff6fa"); it.addColorStop(1, "#fde3ee") }; c.fillRect(0, 0, S, S)
        c.fillStyle = "rgba(255,255,255,.75)"; c.circle(S / 2f, 430f, 380f); c.fill()
        g.img(bq.img)?.let { c.save(); c.shadowColor = "rgba(90,30,60,.22)"; c.shadowBlur = 30f; c.shadowOffsetY = 12f; c.drawImage(it, S / 2f - 360, 70, 720, 720); c.restore() }
        c.textAlign = "center"; c.fillStyle = "#5a2e44"; c.font(Css.face(Css.BALOO, 800), 76f); c.fillText(bq.n, S / 2f, 880f)
        c.fillStyle = "#a0607e"; c.font(Css.face(Css.NUNITO, 700), 44f); c.fillText(bq.occ, S / 2f, 950f)
        c.textAlign = "right"; c.fillStyle = "rgba(232,70,126,.85)"; c.font(Css.face(Css.BALOO, 800), 34f); c.fillText("🌷 Flower Fever", S - 36f, S - 34f)
        return bm
    }
}
