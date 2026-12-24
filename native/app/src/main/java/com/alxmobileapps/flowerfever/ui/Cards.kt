package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.RectF
import com.alxmobileapps.flowerfever.game.Goal
import kotlin.math.*

/**
 * The card pieces of the current game (.card, .ribbon, .lifechip, h2, p, p.focus, .goals, .btn, .btn.alt, .btn.pink,
 * .tipbox, .reward, the win card), with the browser's computed values, and the game's SVG icons.
 */
object Cards {
    const val INK = "rgb(74, 43, 23)"
    fun card(init: Box.() -> Unit) = Box {
        maxW = 360f; width = null; p(34f, 22f, 22f, 22f); radius = 28f
        bg = "radial-gradient(120% 70% at 50% 0%, rgb(255, 255, 255) 0px, rgb(255, 246, 250) 40%, rgb(255, 233, 241) 100%)"
        shadow = "rgb(255, 255, 255) 0px 0px 0px 4px, rgb(246, 184, 207) 0px 8px 0px 4px, rgba(120, 20, 60, 0.35) 0px 24px 50px 0px"
        init()
    }
    private val FLOWER_GLYPH = Css.Font("system", 20f, 400)
    fun ribbon(text: String, top: Float = -6f) = Box {
        val f = Css.Font(Css.BALOO, 22f, 800); val tw = Css.measure(text, f)
        width = tw + 60f; height = 42f; absAt(t = top - 23.1f); radius = 16f
        bg = "linear-gradient(rgb(255, 138, 180), rgb(232, 70, 126))"; shadow = "rgba(255, 255, 255, 0.5) 0px 2px 0px 0px inset, rgb(163, 19, 76) 0px 4px 0px 0px, rgba(160, 20, 70, 0.3) 0px 8px 14px 0px"
        paintExtra = { ctx, r, _ ->
            Css.text(ctx, text, r.centerX(), r.top + 11f, 22f, f, "rgb(255, 244, 214)", "center", null, 3f, "rgb(163, 19, 76)", true)
            Css.text(ctx, "✿", r.left + 9f + 8.38f, r.top + 11f - 1f, 20f, FLOWER_GLYPH, "rgb(255, 243, 160)", "center")
            Css.text(ctx, "✿", r.right - 9f - 8.38f, r.top + 11f - 1f, 20f, FLOWER_GLYPH, "rgb(255, 243, 160)", "center")
        }
    }
    fun lifechip(text: String) = Box { text(this, text, Css.Font(Css.NUNITO, 13f, 800), "rgb(226, 58, 90)", 15.6f); self = "center"; p(4f, 12f); radius = 999f; bg = "rgb(255, 255, 255)"; shadow = "rgb(243, 214, 226) 0px -1.5px 0px 0px inset"; m(0f, 0f, 4f, 0f) }
    private fun text(b: Box, s: String, f: Css.Font, c: String, lh: Float, align: String = "center") { b.text = s; b.font = f; b.color = c; b.lineH = lh; b.textAlign = align }
    fun h2(s: String) = Box { text(this, s, Css.Font(Css.BALOO, 30f, 800), INK, 31.5f); m(14f, 0f, 6f, 0f) }
    fun p(s: String, color: String = "rgb(138, 94, 110)") = Box { text(this, s, Css.Font(Css.NUNITO, 15f, 700), color, 21.75f); m(6f, 0f, 14f, 0f) }
    fun focus(s: String) = Box { text(this, s, Css.Font(Css.NUNITO, 13f, 700, italic = true), "rgb(176, 122, 144)", 18.85f); m(-4f, 0f, 10f, 0f) }
    fun tipbox(tip: String) = Box { text(this, "Tip  $tip", Css.Font(Css.NUNITO, 13f, 700), "#5a3d22", 18.2f, "left"); p(8f, 10f); radius = 14f; bg = "#fff8dc"; shadow = "inset 0 0 0 2px #ffd36b"; m(0f, 0f, 12f, 0f) }
    fun reward(s: String) = Box { text(this, s, Css.Font(Css.NUNITO, 14f, 700), "#2f6e2c", 19.6f); p(8f, 10f); radius = 16f; bg = "linear-gradient(180deg,#f0fbe9,#e2f6d8)"; shadow = "inset 0 0 0 2px #a7dc95"; m(0f, 0f, 10f, 0f) }
    /** the goal pills of a card (.card .goal: 30px icons, 18px numbers) */
    fun goals(goals: List<Goal>, score: Int, icon: (Goal) -> Bitmap?) = Box {
        row = true; gap = 6f; m(10f, 0f, 16f, 0f); justify = "start"
        for (g in goals) box {
            row = true; gap = 4f; align = "center"; p(2f, 10f, 2f, 4f); radius = 14f; bg = "rgb(255, 255, 255)"; shadow = "rgb(243, 214, 226) 0px -2px 0px 0px inset, rgba(160, 40, 90, 0.08) 0px 2px 6px 0px"
            box { width = 30f; height = 30f; img = icon(g) }
            val n = if (g.k == "score") g.n else g.n
            box { text(this, "%,d".format(n), Css.Font(Css.BALOO, 18f, 800), INK, 18f); minW = 25.2f }
        }
    }
    fun btns(init: Box.() -> Unit) = Box { gap = 10f; m(8f, 0f, 0f, 0f); init() }
    fun btn(label: String, kind: String = "main", onTap: () -> Unit) = Box {
        text(this, label, Css.Font(Css.BALOO, 20f, 800), if (kind == "alt") "rgb(122, 58, 85)" else "rgb(255, 255, 255)", 20f); p(14f, 18f, 11f, 18f); radius = 18f
        when (kind) {
            "alt" -> { bg = "rgb(255, 255, 255)"; shadow = "rgb(243, 214, 226) 0px -2px 0px 0px inset, rgb(240, 191, 210) 0px 5px 0px 0px" }
            "pink" -> { bg = "linear-gradient(180deg,#ffb36b,#ff7a45)"; shadow = "inset 0 2px 0 rgba(255,255,255,.45),0 5px 0 #c4501f" }
            else -> { bg = "linear-gradient(rgb(255, 138, 180), rgb(232, 70, 126))"; shadow = "rgba(255, 255, 255, 0.45) 0px 2px 0px 0px inset, rgb(163, 19, 76) 0px 5px 0px 0px, rgba(200, 40, 100, 0.22) 0px 10px 18px 0px" }
        }
        this.onTap = onTap
    }

