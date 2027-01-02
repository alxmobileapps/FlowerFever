package com.alxmobileapps.flowerfever.garden

import android.graphics.Bitmap
import com.alxmobileapps.flowerfever.game.Save
import com.alxmobileapps.flowerfever.ui.*
import com.alxmobileapps.flowerfever.ui.Rich.B
import com.alxmobileapps.flowerfever.ui.Rich.COIN
import com.alxmobileapps.flowerfever.ui.Rich.GEM
import com.alxmobileapps.flowerfever.ui.Rich.b
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*
import kotlin.random.Random
import kotlinx.coroutines.launch

/** My Garden (showMyGarden of the current game): the garden picture, the beds close up, and the bottom sheets. */
class GardenScreen(val save: Save, val sound: Sound?, val img: (String) -> Bitmap?, val chapters: Int, val host: Host, val visit: Visit? = null, val social: com.alxmobileapps.flowerfever.social.Social? = null) {
    /** a friend's garden: the same picture, nothing to tap, and Water / Gift (only = Top 3 visit: just Back) */
    class Visit(val pid: String, val name: String, val lv: Int, val farm: JSONObject, val only: Boolean)
    interface Host { fun play(); fun home(); fun gems(need: Int, done: (Boolean) -> Unit); fun share(png: Bitmap, file: String, text: String, done: (Boolean) -> Unit) { done(false) }; fun savePic(png: Bitmap, file: String, done: (Boolean) -> Unit) { done(false) }
        /** a real text box over the screen at [r] (css px); null text hides it */
        fun field(r: android.graphics.RectF, text: String, max: Int, hint: String, onChange: (String) -> Unit) {}
        /** the one-line search box: no keyboard until it is tapped */
        fun findField(r: android.graphics.RectF, text: String, hint: String, onChange: (String) -> Unit) {}
        fun hideField() {} }
    var W = 393f; var H = 851f
    val f: JSONObject = visit?.farm ?: Farm.farm(save)
    var view = -1; var area: String? = null; var moving = false; var moveFrom: Int? = null
    var root = Box(); private val stageR = android.graphics.RectF()
    var sheet: Box? = null; private var sheetT0 = 0L
    var now = 0L
    private class Float1(val box: Box, val x: Float, val y: Float, val t0: Long)
    private val floats = ArrayList<Float1>()
    val bq = Bouquets(this)
    private val INK = "#6b4a2e"; private val H3 = "#5a2e44"
    private val BODY = Css.Font(Css.NUNITO, 16f, 700); private val BODYB = Css.Font(Css.NUNITO, 16f, 900)

    // ---------- money ----------
    val coins get() = f.optInt("coins"); val water get() = f.optInt("water")
    fun addCoins(n: Int) { f.put("coins", coins + n) }
    fun addWaterRaw(n: Int) { f.put("water", water + n) }
    fun lv() = Farm.level(f.optInt("xp")).lv
    fun persist() = save.persist()

    fun open(w: Float, h: Float) {
        W = w; H = h; render()
        if (visit != null) return
        val ev = Care.tick(f); if (ev.isNotEmpty()) { persist(); sheetShow { h3(if (ev.all { it.gone }) "😢 Animals left for good" else "😢 Your animals are leaving"); p(Care.eventText(ev)); btns { btn("OK") { closeSheet() } } }; return }
        if (!f.has("lvSeen") || f.optInt("lvSeen") == 0) { f.put("lvSeen", lv()); persist() } else if (lv() > f.optInt("lvSeen")) levelUp(f.optInt("lvSeen"))
        if (f.optInt("seen") == 0) { f.put("seen", 1); persist()
            sheetShow { h3("🌷 Welcome to your garden!"); p("Win levels to earn $COIN ${b("flower coins")} and 💧 water."); p("Here are $COIN${b(100)} and 💧${b(5)} to start!"); btns { btn("Let's plant!", id = "x") { closeSheet() } } }
            tut = Tutorial(this).also { it.start() } }
    }
    var tut: Tutorial? = null

