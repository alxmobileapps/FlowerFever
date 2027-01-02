package com.alxmobileapps.flowerfever.garden

import android.graphics.RectF
import com.alxmobileapps.flowerfever.ui.*
import com.alxmobileapps.flowerfever.ui.Rich.COIN
import com.alxmobileapps.flowerfever.ui.Rich.GEM
import com.alxmobileapps.flowerfever.ui.Rich.b
import org.json.JSONArray
import kotlinx.coroutines.launch
import org.json.JSONObject
import kotlin.math.*

/** The basket (picked flowers) and the bouquet sticker album (BOUQUETS_PATCH of the current game). */
class Bouquets(val g: GardenScreen) {
    class Bq(val no: Int, val album: Int, val n: String, val occ: String, val ing: List<Pair<Int, String>>, val img: String, val mean: String, val tags: String, val fl: String)
    companion object { var BQ: List<Bq> = emptyList(); var BQA: List<String> = emptyList(); private var am0: android.content.res.AssetManager? = null
        lateinit var finder: BouquetSearch; private set
        private val pics = LinkedHashMap<String, android.graphics.Bitmap>()
        /** a bouquet picture; only the last 36 used stay in memory */
        fun bqPic(path: String): android.graphics.Bitmap? { pics.remove(path)?.let { pics[path] = it; return it }
            val b = try { am0?.open(path)?.use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } ?: return null
            pics[path] = b; if (pics.size > 36) pics.remove(pics.keys.first()); return b }
        /** the flowers the basket keeps: for the first album that is not finished and for the last bouquet the player looked up */
        fun needOf(f: JSONObject): Map<String, Int> { val stk = f.optJSONObject("stk"); fun made(b: Bq) = (stk?.optInt(b.no.toString()) ?: 0) > 0
            val open = BQ.filter { !made(it) }; val first = open.minOfOrNull { it.album } ?: return emptyMap(); val last = f.optInt("bqLast")
            val n = HashMap<String, Int>(); for (b in open) if (b.album == first || b.no == last) for ((q, id) in b.ing) n[id] = max(n[id] ?: 0, q); return n }
        fun load(am: android.content.res.AssetManager) { am0 = am; if (BQ.isNotEmpty()) return
            val o = JSONObject(am.open("bouquets/bouquets.json").bufferedReader().readText()); val a = o.getJSONArray("bouquets")
            BQ = (0 until a.length()).map { val q = a.getJSONObject(it); val ing = q.getJSONArray("ing"); Bq(q.getInt("no"), q.getInt("album"), q.getString("n"), q.getString("occ"), (0 until ing.length()).map { j -> ing.getJSONArray(j).getInt(0) to ing.getJSONArray(j).getString(1) }, q.getString("img"), q.optString("m"), q.optString("tags"), q.optString("fl")) }
            val al = o.getJSONArray("albums"); BQA = (0 until al.length()).map { al.getJSONObject(it).getString("n") }
            val w = o.optJSONObject("alias") ?: JSONObject(); finder = BouquetSearch(BQ.map { BouquetSearch.Item(it.no, it.n, it.occ, it.tags.split(" "), it.fl) }, w.keys().asSequence().associateWith { w.getString(it).split(" ") }) } }
    /** diamonds, water, coins for a finished album: the 3 first albums, then the same for each newer one and a big one for Master Florist */
    private val ALBUM_GIFT = listOf(intArrayOf(5, 5, 300), intArrayOf(10, 10, 1000), intArrayOf(25, 20, 3000))
    private fun giftOf(a: Int) = ALBUM_GIFT.getOrNull(a) ?: if (BQA.getOrNull(a) == "Master Florist") intArrayOf(25, 10, 1000) else intArrayOf(5, 10, 1000)
    private val PLACE = mapOf("ground" to "🌱 Bed", "water" to "💧 Pond", "hanging" to "🌿 Pergola", "tree" to "🌳 Tree")
    private val f get() = g.f
    private fun obj(k: String) = f.optJSONObject(k) ?: JSONObject().also { f.put(k, it) }
    val inv get() = obj("inv"); val stk get() = obj("stk"); val albDone get() = obj("albDone")
    fun invCount() = inv.keys().asSequence().filter { Farm.SEEDS.containsKey(it) }.sumOf { inv.optInt(it) }
    fun needFor(): Map<String, Int> = needOf(f)
    fun canMake(b: Bq) = stk.optInt(b.no.toString()) == 0 && b.ing.all { (q, id) -> inv.optInt(id) >= q }
    fun anyMake() = BQ.any { canMake(it) }
    fun sellPrice(id: String) = Farm.jsRound(Farm.SEEDS[id]!!.gain * Farm.beeBonus(f))

