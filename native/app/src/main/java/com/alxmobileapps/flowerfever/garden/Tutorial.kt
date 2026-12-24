package com.alxmobileapps.flowerfever.garden

import android.graphics.RectF
import com.alxmobileapps.flowerfever.ui.*
import kotlin.math.*

/** The first-visit guide (gardenTutorial): a ring around the next thing to tap, a hand and a tip, until a flower is planted. */
class Tutorial(val g: GardenScreen) {
    private val DAISY = "daisy__cream"; var on = false; private val ring = RectF(); private var msg = ""; private var gift: Long = 0
    fun start() {
        val f = g.f; if (f.optInt("tut") == 1) return
        if (g.bedsAndAreas().any { s -> (0 until Farm.plots(s).length()).any { Farm.plot(s, it) != null } }) { f.put("tut", 1); g.persist(); return }
        val need = Farm.SEEDS[DAISY]?.cost ?: 25
        if (g.coins < need) { f.put("coins", need); g.persist(); gift = System.currentTimeMillis() + 300 }
        on = true
    }
    fun stop() { on = false }
    private fun finish() { on = false; g.f.put("tut", 1); g.persist() }
    private fun find(b: Box, id: String): Box? = b.find(id)
    private fun target(): RectF? {
        val beds = g.f.getJSONArray("beds")
        if ((0 until beds.length()).any { bi -> val s = beds.getJSONObject(bi); (0 until Farm.plots(s).length()).any { Farm.plot(s, it) != null } }) { finish(); return null }
        val sh = g.sheet
        if (sh != null) { find(sh, "sPlant")?.let { msg = "Tap ${Rich.b("Plant")}"; return it.frame }
            find(sh, "seed:$DAISY")?.let { s -> val sc = sh.kids.firstOrNull { k -> k.maxH != null && k.find("seed:$DAISY") != null }
                if (sc != null) { val top = s.frame.top - sc.scrollY; if (top < sc.frame.top || top + s.frame.height() > sc.frame.bottom) sc.scrollY = (s.frame.top - sc.frame.top - sc.frame.height() / 2 + s.frame.height() / 2).coerceIn(0f, max(0f, sc.contentH - sc.frame.height())) }
                msg = "Tap ${Rich.b("Cream Daisy")}"; val dy = sc?.scrollY ?: 0f; return RectF(s.frame.left, s.frame.top - dy, s.frame.right, s.frame.bottom - dy) }
            msg = ""; return find(sh, "x")?.frame }
        msg = "Tap the soil to plant"
        if (g.view >= 0) { for (i in 0 until 9) if (Farm.plot(beds.getJSONObject(g.view), i) == null) return find(g.root, "plot:$i")?.frame; return null }
        return find(g.root, "bed:0")?.frame
    }
    fun blocks(x: Float, y: Float) = false
    fun draw(ctx: Ctx, t: Long) {
        if (gift > 0) { val e = System.currentTimeMillis() - gift; if (e > 3600) gift = 0 else if (e > 0) { val a = if (e > 3000) 1 - (e - 3000) / 500f else 1f
            ctx.save(); ctx.globalAlpha = a.coerceIn(0f, 1f); val w = min(330f, g.W * .88f); val h = 70f; val x = (g.W - w) / 2; val y = g.H - 110f - h
            Css.box(ctx, x, y, w, h, 20f, "#fff", "0 10px 28px rgba(0,0,0,.3)"); Css.text(ctx, "🎁 Your first flower is on us!", g.W / 2, y + 12f, 24f, Css.Font(Css.BALOO, 20f, 800), "#2f8a3e", "center")
            RichBox("Here are ${Rich.COIN}${Farm.SEEDS[DAISY]?.cost ?: 25} to plant it.", Css.Font(Css.NUNITO, 16f, 700), Css.Font(Css.NUNITO, 16f, 700), "#5a3a20", lh = 20.8f).also { it.measure(w); it.place(x, y + 38f, w, 21f); it.draw(ctx, t) }; ctx.restore() } }
        if (!on) return
        val r = target() ?: return
        ring.set(r)
        ctx.save(); ctx.fillStyle = "rgba(40,15,30,.55)"
        ctx.fillRect(-2000f, -2000f, g.W + 4000f, ring.top + 2000f); ctx.fillRect(-2000f, ring.bottom, g.W + 4000f, g.H + 2000f - ring.bottom)
        ctx.fillRect(-2000f, ring.top, ring.left + 2000f, ring.height()); ctx.fillRect(ring.right, ring.top, g.W + 2000f - ring.right, ring.height())
        ctx.strokeStyle = "#ffd23a"; ctx.lineWidth = 4f; Css.roundRect(ctx, ring.left - 2f, ring.top - 2f, ring.width() + 4f, ring.height() + 4f, 18f); ctx.stroke(); ctx.restore()
        Css.text(ctx, "👆", ring.centerX() - 8f, ring.bottom - 12f, 52f, Css.Font("system", 44f, 400), "#000", "left", "0 3px 4px rgba(0,0,0,.35)")
        if (msg.isNotEmpty()) { val tb = RichBox(msg, Css.Font(Css.BALOO, 20f, 800), Css.Font(Css.BALOO, 20f, 800), "#5a2e44", lh = 25f).also { it.p(12f, 18f, 12f, 18f); it.bg = "#fff"; it.radius = 18f; it.shadow = "0 8px 22px rgba(0,0,0,.3)" }
            val (w, h) = tb.measure(g.W * .88f); val above = ring.top > g.H * .45f; val y = if (above) ring.top - 70f - h else ring.bottom + 64f
            tb.place((g.W - w) / 2, max(8f, min(g.H - h - 8f, y)), w, h); tb.draw(ctx, t) }
    }
}