    // ---------- layout ----------
    fun render() {
        val gv = Box { pad = floatArrayOf(8f, 10f, 8f, 10f); width = W; height = H }
        gv.add(bar())
        val hint = hintBox(); val btns = buttons()
        val iw = W - 20f
        val used = (37.2f + 10f) + hint.measure(iw - 12f).second + 6f + btns.measure(iw).second + 8f
        val ar = if (view < 0) Farm.OV_W / Farm.OV_H else Farm.BD_W / Farm.BD_H
        val avH = max(120f, H - 16f - used - 4f); val sw = min(iw, avH * ar); val sh = sw / ar
        val stage = Box { width = sw; height = sh; self = "center" }
        stage.paintExtra = { ctx, r, t -> drawStage(ctx, r, t) }
        stageKids(stage, sw, sh)
        gv.add(stage); gv.add(hint.also { it.m(6f, 6f, 0f, 6f) }); gv.add(btns.also { it.m(8f, 0f, 0f, 0f) })
        gv.measure(W); gv.place(0f, 0f, W, H); root = gv
        stageR.set(stage.frame)
        pets.respawn()
    }
    private fun chip(init: Box.() -> Unit) = Box { row = true; align = "center"; gap = 5f; bg = "#fff"; radius = 999f; shadow = "0 3px 0 #ead9bd"; p(5f, 12f, 5f, 6f); init() }
    private fun bar() = Box { row = true; align = "center"; gap = 8f; m(2f, 0f, 8f, 0f)
        add(chip { p(6f, 9f, 6f, 9f); add(Cards.iconBox(Cards.icon(listOf(Css.Shape("M3.5 11 12 4l8.5 7", stroke = "#c2477a", width = 2.4f, cap = "round", join = "round"), Css.Shape("M6 9.5V20h4.5v-5.5h3V20H18V9.5", stroke = "#c2477a", width = 2.4f, cap = "round", join = "round")), "#c2477a"), 24f)); onTap = { tut?.stop(); host.home() } })
        if (visit == null) add(chip { box { width = 22f; height = 22f; paintExtra = { ctx, r, _ -> Cards.drawCoin(ctx, r.left, r.top, 22f) } }
            txt(coins.toString()) { font = Css.Font(Css.BALOO, 19f, 800); color = INK; lineH = 19f }
            txt("+") { font = Css.Font(Css.BALOO, 15f, 900); color = "#fff"; lineH = 20f; width = 20f; height = 20f; textAlign = "center"; radius = 10f; bg = "rgb(63, 174, 74)"; m(0f, 0f, 0f, 2f) }
            onTap = { exchange() } })
        if (visit == null) add(chip { txt("💧") { font = Css.Font("system", 18f, 400); lineH = 20f }; txt(water.toString()) { font = Css.Font(Css.BALOO, 19f, 800); color = INK; lineH = 19f } })
        val L = Farm.level(f.optInt("xp"))
        add(Box { grow = 1f; bg = "#fff"; radius = 999f; shadow = "0 3px 0 #ead9bd"; p(6f, 12f, 6f, 12f)
            txt("Garden Lv ${L.lv}") { font = Css.Font(Css.BALOO, min(13f, max(10f, W * .031f)), 800); color = "#3d7a2e"; lineH = min(13f, max(10f, W * .031f)); m(0f, 22f, 4f, 0f) }
            box { height = 9f; radius = 9f; bg = "#e4efd9"; paintExtra = { ctx, r, _ -> val w = r.width() * L.xp / L.need; if (w > 0) Css.box(ctx, r.left, r.top, w, 9f, 9f, "linear-gradient(90deg,#8fd46a,#3fa34a)") } }
            txt("?") { font = Css.Font(Css.BALOO, 12f, 900); color = "#fff"; lineH = 18f; width = 18f; height = 18f; textAlign = "center"; radius = 9f; bg = "#3fae4a"; absAt(r = 8f, t = 5f) }
            onTap = { xpSheet() } })
    }
    private fun readyAll(): Int { var n = 0; val all = bedsAndAreas(); for (s in all) if (s.optInt("open") == 1) for (i in 0 until Farm.plots(s).length()) if (Farm.plotState(Farm.plot(s, i)) == "ready") n++; return n }
    fun bedsAndAreas(): List<JSONObject> { val l = ArrayList<JSONObject>(); val beds = f.getJSONArray("beds"); for (i in Farm.BEDS.indices) l.add(beds.getJSONObject(i)); for (k in Farm.XAREAS.keys) l.add(f.getJSONObject("areas").getJSONObject(k)); return l }
    private fun hintBox(): Box {
        val hf = Css.Font(Css.NUNITO, 15f, 700)
        visit?.let { v -> return RichBox("${b(v.name)}'s garden · Level ${v.lv} · Garden Lv ${lv()}", hf, Css.Font(Css.NUNITO, 15f, 900), "rgb(122, 90, 64)", lh = 19.5f) }
        if (view < 0) { val nr = readyAll()
            if (nr > 0) return Box { align = "center"; txt("🌸 Pick all · $nr") { font = Css.Font(Css.BALOO, 17f, 800); color = "#fff"; lineH = 20.4f; p(8f, 18f, 8f, 18f); radius = 999f; bg = "linear-gradient(180deg,#ff8ab4,#e8467e)"; shadow = "0 3px 0 #b8325f"; onTap = { pickAll(this) } } }
            return Box { text = "Tap a flower bed to plant. Tap the house to change it."; font = hf; color = "rgb(122, 90, 64)"; lineH = 19.5f; textAlign = "center" } }
        return Box { text = if (moving) "Now tap where it should go." else "${Farm.BEDS[view].n}: tap ＋ to plant, tap a flower for options."; font = hf; color = "rgb(122, 90, 64)"; lineH = 19.5f; textAlign = "center" }
    }
    private fun fbtn(label: String, kind: String, grow: Float = 1f, tap: () -> Unit) = Box {
        this.grow = grow; text = label; font = Css.Font(Css.BALOO, 16f, 800); lineH = 16f; textAlign = "center"; p(12f, 4f, 10f, 4f); radius = 18f
        when (kind) { "alt" -> { bg = "#fff"; color = "#7a3a55"; shadow = "inset 0 -2px 0 #f3d6e2,0 5px 0 #f0bfd2" }
            "bk" -> { bg = "linear-gradient(180deg,#fff8e8,#ffe9c2)"; color = "#6b4a1e"; shadow = "0 0 0 2px #f2cf8a,0 4px 0 #e0b76a" }
            else -> { bg = "linear-gradient(180deg,#ff8ab4,#e8467e)"; color = "#fff"; shadow = "inset 0 2px 0 rgba(255,255,255,.45),0 5px 0 #a3134c,0 10px 18px rgba(200,40,100,.22)" } }
        onTap = tap
    }
    private fun basketBtn(withWord: Boolean) = Box { grow = 1f; row = true; justify = "center"; align = "center"; p(12f, 4f, 10f, 4f); radius = 18f; bg = "linear-gradient(180deg,#fff8e8,#ffe9c2)"; shadow = "0 0 0 2px #f2cf8a,0 4px 0 #e0b76a"
        txt(if (withWord) "🧺 Basket" else "🧺") { font = Css.Font(Css.BALOO, 16f, 800); color = "#6b4a1e"; lineH = 16f }
        txt(bq.invCount().toString()) { font = Css.Font(Css.BALOO, 15f, 900); color = "#fff"; lineH = 15f; bg = "#e8467e"; radius = 999f; p(1f, 8f, 1f, 8f); m(-1f, 0f, -1f, 4f) }
        onTap = { bq.basketSheet() } }
    private fun buttons(): Box = Box { gap = 10f
        val v = visit
        if (v != null) { box { row = true; gap = 10f; add(fbtn("⬅ Back", "alt") { close() })
            if (!v.only) { val done = social?.wateredToday(v.pid) == true; val gave = social?.giftedToday(v.pid) == true
                add(fbtn(if (done) "✓ Watered" else "💧 Water", "main") { if (!done) waterIt() }.also { b -> b.bg = "linear-gradient(180deg,#8fd3ff,#4aa8e8)"; b.shadow = "inset 0 2px 0 rgba(255,255,255,.4),0 5px 0 #2f7fbf"; if (done) b.opacity = .45f })
                add(RichBox(if (gave) "✓ Gifted" else "🎁 $COIN${com.alxmobileapps.flowerfever.social.Social.COIN_GIFT}", Css.Font(Css.BALOO, 17f, 800), Css.Font(Css.BALOO, 17f, 800), "#5a3a10", lh = 17f).also { b -> b.grow = 1f; b.p(12f, 6f, 10f, 6f); b.radius = 18f; b.bg = "linear-gradient(180deg,#ffd77a,#f3a72a)"; b.shadow = "inset 0 2px 0 rgba(255,255,255,.4),0 5px 0 #c27a12"; if (gave) b.opacity = .45f else b.onTap = { giftIt() } }) } }
            return@Box }
        if (view < 0) {
            box { row = true; gap = 10f; add(basketBtn(true)); add(fbtn("💐 Album", "bk") { bq.albumSheet() }.also { b -> if (bq.anyMake()) b.paintExtra = { ctx, r, _ -> Css.box(ctx, r.right - 22f, r.top + 8f, 12f, 12f, 6f, "#e8467e", "0 0 0 2px #fff") } }) }
            box { row = true; gap = 10f; add(fbtn("🏠 House", "alt") { houseSheet() }); add(fbtn("🛍 Store", "alt") { storeSheet() }); add(fbtn("▶ Play", "main") { close() }) }
        } else if (moving) box { row = true; add(fbtn("✕ Cancel move", "alt") { moving = false; moveFrom = null; render() }) }
        else box { row = true; gap = 10f; add(fbtn("⬅ Back", "alt") { view = -1; moving = false; moveFrom = null; sound?.sfx("pick"); render() }); add(basketBtn(false)) }
    }
    fun close() { tut?.stop(); host.play() }