    fun pickPlot(i: Int, at: RectF) {
        val s = g.holder(); val p = Farm.plot(s, i) ?: return; if (Farm.plotState(p) != "ready") return
        val id = p.optString("b"); val sd = Farm.SEEDS[id] ?: return; val xp = Farm.pickXP(sd, f); val wb = if (sd.t == "water") 1 else 0
        Farm.plots(s).put(i, JSONObject.NULL); inv.put(id, inv.optInt(id) + 1); val wGot = g.save.addWater(wb); g.persist(); g.sound?.sfx("pick")
        g.floatAt(at, "🧺 +1${if (wGot > 0) " 💧+$wGot" else ""}\n+$xp XP")
        val reopen = g.area?.takeIf { g.sheet != null && Farm.plots(f.getJSONObject("areas").getJSONObject(it)).length() > 1 }
        g.render(); if (reopen != null) g.areaSheet(reopen); g.gainXP(xp)
    }
    fun pickAll(at: RectF) {
        var n = 0; var xp = 0; var w = 0
        for (s in g.bedsAndAreas()) if (s.optInt("open") == 1) { val pl = Farm.plots(s); for (i in 0 until pl.length()) { val p = pl.optJSONObject(i); if (p != null && Farm.plotState(p) == "ready") { val id = p.optString("b"); val sd = Farm.SEEDS[id] ?: continue
            inv.put(id, inv.optInt(id) + 1); xp += Farm.pickXP(sd, f); if (sd.t == "water") w++; pl.put(i, JSONObject.NULL); n++ } } }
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
            add(Box { row = true; align = "center"; justify = "center"; m(8f, 0f, 0f, 0f); p(12f, 14f, 10f, 14f); radius = 16f; bg = "#fff"; shadow = "0 0 0 2px #f0c2d4"; txt("🔍 Find a bouquet") { font = Css.Font(Css.BALOO, 18f, 800); color = "#b8245c"; lineH = 20f }; onTap = { searchSheet(true) } })
            grid(3, list.map { bq -> val made = stk.optInt(bq.no.toString()) > 0; val ok = canMake(bq)
                Box { align = "center"; gap = 3f; p(6f, 4f, 5f, 4f); radius = 16f; bg = if (made) "#fff" else "#fff6ea"; shadow = if (ok) "0 0 0 3px #ffb81f,0 0 14px rgba(255,184,31,.7)" else "0 0 0 2px #f0d9b8"
                    add(Box { img = bqPic(bq.img); imgFit = "contain"; aspect = 1f; if (!made && !ok) { opacity = .45f; grey = 1.15f } })
                    if (!made) box { row = true; wrap = true; justify = "center"; gap = 2f
                        for ((q, id) in bq.ing) { val have = inv.optInt(id); box { align = "center"; if (have < q) opacity = .55f
                            add(Box { width = 20f; height = 20f; img = g.img(Farm.brImg(id)); imgFit = "contain" })
                            txt("${min(have, q)}/$q") { font = Css.Font(Css.NUNITO, 10f, 900); color = if (have >= q) "#2f8a3e" else "#6b4a2e"; lineH = 10f } } } }
                    if (ok) txt("Make") { font = Css.Font(Css.BALOO, 15f, 800); color = "#fff"; lineH = 15f; bg = "linear-gradient(180deg,#ff8ab4,#e8467e)"; radius = 999f; p(7f, 12f, 7f, 12f); shadow = "0 3px 0 #b8325f"; absAt(t = 30f) }
                    onTap = { backTo = null; stickerTap(bq.no) } } }, 8f, g.H * .5f).also { it.p(3f) }
            btns { btn("Close", "alt") { closeSheet() } } } }
    }
    fun stickerTap(no: Int) {
        val bq = BQ.find { it.no == no } ?: return
        if (canMake(bq) && backTo == null) { makeBouquet(bq); return }
        if (stk.optInt(no.toString()) > 0) { bouquetCard(bq); return }
        val ok = canMake(bq); if (f.optInt("bqLast") != no) { f.put("bqLast", no); g.persist() }
        g.sheetShow { with(g) { add(Box { width = 150f; height = 150f; self = "center"; img = bqPic(bq.img); imgFit = "contain"; if (!ok) { opacity = .5f; grey = 1f } }); h3(bq.n); sub(bq.occ); meaning(bq)
            box { gap = 6f; m(10f, 0f, 10f, 0f)
                for ((q, id) in bq.ing) { val h = inv.optInt(id); val sd = Farm.SEEDS[id] ?: continue
                    box { row = true; align = "center"; gap = 8f; bg = "#fff6ea"; radius = 12f; p(4f, 10f, 4f, 4f)
                        add(Box { width = 44f; height = 44f; img = g.img(Farm.brImg(id)); imgFit = "contain" })
                        box { grow = 1f; txt(sd.n) { font = Css.Font(Css.BALOO, 14f, 800); color = "#5a3a20"; lineH = 16.8f }; txt(PLACE[sd.t] ?: "") { font = Css.Font(Css.NUNITO, 12f, 700); color = "#8a6a50"; lineH = 14.4f } }
                        txt("${min(h, q)}/$q") { font = Css.Font(Css.BALOO, 16f, 800); color = if (h >= q) "#2f8a3e" else "#b8325f"; lineH = 16f }
                        val so = g.social
                        if (h < q && so != null && so.flAskable(id)) { val asked = so.flAskLive(g.save.s.optJSONObject("flAsk")) && g.save.s.optJSONObject("flAsk")?.optString("f") == id
                            if (asked) txt("🙏 Asked") { font = Css.Font(Css.BALOO, 14f, 800); color = "#2f8a3e"; lineH = 14f; radius = 12f; p(8f, 10f, 8f, 10f); bg = "#e9f6ea" }
                            else txt("🙏 Ask") { font = Css.Font(Css.BALOO, 14f, 800); color = "#fff"; lineH = 14f; radius = 12f; p(8f, 10f, 8f, 10f); bg = "linear-gradient(180deg,#ff8fb8,#e8467e)"; shadow = "0 3px 0 #b8325f"; onTap = { ask(id, no) } } } } } }
            askNote?.let { add(RichBox(it, Css.Font(Css.NUNITO, 14f, 700), Css.Font(Css.NUNITO, 14f, 900), "#8a5e6e", lh = 19.6f).also { r -> r.m(4f, 0f, 0f, 0f) }) }
            btns(col = true) { if (ok) btn("💐 Make") { makeBouquet(bq) } else if (plantNeed(bq).isNotEmpty()) btn("🌱 Plant all I need") { plantAll(no) }; btn("Back", "alt") { goBack() } } } }
    }
    /** where "Back" goes: the search, when the bouquet was opened from there */
    private var backTo: (() -> Unit)? = null
    private fun goBack() { backTo?.invoke() ?: albumSheet() }
    private fun Box.meaning(bq: Bq) { if (bq.mean.isEmpty()) return
        box { bg = "#fdeef4"; radius = 14f; p(9f, 12f, 9f, 12f); m(8f, 0f, 2f, 0f)
            txt("Meaning") { font = Css.Font(Css.NUNITO, 14f, 900); color = "#d8346c"; lineH = 17f; textAlign = "center" }
            txt(bq.mean) { font = Css.Font(Css.NUNITO, 18f, 700); color = "#5a2e44"; lineH = 24f; textAlign = "center" } } }

    // ---------- Find a bouquet: type who it is for, or tap a person and an occasion ----------
    private val WHO = listOf("Mom", "Dad", "Wife", "Husband", "Grandma", "Grandpa", "Friend", "Sister", "Brother", "Child", "Teacher", "Coworker", "Neighbor")
    private val OCC = listOf("Birthday", "Thank You", "Love", "Anniversary", "Get Well", "Congrats", "Sorry", "Sympathy", "Wedding", "New Baby", "Good Luck", "Christmas", "Miss You")
    private var sText = ""; private var sWho = ""; private var sOcc = ""; private var sY = 0f; private var whoX = 0f; private var occX = 0f
    fun searchSheet(fresh: Boolean = false) {
        g.area = null; if (fresh) { sText = ""; sWho = ""; sOcc = ""; sY = 0f; whoX = 0f; occX = 0f }
        lateinit var slot: Box; lateinit var list: Box; lateinit var clear: Box; val chips = ArrayList<Triple<Box, String, Boolean>>(); val rows = ArrayList<Box>()
        val cw = min(440f, g.W - 24f) - 36f; val tile = (cw - 6f - 9f) / 2; val listH = (g.H * .9f - 400f).coerceIn(230f, g.H * .55f)
        fun paint() { for ((c, s, who) in chips) { val on = s == (if (who) sWho else sOcc); c.bg = if (on) "#d83a75" else "#fde3ee"; c.color = if (on) "#fff" else "#b8245c" }; clear.visible = (sText + sWho + sOcc).isNotBlank() }
        fun cell(no: Int): Box? { val q = BQ.find { it.no == no } ?: return null; val done = stk.optInt(no.toString()) > 0
            return Box { align = "center"; p(6f, 5f, 8f, 5f); radius = 16f; bg = "#fff"; shadow = if (canMake(q)) "0 0 0 3px #ffb81f" else "0 0 0 2px #f5c2d6"
                // the picture is loaded only when it is on the screen
                add(Box { width = min(130f, tile - 10f); height = width; paintExtra = { ctx, r, _ -> if (r.bottom > list.frame.top + list.scrollY && r.top < list.frame.bottom + list.scrollY) bqPic(q.img)?.let { ctx.drawImage(it, r.left, r.top, r.width(), r.height()) } } })
                if (done) txt("✓") { font = Css.Font(Css.BALOO, 15f, 800); color = "#fff"; lineH = 24f; width = 24f; textAlign = "center"; bg = "#2f8a3e"; radius = 12f; absAt(r = 6f, t = 6f) }
                txt(q.n) { font = Css.Font(Css.BALOO, 16f, 800); color = "#5a2e44"; lineH = 18f; textAlign = "center"; m(3f, 0f, 1f, 0f) }
                txt(q.occ) { font = Css.Font(Css.NUNITO, 14f, 700); color = "#8a6a50"; lineH = 17f; textAlign = "center" }
                onTap = { sY = list.scrollY; whoX = rows[0].scrollX; occX = rows[1].scrollX; backTo = { searchSheet() }; stickerTap(no) } } }
        fun fill() { list.kids.clear(); val q = sText.ifBlank { "$sWho $sOcc".trim() }
            fun Box.note(s: String) = txt(s) { font = Css.Font(Css.NUNITO, 18f, 700); color = "#8a5e6e"; lineH = 25f; textAlign = "center"; m(24f, 0f, 0f, 0f) }
            fun Box.tiles(nos: List<Int>) = nos.mapNotNull { cell(it) }.chunked(2).forEach { r -> box { row = true; gap = 9f; align = "stretch"; r.forEach { add(it.also { k -> k.grow = 1f; k.minW = 0f }) }; if (r.size == 1) box { grow = 1f } } }
            if (q.isBlank()) list.note("Type a name like “Mom”,\nor tap the buttons.")
            else { val res = finder.find(q); list.tiles(res.exact.take(40))
                if (res.also.isNotEmpty()) { list.txt(if (res.exact.isEmpty()) "Close matches" else "You may also like") { font = Css.Font(Css.NUNITO, 15f, 900); color = "#8a6a50"; lineH = 20f; m(4f, 0f, 0f, 0f) }; list.tiles(res.also) }
                if (list.kids.isEmpty()) list.note("No bouquet found.\nTry a button above.") } }
        g.sheetShow { with(g) { h3("🔍 Find a bouquet")
            box { row = true; align = "center"; height = 54f; radius = 16f; bg = "#fff"; border = 2f; borderColor = "#f0c2d4"; p(0f, 5f, 0f, 14f)
                slot = add(Box { grow = 1f; height = 50f })
                clear = add(Box { width = 44f; height = 44f; text = "✕"; font = Css.Font("system", 20f, 400); color = "#b8325f"; lineH = 44f; textAlign = "center"; onTap = { searchSheet(true) } }) }
            for (who in listOf(true, false)) { txt(if (who) "For" else "Occasion") { font = Css.Font(Css.NUNITO, 15f, 900); color = "#8a6a50"; lineH = 18f; m(9f, 0f, 5f, 0f) }
                rows.add(box { row = true; gap = 7f; hscroll = true; scrollX = if (who) whoX else occX
                    for (s in if (who) WHO else OCC) chips.add(Triple(txt(s) { font = Css.Font(Css.BALOO, 17f, 800); lineH = 22f; p(13f, 16f, 9f, 16f); radius = 999f; textAlign = "center"
                        onTap = { if (who) sWho = if (sWho == s) "" else s else sOcc = if (sOcc == s) "" else s; val had = sText.isNotEmpty(); sText = ""; sY = 0f
                            if (had) { whoX = rows[0].scrollX; occX = rows[1].scrollX; searchSheet() } else { paint(); fill(); list.scrollY = 0f; g.relayout() } } }, s, who)) }) }
            box { height = listH; m(9f, 0f, 0f, 0f); list = add(Box { maxH = listH; gap = 9f; p(3f) }) }
            btns { btn("Back", "alt") { backTo = null; albumSheet() } } } }
        fill(); paint(); list.scrollY = sY; g.relayout()
        g.host.findField(slot.frame, sText, "Who is it for?") { v -> if (v != sText) { sText = v; if (v.isNotBlank()) { sWho = ""; sOcc = "" }; sY = 0f; paint(); fill(); list.scrollY = 0f; g.relayout() } }
    }
    private var askNote: String? = null
    private fun ask(id: String, no: Int) {
        val so = g.social ?: return; val fr = so.friends(); val any = (0 until fr.length()).any { !so.isBlocked(fr.optJSONObject(it)?.optString("p") ?: "") }
        if (!any) { askNote = "Add a friend first, then you can ask them for flowers."; stickerTap(no); askNote = null; return }
        val old = g.save.s.optJSONObject("flAsk")?.takeIf { so.flAskLive(it) }?.optString("f") ?: ""
        so.scope.launch { val ok = so.flAsk(id); g.sound?.sfx("create")
            askNote = if (ok) "🙏 You asked your friends for a ${b(Farm.SEEDS[id]!!.n)}." + (if (old.isNotEmpty() && old != id) " (Instead of the ${Farm.SEEDS[old]?.n}.)" else "") + " It lasts 1 day." else so.why(so.lastErr)
            stickerTap(no); askNote = null }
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
                    val back = Care.planted(f); persist(); sound?.sfx("dirt"); render()
                    g.sheetShow { h3("🌱 Planted ${again.plan.size} seed${if (again.plan.size > 1) "s" else ""}!"); p("They are growing in your garden. Come back when they bloom."); if (back.isNotEmpty()) p(Care.backText(back)); whyBox("Not planted:", again.why); btns { btn("OK") { closeSheet() } } } }
                btn("Back", "alt") { stickerTap(no) } } } }
    }
    fun makeBouquet(bq: Bq) {
        for ((q, id) in bq.ing) inv.put(id, inv.optInt(id) - q); stk.put(bq.no.toString(), 1); val w = g.save.addWater(1); g.persist(); g.sound?.sfx("win")
        val full = BQ.filter { it.album == bq.album }.all { stk.optInt(it.no.toString()) > 0 } && albDone.optInt(bq.album.toString()) == 0
        g.render()
        g.sheetShow { with(g) { add(Box { width = 150f; height = 150f; self = "center"; img = bqPic(bq.img); imgFit = "contain" }); h3(bq.n); p("💐 +5 XP" + if (w > 0) " · 💧+$w" else "", big = true)
            btns { btn("Lovely!") { if (full) albumGift(bq.album) else if (backTo != null) bouquetCard(bq) else albumSheet(bq.album) } } } }
        g.gainXP(5)
    }
    // ---------- Valentine month: one free bouquet a year, picked from the whole album (all of February) ----------
    private fun year() = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
    fun valOpen(): Boolean { val c = java.util.Calendar.getInstance(); return com.alxmobileapps.flowerfever.BuildConfig.DEBUG || c.get(java.util.Calendar.MONTH) == java.util.Calendar.FEBRUARY }   // all of February   // the test copy can try it any day
    /** the Valentine bouquet's message is free all February (test copy: any day) */
    fun valMsgFree(bq: Bq): Boolean { val c = java.util.Calendar.getInstance()
        return f.optInt("valYear") == year() && f.optInt("valNo") == bq.no && (com.alxmobileapps.flowerfever.BuildConfig.DEBUG || c.get(java.util.Calendar.MONTH) == java.util.Calendar.FEBRUARY) }
    fun valentineSheet(pg: Int = 0) {
        g.area = null
        if (f.optInt("valYear") == year()) { val mine = BQ.firstOrNull { it.no == f.optInt("valNo") }
            g.sheetShow { with(g) { h3("💝 Happy Valentine's Day"); p("You already picked your free bouquet this year.")
                btns(col = true) { if (mine != null) btn("💐 See my bouquet") { bouquetCard(mine) }; btn("Close", "alt") { closeSheet() } } } }; return }
        if (!valOpen()) { g.sheetShow { with(g) { h3("💝 Valentine's gift"); p("The free bouquet is a Valentine gift for February."); btns { btn("Close", "alt") { closeSheet() } } } }; return }
        val page = pg.coerceIn(0, BQA.size - 1); val list = BQ.filter { it.album == page }
        g.sheetShow { with(g) {
            h3("💝 A free bouquet for you"); sub("Pick one, add a sweet message, and send it to someone you care about. You can pick only one.")
            box { row = true; align = "center"; justify = "between"; gap = 8f; m(6f, 0f, 0f, 0f)
                fun pgBtn(s: String, on: Boolean, tap: () -> Unit) = Box { width = 44f; height = 44f; radius = 22f; bg = "#fde3ee"; text = s; font = Css.Font("system", 18f, 400); color = "#e8467e"; lineH = 44f; textAlign = "center"; if (on) onTap = tap else opacity = .35f }
                add(pgBtn("◀", page > 0) { valentineSheet(page - 1) })
                box { grow = 1f; align = "center"; txt(BQA.getOrElse(page) { "" }) { font = Css.Font(Css.BALOO, 20f, 800); color = "#5a2e44"; lineH = 24f; textAlign = "center" } }
                add(pgBtn("▶", page < BQA.size - 1) { valentineSheet(page + 1) }) }
            grid(3, list.map { bq -> Box { align = "center"; gap = 3f; p(6f, 4f, 6f, 4f); radius = 16f; bg = "#fff"; shadow = "0 0 0 2px #ffc2d6"
                add(Box { img = bqPic(bq.img); imgFit = "contain"; aspect = 1f })
                txt(bq.n) { font = Css.Font(Css.NUNITO, 11f, 800); color = "#6b2147"; lineH = 13f; textAlign = "center" }
                onTap = { valentinePick(bq, page) } } }, 8f, g.H * .5f).also { it.p(3f) }
            btns { btn("Later", "alt") { closeSheet() } } } }
    }
    private fun valentinePick(bq: Bq, page: Int) {
        g.sheetShow { with(g) { add(Box { width = 170f; height = 170f; self = "center"; img = bqPic(bq.img); imgFit = "contain" }); h3(bq.n); sub(bq.occ)
            p("This is your free Valentine bouquet. You can pick only one.")
            btns(col = true) {
                btn("💝 Pick this one") { if (f.optInt("valYear") == year()) { valentineSheet(); return@btn }
                    f.put("valYear", year()); f.put("valNo", bq.no); if (stk.optInt(bq.no.toString()) == 0) stk.put(bq.no.toString(), 1)
                    g.persist(); g.sound?.sfx("win"); g.render(); bouquetCard(bq) }
                btn("Back", "alt") { valentineSheet(page) } } } }
    }
    fun albumGift(a: Int) {
        val gift = giftOf(a); albDone.put(a.toString(), 1); val w = g.save.addWater(gift[1]); g.addCoins(gift[2]); g.persist(); if (gift[0] > 0) g.save.addGems(gift[0]); g.sound?.sfx("win"); g.render()
        g.sheetShow { with(g) { h3("🎉 ${BQA.getOrElse(a) { "" }}"); p("Album complete!"); p("$GEM${b("+${gift[0]}")} · " + (if (w > 0) "💧${b("+$w")} · " else "") + "$COIN${b("+${gift[2]}")}", big = true); btns { btn("Thank you!") { closeSheet() } } } }
    }
    private val MSG_COST = 10; private val MSG_FREE_MS = 5 * 60 * 1000L; private val MSG_MAX = 80
    private val bmsg get() = obj("bmsg")
    private fun msgOf(bq: Bq) = bmsg.optJSONObject(bq.no.toString())?.optString("t")?.trim().orEmpty()
    private fun todayStr() = java.text.SimpleDateFormat("EEE MMM dd yyyy", java.util.Locale.US).format(java.util.Date())   // Date.toDateString()
    fun bouquetCard(bq: Bq) {
        val today = todayStr(); val bonus = f.optString("shareDay") != today; val m = msgOf(bq)
        g.sheetShow { with(g) {
            add(Box { width = 210f; height = 210f; self = "center"; img = if (m.isNotEmpty()) card(bq) else bqPic(bq.img); imgFit = "contain"; if (m.isNotEmpty()) { radius = 16f; bg = "#fff6fa" } }); h3(bq.n); sub(if (m.isNotEmpty()) "“$m”" else bq.occ); meaning(bq)
            btns(col = true) {
                btn("📤 Share" + if (bonus) " · $GEM+1" else "") { g.host.share(card(bq), file(bq), "${bq.n} 💐 ${bq.occ} — made in Flower Fever") { ok ->
                    if (ok && f.optString("shareDay") != todayStr()) { f.put("shareDay", todayStr()); persist(); g.save.addGems(1); sound?.sfx("create"); bouquetCard(bq) } } }
                btn(if (m.isNotEmpty()) "✏️ Change message" else if (valMsgFree(bq)) "✏️ Add a message · free 💝" else "✏️ Add a message · $GEM$MSG_COST", "alt") { messageSheet(bq) }
                btn("⬇ Save", "alt") { g.host.savePic(card(bq), file(bq)) { } }
                btn("Back", "alt") { goBack() } } } }
    }
    fun messageSheet(bq: Bq) {
        val cur = bmsg.optJSONObject(bq.no.toString()); val promo = valMsgFree(bq); val free = promo || (cur != null && System.currentTimeMillis() - cur.optLong("at") < MSG_FREE_MS)
        var text = cur?.optString("t")?.replace(Regex("[<&]"), "") ?: ""
        lateinit var prev: Box; lateinit var left: Box; lateinit var slot: Box
        g.sheetShow { with(g) { h3("✏️ Your message")
            prev = add(Box { width = 190f; height = 190f; self = "center"; radius = 16f; bg = "#fff6fa"; shadow = "0 2px 8px rgba(90,30,60,.15)"; img = card(bq, text.trim()); imgFit = "contain"; m(6f, 0f, 6f, 0f) })
            slot = add(Box { height = 18f * 1.35f * 2 + 24f; radius = 14f; bg = "#fff"; border = 2f; borderColor = "#f0c2d4" })
            left = add(Box { text = "${MSG_MAX - text.length} letters left"; font = Css.Font(Css.NUNITO, 13f, 700); color = "#8a6a50"; lineH = 17f; textAlign = "right"; m(4f, 0f, 0f, 0f) })
            btns(col = true) {
                btn(if (free) "Use message · free" else "Use message · $GEM$MSG_COST") {
                    val v = text.trim().take(MSG_MAX); if (v.isEmpty()) return@btn
                    if (!free) { if (g.save.gems < MSG_COST) { closeSheet(); g.host.gems(MSG_COST) { } ; return@btn }
                        g.save.addGems(-MSG_COST); bmsg.put(bq.no.toString(), JSONObject().put("t", v).put("at", System.currentTimeMillis())) }
                    else if (cur != null) cur.put("t", v) else bmsg.put(bq.no.toString(), JSONObject().put("t", v).put("at", System.currentTimeMillis()))
                    persist(); sound?.sfx("create"); bouquetCard(bq) }
                if (cur != null) btn("Remove message", "alt") { bmsg.remove(bq.no.toString()); persist(); bouquetCard(bq) }
                btn("Back", "alt") { bouquetCard(bq) } } } }
        var tick = 0L
        g.host.field(slot.frame, text, MSG_MAX, "Happy birthday, Mama! Love, Alex") { v -> text = v; left.text = "${MSG_MAX - v.length} letters left"
            val my = ++tick; android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ if (my == tick) prev.img = card(bq, text.trim()) }, 250) }
    }
    private fun file(bq: Bq) = "flower-fever-" + bq.n.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-') + ".png"
    /** the 1080 x 1080 picture of a made bouquet, with the player's message if there is one */
    fun card(bq: Bq, msgOverride: String? = null): android.graphics.Bitmap {
        val msg = (msgOverride ?: msgOf(bq)).trim()
        val S = 1080; val bm = android.graphics.Bitmap.createBitmap(S, S, android.graphics.Bitmap.Config.ARGB_8888); val c = Ctx(android.graphics.Canvas(bm))
        c.fillStyle = c.createLinearGradient(0, 0, 0, S).also { it.addColorStop(0, "#fff6fa"); it.addColorStop(1, "#fde3ee") }; c.fillRect(0, 0, S, S)
        val big = msg.isEmpty()
        c.fillStyle = "rgba(255,255,255,.75)"; c.circle(S / 2f, if (big) 430f else 330f, if (big) 380f else 300f); c.fill()
        bqPic(bq.img)?.let { c.save(); c.shadowColor = "rgba(90,30,60,.22)"; c.shadowBlur = 30f; c.shadowOffsetY = 12f; if (big) c.drawImage(it, S / 2f - 360, 70, 720, 720) else c.drawImage(it, S / 2f - 290, 40, 580, 580); c.restore() }
        c.textAlign = "center"; c.fillStyle = "#5a2e44"; c.font(Css.face(Css.BALOO, 800), if (big) 76f else 58f); c.fillText(bq.n, S / 2f, if (big) 880f else 680f)
        if (big) { c.fillStyle = "#a0607e"; c.font(Css.face(Css.NUNITO, 700), 44f); c.fillText(bq.occ, S / 2f, 950f) }
        else {
            c.font(Css.face(Css.NUNITO, 700), 50f); c.textSkew = -.2f
            val lines = ArrayList<String>(); var line = ""
            for (w in msg.split(Regex("\\s+"))) { val t = if (line.isEmpty()) w else "$line $w"; if (c.measureText(t) > 820 && line.isNotEmpty()) { lines.add(line); line = w } else line = t }
            if (line.isNotEmpty()) lines.add(line); val ls = lines.take(3); val lh = 64f; val ch = 70 + ls.size * lh; val x = 100f; val y = 720f; val w = S - 200f
            c.save(); c.shadowColor = "rgba(90,30,60,.18)"; c.shadowBlur = 20f; c.shadowOffsetY = 6f; c.fillStyle = "#fff"; c.rrect(x, y, w, ch, 28f); c.fill(); c.restore()
            c.strokeStyle = "#f3bdd2"; c.lineWidth = 4f; c.setLineDash(floatArrayOf(12f, 10f)); c.rrect(x + 14, y + 14, w - 28, ch - 28, 20f); c.stroke(); c.setLineDash(floatArrayOf())
            c.fillStyle = "#7a2e52"; ls.forEachIndexed { i, l -> c.fillText(l, S / 2f, y + 35 + lh * (i + .75f)) }; c.textSkew = 0f
        }
        c.textAlign = "right"; c.fillStyle = "rgba(232,70,126,.85)"; c.font(Css.face(Css.BALOO, 800), if (big) 34f else 30f); c.fillText("🌷 Flower Fever", S - (if (big) 36f else 30f), S - (if (big) 34f else 26f))
        return bm
    }
}