    // ---------- icons (the original SVGs) ----------
    val HOME = listOf(Css.Shape("M3.5 11 12 4l8.5 7", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"), Css.Shape("M6 9.5V20h4.5v-5.5h3V20H18V9.5", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"))
    val SHARE = listOf(Css.Shape("M12 15V3.5", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"), Css.Shape("M7.5 8 12 3.5 16.5 8", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"), Css.Shape("M5 12.5V19a1.5 1.5 0 0 0 1.5 1.5h11A1.5 1.5 0 0 0 19 19v-6.5", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"))
    val REPLAY = listOf(Css.Shape("M19.5 12a7.5 7.5 0 1 1-2.2-5.3", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"), Css.Shape("M19.8 3.8v4.6h-4.6", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"))
    val GEM = listOf(Css.Shape("M6 3h12l4 6-10 12L2 9Z", fill = "#4fd6ff"), Css.Shape("M2 9h20L12 21Z", fill = "#1fa8e0"), Css.Shape("M6 3l3 6h6l3-6M9 9l3 12 3-12", stroke = "#fff", width = 1.2f, join = "round", opacity = .75f), Css.Shape("M7.5 4.5 6 8", stroke = "#fff", width = 1.6f, cap = "round"))
    val TV = listOf(Css.Shape("M5.5 5h13a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3h-13a3 3 0 0 1-3-3V8a3 3 0 0 1 3-3z", stroke = "#fff", width = 2f, join = "round"), Css.Shape("M10 9.2v5.6l4.8-2.8z", fill = "#fff", stroke = "#fff", width = 2f, join = "round"))
    fun icon(shapes: List<Css.Shape>, color: String) = shapes.map { Css.Shape(it.d, it.fill?.replace("currentColor", color), it.stroke?.replace("currentColor", color), it.width, it.cap, it.join, it.opacity) }
    /** the flower coin (svg.fcoin) */
    fun drawCoin(ctx: Ctx, x: Float, y: Float, s: Float) {
        ctx.save(); ctx.translate(x, y); ctx.scale(s / 24f, s / 24f)
        ctx.fillStyle = "#f3b72a"; ctx.circle(12, 12, 11); ctx.fill()
        ctx.fillStyle = "#ffd75a"; ctx.circle(12, 12, 9); ctx.fill(); ctx.strokeStyle = "#e09a12"; ctx.lineWidth = 1.2f; ctx.stroke()
        ctx.fillStyle = "#fff6c8"; for (i in 0 until 5) { ctx.save(); ctx.translate(12f, 12f); ctx.rotate(Math.toRadians(72.0 * i).toFloat()); ctx.beginPath(); ctx.ellipse(0, -4.4, 2.3, 3.3, 0, 0, TAU); ctx.fill(); ctx.restore() }
        ctx.fillStyle = "#e98a12"; ctx.circle(12, 12, 2.1); ctx.fill(); ctx.restore()
    }
    fun iconBox(shapes: List<Css.Shape>, size: Float) = Box { width = size; height = size; paintExtra = { ctx, r, _ -> Css.icon(ctx, shapes, r.left, r.top, r.width(), r.height(), 24f, 24f) } }

    /** a grid button of the win card (.wgb) */
    fun wgb(label: String, iconBox: Box, onTap: () -> Unit) = Box {
        row = true; gap = 7f; align = "center"; justify = "center"; height = 60f; radius = 20f; bg = "rgb(255, 255, 255)"; shadow = "rgb(243, 214, 226) 0px -1.8px 0px 0px inset, rgb(240, 191, 210) 0px 4px 0px 0px"
        add(iconBox); txt(label) { font = Css.Font(Css.BALOO, 21f, 800); color = "rgb(122, 58, 85)"; lineH = 29f }
        this.onTap = onTap; grow = 1f
    }
    /** the win card's stars: ★ pop in one by one (scale .4 → 1 with the overshoot curve) over a slowly turning glow */
    fun winStars(stars: Int, shownAt: Long, already: Boolean, onStar: (Int) -> Unit) = Box {
        height = 58f; m(4f, 0f, 0f, 0f)
        val fired = BooleanArray(3) { already }
        paintExtra = { ctx, r, t ->
            val cx = r.centerX(); val cy = r.centerY()
            // rays (160px disc, conic stripes, 14s turn)
            ctx.save(); ctx.translate(cx, cy); ctx.rotate((t % 14000) / 14000f * TAU); ctx.fillStyle = "rgba(255,206,60,.32)"
            var a = 0f; while (a < 360f) { ctx.beginPath(); ctx.moveTo(0, 0); ctx.arc(0, 0, 80f, Math.toRadians(a - 90.0).toFloat(), Math.toRadians(a + 9.0 - 90).toFloat()); ctx.closePath(); ctx.fill(); a += 22f }
            ctx.restore()
            val sizes = floatArrayOf(40f, 52f, 40f); val widths = sizes.map { it * 1.045f }
            val total = widths.sum() + 8f; var x = cx - total / 2
            for (i in 0 until 3) {
                val fs = sizes[i]; val w = widths[i]; val onAt = shownAt + 350 + i * 300
                if (i < stars && !fired[i] && t >= onAt) { fired[i] = true; onStar(i) }
                val k = if (i < stars) (if (already) 1f else ((t - onAt) / 450f).coerceIn(0f, 1f)) else 0f
                val sc = if (k <= 0f) .4f else .4f + .6f * overshoot(k)
                val on = i < stars && k > 0f; val colK = if (on) min(1f, (t - onAt) / 200f).coerceAtLeast(if (already) 1f else 0f) else 0f
                val bottomPad = if (i == 1) 4f else 0f
                ctx.save(); ctx.translate(x + w / 2, r.bottom - bottomPad - fs / 2); ctx.scale(sc, sc)
                if (on) Css.text(ctx, "★", 0f, -fs / 2, fs, Css.Font(Css.BALOO, fs, 800), mixC("#f3dde6", "#ffd23a", colK), "center", if (colK > .5f) "0 0 18px rgba(255,200,40,.75)" else null, 2f + .5f * colK, mixC("#e8c6d4", "#d48a00", colK))
                else Css.text(ctx, "★", 0f, -fs / 2, fs, Css.Font(Css.BALOO, fs, 800), "#f3dde6", "center", null, 2f, "#e8c6d4")
                ctx.restore(); x += w + 4f
            }
        }
    }
    /** cubic-bezier(.2, 1.7, .4, 1) */
    fun overshoot(x: Float): Float { var lo = 0f; var hi = 1f; var u = x; repeat(22) { val bx = 3 * (1 - u) * (1 - u) * u * .2f + 3 * (1 - u) * u * u * .4f + u * u * u; if (bx < x) lo = u else hi = u; u = (lo + hi) / 2 }; return 3 * (1 - u) * (1 - u) * u * 1.7f + 3 * (1 - u) * u * u * 1f + u * u * u }
    fun mixC(a: String, b: String, k: Float): String {
        val ca = Ctx.parseColor(a); val cb = Ctx.parseColor(b)
        fun m(x: Int, y: Int): Int = (x + (y - x) * k).roundToInt()
        return "rgb(" + m((ca shr 16) and 255, (cb shr 16) and 255) + "," + m((ca shr 8) and 255, (cb shr 8) and 255) + "," + m(ca and 255, cb and 255) + ")"
    }
    /** the Top 3 award rosette: rank 1 gold, 2 silver, 3 bronze, with "1st"/"2nd"/"3rd" on it; pops in over [age] ms */
    fun rosette(ctx: Ctx, r: android.graphics.RectF, rank: Int, age: Long) {
        val (hi, mid, lo, ink) = when (rank) { 1 -> listOf("#fff3a8", "#ffc928", "#b77e00", "#7a4a00"); 2 -> listOf("#ffffff", "#d3d9e2", "#7f8a9a", "#3f4856"); else -> listOf("#ffd9b0", "#d9894a", "#8a4a1c", "#5a2c0c") }
        val k = (age / 450f).coerceIn(0f, 1f); val s = if (k < .7f) 1.25f * (k / .7f) else 1.25f - .25f * ((k - .7f) / .3f)
        if (s <= .01f) return
        val cx = r.centerX(); val cy = r.top + 52f
        ctx.save(); ctx.translate(cx, cy); ctx.rotate(Math.toRadians(-12.0).toFloat()); ctx.scale(s * 1.32f, s * 1.32f)
        // soft glow behind, gently pulsing
        val glow = when (rank) { 1 -> "255,214,74"; 2 -> "214,228,255"; else -> "255,170,100" }; val pulse = .75f + .25f * sin(age / 420f)
        ctx.fillStyle = ctx.rg(0f, 4f, 58f, 0 to "rgba($glow,${.85f * pulse})", .5 to "rgba($glow,${.35f * pulse})", 1 to "rgba($glow,0)"); ctx.circle(0f, 4f, 58f); ctx.fill()
        // two tails with a V cut, their edges glowing
        for (side in listOf(-1f, 1f)) {
            ctx.save(); ctx.shadowColor = "rgba($glow,${.9f * pulse})"; ctx.shadowBlur = 12f
            ctx.fillStyle = if (side < 0) mid else lo; ctx.beginPath()
            ctx.moveTo(side * 6f, 0f); ctx.lineTo(side * 24f, 50f); ctx.lineTo(side * 16f, 44f); ctx.lineTo(side * 8f, 54f); ctx.lineTo(side * -6f, 4f); ctx.closePath(); ctx.fill(); ctx.restore()
        }
        // pleated edge
        ctx.save(); ctx.shadowColor = "rgba($glow,${pulse})"; ctx.shadowBlur = 16f   // glowing edge
        ctx.fillStyle = lo; ctx.beginPath()
        for (j in 0 until 32) { val a = Math.toRadians(j * 360.0 / 32); val rr = if (j % 2 == 0) 34f else 29f; val x = (rr * kotlin.math.cos(a)).toFloat(); val y = (rr * kotlin.math.sin(a)).toFloat(); if (j == 0) ctx.moveTo(x, y) else ctx.lineTo(x, y) }
        ctx.closePath(); ctx.fill(); ctx.restore()
        // medal face
        ctx.fillStyle = ctx.rg2(-8f, -10f, 0f, 0f, 28f, 0 to hi, .55 to mid, 1 to lo); ctx.circle(0f, 0f, 27f); ctx.fill()
        ctx.strokeStyle = hi; ctx.lineWidth = 2f; ctx.circle(0f, 0f, 22f); ctx.stroke()
        val label = when (rank) { 1 -> "1st"; 2 -> "2nd"; else -> "3rd" }
        Css.text(ctx, label, 0f, -12f, 24f, Css.Font(Css.BALOO, 21f, 900), ink, "center", "rgba(255,255,255,.7) 0px 1px 0px")
        ctx.restore()
    }
}