    // ---------- the picture ----------
    private fun px(r: FloatArray, sw: Float, sh: Float) = floatArrayOf(r[0] / 100 * sw, r[1] / 100 * sh, r[2] / 100 * sw, r[3] / 100 * sh)
    private fun stageKids(stage: Box, sw: Float, sh: Float) {
        if (visit != null) return
        fun tapBox(r: FloatArray, bid: String = "", tap: (Box) -> Unit) { val q = px(r, sw, sh); stage.add(Box { id = bid; width = q[2]; height = q[3]; absAt(l = q[0], t = q[1]); val me = this; onTap = { tap(me) } }) }
        if (view < 0) {
            tapBox(Farm.houseBox(f.optString("house"))) { houseSheet() }
            Farm.BEDS.forEachIndexed { bi, bd -> tapBox(floatArrayOf(bd.box[0] - 1, bd.box[1] - 1, bd.box[2] + 2, bd.box[3] + 2), "bed:$bi") { openBed(bi) }; bedBoxes[bi] = floatArrayOf(bd.box[0] - 1, bd.box[1] - 1, bd.box[2] + 2, bd.box[3] + 2) }
            for ((k, a) in Farm.XAREAS) tapBox(a.box) { b -> openArea(k, b) }
        } else Farm.BED_CELLS.forEachIndexed { i, c -> tapBox(c, "plot:$i") { b -> tapPlot(i, b) } }
    }
    val bedBoxes = arrayOfNulls<FloatArray>(3)
    fun stageRect() = stageR
    private fun bmp(n: String?) = n?.let { img(it) }
    private fun drawStage(ctx: Ctx, r: android.graphics.RectF, t: Long) {
        val sw = r.width(); val sh = r.height()
        Css.box(ctx, r.left, r.top, sw, sh, 18f, null, "0 0 0 3px #fff,0 8px 20px rgba(60,40,20,.2)")
        ctx.save(); Css.roundRect(ctx, r.left, r.top, sw, sh, 18f); ctx.clip(); ctx.translate(r.left, r.top)
        bmp(if (view < 0) "garden/overview.webp" else "art/farm_img_bed.webp")?.let { ctx.drawImage(it, 0, 0, sw, sh) }
        val nowMs = System.currentTimeMillis()
        if (view < 0) {
            val hb = px(Farm.houseBox(f.optString("house")), sw, sh)
            ctx.save(); ctx.translate(hb[0] + hb[2] * .08f + hb[2] * .42f, hb[1] + hb[3] * .9f + hb[3] * .07f); ctx.scale(hb[2] * .42f, hb[3] * .07f)
            ctx.fillStyle = ctx.rg(0, 0, 1, 0 to "rgba(30,50,10,.45)", 1 to "rgba(30,50,10,0)"); ctx.circle(0f, 0f, 1f); ctx.fill(); ctx.restore()
            bmp("art/farm_house_${f.optString("house")}.webp")?.let { b -> ctx.save(); ctx.shadowColor = "rgba(0,0,0,.25)"; ctx.shadowBlur = 3f * ctx.scaleNow; ctx.shadowOffsetY = 2f * ctx.scaleNow; ctx.drawImage(b, hb[0], hb[1], hb[2], hb[3]); ctx.restore() }
            val beds = f.getJSONArray("beds")
            Farm.BEDS.forEachIndexed { bi, bd -> val s = beds.getJSONObject(bi); for (i in bd.cells.indices) { val c = px(bd.cells[i], sw, sh); val p = if (s.optInt("open") == 1) Farm.plot(s, i) else null; drawPlant(ctx, c, p, Farm.plotState(p, nowMs), t, false) } }
            pets.draw(ctx, sw, sh, t, ground = true)
            Farm.BEDS.forEachIndexed { bi, bd -> val s = beds.getJSONObject(bi); if (s.optInt("open") != 1 && visit == null) { val q = px(Farm.BEDS[bi].box.let { floatArrayOf(it[0] - 1, it[1] - 1, it[2] + 2, it[3] + 2) }, sw, sh); lockLabel(ctx, q[0] + q[2] / 2, q[1] + q[3] / 2, "🔒 ${bd.n}", "Garden Level ${bd.lv} · $COIN${bd.coins}", 10.5f) } }
            for ((k, a) in Farm.XAREAS) { val s = f.getJSONObject("areas").getJSONObject(k); val q = px(a.box, sw, sh)
                if (s.optInt("open") == 1) { var rdy = 0
                    a.cells.forEachIndexed { i, cc -> val p = Farm.plot(s, i); val st = Farm.plotState(p, nowMs); if (st == "ready") rdy++
                        if (st != "empty") { val c = px(cc, sw, sh); drawArea(ctx, c, p!!, st, a.kind, t)
                            if (a.kind == "water") { val dx = c[0] - c[2] * .15f; val dy = c[1] + c[3] * .45f; val dw = c[2] * 1.3f; val dh = c[3] * .8f
                                ctx.save(); ctx.shadowColor = "rgba(120,200,255,.9)"; ctx.shadowBlur = 4f * ctx.scaleNow; ctx.strokeStyle = "rgba(255,255,255,.95)"; ctx.lineWidth = 2.5f
                                ctx.beginPath(); ctx.ellipse(dx + dw / 2, dy + dh * .5f, dw * .4f - 1.25f, dh * .2f - 1.25f, 0f, 0f, TAU); ctx.stroke(); ctx.restore() } } }
                    if (rdy > 0) Css.text(ctx, "🌸", q[0] + q[2] * .96f - 18f, q[1] + q[3] * .04f, 22f, Css.Font("system", 18f, 400), "#000", "left", "0 1px 2px rgba(0,0,0,.4)")
                } else if (visit == null) lockLabel(ctx, q[0] + q[2] / 2, q[1] + q[3] * (if (a.kind == "tree") .62f else .5f), "🔒 Lv ${a.lv}", null, 11f) }
        } else {
            val s = f.getJSONArray("beds").getJSONObject(view)
            Farm.BED_CELLS.forEachIndexed { i, cc -> val c = px(cc, sw, sh); val p = Farm.plot(s, i); val st = Farm.plotState(p, nowMs)
                drawPlant(ctx, c, p, st, t, true)
                if (moveFrom == i) { val k = (1 - cos(t / 1000.0 * TAU).toFloat()) / 2; val sc = 1 + .04f * k; ctx.save(); ctx.translate(c[0] + c[2] / 2, c[1] + c[3] / 2); ctx.scale(sc, sc)
                    ctx.strokeStyle = "#ffe14d"; ctx.lineWidth = 4f; Css.roundRect(ctx, -c[2] / 2 + 2f, -c[3] / 2 + 2f, c[2] - 4f, c[3] - 4f, 12f); ctx.stroke(); ctx.restore() }
                if (st == "empty") { val f1 = Css.Font(Css.BALOO, 30f, 900); val f2 = Css.Font(Css.BALOO, 14f, 800); val w = max(Css.measure("＋", f1), Css.measure("Plant", f2)) + 28f; val h = 30f + 15.4f + 11f
                    Css.box(ctx, c[0] + c[2] / 2 - w / 2, c[1] + c[3] / 2 - h / 2, w, h, 10f, "rgba(255,255,255,.93)", "0 2px 6px rgba(0,0,0,.25)")
                    Css.text(ctx, "＋", c[0] + c[2] / 2, c[1] + c[3] / 2 - h / 2 + 6f, 30f, f1, "#3d8a2e", "center"); Css.text(ctx, "Plant", c[0] + c[2] / 2, c[1] + c[3] / 2 - h / 2 + 36f, 15.4f, f2, "#5a3a22", "center")
                } else if (st != "ready") { val tx = if (st == "wilted") "🥀 Wilted" else Farm.fmtLeft(p!!.optLong("at") + p.optDouble("ms").toLong() - nowMs); val ff = Css.Font(Css.BALOO, 15f, 800); val w = Css.measure(tx, ff) + 16f; val h = 15f * 1.15f + 8f
                    Css.box(ctx, c[0] + c[2] / 2 - w / 2, c[1] + c[3] * .94f - h, w, h, 10f, "rgba(255,255,255,.93)", "0 2px 6px rgba(0,0,0,.25)"); Css.text(ctx, tx, c[0] + c[2] / 2, c[1] + c[3] * .94f - h + 4f, 15f * 1.15f, ff, "#2f6a26", "center") } }
            pets.draw(ctx, sw, sh, t, ground = true)
        }
        pets.draw(ctx, sw, sh, t, ground = false)
        ctx.restore()
    }
    private fun lockLabel(ctx: Ctx, cx: Float, cy: Float, top: String, small: String?, fs: Float) {
        val tf = Css.Font(Css.BALOO, fs, 800); val sf = Css.Font(Css.NUNITO, 9f, 700)
        val sb = small?.let { RichBox(it, sf, sf, "#8a6a50", lh = 9f * 1.2f) }; val sbw = sb?.measure(400f)?.first ?: 0f
        val w = max(Css.measure(top, tf), sbw) + (if (fs >= 11f) 14f else 14f); val h = fs * 1.2f + (if (sb != null) 9f * 1.2f else 0f) + (if (fs >= 11f) 8f else 6f)
        Css.box(ctx, cx - w / 2, cy - h / 2, w, h, 12f, "rgba(255,255,255,.94)", "0 3px 8px rgba(0,0,0,.25)")
        val y0 = cy - h / 2 + (if (fs >= 11f) 4f else 3f)
        Css.text(ctx, top, cx, y0, fs * 1.2f, tf, INK, "center")
        sb?.let { it.place(cx - sbw / 2, y0 + fs * 1.2f, sbw, 9f * 1.2f); it.draw(ctx, 0L) }
    }
    private fun sway(t: Long) = (1 - cos(t / 3200.0 * TAU).toFloat()) / 2
    private fun drawPlant(ctx: Ctx, c: FloatArray, p: JSONObject?, st: String, t: Long, big: Boolean) {
        if (st == "empty" || p == null) return
        val b = bmp(Farm.plotImg(p, st)) ?: return
        val cw = c[2]; val ch = c[3]
        ctx.save(); ctx.translate(c[0], c[1])
        ctx.save(); ctx.translate(cw / 2, ch * .94f - ch * .08f); ctx.scale(cw * .38f, ch * .08f); ctx.fillStyle = ctx.rg(0, 0, 1, 0 to "rgba(40,20,5,.35)", 1 to "rgba(40,20,5,0)"); ctx.circle(0f, 0f, 1f); ctx.fill(); ctx.restore()
        val (l, wf, bt, mh) = when (st) { "sprout" -> listOf(.12f, .76f, .14f, .80f); "bud" -> listOf(.08f, .84f, .10f, 1f); else -> listOf(.04f, .92f, .08f, 1.18f) }
        val bw = cw * wf; val bh = min(bw * b.height / b.width, ch * mh); val s = min(bw / b.width, bh / b.height); val dw = b.width * s; val dh = b.height * s
        val bx = cw * l + (bw - dw) / 2; val by = ch * (1 - bt) - dh
        if (st == "wilted") { ctx.translate(cw * l + bw / 2, ch * (1 - bt)); ctx.rotate(Math.toRadians(-14.0).toFloat()); ctx.scale(1f, .82f); ctx.translate(-(cw * l + bw / 2), -(ch * (1 - bt))); ctx.cssFilter(.65f, .72f) }
        if (st == "ready") { val k = sway(t); ctx.translate(cw * l + bw / 2, ch * (1 - bt)); ctx.rotate(Math.toRadians(1.2 * k).toFloat()); ctx.scale(1 + .02f * k, 1 + .02f * k); ctx.translate(-(cw * l + bw / 2), -(ch * (1 - bt))) }
        ctx.drawImage(b, bx, by, dw, dh); if (st == "wilted") ctx.filter = null
        ctx.restore()
    }
    private fun drawArea(ctx: Ctx, c: FloatArray, p: JSONObject, st: String, kind: String, t: Long) {
        val b = bmp(Farm.plotImg(p, st)) ?: return
        val s0 = min(c[2] / b.width, c[3] / b.height); val dw = b.width * s0; val dh = b.height * s0
        var k = 1f; if (st == "sprout") k = if (kind == "tree") .45f else .8f else if (st == "bud" && kind == "tree") k = .65f
        ctx.save(); ctx.translate(c[0] + c[2] / 2, c[1] + c[3]); ctx.scale(k, k)
        if (st == "ready") { val q = sway(t); ctx.rotate(Math.toRadians(1.2 * q).toFloat()); ctx.scale(1 + .02f * q, 1 + .02f * q) }
        ctx.drawImage(b, -dw / 2, -dh, dw, dh); ctx.restore()
    }

