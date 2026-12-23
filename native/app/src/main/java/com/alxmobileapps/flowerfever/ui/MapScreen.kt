package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Typeface
import com.alxmobileapps.flowerfever.game.Save
import org.json.JSONArray
import kotlin.math.*

/**
 * The level map (showMap of the current game): pages of 25 levels painted by MapArt, stacked from the top page reached
 * down to the first, level buttons with stars and titles, the "Play!" pin, the header (garden name, level range, close)
 * and the legend. Pages are painted once into pictures and only kept near the screen.
 */
class MapScreen(val save: Save, val levelsCount: Int, val sprites: Map<String, Bitmap>, private val gardens: JSONArray, private val density: Float) {
    var onPick: ((Int) -> Unit)? = null; var onClose: (() -> Unit)? = null
    var W = 393f; var H = 851f
    private val scene = RectF(); private var pageH = 0f; private var top = 0; private var cur = 0
    var scroll = 0f; private var maxScroll = 0f; private var vel = 0f
    private val pics = HashMap<Int, Bitmap>()
    private val MAP_K = 1.35f; private val SEAM = 56f
    private val serif = Typeface.create(Typeface.SERIF, Typeface.BOLD)

    fun open(w: Float, h: Float, page0: Int? = null, focus: Int? = null) {
        W = w; H = h
        cur = min(save.unlocked - 1, levelsCount - 1)
        val last = min(80, (levelsCount + 24) / 25) - 1   // gardensShown()*2-1
        top = min(last, cur / 25 + 1)
        // header ~ 58.7 + padding 8; legend ~ 33
        scene.set(10f, 8f + 58.7f, W - 10f, H - 8f - 36f)
        pageH = scene.height() * MAP_K
        maxScroll = max(0f, (top + 1) * pageH + 104f - scene.height())
        val want = focus ?: if (page0 != null) (if (page0 == cur / 25) cur else page0 * 25 + 12) else cur
        scrollTo(min(want, cur))
    }
    private fun pageTop(pg: Int) = (top - pg) * pageH            // content y of a page (top page first)
    private fun nodeAt(i: Int): Pair<Float, Float> { val pg = i / 25; val (nodes, _) = MapArt.mapPoints(pg); val p = nodes[i % 25]; return (p[0] / 100f * scene.width()) to (pageTop(pg) + p[1] / 100f * pageH) }
    fun scrollTo(i: Int) { val (_, y) = nodeAt(i); scroll = (y - scene.height() * .55f).coerceIn(0f, maxScroll) }
    private fun pic(pg: Int): Bitmap? {
        pics[pg]?.let { return it }
        val pad = if (pg < top) SEAM else 0f
        val bw = (scene.width() * density).roundToInt(); val bh = ((pageH + pad) * density).roundToInt()
        if (bw <= 0 || bh <= 0) return null
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(b)); g.setTransform(density, 0f, 0f, density, 0f, pad * density)
        MapArt.drawMapScene(g, scene.width(), pageH, pg, pad, sprites)
        if (pad > 0) {   // mask: the extra strip fades in from transparent over 56px
            val c = Canvas(b); val p = android.graphics.Paint(); p.shader = android.graphics.LinearGradient(0f, 0f, 0f, pad * density, 0, 0xFF000000.toInt(), android.graphics.Shader.TileMode.CLAMP)
            p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN); c.drawRect(0f, 0f, bw.toFloat(), pad * density, p)
        }
        pics[pg] = b; return b
    }

    fun fling(v: Float) { vel = v }
    fun drag(dy: Float) { vel = 0f; scroll = (scroll - dy).coerceIn(0f, maxScroll) }
    private var lastT = 0L
    fun draw(ctx: Ctx, t: Long) {
        val dt = if (lastT == 0L) 16f else min(40L, t - lastT).toFloat(); lastT = t
        if (abs(vel) > .01f) { scroll = (scroll - vel * dt).coerceIn(0f, maxScroll); vel *= .95f.pow(dt / 16f) }
        ctx.fillStyle = "rgb(251, 243, 228)"; ctx.fillRect(0, -200, W, H + 400)
        drawHeader(ctx)
        Css.box(ctx, scene.left, scene.top, scene.width(), scene.height(), 20f, null, "0 0 0 3px #fff,0 8px 20px rgba(60,40,20,.18)")
        ctx.save(); Css.roundRect(ctx, scene.left, scene.top, scene.width(), scene.height(), 20f); ctx.clip()
        ctx.translate(scene.left, scene.top - scroll)
        // pages from the bottom (page 0) up, so a page's fade strip lies over the page above
        val visTop = scroll - pageH; val visBot = scroll + scene.height() + pageH
        for (pg in 0..top) { val y = pageTop(pg); if (y + pageH < visTop || y > visBot) { pics.remove(pg)?.recycle(); continue }
            val pad = if (pg < top) SEAM else 0f; pic(pg)?.let { ctx.drawImage(it, 0, y - pad, scene.width(), pageH + pad) } }
        ctx.fillStyle = MapArt.THEMES[0].lawn[1]; ctx.fillRect(0, (top + 1) * pageH, scene.width(), 104f)
        // garden gates and level buttons
        for (pg in 0..top) { val y = pageTop(pg); if (y + pageH < scroll - 60 || y > scroll + scene.height() + 60) continue
            if (pg % 2 == 0 && pg > 0) drawGate(ctx, scene.width() / 2, y + pageH + 17f - 17f, gardens.getJSONArray(pg / 2).getString(0))
            for (j in 0 until 25) { val i = pg * 25 + j; if (i >= levelsCount) break; if (i != cur) drawNode(ctx, i, t) } }
        if (cur / 25 <= top) drawNode(ctx, cur, t)
        ctx.restore()
        // "Play N" when the current level is off screen
        val (_, cy) = nodeAt(cur); val sy = cy - scroll
        if (sy < 0 || sy > scene.height()) { val f = Css.Font(Css.NUNITO, 15f, 800); val label = "Play ${cur + 1}"; val w = Css.measure(label, f) + 36f; val h = 35f
            jump.set(scene.centerX() - w / 2, scene.bottom - 12f - h, scene.centerX() + w / 2, scene.bottom - 12f)
            Css.box(ctx, jump.left, jump.top, w, h, 999f, "linear-gradient(#ff7fb4,#e8467e)", "0 4px 10px rgba(0,0,0,.22)"); Css.text(ctx, label, jump.centerX(), jump.top, h, f, "#fff", "center") } else jump.setEmpty()
        drawLegend(ctx)
    }
    private val jump = RectF(); private val closeR = RectF()
    private fun drawHeader(ctx: Ctx) {
        val mid = scroll + scene.height() / 2; val k = (top - floor(mid / pageH).toInt()).coerceIn(0, top); val g = k / 2; val from = k * 25
        val x0 = 12f; val y0 = 10f
        Css.text(ctx, "GARDEN ${g + 1}", x0, y0, 11f, Css.Font(Css.NUNITO, 11f, 800, 1.54f), "#d77a96")
        val chip = "${from + 1}–${min(levelsCount, from + 25)}"; val cf = Css.Font(Css.BALOO, 14f, 800); val cw = Css.measure(chip, cf) + 24f
        closeR.set(W - 12f - 40f, 14.3f, W - 12f, 54.3f)
        val chipX = closeR.left - 10f - cw
        Css.box(ctx, chipX, 19.3f, cw, 30f, 14f, "#fff", "0 3px 0 #e8d8bf"); Css.text(ctx, chip, chipX + cw / 2, 19.3f + 9f, 14f, cf, "#6b5240", "center")
        Css.box(ctx, closeR.left, closeR.top, 40f, 40f, 20f, "#fff", "0 3px 0 #e8d8bf,0 6px 12px rgba(0,0,0,.12)"); Css.text(ctx, "✕", closeR.centerX(), closeR.top + 11f, 18f, Css.Font(Css.NUNITO, 18f, 800), "#6b5240", "center")
        // the garden name, serif, made smaller if it would not fit
        val name = gardens.getJSONArray(g).getString(0); val maxW = chipX - 10f - x0
        var fs = min(36f, max(26f, W * .07f)); ctx.font(serif, fs); while (fs > 14 && ctx.measureText(name) > maxW) { fs -= 1f; ctx.font(serif, fs) }
        ctx.textAlign = "left"; ctx.textBaseline = "alphabetic"; ctx.fillStyle = "#5a4636"; ctx.fillText(name, x0, y0 + 13f + fs * 1.05f * .5f + fs * .35f)
    }
    private fun drawGate(ctx: Ctx, x: Float, y: Float, name: String) {
        val f = Css.Font(Css.NUNITO, 14f, 800); val w = Css.measure(name, f) + 32f; val h = 14f * 1.2f + 12f
        Css.box(ctx, x - w / 2, y - h / 2, w, h, 999f, "#fff8ec", "0 0 0 2.5px #f3b6cc,0 4px 10px rgba(60,40,20,.2)"); Css.text(ctx, name, x, y - h / 2 + 6f, 16.8f, f, "#7a3a52", "center")
    }
    private val NODE_SIZE get() = min(56f, max(40f, W * .122f))
    private val MAP_ICON = mapOf(
        "spr" to listOf(Css.Shape("M6 10h12a1.5 1.5 0 0 1 1.5 1.5v7a1.5 1.5 0 0 1-1.5 1.5h-12a1.5 1.5 0 0 1-1.5-1.5v-7a1.5 1.5 0 0 1 1.5-1.5z", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"), Css.Shape("M3.5 7.5h17v3h-17ZM12 7.5V20M12 7.5C9.5 3.5 6 4.5 7.8 7.5M12 7.5c2.5-4 6-3 4.2 0", stroke = "currentColor", width = 1.9f, cap = "round", join = "round")),
        "show" to listOf(Css.Shape("M8 4.5h8v4a4 4 0 0 1-8 0Z", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"), Css.Shape("M8 6H5.2c0 2.6 1.3 4 3.2 4.3M16 6h2.8c0 2.6-1.3 4-3.2 4.3M12 12.5v3.5M8.5 19.5h7l-.8-3.5h-5.4Z", stroke = "currentColor", width = 1.9f, cap = "round", join = "round")))
    private fun drawNode(ctx: Ctx, i: Int, t: Long) {
        val (x, y) = nodeAt(i); val s = NODE_SIZE; val cls = if ((i + 1) % 25 == 0) "show" else if ((i + 1) % 5 == 0) "spr" else "lvl"
        val isCur = i == cur; val locked = i >= save.unlocked; val st = save.stars(i); val title = save.s.optJSONObject("title")?.optInt(i.toString(), 0) ?: 0
        val (a, b, ic) = if (isCur) Triple("#fff59a", "#ffbf1f", "#c08f12") else when (cls) { "show" -> Triple("#ffe891", "#e3b22b", "#c08f12"); "spr" -> Triple("#ffc4d8", "#e8558a", "#c2346c"); else -> Triple("#ffc2d8", "#ee5b92", "#e8467e") }
        ctx.save(); ctx.translate(x, y - s * .06f)   // translate(-50%,-56%)
        if (isCur) ctx.scale(1.32f, 1.32f)
        if (locked) ctx.globalAlpha = .96f
        val r = s / 2
        Css.box(ctx, -r, -r, s, s, r, "linear-gradient(180deg,$a,$b)", if (isCur) "0 0 0 4px #fff,0 0 0 8px #ff5f9e,0 6px 0 8px rgba(160,20,70,.25),0 0 30px 14px rgba(255,236,120,.95)" else "0 0 0 4px #fff6e4,0 5px 0 4px rgba(70,50,30,.22),0 10px 14px rgba(0,0,0,.18)")
        ctx.save(); ctx.beginPath(); ctx.arc(0, 0, r, 0, TAU); ctx.clip(); ctx.translate(-r + s * .38f, -r + s * .3f); ctx.fillStyle = ctx.rg(0, 0, s * .34f * 1.2f, 0 to "rgba(255,255,255,.533)", .35 to "rgba(255,255,255,.533)", 1 to "rgba(0,0,0,0)"); ctx.fillRect(-s, -s, 2 * s, 2 * s); ctx.restore()
        if (locked) { ctx.fillStyle = "rgba(128,128,128,.12)"; ctx.circle(0, 0, r); ctx.fill() }
        val fs = min(23f, max(17f, W * .05f)); val f = Css.Font(Css.BALOO, fs, 800); val by = -fs / 2 + 2f - (if (st > 0 && title > 0) 7f else 0f)
        if (cls == "lvl" && !isCur) Css.text(ctx, (i + 1).toString(), 0f, by, fs, f, "#fff", "center", null, 3f, "#b8235f", true)
        else Css.text(ctx, (i + 1).toString(), 0f, by, fs, f, if (isCur) "#5a3a00" else "rgb(36, 56, 74)", "center")
        if (cls != "lvl") { val bs = s * .44f; val bx = r + 7f - bs; val byy = -r - 7f
            Css.box(ctx, bx, byy, bs, bs, bs / 2, "#fff", "0 2px 4px rgba(0,0,0,.2)"); Css.icon(ctx, Cards.icon(MAP_ICON[cls]!!, ic), bx + bs * .14f, byy + bs * .14f, bs * .72f, bs * .72f, 24f, 24f) }
        if (st > 0) { val w = 13f * 1.0f * 3 + 2 + 10f + 2f; val h = 18f; val sy = r + 4f
            Css.box(ctx, -w / 2, sy, w, h, 10f, "rgba(255,255,255,.95)", "0 2px 4px rgba(0,0,0,.2)")
            for (k in 0 until 3) { val on = k < st; val fsz = if (k == 1) 15f else 13f; val cx = -w / 2 + 5f + 6.5f + k * 14f
                Css.text(ctx, "★", cx, sy + 2f - (if (k == 1) 2f else 0f), fsz, Css.Font(Css.NUNITO, fsz, 900), if (on) "#ffc928" else "#d9cfd5", "center", null, if (on) .6f else 0f, "#b57d00") } }
        if (st > 0 && title > 0) { val tf = Css.Font("Pacifico", if (title == 2) 14f else 15f, 400); val lbl = listOf("", "Amazing", "Magnificent", "Phenomenal")[title]
            ctx.save(); ctx.translate(0f, -r + s * .58f + 8f); ctx.rotate(Math.toRadians(-4.0).toFloat())
            Css.text(ctx, lbl, 0f, -10f, 20f, tf, "#fff0fa", "center", "0 0 2px #fff,0 0 5px #ff3fae,1px 1px 0 #5a0718,-1px 1px 0 #5a0718,1px -1px 0 #5a0718,-1px -1px 0 #5a0718,0 2px 0 #5a0718,0 0 9px rgba(255,46,166,.7)", .5f, "#ff3fae", true); ctx.restore() }
        if (isCur) { val pf = Css.Font(Css.BALOO, 13f, 800); val pw = Css.measure("Play!", pf) + 20f; val ph = 23f; val py = -r - 14f - ph
            Css.box(ctx, -pw / 2, py, pw, ph, 12f, "linear-gradient(180deg,#ff8ab4,#e8467e)", "0 0 0 2px #fff,0 4px 8px rgba(160,20,70,.35)")
            ctx.fillStyle = "#e8467e"; ctx.beginPath(); ctx.moveTo(-6, py + ph); ctx.lineTo(6, py + ph); ctx.lineTo(0, py + ph + 6); ctx.closePath(); ctx.fill()
            Css.text(ctx, "Play!", 0f, py + 6f, 13f, pf, "#fff", "center") }
        ctx.restore()
    }
    private fun drawLegend(ctx: Ctx) {
        val f = Css.Font(Css.NUNITO, 13f, 700); val items = listOf("spr" to "Gift level", "show" to "Chapter finale 🎁")
        val widths = items.map { 24f + 6f + Css.measure(it.second, f) }; var x = W / 2 - (widths.sum() + 14f) / 2; val y = H - 8f - 26f + 10f
        items.forEachIndexed { i, (k, label) -> val (a, b) = if (k == "show") "#ffe891" to "#e3b22b" else "#ffc4d8" to "#e8558a"
            Css.box(ctx, x, y, 24f, 24f, 12f, "linear-gradient(180deg,$a,$b)", "0 0 0 2px #fff6e4"); Css.icon(ctx, Cards.icon(MAP_ICON[k]!!, "#fff"), x + 4.5f, y + 4.5f, 15f, 15f, 24f, 24f)
            Css.text(ctx, label, x + 30f, y, 24f, f, "#5a4636"); x += widths[i] + 14f }
    }
    fun tap(px: Float, py: Float) {
        if (closeR.contains(px, py)) { onClose?.invoke(); return }
        if (!jump.isEmpty && jump.contains(px, py)) { scrollTo(cur); return }
        if (!scene.contains(px, py)) return
        val cx = px - scene.left; val cy = py - scene.top + scroll; val s = NODE_SIZE
        for (i in (0..min(levelsCount - 1, (top + 1) * 25 - 1)).reversed()) { val (x, y) = nodeAt(i); if (hypot(cx - x, cy - (y - s * .06f)) < s * .6f) { if (i < save.unlocked) onPick?.invoke(i); return } }
    }
    fun release() { pics.values.forEach { it.recycle() }; pics.clear() }
}