    // ---------- draw / touch ----------
    private var lastTick = 0L; private var lastSig = ""
    fun draw(ctx: Ctx, t: Long) {
        now = t
        if (t - lastTick > 1000) { lastTick = t; val sg = sig(); if (sg != lastSig) { val first = lastSig.isEmpty(); lastSig = sg; if (!first && !moving) render() } }
        ctx.fillStyle = ctx.createLinearGradient(0, 0, 0, H).also { it.addColorStop(0, "#e6f6d9"); it.addColorStop(1, "#fbf3e4") }; ctx.fillRect(0, -200, W, H + 400)
        root.draw(ctx, t)
        floats.removeAll { t - it.t0 > 1300 }
        for (fl in floats) { val q = (t - fl.t0) / 1300f; val e = 1 - (1 - q).pow(2); val a = if (q < .15f) q / .15f else 1 - (q - .15f) / .85f; val dy = 10f + (-70f - 10f) * e
            ctx.save(); ctx.globalAlpha = a.coerceIn(0f, 1f); val (w, h) = fl.box.measure(400f); fl.box.place(fl.x - w / 2, fl.y + dy - h / 2, w, h); fl.box.draw(ctx, t); ctx.restore() }
        sheet?.let { c -> ctx.fillStyle = "rgba(40,30,20,.45)"; ctx.fillRect(0, -200, W, H + 400)
            val k = min(1f, (t - sheetT0) / 250f); val e = 1 - (1 - k).pow(2); ctx.save(); ctx.globalAlpha = e; val s = .6f + .4f * e
            ctx.translate(c.frame.centerX(), c.frame.centerY()); ctx.scale(s, s); ctx.translate(-c.frame.centerX(), -c.frame.centerY()); c.draw(ctx, t); ctx.restore() }
        waterAt?.let { r -> if (t - waterT0 > 1700) waterAt = null else { ctx.save(); ctx.translate(r.left + r.width() / 2 + 3f, r.top - r.height() * .38f + 18f); ctx.rotate(Math.toRadians(-25.0).toFloat()); Css.text(ctx, "🚿", 0f, -18f, 36f, Css.Font("system", 30f, 400), "#000", "left"); ctx.restore() } }
        drawDrops(ctx, t)
        tut?.draw(ctx, t)
    }
    private var waterAt: android.graphics.RectF? = null; private var waterT0 = 0L
    private val drops = ArrayList<FloatArray>()   // x %, delay ms, start
    private fun drawDrops(ctx: Ctx, t: Long) { drops.removeAll { t - it[2] - it[1] > 1500 }
        for (d in drops) { val q = ((t - d[2] - d[1]) / 1500f); if (q < 0) continue; val e = q * q; val a = if (q < .15f) q / .15f else 1 - (q - .15f) / .85f
            ctx.save(); ctx.globalAlpha = a.coerceIn(0f, 1f); Css.text(ctx, "💧", stageR.left + stageR.width() * d[0] / 100, stageR.top - stageR.height() * .06f + 26f * 5.6f * e * 1.25f, 32f, Css.Font("system", 26f, 400), "#000", "left"); ctx.restore() } }
    private fun waterIt() { val v = visit ?: return; val so = social ?: return
        so.scope.launch { val r = so.water(v.pid, v.name)
            if (r.ok) { sound?.sfx("create"); sound?.haptic("swap"); render(); repeat(14) { drops.add(floatArrayOf(15 + Random.nextFloat() * 70, Random.nextFloat() * 600, now.toFloat())) }
                sheetShow { h3("💧 Watered!"); p("${b(v.name)} gets 💧${b("+1")} next time they play."); if (r.got > 0) p("You get 💧${b("+1")} and ⭐${b("+${com.alxmobileapps.flowerfever.social.Social.WATER_XP}")} Garden XP!", big = true) else p("You've had today's ${com.alxmobileapps.flowerfever.social.Social.WATER_GIVE_MAX} water rewards. Come back tomorrow for more!"); btns { btn("Lovely!") { closeSheet() } } } }
            else sheetShow { h3("💧 Not watered"); p(r.msg.ifEmpty { "Couldn't reach the garden. Check your internet and try again." }); btns { btn("OK") { closeSheet() } } } } }
    private fun giftIt() { val v = visit ?: return; val so = social ?: return; val G = com.alxmobileapps.flowerfever.social.Social.COIN_GIFT
        val mine = Farm.farm(save)
        if (!so.gardenStarted()) { sheetShow { h3("🎁 Gift $COIN$G"); p(so.GIFT_LOCKED); btns { btn("OK", "alt") { closeSheet() } } }; return }
        val have = mine.optInt("coins"); val can = have >= G
        sheetShow { h3("🎁 Gift $COIN$G"); p(if (can) "Send ${b(G)} of your flower coins to ${b(v.name)}?" else "You need $COIN${b(G)} to send a gift.")
            p("You have $COIN${b(have)}" + if (can) " · You get ⭐${b("+${com.alxmobileapps.flowerfever.social.Social.GIFT_XP}")} Garden XP" else "")
            btns { if (can) btn("Send gift") { so.scope.launch { val r = so.gift(v.pid, v.name); render()
                    if (r.ok) { sound?.sfx("create"); sound?.haptic("swap"); sheetShow { h3("🎁 Gift sent!"); p("${b(v.name)} gets $COIN${b(G)} next time they play."); btns { btn("Lovely!") { closeSheet() } } } }
                    else sheetShow { h3("🎁 Gift $COIN$G"); p(r.msg); btns { btn("OK", "alt") { closeSheet() } } } } }
                btn(if (can) "Not now" else "OK", "alt") { closeSheet() } } }
    }
    private fun sig(): String { val sb = StringBuilder(); val nowMs = System.currentTimeMillis(); for (s in bedsAndAreas()) { for (i in 0 until Farm.plots(s).length()) sb.append(Farm.plotState(Farm.plot(s, i), nowMs)[0]); sb.append('|') }; return sb.toString() }
    private var dragBox: Box? = null; private var dragRow: Box? = null
    fun down(x: Float, y: Float) { dragRow = sheet?.hscroller(x, y); dragBox = if (dragRow == null) sheet?.scroller(x, y) else null }
    fun drag(dx: Float, dy: Float) { dragRow?.scrollXBy(dx); dragBox?.scrollBy(dy) }
    fun tap(x: Float, y: Float) {
        tut?.let { if (it.blocks(x, y)) return }
        val c = sheet
        if (c != null) { if (!c.frame.contains(x, y)) { closeSheet(); return }; c.hit(x, y)?.onTap?.invoke(); return }
        root.hit(x, y)?.onTap?.invoke()
    }

    // ---------- sheets ----------
    fun sheetShow(build: Box.() -> Unit) {
        host.hideField()
        val card = Box { bg = "#fffaf0"; radius = 24f; p(18f, 18f, 14f, 18f); shadow = "0 10px 30px rgba(0,0,0,.3)"; collapse = true }
        card.build(); val cw = min(440f, W - 24f); card.width = cw; card.maxH = (H - 24f) * .9f
        val (_, h) = card.measure(cw); card.place((W - cw) / 2, H - 12f - h, cw, h)
        val first = sheet == null; sheet = card; if (first) sheetT0 = now
        if (area != null) card.find("sMove")?.visible = false
    }
    fun closeSheet() { sheet = null; host.hideField() }
    /** lays the open sheet out again in the same place (its content changed, its size did not) */
    fun relayout() { sheet?.let { val r = android.graphics.RectF(it.frame); it.place(r.left, r.top, r.width(), r.height()) } }
    fun Box.h3(s: String) = add(Box { text = s; font = Css.Font(Css.BALOO, 23f, 800); color = H3; lineH = 23f * 1.15f; textAlign = "center"; m(4f, 0f, 8f, 0f) })
    fun Box.p(s: String, big: Boolean = false, col: String = INK) = add(RichBox(s, if (big) Css.Font(Css.NUNITO, 20f, 700) else BODY, if (big) Css.Font(Css.NUNITO, 20f, 900) else BODYB, col, lh = (if (big) 20f else 16f) * 1.4f).also { it.m(6f, 0f, 6f, 0f) })
    fun Box.sub(s: String) = add(RichBox(s, BODY, BODYB, "#8a6a50", lh = 22.4f))
    fun Box.btns(col: Boolean = false, init: Box.() -> Unit) = add(Box { gap = 10f; m(12f, 0f, 0f, 0f); if (!col) { row = true; justify = "center" }; init(); if (!col) kids.forEach { it.grow = 1f } })
    fun Box.btn(label: String, kind: String = "main", id: String = "", enabled: Boolean = true, tap: () -> Unit): Box {
        val r = RichBox(label, Css.Font(Css.BALOO, 17f, 800), Css.Font(Css.BALOO, 17f, 800), if (kind == "alt") "#7a3a55" else "#fff", lh = 17f).also { rb ->
            rb.p(14f, 18f, 11f, 18f); rb.radius = 18f; rb.id = id
            when (kind) { "alt" -> { rb.bg = "#fff"; rb.shadow = "inset 0 -2px 0 #f3d6e2,0 5px 0 #f0bfd2" }
                "gem" -> { rb.bg = "linear-gradient(180deg,#5fdcff,#1fa0e0)"; rb.shadow = "inset 0 2px 0 rgba(255,255,255,.45),0 5px 0 #11679a" }
                else -> { rb.bg = "linear-gradient(180deg,#ff8ab4,#e8467e)"; rb.shadow = "inset 0 2px 0 rgba(255,255,255,.45),0 5px 0 #a3134c,0 10px 18px rgba(200,40,100,.22)" } }
            if (!enabled) rb.opacity = .45f else rb.onTap = tap }
        return add(r)
    }
    fun Box.pic(path: String, w: Float = 130f, ring: Boolean = true, grey: Boolean = false) = add(Box { val bm = bmp(path); width = w; height = if (bm != null) w * bm.height / bm.width else w; self = "center"; img = bm; imgFit = "contain"; radius = 14f
        if (ring) shadow = "0 0 0 3px #fff,0 4px 10px rgba(0,0,0,.2)"; if (grey) opacity = .5f })
    fun Box.rare(r: String) = add(Box { self = "center"; m(8f, 0f, 0f, 0f); text = r; font = Css.Font(Css.BALOO, 13f, 800); color = "#fff"; lineH = 13f * 1.3f; p(3f, 10f, 3f, 10f); radius = 999f
        bg = when (r) { "Uncommon" -> "#3fa34a"; "Rare" -> "#2f7fd0"; "Epic" -> "linear-gradient(90deg,#a14fd8,#e0559a)"; "Legendary" -> "linear-gradient(90deg,#e0a01a,#f06a2a)"; else -> "#8a9a7a" } })
    /** a grid of [cols] equal columns */
    fun Box.grid(cols: Int, items: List<Box>, gapX: Float = 8f, maxH: Float? = null) = add(Box { gap = gapX; this.maxH = maxH; p(2f); m(8f, 0f, 8f, 0f)
        items.chunked(cols).forEach { rowItems -> box { row = true; gap = gapX; align = "stretch"; rowItems.forEach { add(it.also { k -> k.grow = 1f; k.minW = 0f }) }; repeat(cols - rowItems.size) { box { grow = 1f } } } } })
    fun floatAt(node: android.graphics.RectF, s: String) {
        val bx = RichBox(s, Css.Font(Css.BALOO, 26f, 900), Css.Font(Css.BALOO, 26f, 900), "#fff", lh = 26f)
        val lines = s.split("\n"); val box = Box { align = "center"
            add(RichBox(lines[0], Css.Font(Css.BALOO, 26f, 900), Css.Font(Css.BALOO, 26f, 900), "#fff", lh = 26f).also { it.textShadow = "0 2px 0 #b07a12,0 0 8px rgba(0,0,0,.4)" })
            if (lines.size > 1) add(RichBox(lines[1], Css.Font(Css.BALOO, 15f, 900), Css.Font(Css.BALOO, 15f, 900), "#e8ffd8", lh = 15f)) }
        @Suppress("UNUSED_VARIABLE") val u = bx
        floats.add(Float1(box, node.centerX(), node.top + node.height() / 3, now))
    }

    // ---------- XP ----------
    fun gainXP(n: Int) { if (n == 0) return; val L0 = lv(); val before = min(L0, if (f.has("lvSeen")) f.optInt("lvSeen") else L0); f.put("xp", f.optInt("xp") + n); persist(); render(); levelUp(before) }
    fun levelUp(before: Int) {
        val L = lv(); if (L <= before) { f.put("lvSeen", L); return }; f.put("lvSeen", L); persist()
        sound?.sfx("win")
        val nb = (Farm.BEDS.filter { it.lv == L }.map { it.n } + Farm.XAREAS.values.filter { it.lv == L }.map { it.n })
        val done = Farm.chaptersDone(save, chapters)
        val nn = (if (Farm.NEW_SEED_IDS.isNotEmpty()) Farm.NEW_SEED_IDS else Farm.SEED_IDS).map { Farm.SEEDS[it]!! }.filter { it.lv > before && it.lv <= L && it.ch <= done }.map { it.n }
        val nh = Farm.HOUSES.filter { it.lv > before && it.lv <= L }
        val g = save.addWater(2); persist()
        sheetShow { h3("🎉 Garden Level $L!"); p("Your garden is growing.")
            if (nn.isNotEmpty()) p("🌱 New plants: ${b(nn.take(6).joinToString(", "))}" + if (nn.size > 6) " and ${nn.size - 6} more" else "")
            if (nb.isNotEmpty()) p("🔓 You can now open the ${nb.joinToString(" and the ") { b(it) }}.")
            if (nh.isNotEmpty()) p("🏠 New house: ${b(nh.joinToString(", ") { it.n })}")
            if (g > 0) p("Gift: 💧 +$g water")
            btns { btn("Yay!") { closeSheet() } } }
    }
    fun xpSheet() { val L = Farm.level(f.optInt("xp"))
        sheetShow { h3("🌼 Garden Level ${L.lv}"); p(b("${L.xp} / ${L.need} XP") + " to Level ${L.lv + 1}")
            add(Box { text = "How to earn Garden XP:"; font = BODYB; color = H3; lineH = 22.4f; textAlign = "center"; m(10f, 0f, 6f, 0f) })
            box { gap = 0f; m(6f, 0f, 10f, 0f); for (li in listOf("🌸 Pick flowers in bloom (rarer flowers give more)", "💧 Water your plants", "🛍 Buy houses, garden visitors, beds and ponds", "🧩 Win new puzzle levels"))
                add(Box { text = li; font = Css.Font(Css.NUNITO, 16f, 700); color = "#5a3a22"; lineH = 19.2f; bg = "#fff"; radius = 12f; p(9f, 12f, 9f, 12f); m(6f, 0f, 6f, 0f) }) }
            p("Higher levels unlock new plants, beds, ponds, the pergola, flowering trees and grander houses.")
            btns { btn("Got it") { closeSheet() } } } }

    // ---------- beds and areas ----------
    fun holder(): JSONObject = area?.let { f.getJSONObject("areas").getJSONObject(it) } ?: f.getJSONArray("beds").getJSONObject(view)
    private fun needList(okLv: Boolean, lvNeed: Int, okC: Boolean, cost: Int): Box = Box { m(10f, 0f, 10f, 0f)
        val L = lv()
        for ((ok, s) in listOf(okLv to "${if (okLv) "✓" else "✗"} Garden Level $lvNeed ${B}\u0002(you are Level $L)$B", okC to "${if (okC) "✓" else "✗"} $COIN$cost (you have $coins)"))
            add(RichBox(s.replace("$B\u0002", "").replace(B, ""), Css.Font(Css.NUNITO, 16f, 900), Css.Font(Css.NUNITO, 16f, 900), if (ok) "#2f8a3a" else "#b04a3a", lh = 22.4f, ta = "left").also { it.bg = "#fff"; it.radius = 12f; it.p(9f, 12f, 9f, 12f); it.m(6f, 0f, 6f, 0f) })
    }
    fun openBed(bi: Int) {
        area = null; val bd = Farm.BEDS[bi]; val s = f.getJSONArray("beds").getJSONObject(bi)
        if (s.optInt("open") == 1) { view = bi; sound?.sfx("pick"); render(); return }
        val okLv = lv() >= bd.lv; val okC = coins >= bd.coins
        sheetShow { h3("🔒 ${bd.n}"); p("Open 9 more plots for your garden."); add(needList(okLv, bd.lv, okC, bd.coins))
            btns { if (okLv && okC) btn("Open for $COIN${bd.coins}") { addCoins(-bd.coins); s.put("open", 1); persist(); closeSheet(); sound?.sfx("create"); gainXP(Farm.buyXP(bd.coins)); render() }
                btn(if (okLv && okC) "Not now" else "OK", "alt") { closeSheet() } } }
    }
    fun openArea(k: String, btnBox: Box) {
        val a = Farm.XAREAS[k]!!; val s = f.getJSONObject("areas").getJSONObject(k)
        if (s.optInt("open") != 1) { val okLv = lv() >= a.lv; val okC = coins >= a.coins; val what = when (a.kind) { "water" -> "water flowers"; "hanging" -> "hanging plants"; else -> "a flowering tree" }
            sheetShow { h3("🔒 ${a.n}"); p("Grow $what here."); add(needList(okLv, a.lv, okC, a.coins))
                btns { if (okLv && okC) btn("Open for $COIN${a.coins}") { addCoins(-a.coins); s.put("open", 1); persist(); closeSheet(); sound?.sfx("create"); gainXP(Farm.buyXP(a.coins)); render() }
                    btn(if (okLv && okC) "Not now" else "OK", "alt") { closeSheet() } } }
            return }
        area = k; sound?.sfx("pick")
        if (Farm.plots(s).length() == 1) { tapPlot(0, btnBox); return }
        areaSheet(k)
    }
    fun areaSheet(k: String) { val a = Farm.XAREAS[k]!!; val s = f.getJSONObject("areas").getJSONObject(k)
        sheetShow { h3(a.n)
            val slots = (0 until Farm.plots(s).length()).map { i -> val p = Farm.plot(s, i); val st = Farm.plotState(p); val sd = p?.let { Farm.SEEDS[it.optString("b")] }
                Box { align = "center"; gap = 3f; p(10f, 6f, 10f, 6f); radius = 16f; bg = "#fff6ea"; shadow = "0 0 0 2px #f0d9b8"
                    if (p != null && sd != null) { add(Box { width = 72f; height = 72f; img = bmp(Farm.plotImg(p, st)); imgFit = "contain"; if (st == "wilted") { grey = .55f; opacity = .8f } }); txt(sd.n) { font = Css.Font(Css.BALOO, 14f, 800); color = "#5a3a20"; lineH = 16.8f; textAlign = "center" }
                        txt(if (st == "ready") "🌸 Ready to pick" else if (st == "wilted") "🥀 Wilted" else "⏳ " + Farm.fmtLeft(p.optLong("at") + p.optDouble("ms").toLong() - System.currentTimeMillis())) { font = Css.Font(Css.NUNITO, 12f, 700); color = "#8a6a50"; lineH = 14.4f } }
                    else { txt("＋") { font = Css.Font(Css.BALOO, 40f, 800); color = "#e8467e"; lineH = 72f; height = 72f }; txt("Plant") { font = Css.Font(Css.BALOO, 14f, 800); color = "#5a3a20"; lineH = 16.8f } }
                    val me = this; onTap = { tapPlot(i, me) } } }
            grid(2, slots, 10f); btns { btn("Close", "alt") { closeSheet() } } } }
    fun clockSheet() = sheetShow { h3("⏰ Your phone's clock changed"); p("Your garden is resting until the phone's time is right again. Please check the date and time in your phone's settings."); btns { btn("OK") { closeSheet() } } }
    fun tapPlot(i: Int, btnBox: Box) {
        if (!moving && !save.clockOK()) { clockSheet(); return }
        val s = holder(); val p = Farm.plot(s, i); val st = Farm.plotState(p); val sd = p?.let { Farm.SEEDS[it.optString("b")] }
        if (moving) { val a = moveFrom ?: return
            if (a == i) { moving = false; moveFrom = null; render(); return }
            if (coins < Farm.MOVE_COST) { short(Farm.MOVE_COST); return }
            addCoins(-Farm.MOVE_COST); val pl = Farm.plots(s); val x = pl.opt(a); pl.put(a, pl.opt(i)); pl.put(i, x); moving = false; moveFrom = null; persist(); sound?.sfx("swap"); render(); return }
        when (st) {
            "empty" -> picker(i)
            "ready" -> bq.pickPlot(i, btnBox.frame)
            "wilted" -> { p!!; sheetShow { pic(Farm.plotImg(p, st)!!, grey = true); h3("🥀 ${sd?.n ?: "This flower"} wilted"); p("It was not picked within ${Care.freshMs(f) / Care.HOUR} hours of blooming, so it can't be picked anymore.")
                btns(col = true) { btn("Remove wilted flower") { Farm.plots(s).put(i, JSONObject.NULL); persist(); closeSheet(); sound?.sfx("dirt"); render() }; btn("Keep it for now", "alt") { closeSheet() } } } }
            else -> { p!!; sd!!
                val left = p.optLong("at") + p.optDouble("ms").toLong() - System.currentTimeMillis(); val gem = max(1, ceil(left / 3600000.0).toInt())
                sheetShow { pic(Farm.plotImg(p, st)!!); h3("${sd.n} is growing"); p("⏳ ${b(Farm.fmtLeft(left))} left", big = true)
                    btns(col = true) {
                        btn("💧 Water it · 20% faster (you have $water)", enabled = water > 0) { val l = p.optLong("at") + p.optDouble("ms").toLong() - System.currentTimeMillis(); addWaterRaw(-1); p.put("ms", p.optDouble("ms") - l * .2); persist(); closeSheet(); sound?.sfx("ice"); if (btnBox.frame.width() > 0) { waterAt = android.graphics.RectF(btnBox.frame); waterT0 = now }; render(); gainXP(1) }
                        btn("$GEM Bloom now · $gem diamond${if (gem > 1) "s" else ""}", "gem") { if (save.gems < gem) { closeSheet(); host.gems(gem) { render() }; return@btn }
                            save.addGems(-gem); p.put("ms", (System.currentTimeMillis() - p.optLong("at")).toDouble()); persist(); closeSheet(); sound?.sfx("create"); render() }
                        btn("↔ Move · $COIN${Farm.MOVE_COST}", "alt", id = "sMove") { closeSheet(); moving = true; moveFrom = i; sound?.sfx("pick"); render() }
                        btn("OK", "alt") { closeSheet() } } } }
        }
    }
    fun picker(i: Int) {
        val L = lv(); val done = Farm.chaptersDone(save, chapters)
        sheetShow { h3("🌱 What will you plant?"); p("You have $COIN${b(coins)} · Garden Level ${b(L)}").also { (it as RichBox).rf = Css.Font(Css.NUNITO, 15f, 700); it.bf = Css.Font(Css.NUNITO, 15f, 900); it.lh = 21f }
            val items = Farm.seedsFor(area?.let { Farm.XAREAS[it]!!.kind } ?: "ground").map { k -> val d = Farm.SEEDS[k]!!; val chL = d.ch > done; val lock = d.lv > L || chL
                Box { align = "center"; gap = 2f; p(5f, 4f, 7f, 4f); radius = 14f; bg = "#fff"
                    shadow = when (d.r) { "Uncommon" -> "inset 0 -3px 0 #3fa34a"; "Rare" -> "inset 0 -3px 0 #2f7fd0"; "Epic" -> "inset 0 -3px 0 #a14fd8"; "Legendary" -> "inset 0 -3px 0 #e0a01a,0 0 0 2px #ffd75a"; else -> "inset 0 -3px 0 #8a9a7a" }
                    add(Box { img = bmp(Farm.brImg(k)); imgFit = "contain"; aspect = 1f; if (lock) { opacity = .6f; grey = .85f } })
                    txt(d.n) { font = Css.Font(Css.BALOO, 13f, 800); color = "#5a3a22"; lineH = 14.95f; textAlign = "center" }
                    add(RichBox(if (lock) (if (chL) "🔒 Finish chapter ${d.ch}" else "🔒 Level ${d.lv}") else "$COIN${d.cost}${if (d.w > 0) " 💧${d.w}" else ""} · ⏳${Farm.fmtLeft(d.min * 60000L).removeSuffix(" 0s")}",
                        Css.Font(Css.NUNITO, 11.5f, 700), Css.Font(Css.NUNITO, 11.5f, 700), if (lock) "#9a8a7a" else if (coins < d.cost) "#c0503a" else INK, lh = 13.8f))
                    id = "seed:$k"
                    onTap = { seedTap(i, k) } } }
            grid(3, items, 8f, H * .52f); btns { btn("Close", "alt") { closeSheet() } } }
    }
    private fun seedTap(i: Int, k: String) {
        val d = Farm.SEEDS[k]!!; val L = lv(); val done = Farm.chaptersDone(save, chapters)
        if (d.ch > done) { sheetShow { pic(Farm.brImg(k)); rare(d.r); h3(d.n); p("🔒 Finish ${b("puzzle chapter ${d.ch}")} to unlock these seeds.\nYou have finished $done chapter${if (done == 1) "" else "s"}. Each chapter is 25 levels.")
            btns(col = true) { btn("▶ Play a level") { closeSheet(); close() }; btn("Back", "alt") { picker(i) } } }; return }
        if (d.lv > L) { sheetShow { pic(Farm.brImg(k)); rare(d.r); h3(d.n); p("🔒 Reach ${b("Garden Level ${d.lv}")} to buy these seeds.\nYou are Level $L. Pick flowers to earn Garden XP."); btns { btn("Back") { picker(i) } } }; return }
        confirmPlant(i, k)
    }
    fun confirmPlant(i: Int, k: String) {
        val s = holder(); val sd = Farm.SEEDS[k]!!
        fun stat(lbl: String, v: String, xp: Boolean = false) = Box { bg = "#fff"; radius = 14f; p(8f); shadow = "inset 0 -2px 0 #efe0c6"
            txt(lbl) { font = Css.Font(Css.NUNITO, 13f, 700); color = "#9a7a5a"; lineH = 15.6f; textAlign = "center" }
            add(RichBox(v, Css.Font(Css.BALOO, if (xp) 15f else 20f, 800), Css.Font(Css.BALOO, if (xp) 15f else 20f, 800), "#5a3a22", lh = (if (xp) 15f else 20f) * 1.3f)) }
        sheetShow { pic(Farm.brImg(k)); rare(sd.r); h3("Plant ${sd.n}?")
            grid(2, listOf(stat("Seeds", "$COIN${sd.cost}${if (sd.w > 0) " + 💧${sd.w}" else ""}"), stat("Grows in", Farm.fmtLeft((sd.min * 60000 * Farm.growMul(f)).toLong()).removeSuffix(" 0s")),
                stat("You earn", "$COIN${Farm.jsRound(sd.gain * Farm.beeBonus(f))}"), stat("Garden XP", "+${Farm.pickXP(sd, f)} when picked", true)), 8f).also { it.p(0f); it.m(10f, 0f, 10f, 0f) }
            btns { btn("🌱 Plant", id = "sPlant") {
                    if (coins < sd.cost) { short(sd.cost); return@btn }
                    if (sd.w > water) { sheetShow { h3("Not enough 💧"); p("${sd.n} needs 💧${b(sd.w)} to plant and you have 💧${b(water)}.\nWin puzzle levels with 3 stars to get water."); btns(col = true) { btn("▶ Play a level") { closeSheet(); close() }; btn("OK", "alt") { closeSheet() } } }; return@btn }
                    addCoins(-sd.cost); addWaterRaw(-sd.w); Farm.plots(s).put(i, JSONObject().put("b", k).put("at", System.currentTimeMillis()).put("ms", Farm.jsRound(sd.min * 60000 * Farm.growMul(f))))
                    val back = Care.planted(f); persist(); closeSheet(); sound?.sfx("dirt"); render()
                    if (back.isNotEmpty()) sheetShow { h3("🐝 Welcome back!"); p(Care.backText(back)); btns { btn("OK") { closeSheet() } } } }
                btn("Back", "alt") { picker(i) } } }
    }
    fun short(need: Int) { val gems = ceil((need - coins).toDouble() / Farm.FC_PER_GEM).toInt()
        sheetShow { h3("Not enough $COIN"); p("You need $COIN${b(need)} and you have $COIN${b(coins)}.\nWin levels to earn coins: a new level gives ${COIN}15 + 5 per star, and an ad can double it.")
            btns(col = true) { btn("$GEM Use $gems diamond${if (gems > 1) "s" else ""} → $COIN${gems * Farm.FC_PER_GEM}", "gem") { convert(gems) }; btn("▶ Play a level") { closeSheet(); close() }; btn("OK", "alt") { closeSheet() } } } }
    fun convert(g: Int) {
        if (save.gems < g) { closeSheet(); host.gems(g) { render(); exchange() }; return }
        save.addGems(-g); addCoins(g * Farm.FC_PER_GEM); persist(); sound?.sfx("create"); render()
        sheetShow { h3("✓ Done!"); p("$GEM${b(g)} → $COIN${b("+${g * Farm.FC_PER_GEM}")}", big = true); p("You now have $COIN${b(coins)}"); btns { btn("OK") { closeSheet() } } }
    }
    fun exchange() {
        val left = Farm.sellLeft(f, save.todayKey())
        fun cv(sell: Boolean, g: Int) = RichBox(if (sell) "$COIN${g * Farm.FC_SELL} → $GEM${b(g)}" else "$GEM${b(g)} → $COIN${g * Farm.FC_PER_GEM}", Css.Font(Css.BALOO, 18f, 800), Css.Font(Css.BALOO, 18f, 800), "#5a3a22", "#1a7fb0", lh = 18f).also { r ->
            r.bg = "#fff"; r.radius = 14f; r.p(12f, 6f, 12f, 6f); r.shadow = if (sell) "inset 0 -3px 0 #f3c95a" else "inset 0 -3px 0 #9fdcf5"; if (sell && (coins < g * Farm.FC_SELL || g > left)) r.opacity = .5f
            r.onTap = { if (sell) sellCoins(g) else convert(g) } }
        sheetShow { h3("💱 Exchange")
            box { row = true; gap = 8f; justify = "center"
                add(RichBox("$GEM${save.gems}", Css.Font(Css.BALOO, 20f, 800), Css.Font(Css.BALOO, 20f, 800), "#3d2a1e", lh = 38f).also { it.bg = "#fff"; it.radius = 999f; it.p(0f, 16f, 0f, 12f); it.shadow = "inset 0 -1.7px 0 #f3d6e2,0 3px 0 #f0bfd2" })
                add(RichBox("$COIN${coins}", Css.Font(Css.BALOO, 18f, 800), Css.Font(Css.BALOO, 18f, 800), INK, lh = 26f).also { it.bg = "#fff"; it.radius = 14f; it.p(6f, 12f, 6f, 12f); it.shadow = "inset 0 -2px 0 #efe0c6" }) }
            p("Buy: 1 diamond → $COIN${Farm.FC_PER_GEM} · Sell: $COIN${Farm.FC_SELL} → 1 diamond")
            add(RichBox("$GEM → $COIN", Css.Font(Css.BALOO, 21f, 800), Css.Font(Css.BALOO, 21f, 800), H3, lh = 25f, ta = "left").also { it.m(10f, 0f, 0f, 0f) })
            grid(2, listOf(1, 5, 10, 25).map { cv(false, it) }, 8f).also { it.p(0f); it.m(10f, 0f, 10f, 0f) }
            add(RichBox("$COIN → $GEM (${left} of ${Farm.SELL_DAY} left today)", Css.Font(Css.BALOO, 21f, 800), Css.Font(Css.BALOO, 21f, 800), H3, lh = 25f, ta = "left").also { it.m(10f, 0f, 0f, 0f) })
            grid(2, listOf(1, 2, 3, 5).map { cv(true, it) }, 8f).also { it.p(0f); it.m(10f, 0f, 10f, 0f) }
            btns { btn("Close", "alt") { closeSheet() } } }
    }
    fun sellCoins(g: Int) {
        val cost = g * Farm.FC_SELL; val left = Farm.sellLeft(f, save.todayKey())
        if (!save.clockOK()) { clockSheet(); return }
        if (g > left) { sheetShow { h3("Daily limit reached"); p("You can change up to ${b("${Farm.SELL_DAY} diamonds")} a day from $COIN.\n" + if (left > 0) "You can still get ${b(left)} today." else "Come back tomorrow for more!"); btns { btn("Back") { exchange() } } }; return }
        if (coins < cost) { short(cost); return }
        val today = save.todayKey(); var sold = f.optJSONObject("sold"); if (sold == null || sold.optString("d") != today) { sold = JSONObject().put("d", today).put("n", 0); f.put("sold", sold) }; sold.put("n", sold.optInt("n") + g)
        addCoins(-cost); save.addGems(g); persist(); sound?.sfx("create"); render()
        sheetShow { h3("✓ Done!"); p("$COIN${b(cost)} → $GEM${b("+$g")}", big = true); p("You now have $GEM${b(save.gems)} diamonds"); btns { btn("OK") { closeSheet() } } }
    }
    fun storeSheet() {
        val L = lv()
        sheetShow { h3("🛍 Garden Store"); p("Bring little visitors to your garden. Some even help your flowers!")
            add(Box { gap = 7f; m(8f, 0f, 8f, 0f); p(2f); maxH = H * .52f
                for (pt in Farm.PETS) { val n = Farm.petCount(f, pt.k); val full = n >= pt.max; val lock = pt.lv > L; val price = Farm.petPrice(pt, n)
                    box { row = true; align = "center"; gap = 10f; bg = "#fff"; radius = 14f; p(8f, 10f, 8f, 10f); shadow = "inset 0 -3px 0 #efe0c6"; if (lock) opacity = .6f
                        box { width = 46f; height = 46f; radius = 12f; p(5f); bg = "radial-gradient(circle,#eaf7dc,#d4ecc0)"; add(Box { img = bmp("art/farm_pet_${pt.k}_0.webp"); imgFit = "contain"; width = 36f; height = 36f; if (lock) grey = 1f }) }
                        box { grow = 1f; txt(pt.n) { font = Css.Font(Css.BALOO, 15f, 800); color = "#5a3a22"; lineH = 18f }; txt(pt.what) { font = Css.Font(Css.NUNITO, 10.83f, 700); color = "#8a6a50"; lineH = 13.5f }
                            if (n > 0) txt("You have $n" + if (pt.max > 1) " of ${pt.max}" else "") { font = Css.Font(Css.NUNITO, 12f, 700); color = "#3d8a2e"; lineH = 14.4f }
                            val aw = Care.awayCount(f, pt.k); if (aw > 0) txt("$aw left your garden · plant something to bring ${if (aw > 1) "them" else "it"} back") { font = Css.Font(Css.NUNITO, 11f, 700); color = "#c0392b"; lineH = 13.5f } }
                        add(RichBox(if (full) "✓ Owned" else if (lock) "🔒 Lv ${pt.lv}" else "$COIN$price", Css.Font(Css.BALOO, 15f, 800), Css.Font(Css.BALOO, 15f, 800), if (full) "#3d8a2e" else "#5a3a22", lh = 15f))
                        onTap = { petTap(pt) } } } })
            btns { btn("Close", "alt") { closeSheet() } } }
    }
    private fun petTap(pt: Farm.Pet) {
        val L = lv(); val n = Farm.petCount(f, pt.k); val price = Farm.petPrice(pt, n); if (n >= pt.max) return
        val petPic = Box { width = 96f; height = 96f; self = "center"; p(14f); radius = 24f; bg = "radial-gradient(circle,#eaf7dc,#d4ecc0)"; add(Box { img = bmp("art/farm_pet_${pt.k}_0.webp"); imgFit = "contain"; width = 68f; height = 68f }) }
        if (pt.lv > L) { sheetShow { add(petPic); h3("🔒 ${pt.n}"); p("Reach ${b("Garden Level ${pt.lv}")} to buy this.\nYou are Level $L."); btns { btn("Back") { storeSheet() } } }; return }
        sheetShow { add(petPic); h3("Buy ${pt.n}?"); p(pt.what); p("$COIN${b(price)}", big = true)
            btns { btn("Buy") { if (coins < price) { short(price); return@btn }
                    addCoins(-price); val pets = f.optJSONObject("pets") ?: JSONObject().also { f.put("pets", it) }; pets.put(pt.k, n + 1); persist(); sound?.sfx("create"); render(); storeSheet(); gainXP(Farm.buyXP(price)) }
                btn("Back", "alt") { storeSheet() } } }
    }
    fun houseSheet() {
        val L = lv(); val owned = f.optJSONArray("houses") ?: JSONArray().put("h1").also { f.put("houses", it) }
        fun owns(k: String) = (0 until owned.length()).any { owned.optString(it) == k }
        sheetShow { h3("🏠 Your house"); p("Grander houses open as your Garden Level grows. Houses you bought are free to switch back to.")
            val items = Farm.HOUSES.map { h -> val own = owns(h.k); val lock = !own && h.lv > L; val on = f.optString("house") == h.k
                Box { align = "center"; gap = 3f; bg = "#fff"; radius = 14f; p(6f); shadow = if (on) "0 0 0 3px #3fae4a" else "inset 0 -2px 0 #efe0c6"
                    add(Box { height = 78f; img = bmp("art/farm_house_${h.k}.webp"); imgFit = "contain"; self = "stretch"; if (lock) { opacity = .6f; grey = 1f } })
                    txt(h.n) { font = Css.Font(Css.NUNITO, 12f, 700); color = INK; lineH = 14.4f; textAlign = "center" }
                    add(RichBox(if (on) "✓ Using" else if (own) "Owned" else if (lock) "🔒 Level ${h.lv}" else "$COIN${h.price}", Css.Font(Css.BALOO, 13f, 800), Css.Font(Css.BALOO, 13f, 800), "#3d7a2e", lh = 13f))
                    onTap = { houseTap(h) } } }
            grid(3, items, 8f, H * .52f).also { it.p(3f) }; btns { btn("Close", "alt") { closeSheet() } } }
    }
    private fun fmtN(n: Int) = String.format(java.util.Locale.US, "%,d", n)
    private fun houseTap(h: Farm.House) {
        val L = lv(); val owned = f.getJSONArray("houses"); if (f.optString("house") == h.k) return
        if ((0 until owned.length()).none { owned.optString(it) == h.k }) {
            if (h.lv > L) { sheetShow { pic("art/farm_house_${h.k}.webp", 150f, false); h3("🔒 ${h.n}"); p("Reach ${b("Garden Level ${h.lv}")} to buy this house.\nYou are Level $L."); btns { btn("Back") { houseSheet() } } }; return }
            sheetShow { pic("art/farm_house_${h.k}.webp", 150f, false); h3(h.n); p("$COIN${b(fmtN(h.price))}", big = true); p("You have $COIN${b(fmtN(coins))}")
                btns { btn("Buy for $COIN${fmtN(h.price)}") { if (coins < h.price) { short(h.price); return@btn }
                        addCoins(-h.price); owned.put(h.k); f.put("house", h.k); persist(); sound?.sfx("win"); render(); houseSheet(); gainXP(Farm.buyXP(h.price)) }
                    btn("Back", "alt") { houseSheet() } } }
            return }
        f.put("house", h.k); persist(); sound?.sfx("create"); render(); houseSheet()
    }
    fun pickAll(from: Box) = bq.pickAll(from.frame)

    // ---------- visitors ----------
    val pets = Pets(this)
}
