package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
import com.alxmobileapps.flowerfever.game.Game
import com.alxmobileapps.flowerfever.game.Goal
import kotlin.math.*
import kotlin.random.Random

/**
 * The play screen of the current game, drawn natively: the garden background, the HUD card (menu, Moves, Lifeline,
 * goals, star bar, score), the board with its cascade glow and rays, the praise words, the flying goal icons and the
 * full-screen petals. Sizes and colours are the browser's own (getComputedStyle of the current game at 393 x 851).
 * Everything is in CSS px (= dp); [draw] is given the screen size in dp.
 */
class GameScreen(val art: Art, val scene: BoardScene, private val bitmaps: (String) -> Bitmap?) {
    val game: Game get() = scene.game
    // ---- layout (dp) ----
    var W = 393f; var H = 851f
    val hud = RectF(); val stage = RectF(); val frame = RectF(); val ad = RectF()
    var boardX = 0f; var boardY = 0f
    val menuBtn = RectF(); val movesBox = RectF(); val lifeBtn = RectF(); val goalsArea = RectF(); val helpBtn = RectF()

    fun layout(w: Float, h: Float) {
        W = w; H = h
        val padT = 20f; val padX = 14f; val padB = 10f; val gap = 8f
        // 4 goals wrap to a second row like the current game (flex-wrap), and the HUD grows by one row
        val gLeft = padX + 174f; val gAvail = (W - padX - 10f) - gLeft - 20f
        val pw = pillWidths(); val maxP = pw.maxOrNull() ?: 60f
        goalPerRow = max(1, if (pw.sum() + 5f * max(0, pw.size - 1) <= gAvail) pw.size else ((gAvail + 5f) / (maxP + 5f)).toInt())
        goalRows = max(1, ceil(pw.size / goalPerRow.toFloat()).toInt())
        hud.set(padX, padT, W - padX, padT + 75f + 35f * (goalRows - 1))
        ad.set(padX, H - padB - 56f, W - padX, H - padB)
        stage.set(padX - 12f, hud.bottom + gap, W - padX + 12f, ad.top - gap)
        val b = game.board; val COLS = b.cols; val ROWS = b.rows
        val nudge = game.L.optJSONArray("nudge"); val nx = nudge?.optDouble(0, 0.0)?.toFloat() ?: 0f; val ny = nudge?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val tablet = H / W < 1.8f
        val sh = if (tablet) max(120f, min(stage.height(), (H * .70f - stage.top).roundToInt().toFloat())) else stage.height()
        art.CELL = max(12f, min(110f, floor(min((stage.width() - 4) / COLS, (sh - 26 - 4) / (ROWS + max(0f, ny))))))
        val fw = art.CELL * COLS; val fh = art.CELL * ROWS
        frame.set(stage.left + (stage.width() - fw) / 2, stage.top + 20f, stage.left + (stage.width() + fw) / 2, stage.top + 20f + fh)
        boardX = frame.left + nx * art.CELL; boardY = frame.top + ny * art.CELL
        // HUD parts
        val cx = hud.left + 10f; val cy = hud.top + (hud.height() - 54f) / 2
        menuBtn.set(cx, cy, cx + 34f, cy + 54f); movesBox.set(menuBtn.right + 6f, cy, menuBtn.right + 60f, cy + 54f); lifeBtn.set(movesBox.right + 6f, cy, movesBox.right + 60f, cy + 54f)
        goalsArea.set(lifeBtn.right + 10f, hud.top + 8f, hud.right - 10f, hud.top + 67f + 35f * (goalRows - 1))
        helpBtn.set(hud.right - 28f, hud.top + 8f, hud.right - 8f, hud.top + 28f)
    }

    // ---- background ----
    private var bgName = ""; private var bg: Bitmap? = null
    fun background(levelIdx: Int) { val g = max(0, min(39, levelIdx / 50)) + 1; val n = "bg/g${g.toString().padStart(2, '0')}.webp"; if (n != bgName) { bgName = n; bg = bitmaps(n) } }
    /** the system bars above and below the screen (dp): the garden picture runs under them */
    var extTop = 0f; var extBottom = 0f
    private fun drawCover(ctx: Ctx, img: Bitmap?) {
        val top = -extTop; val fullH = H + extTop + extBottom
        ctx.fillStyle = "#9fd3a8"; ctx.fillRect(0, top, W, fullH)
        if (img == null) return
        // background-size: cover; background-position: center (of the game area), stretched to also fill under the bars
        val s = max(max(W / img.width, H / img.height), fullH / img.height); val w = img.width * s; val h = img.height * s
        val y0 = min(top, max(H + extBottom - h, (H - h) / 2))
        ctx.drawImage(img, (W - w) / 2, y0, w, h)
    }

    // ---- HUD state ----
    var fillShown = 0f; private var fillFrom = 0f; private var fillTo = 0f; private var fillT0 = 0L
    private val litT = LongArray(3); private val lit = BooleanArray(3)
    val bumpT = HashMap<Goal, Long>()
    var lifeSpent = false
    /** while a lifeline is in use, its picture shows on the button */
    var lifeImage: Bitmap? = null
    fun hudChanged(t: Long) {
        val s = game.L.getJSONArray("stars"); val want = min(100f, game.score.toFloat() / s.getInt(2) * 100f)
        if (want != fillTo) { fillFrom = fillShown; fillTo = want; fillT0 = t }
        for (i in 0 until 3) { val l = game.score >= s.getInt(i); if (l != lit[i]) { lit[i] = l; litT[i] = t } }
    }
    private val goalIcons = HashMap<String, Bitmap?>()
    private fun goalIcon(g: Goal): Bitmap? {
        val k = when (g.k) { "color" -> "flower${g.c}"; "special" -> g.t; "make", "combo" -> g.k; "ice" -> "ice"; "ground" -> "ground"; "hive" -> "hive"; "swamp" -> "swamp"; else -> "" }
        return goalIcons.getOrPut(k) { if (k.isEmpty()) null else bitmaps("icons/$k.png") }
    }
    private val INK = "rgb(74, 43, 23)"

    private fun ease(k: Float) = if (k < .5f) 2 * k * k else 1 - (-2 * k + 2).pow(2) / 2

    fun drawHud(ctx: Ctx, t: Long) {
        Css.box(ctx, hud.left, hud.top, hud.width(), hud.height(), 18f, "rgb(255, 250, 243)", "rgba(70, 40, 20, 0.12) 0px 4px 14px 0px")
        // menu
        Css.icon(ctx, listOf(Css.Shape("M4 7h16M4 12h16M4 17h16", stroke = "rgb(138, 90, 110)", width = 2.6f, cap = "round")), menuBtn.left + 6f, menuBtn.top + 16f, 22f, 22f, 24f, 24f)
        // moves
        val low = game.moves in 1..5 && !game.board.inShower
        ctx.save()
        if (low) { val ph = ((t % 900) / 900f)
            val glowK = if (ph < .4f) ph / .4f else (1 - ph) / .6f; val gs = .9f + .2f * glowK; val ga = .45f + .55f * glowK
            ctx.save(); ctx.globalAlpha = ga; val gcx = movesBox.centerX(); val gcy = movesBox.centerY(); ctx.translate(gcx, gcy); ctx.scale(gs, gs); ctx.translate(-gcx, -gcy)
            Css.box(ctx, movesBox.left - 10, movesBox.top - 10, movesBox.width() + 20, movesBox.height() + 20, 18f, "radial-gradient(circle, rgba(255,70,90,.75), rgba(255,140,60,.35) 45%, rgba(255,120,60,0) 70%)"); ctx.restore()
            val (sc, rot) = lowPulse(ph); val mcx = movesBox.centerX(); val mcy = movesBox.centerY(); ctx.translate(mcx, mcy); ctx.rotate(rot); ctx.scale(sc, sc); ctx.translate(-mcx, -mcy) }
        Css.box(ctx, movesBox.left, movesBox.top, 54f, 54f, 14f, "linear-gradient(rgb(255, 122, 168), rgb(232, 70, 126))", "rgba(255, 255, 255, 0.4) 0px 1px 0px 0px inset, rgb(184, 30, 92) 0px 3px 0px 0px")
        Css.text(ctx, game.moves.toString(), movesBox.centerX(), movesBox.top + 9f, 24f, Css.Font(Css.BALOO, 24f, 800), if (low) "#fff3a0" else "rgb(255, 255, 255)", "center", "rgba(120, 10, 50, 0.35) 0px 1px 0px")
        Css.text(ctx, "MOVES", movesBox.centerX(), movesBox.top + 36f, 9f, Css.Font(Css.NUNITO, 9f, 800, .72f), "rgb(255, 227, 238)", "center")
        ctx.restore()
        // lifeline
        ctx.save(); if (lifeSpent) ctx.globalAlpha = .55f
        Css.box(ctx, lifeBtn.left, lifeBtn.top, 54f, 54f, 14f, "linear-gradient(rgb(255, 230, 109), rgb(255, 184, 31))", "rgb(224, 138, 0) 0px 0px 0px 2.5px, rgb(184, 106, 0) 0px 4px 0px 0px, rgba(150, 90, 0, 0.35) 0px 6px 12px 0px", 3f, "rgb(255, 255, 255)")
        val li = lifeImage
        if (li != null) { val sz = 48f * .84f; ctx.drawImage(li, lifeBtn.centerX() - sz / 2, lifeBtn.centerY() - sz / 2, sz, sz) } else drawLifeIcon(ctx, lifeBtn.left + 8.75f, lifeBtn.top + 8.75f, 36.5f)
        ctx.restore()
        // goals
        val goals = game.goals; val rects = goalRects()
        for ((gi, g) in goals.withIndex()) {
            val txt = goalTxt(g); val rr = rects[gi]; val x = rr.left; val y = rr.top; val w = rr.width()
            ctx.save(); val bt = bumpT[g]; if (bt != null && t - bt < 250) { val k = (t - bt) / 250f; val s = 1 + .18f * (1 - abs(k * 2 - 1)); ctx.translate(x + w / 2, y + 15f); ctx.scale(s, s); ctx.translate(-x - w / 2, -y - 15f) }
            Css.box(ctx, x, y, w, 30f, 12f, "rgb(255, 255, 255)", "rgb(239, 226, 207) 0px -2px 0px 0px inset, rgba(0, 0, 0, 0.08) 0px 1px 3px 0px")
            goalIcon(g)?.let { ctx.drawImage(it, x + 3f, y + 2f, 26f, 26f) }
            val tw = w - 3f - 26f - 4f - 8f
            Css.text(ctx, txt, x + 33f + tw / 2, y + 7f, 16f, Css.Font(Css.BALOO, 16f, 800), if (txt == "✓") "#2f8f3a" else INK, "center")
            ctx.restore()
        }
        // help
        Css.box(ctx, helpBtn.left, helpBtn.top, 20f, 20f, 10f, "linear-gradient(rgb(255, 138, 180), rgb(232, 74, 133))", "rgb(163, 19, 76) 0px 2px 0px 0px")
        Css.text(ctx, "?", helpBtn.centerX(), helpBtn.top, 20f, Css.Font(Css.NUNITO, 12f, 900), "rgb(255, 255, 255)", "center")
        // star bar + score
        val by = goalsArea.top + 44f + 35f * (goalRows - 1); val barX = goalsArea.left; val barW = goalsArea.width() - 8f - 54f; val barY = by + 3.5f
        Css.box(ctx, barX, barY, barW, 8f, 8f, "rgb(239, 226, 207)", "rgba(0, 0, 0, 0.14) 0px 2px 3px 0px inset")
        val k = min(1f, (t - fillT0) / 350f); fillShown = fillFrom + (fillTo - fillFrom) * ease(k)
        if (fillShown > 0.01f) Css.box(ctx, barX, barY, barW * fillShown / 100f, 8f, 8f, "linear-gradient(rgb(255, 224, 122), rgb(255, 178, 31))", "rgba(255, 255, 255, 0.6) 0px 2px 0px 0px inset")
        val s = game.L.getJSONArray("stars")
        for (i in 0 until 3) {
            val left = if (i == 2) 96f else s.getInt(i).toFloat() / s.getInt(2) * 96f
            val kk = min(1f, (t - litT[i]) / 300f); val on = if (lit[i]) kk else 1 - kk
            val sc = 1 + .25f * on
            ctx.save(); ctx.translate(barX + barW * left / 100f, barY + 4f); ctx.scale(sc, sc)
            Css.text(ctx, "★", 0f, -11f, 22f, Css.Font(Css.BALOO, 22f, 800), mix("#ffd84a", "#ffc928", on), "center", null, 1f + .5f * on, mix("#cdb796", "#c48a00", on))
            ctx.restore()
        }
        Css.text(ctx, "%,d".format(game.score), goalsArea.right, by, 15f, Css.Font(Css.BALOO, 15f, 800), "rgb(138, 106, 79)", "right")
    }
    private fun lowPulse(ph: Float): Pair<Float, Float> {
        // 0%,100% scale 1 rot 0; 12% 1.12 -5deg; 24% 1.12 5deg; 36% 1.08 0
        val keys = listOf(0f to (1f to 0f), .12f to (1.12f to -5f), .24f to (1.12f to 5f), .36f to (1.08f to 0f), 1f to (1f to 0f))
        for (i in 0 until keys.size - 1) { val (a, va) = keys[i]; val (b, vb) = keys[i + 1]; if (ph <= b) { val u = ease((ph - a) / (b - a)); return (va.first + (vb.first - va.first) * u) to Math.toRadians((va.second + (vb.second - va.second) * u).toDouble()).toFloat() } }
        return 1f to 0f
    }
    private fun mix(a: String, b: String, k: Float): String { val ca = Ctx.parseColor(a); val cb = Ctx.parseColor(b); fun m(x: Int, y: Int) = (x + (y - x) * k).roundToInt()
        return "rgb(${m(ca shr 16 and 255, cb shr 16 and 255)},${m(ca shr 8 and 255, cb shr 8 and 255)},${m(ca and 255, cb and 255)})" }
    private fun drawLifeIcon(ctx: Ctx, x: Float, y: Float, s: Float) {
        ctx.save(); ctx.translate(x, y); ctx.scale(s / 40f, s / 40f)
        val circle = { r: Float -> "M${20 + r} 20A$r $r 0 1 1 ${20 - r} 20A$r $r 0 1 1 ${20 + r} 20" }
        // drop-shadow(rgba(90,20,20,.35) 0 1px 1px)
        ctx.save(); ctx.translate(0f, 1f * 40f / s); ctx.globalAlpha = .35f; ctx.beginPath(); Css.svgPath(ctx, circle(15f)); ctx.strokeStyle = "rgb(90,20,20)"; ctx.lineWidth = 9f; ctx.stroke(); ctx.restore()
        ctx.beginPath(); Css.svgPath(ctx, circle(15f)); ctx.strokeStyle = "#fff"; ctx.lineWidth = 9f; ctx.stroke()
        ctx.save(); ctx.beginPath(); Css.svgPath(ctx, circle(15f)); ctx.strokeStyle = "#e8364a"; ctx.lineWidth = 9f; ctx.setLineDash(floatArrayOf(11.78f, 11.78f)); ctx.lineDashOffset = 5.9f; ctx.stroke(); ctx.restore()
        ctx.beginPath(); Css.svgPath(ctx, circle(19.5f)); ctx.strokeStyle = "#a81a2c"; ctx.lineWidth = 1f; ctx.stroke()
        ctx.beginPath(); Css.svgPath(ctx, circle(10.5f)); ctx.stroke()
        ctx.beginPath(); Css.svgPath(ctx, "M8 13c5-8 19-8 24 0"); ctx.strokeStyle = "rgba(255,255,255,.55)"; ctx.lineWidth = 2f; ctx.lineCap = "round"; ctx.stroke()
        ctx.restore()
    }

    // ---- cascade celebration: frame glow + rays ----
    var fever = 0; private var feverT = 0L; private var feverOffT = 0L; private var raysOn = 0f; private var raysTarget = 0f; private var raysT0 = 0L; private var raysFrom = 0f
    fun celebrate(n: Int, t: Long) { fever = n; feverT = t; val ro = min(1f, max(0f, (n - 2) * .4f)); if (ro != raysTarget) { raysFrom = raysOn; raysTarget = ro; raysT0 = t } }
    fun celebrateEnd(t: Long) { if (fever != 0) feverOffT = t; fever = 0; if (raysTarget != 0f) { raysFrom = raysOn; raysTarget = 0f; raysT0 = t } }
    private var glowA = 0f; private var glowTarget = 0f; private var glowFrom = 0f; private var glowT0 = 0L; private var glowYellow = false
    private fun drawRays(ctx: Ctx, t: Long) {
        raysOn = raysFrom + (raysTarget - raysFrom) * min(1f, (t - raysT0) / 500f)
        if (raysOn <= .01f) return
        val cx = stage.centerX(); val cy = stage.centerY(); val size = 1.7f * max(W, H); val R = size * .7071f
        ctx.save(); ctx.globalAlpha = raysOn; ctx.translate(cx, cy); ctx.rotate((t % 14000) / 14000f * TAU)
        val mask = ctx.createRadialGradient(0, 0, 0, 0, 0, R); mask.addColorStop(0, "rgba(255,244,190,.75)"); mask.addColorStop(.14, "rgba(255,244,190,.75)"); mask.addColorStop(.48, "rgba(255,244,190,0)")
        ctx.fillStyle = mask
        val step = 16f; var a = 0f
        while (a < 360f) { val a0 = Math.toRadians(a.toDouble() - 90).toFloat(); val a1 = Math.toRadians(a + 6.0 - 90).toFloat(); ctx.beginPath(); ctx.moveTo(0, 0); ctx.arc(0, 0, R * .48f, a0, a1); ctx.closePath(); ctx.fill(); a += step }
        ctx.restore()
    }
    private fun drawFrameGlow(ctx: Ctx, t: Long) {
        val want = when { fever >= 4 -> 1f; fever == 3 -> .85f; fever == 2 -> .7f; else -> 0f }
        if (want != glowTarget) { glowFrom = glowA; glowTarget = want; glowT0 = t }
        glowA = glowFrom + (glowTarget - glowFrom) * min(1f, (t - glowT0) / 400f)
        if (fever == 3) glowYellow = true else if (fever == 2 || fever >= 4) glowYellow = false
        if (glowA <= .01f) return
        ctx.save(); ctx.globalAlpha = glowA
        val x = frame.left - 14; val y = frame.top - 14; val w = frame.width() + 28; val h = frame.height() + 28
        ctx.save(); Css.roundRect(ctx, x, y, w, h, 30f); ctx.clip()
        ctx.translate(x + w / 2, y + h / 2); ctx.scale(w / 2, h / 2)
        val g = ctx.createRadialGradient(0, 0, 0, 0, 0, 1); val c = if (glowYellow) "255,210,80" else "255,150,200"; g.addColorStop(0, "rgba($c,${if (glowYellow) .8 else .75})"); g.addColorStop(1, "rgba($c,0)")
        ctx.fillStyle = g; ctx.fillRect(-1, -1, 2, 2); ctx.restore()
        ctx.restore()
    }

    // ---- praise words ----
    private var praiseText: String? = null; private var praiseT0 = 0L; private var praiseBig = false
    fun showPraise(text: String, big: Boolean, t: Long) { praiseText = text; praiseT0 = t; praiseBig = big }
    private val pacifico by lazy { try { android.graphics.Typeface.createFromAsset(Css.assets, "fonts/pacifico.ttf") } catch (e: Exception) { android.graphics.Typeface.DEFAULT } }
    private val PRAISE_SHADOW = "0 0 3px #fff,0 0 6px #ff3fae,0 0 10px #ff3fae,5px 0px 0 #5a0718,-5px 0px 0 #5a0718,0px 5px 0 #5a0718,0px -5px 0 #5a0718,4px 4px 0 #5a0718,-4px 4px 0 #5a0718,4px -4px 0 #5a0718,-4px -4px 0 #5a0718,3px 6px 0 #5a0718,-3px 6px 0 #5a0718,6px 3px 0 #5a0718,-6px 3px 0 #5a0718,0px 7px 0 #5a0718,0 0 14px #ff4fbf,0 0 28px #ff2ea6,0 0 48px #ff2ea6,0 0 80px rgba(255,46,166,.7)"
    private fun cubicBez(x1: Float, y1: Float, x2: Float, y2: Float, x: Float): Float {
        var lo = 0f; var hi = 1f; var u = x; repeat(24) { val bx = 3 * (1 - u) * (1 - u) * u * x1 + 3 * (1 - u) * u * u * x2 + u * u * u; if (bx < x) lo = u else hi = u; u = (lo + hi) / 2 }
        return 3 * (1 - u) * (1 - u) * u * y1 + 3 * (1 - u) * u * u * y2 + u * u * u
    }
    private fun easeOut(x: Float) = cubicBez(0f, 0f, .58f, 1f, x)
    /** keyframe track: list of (offset, value) with CSS "ease-out" between keys */
    private fun track(k: Float, keys: List<Pair<Float, FloatArray>>): FloatArray {
        for (i in 0 until keys.size - 1) { val (a, va) = keys[i]; val (b, vb) = keys[i + 1]; if (k <= b) { val u = easeOut(((k - a) / (b - a)).coerceIn(0f, 1f)); return FloatArray(va.size) { va[it] + (vb[it] - va[it]) * u } } }
        return keys.last().second
    }
    private fun drawPraise(ctx: Ctx, t: Long) {
        val text = praiseText ?: return
        val dur = if (praiseBig) 2200f else 800f; val e = (t - praiseT0).toFloat(); val k = e / dur
        if (k >= 1f) { praiseText = null; return }
        // [opacity, translateY(-50% -> -72% as fraction), scale, rotate deg]
        val v = if (!praiseBig) track(k, listOf(0f to floatArrayOf(1f, -.5f, .9f, -6f), .36f to floatArrayOf(1f, -.5f, 1.05f, -3f), .52f to floatArrayOf(1f, -.5f, 1f, -3f), .82f to floatArrayOf(1f, -.5f, 1f, -3f), 1f to floatArrayOf(0f, -.72f, 1f, -3f)))
            else track(k, listOf(0f to floatArrayOf(0f, -.5f, .4f, -10f), .14f to floatArrayOf(1f, -.5f, 1.25f, -2f), .24f to floatArrayOf(1f, -.5f, .95f, -4f), .34f to floatArrayOf(1f, -.5f, 1.08f, -3f), .48f to floatArrayOf(1f, -.5f, 1f, -3f), .55f to floatArrayOf(1f, -.5f, 1.06f, -3f), .62f to floatArrayOf(1f, -.5f, 1f, -3f), .86f to floatArrayOf(1f, -.5f, 1f, -3f), 1f to floatArrayOf(0f, -.5f, 1.15f, -3f)))
        val fs = min(74f, max(44f, W * .125f)); val lh = fs * 1.55f; val pad = fs * .45f
        ctx.font(pacifico, fs); val tw = ctx.measureText(text); val boxW = tw + 2 * pad; val boxH = lh
        val ax = frame.centerX(); val ay = frame.top + frame.height() * .06f
        pacBase = ctx.scaleNow
        ctx.save(); ctx.globalAlpha = v[0]; ctx.translate(ax, ay + boxH * (v[1] + .5f)); ctx.rotate(Math.toRadians(v[3].toDouble()).toFloat()); ctx.scale(v[2], v[2]); ctx.translate(-boxW / 2, -boxH / 2)
        // writing: the word is revealed left to right in .52 s (clip-path inset right 100% -> -30%)
        val wk = cubicBez(.45f, .05f, .55f, 1f, min(1f, e / 520f))
        ctx.save(); ctx.beginPath(); ctx.rect(-.3f * boxW, -.6f * boxH, 1.3f * wk * boxW + .3f * boxW, 2.2f * boxH); ctx.clip()
        textPacifico(ctx, text, pad, lh, fs, neon(e / 1400f))
        ctx.restore()
        // shine sweep (.32 s, starting at .52 s): a white band through the letters
        val sk = ((e - 520f) / 320f).coerceIn(0f, 1f)
        if (sk > 0f && sk < 1f) {
            val bw = boxW * 2.6f; val pos = 1.6f + (-.6f - 1.6f) * easeIn(sk); val bx = (boxW - bw) * pos
            ctx.save(); ctx.font(pacifico, fs); ctx.textAlign = "left"; ctx.textBaseline = "alphabetic"
            ctx.fillStyle = Css.background(ctx, "linear-gradient(105deg,transparent 38%,rgba(255,255,255,.95) 50%,transparent 62%)", bx, 0f, bw, boxH)
            ctx.fillText(text, pad, baselinePac(lh, fs)); ctx.restore()
        }
        // the pen dot that writes the word
        if (e < 520f * .92f) { val pk = cubicBez(.45f, .05f, .55f, 1f, e / 520f); val dx = pad + pk * (boxW - .9f * fs); val dy = boxH * .38f
            ctx.save(); val R = 8f * 1.41421f; val g = ctx.createRadialGradient(dx, dy, 0, dx, dy, R)
            g.addColorStop(0, "#fff"); g.addColorStop(.25, "#fff"); g.addColorStop(.45, "rgba(255,90,190,.9)"); g.addColorStop(.7, "rgba(255,90,190,0)"); g.addColorStop(1, "rgba(255,90,190,0)")
            ctx.fillStyle = g; ctx.beginPath(); ctx.arc(dx, dy, 8f, 0, TAU); ctx.fill(); ctx.restore() }
        ctx.restore()
    }
    private fun easeIn(x: Float) = cubicBez(.42f, 0f, 1f, 1f, x)
    private fun neon(k: Float): Float = when { k < .55f -> 1f; k < .58f -> 1 - .18f * (k - .55f) / .03f; k < .61f -> .82f + .18f * (k - .58f) / .03f; k < .66f -> 1 - .12f * (k - .61f) / .05f; k < .69f -> .88f + .12f * (k - .66f) / .03f; else -> 1f }
    private val pacPaint = android.graphics.Paint()
    private fun baselinePac(lh: Float, fs: Float): Float { val p = pacPaint; p.typeface = pacifico; p.textSize = fs; val fm = p.fontMetrics; return (lh - (fm.descent - fm.ascent)) / 2 - fm.ascent }
    /** the praise word's blurred shadows and pink outline, made once per word (they cost 4-14 ms a frame drawn live) */
    private var pacBase = 1f; private var pacKey = ""; private var pacBmp: Bitmap? = null
    private fun textPacifico(ctx: Ctx, text: String, x: Float, lh: Float, fs: Float, bright: Float) {
        val y = baselinePac(lh, fs); ctx.font(pacifico, fs); ctx.textAlign = "left"
        val M = fs * .9f; val bw = ctx.measureText(text) + 2 * x; val S = pacBase * 1.3f
        val key = "$text|$fs|$S"
        if (key != pacKey || pacBmp == null) {
            val wpx = ceil((bw + 2 * M) * S).toInt(); val hpx = ceil((lh + 2 * M) * S).toInt()
            if (wpx > 0 && hpx > 0 && wpx * hpx < 12_000_000) {
                val b = Bitmap.createBitmap(wpx, hpx, Bitmap.Config.ARGB_8888); val c = Ctx(android.graphics.Canvas(b)); c.setTransform(S, 0f, 0f, S, M * S, M * S)
                pacLayers(c, text, x, y, fs); pacBmp = b; pacKey = key } }
        val pb = pacBmp
        if (pb != null && pacKey == key) ctx.drawImage(pb, -M, -M, bw + 2 * M, lh + 2 * M) else pacLayers(ctx, text, x, y, fs)
        ctx.font(pacifico, fs); ctx.textAlign = "left"
        ctx.fillStyle = if (bright < 1f) mix("#000000", "#fff0fa", bright) else "#fff0fa"; ctx.fillText(text, x, y)
    }
    private fun pacLayers(ctx: Ctx, text: String, x: Float, y: Float, fs: Float) {
        ctx.font(pacifico, fs); ctx.textAlign = "left"
        for (sh in Css.shadows(PRAISE_SHADOW).reversed()) {
            ctx.save()
            if (sh.blur > 0f) { ctx.shadowColor = Css.argb(sh.color); ctx.shadowBlur = sh.blur * ctx.scaleNow; ctx.fillStyle = "#000"; ctx.translate(-20000f, 0f); ctx.shadowOffsetX = (20000f + sh.dx) * ctx.scaleNow; ctx.shadowOffsetY = sh.dy * ctx.scaleNow; ctx.fillText(text, x, y) }
            else { ctx.fillStyle = Css.argb(sh.color); ctx.fillText(text, x + sh.dx, y + sh.dy); ctx.strokeStyle = Css.argb(sh.color); ctx.lineWidth = 2.5f; ctx.strokeText(text, x + sh.dx, y + sh.dy) }
            ctx.restore()
        }
        ctx.strokeStyle = "#ff3fae"; ctx.lineWidth = 2.5f; ctx.lineJoin = "round"; ctx.strokeText(text, x, y)   // paint-order: stroke fill
    }

    // ---- party layer (full screen): petals from the board, flower pops, blooms ----
    class Drift(var x: Float, var y: Float, var vx: Float, var vy: Float, val g: Float, var rot: Float, val vr: Float, val size: Float, val col: String, val flower: Boolean, val ci: Int, var life: Float, val max: Float, val ph: Float)
    class Pop(var x: Float, var y: Float, var vx: Float, var vy: Float, val ci: Int, val size: Float, var rot: Float, val vr: Float, var life: Float, val max: Float)
    val drift = ArrayList<Drift>(); val pops = ArrayList<Pop>()
    private val PETAL_COLS = listOf("#ff9ec4", "#ff6f9f", "#ffd1e1", "#fff3f7", "#ffb47a", "#ffd84a", "#c9a2ff", "#ff5f7e", "#ffffff")
    fun boardPetals(r: Float, c: Float, count: Int) {
        val x = boardX + (c + .5f) * art.CELL; val y = boardY + (r + .5f) * art.CELL
        val density = max(.55f, 1f); val limit = (140 * density).roundToInt(); val amount = min((count * density).roundToInt(), max(0, limit - drift.size))
        repeat(amount) { val angle = -PI.toFloat() + Random.nextFloat() * PI.toFloat(); val speed = .18f + Random.nextFloat() * .28f
            drift.add(Drift(x, y, cos(angle) * speed, sin(angle) * speed - .08f, .00035f, Random.nextFloat() * TAU, (Random.nextFloat() - .5f) * .012f, 13 + Random.nextFloat() * 9, PETAL_COLS[Random.nextInt(PETAL_COLS.size)], false, 0, 0f, 1800 + Random.nextFloat() * 500, Random.nextFloat() * TAU)) }
    }
    fun popBurst(cx: Float, cy: Float, n: Int, vMin: Float, vRand: Float, up: Float, sizeMin: Float, sizeRand: Float, max: Float, delay: Float = 0f) {
        repeat(n) { i -> val a = i.toFloat() / n * TAU; val v = vMin + Random.nextFloat() * vRand; pops.add(Pop(cx, cy, cos(a) * v, sin(a) * v - up, Random.nextInt(6), sizeMin + Random.nextFloat() * sizeRand, 0f, (Random.nextFloat() - .5f) * .012f, -delay, max)) }
    }
    private fun drawParty(ctx: Ctx, t: Long, dt: Float) {
        var i = drift.size - 1
        while (i >= 0) { val q = drift[i]; q.life += dt
            if (q.g != 0f) { q.vy = min(.16f, q.vy + q.g * dt); q.vx *= .998f.pow(dt) }
            q.x += (q.vx + sin((q.life + i * 90) / 400) * .03f) * dt; q.y += q.vy * dt; q.rot += q.vr * dt
            if (q.y > H + 30 || q.life > q.max) { drift.removeAt(i); i--; continue }
            if (q.g != 0f && q.life > q.max - 500) ctx.globalAlpha = max(0f, (q.max - q.life) / 500)
            ctx.save(); ctx.translate(q.x, q.y); ctx.rotate(q.rot)
            val z = q.size; ctx.scale(cos(q.life / 260 + q.ph), 1f)
            ctx.fillStyle = q.col; ctx.beginPath(); ctx.moveTo(0, -z * .7f); ctx.bezierCurveTo(z * .58f, -z * .4f, z * .45f, z * .5f, 0, z * .72f); ctx.bezierCurveTo(-z * .45f, z * .5f, -z * .58f, -z * .4f, 0, -z * .7f); ctx.fill()
            ctx.strokeStyle = "rgba(180,60,110,.25)"; ctx.lineWidth = 1f; ctx.stroke()
            ctx.fillStyle = "rgba(255,255,255,.45)"; ctx.beginPath(); ctx.ellipse(-z * .12f, -z * .2f, z * .1f, z * .3f, 0, 0, TAU); ctx.fill()
            ctx.restore(); ctx.globalAlpha = 1f; i-- }
        i = pops.size - 1
        while (i >= 0) { val q = pops[i]; q.life += dt; if (q.life < 0) { i--; continue }; if (q.life > q.max) { pops.removeAt(i); i--; continue }
            q.vy += .0006f * dt; q.x += q.vx * dt; q.y += q.vy * dt; q.rot += q.vr * dt
            val k = q.life / q.max; ctx.globalAlpha = if (k < .7f) 1f else 1 - (k - .7f) / .3f
            ctx.save(); ctx.translate(q.x, q.y); ctx.rotate(q.rot); val s = q.size * (if (k < .15f) k / .15f else 1f)
            art.sprites[q.ci.toString()]?.let { ctx.drawImage(it, -s / 2, -s / 2, s, s) }; ctx.restore(); ctx.globalAlpha = 1f; i-- }
    }

    // ---- flying goal icons ----
    class Fly(val g: Goal, val sx: Float, val sy: Float, val mx: Float, val my: Float, val ex: Float, val ey: Float, val t0: Long, val dur: Long, val done: () -> Unit)
    val flies = ArrayList<Fly>()
    var goalPerRow = 99; var goalRows = 1
    private fun goalTxt(g: Goal) = (if (g.k == "score") max(0, g.n - game.score) else g.shown).let { if (it > 0) it.toString() else "✓" }
    private fun pillWidths(): List<Float> = game.goals.map { g -> 3f + 26f + 4f + max(19.2f, Css.measure(goalTxt(g), Css.Font(Css.BALOO, 16f, 800))) + 8f }
    /** where each goal pill sits: one centred row, or left-aligned rows of [goalPerRow] when they wrap */
    fun goalRects(): List<RectF> {
        val pw = pillWidths(); val out = ArrayList<RectF>()
        if (goalRows <= 1) { val gw = pw.sum() + 5f * max(0, pw.size - 1); var x = goalsArea.left + (goalsArea.width() - gw - 20f) / 2; val y = goalsArea.top + 4f
            for (w in pw) { out.add(RectF(x, y, x + w, y + 30f)); x += w + 5f } }
        else pw.forEachIndexed { i, w -> val r = i / goalPerRow; val c = i % goalPerRow; var x = goalsArea.left; for (j in r * goalPerRow until r * goalPerRow + c) x += pw[j] + 5f; val y = goalsArea.top + 4f + 35f * r; out.add(RectF(x, y, x + w, y + 30f)) }
        return out
    }
    fun goalCenter(g: Goal): Pair<Float, Float> {
        val i = game.goals.indexOfFirst { it === g }; if (i >= 0) { val r = goalRects()[i]; return (r.left + 3f + 13f) to r.centerY() }
        return goalsArea.centerX() to goalsArea.centerY()
    }
    private fun goalCenterOld(g: Goal): Pair<Float, Float> {
        val goals = game.goals; val pills = goals.map { gg -> val txt = (if (gg.k == "score") max(0, gg.n - game.score) else gg.shown).let { if (it > 0) it.toString() else "✓" }; 3f + 26f + 4f + max(19.2f, Css.measure(txt, Css.Font(Css.BALOO, 16f, 800))) + 8f }
        val gw = pills.sum() + 5f * max(0, pills.size - 1); var x = goalsArea.left + (goalsArea.width() - gw - 20f) / 2
        for ((i, gg) in goals.withIndex()) { if (gg === g) return (x + 3f + 13f) to (goalsArea.top + 4f + 15f); x += pills[i] + 5f }
        return goalsArea.centerX() to goalsArea.centerY()
    }
    fun flyIcon(g: Goal, r: Float, c: Float, t: Long, done: () -> Unit) {
        if (flies.size > 30) { done(); return }
        val sx = boardX + (c + .5f) * art.CELL; val sy = boardY + (r + .5f) * art.CELL; val (ex, ey) = goalCenter(g)
        val dx = ex - sx; val dy = ey - sy
        flies.add(Fly(g, sx, sy, sx + dx * .25f + (Random.nextFloat() - .5f) * 60, sy + dy * .2f - 40, ex, ey, t, (650 + Random.nextFloat() * 200).toLong(), done))
    }
    private fun drawFlies(ctx: Ctx, t: Long) {
        val it = flies.iterator()
        while (it.hasNext()) { val f = it.next(); val k0 = (t - f.t0).toFloat() / f.dur
            if (k0 >= 1f) { it.remove(); f.done(); continue }
            val k = cubicBez(.42f, 0f, 1f, 1f, k0)   // ease-in over the whole path
            val (x, y, s) = if (k < .35f) { val u = k / .35f; Triple(f.sx + (f.mx - f.sx) * u, f.sy + (f.my - f.sy) * u, 1 + .35f * u) } else { val u = (k - .35f) / .65f; Triple(f.mx + (f.ex - f.mx) * u, f.my + (f.ey - f.my) * u, 1.35f + (.7f - 1.35f) * u) }
            goalIcon(f.g)?.let { b -> ctx.save(); ctx.translate(x, y); ctx.scale(s, s); ctx.drawImage(b, -17f, -17f, 34f, 34f); ctx.restore() } }
    }

    // ---- shake (the board frame) ----
    private var shakeT0 = 0L; private var shakeMag = 0f
    fun shake(mag0: Int, t: Long) { shakeMag = min(3f, mag0 * .72f) / hypot(1f, .5f); shakeT0 = t }
    private fun shakeOffset(t: Long): Pair<Float, Float> {
        val k = (t - shakeT0) / 260f; if (k >= 1f || shakeMag == 0f) return 0f to 0f; val m = shakeMag
        val keys = listOf(0f to (0f to 0f), .25f to (m to -m / 2), .5f to (-m to m / 2), .75f to (m / 2 to m), 1f to (0f to 0f))
        for (i in 0 until keys.size - 1) { val (a, va) = keys[i]; val (b, vb) = keys[i + 1]; if (k <= b) { val u = (k - a) / (b - a); return (va.first + (vb.first - va.first) * u) to (va.second + (vb.second - va.second) * u) } }
        return 0f to 0f
    }

    // ---- the frame ----
    private var lastT = 0L
    /** test copy only: time spent in each part of the picture (ns) */
    var perfOn = false; val perf = LongArray(9)
    // ---- flower shower controls (ffBtn / skipBtn / turboCover of the original) ----
    var showerBtnsAt = 0L; var ffOn = false; var cover = false
    val ffRect = RectF(); val skipRect = RectF()
    private fun pillBtn(label: String, on: Boolean, ff: Boolean) = Box { text = label; font = Css.Font(Css.BALOO, 16f, 800); lineH = 16f; radius = 16f; p(9f, 14f, 7f, 14f)
        if (!ff) { color = "#fff"; bg = "linear-gradient(180deg,#ff8ab4,#e8467e)"; shadow = "0 0 0 2px #fff,0 4px 0 #a3134c,0 8px 16px rgba(0,0,0,.25)" }
        else if (on) { color = "#5a3a00"; bg = "linear-gradient(180deg,#ffd23a,#ffb21f)"; shadow = "0 0 0 2px #fff,0 4px 0 #c48a00,0 8px 16px rgba(0,0,0,.25)" }
        else { color = "#e8467e"; bg = "linear-gradient(180deg,#ffffff,#ffe9f1)"; shadow = "0 0 0 2px #ff8ab4,0 4px 0 #f0bfd2,0 8px 16px rgba(0,0,0,.2)" } }
    private fun drawShowerBtns(ctx: Ctx, t: Long) {
        if (cover) { ctx.fillStyle = "rgba(255,248,240,.55)"; ctx.fillRect(stage.left, stage.top, stage.width(), stage.height())
            val f = Css.Font(Css.BALOO, 18f, 800); val tx = "✨ Adding up your bonus…"; val w = Css.measure(tx, f) + 36f; val h = 18f * 1.2f + 24f
            val bx = Box { radius = 18f; bg = "#fff"; shadow = "0 6px 18px rgba(0,0,0,.18)"; p(12f, 18f, 12f, 18f); text = tx; font = f; color = "#c2477a"; lineH = 18f * 1.2f }
            bx.place(stage.centerX() - w / 2, stage.centerY() - h / 2, w, h); bx.draw(ctx, t) }
        if (showerBtnsAt == 0L || t < showerBtnsAt) { ffRect.setEmpty(); skipRect.setEmpty(); return }
        val k = min(1f, (t - showerBtnsAt) / 300f)
        val ff = pillBtn(if (ffOn) "⏩ ${scene.SHOWER_FAST_SPEED}×" else "⏩ Fast", ffOn, true); val sk = pillBtn("Skip ▸▸", false, false)
        val (fw, fh) = ff.measure(200f); val (sw, sh) = sk.measure(200f)
        val bottom = boardY + game.board.rows * art.CELL; val bh = max(max(fh, sh), 38f)
        val top = stage.top + max(0f, min(bottom - stage.top + 4f, stage.height() - bh - 6f))
        ffRect.set(stage.left + 10f, top, stage.left + 10f + fw, top + fh); skipRect.set(stage.right - 10f - sw, top, stage.right - 10f, top + sh)
        ctx.save(); ctx.globalAlpha = k
        ff.place(ffRect.left, ffRect.top, fw, fh); ff.draw(ctx, t); sk.place(skipRect.left, skipRect.top, sw, sh); sk.draw(ctx, t)
        ctx.restore()
    }
    fun draw(ctx: Ctx, t: Long) {
        val dt = if (lastT == 0L) 16f else min(100L, t - lastT).toFloat(); lastT = t
        var p0 = if (perfOn) System.nanoTime() else 0L
        fun mark(i: Int) { if (perfOn) { val n = System.nanoTime(); perf[i] += n - p0; p0 = n } }
        drawCover(ctx, bg); mark(0)
        drawRays(ctx, t); mark(1)
        val (sx, sy) = shakeOffset(t)
        ctx.save(); ctx.translate(sx, sy)
        drawFrameGlow(ctx, t); mark(2)
        ctx.save(); ctx.translate(boardX, boardY); scene.draw(ctx, t); ctx.restore(); mark(3)
        drawPraise(ctx, t); mark(4)
        ctx.restore()
        drawHud(ctx, t); mark(5)
        drawParty(ctx, t, dt); mark(6)
        drawFlies(ctx, t); mark(7)
        drawShowerBtns(ctx, t); mark(8)
        drawTraining(ctx, t)
    }
    /** Level 1 training: everything but the flowers of the shown match is dimmed (like the garden tutorial), gold rings,
     *  the hand sliding along the swap, and what to do. When a power-up is made: only it stays lit, with a speech
     *  bubble pointing at it (what it does, OK). */
    class Teach(val r: Int, val c: Int, val box: Box, val ok: Box, val done: () -> Unit)
    var teach: Teach? = null
    fun showTeach(kind: String, r: Int, c: Int, title: String, lines: List<String>, done: () -> Unit) {
        lateinit var ok: Box
        val box = Box { bg = "#fff"; radius = 20f; p(14f, 16f, 14f, 16f); gap = 6f; shadow = "0 10px 28px rgba(0,0,0,.35)"; align = "center"
            box { row = true; gap = 10f; align = "center"; self = "center"
                box { width = 44f; height = 44f; img = bitmaps("icons/${if (kind == "combo") "bomb" else kind}.png") }
                txt(title) { font = Css.Font(Css.BALOO, 22f, 800); color = "#5a2e44"; lineH = 26f } }
            for ((i, l) in lines.withIndex()) txt(l) { font = Css.Font(Css.NUNITO, 16f, if (i == 0) 700 else 800); color = if (i == 0) "#8a5e6e" else "#7a3a55"; lineH = 21f; textAlign = "center" }
            ok = add(Cards.btn("OK") { }.also { it.self = "stretch"; it.m(6f, 0f, 0f, 0f) }) }
        teach = Teach(r, c, box, ok, done)
    }
    fun teachTap(px: Float, py: Float): Boolean { val tc = teach ?: return false; if (tc.ok.frame.contains(px, py)) { teach = null; tc.done() }; return true }
    private fun dimExcept(ctx: Ctx, lit: List<IntArray>) {
        val C = art.CELL; val b = scene.game.board; val bx = boardX; val by = boardY; val big = 400f
        val on = lit.map { it[0] * b.cols + it[1] }.toSet()
        ctx.save()
        // one even veil with round holes: separate rectangles left thin lines between them, and square holes lit the board's corners
        val veil = android.graphics.Path(); veil.fillType = android.graphics.Path.FillType.EVEN_ODD; veil.addRect(-big, -big, W + big, H + big, android.graphics.Path.Direction.CW)
        for (r in 0 until b.rows) for (c in 0 until b.cols) if (r * b.cols + c in on) { val x = bx + c * C; val y = by + r * C; veil.addRoundRect(android.graphics.RectF(x + 1.5f, y + 1.5f, x + C - 1.5f, y + C - 1.5f), 10f, 10f, android.graphics.Path.Direction.CW) }
        ctx.fillPath(veil, 0x99280F1E.toInt())
        ctx.strokeStyle = "#ffd23a"; ctx.lineWidth = 3f
        for (cl in lit) { Css.roundRect(ctx, bx + cl[1] * C + 1.5f, by + cl[0] * C + 1.5f, C - 3f, C - 3f, 10f); ctx.stroke() }
        ctx.restore()
    }
    private fun drawTraining(ctx: Ctx, t: Long) {
        val C = art.CELL
        teach?.let { tc ->
            if (tc.r < 0) {   // a tip with no flower to point at: in the middle, everything dimmed
                dimExcept(ctx, emptyList()); val bw = min(W - 32f, 340f); val (_, bh) = tc.box.measure(bw)
                tc.box.place((W - bw) / 2, (H - bh) / 2, bw, bh); tc.box.draw(ctx, t); return }
            dimExcept(ctx, listOf(intArrayOf(tc.r, tc.c)))
            // the bubble: under the power-up if it fits, else above; its tail points at the power-up
            val cx = boardX + (tc.c + .5f) * C; val top = boardY + tc.r * C; val bot = top + C
            val bw = min(W - 32f, 340f); val (_, bh) = tc.box.measure(bw); val below = bot + 18f + bh < H - 10f
            val x = (cx - bw / 2).coerceIn(16f, W - 16f - bw); val y = if (below) bot + 18f else top - 18f - bh
            tc.box.place(x, y, bw, bh)
            val tx = cx.coerceIn(x + 24f, x + bw - 24f)
            ctx.save(); ctx.fillStyle = "#fff"; ctx.beginPath()
            if (below) { ctx.moveTo(tx - 12f, y + 1f); ctx.lineTo(cx, bot + 4f); ctx.lineTo(tx + 12f, y + 1f) } else { ctx.moveTo(tx - 12f, y + bh - 1f); ctx.lineTo(cx, top - 4f); ctx.lineTo(tx + 12f, y + bh - 1f) }
            ctx.closePath(); ctx.fill(); ctx.restore()
            tc.box.draw(ctx, t); return
        }
        val f = scene.forcedHint ?: return; if (scene.hint !== f) return
        dimExcept(ctx, scene.trainLit.ifEmpty { f })
        // the hand slides from the flower to move to its new place
        val k = (((t - scene.hintT) % 1400) / 1400f).let { if (it < .7f) it / .7f else 1f }; val e = k * k * (3 - 2 * k)
        val hx = boardX + (f[0][1] + .5f + (f[1][1] - f[0][1]) * e) * C - 6f; val hy = boardY + (f[0][0] + .5f + (f[1][0] - f[0][0]) * e) * C + C * .15f
        Css.text(ctx, "👆", hx, hy, 52f, Css.Font("system", 44f, 400), "#000", "left", "0 3px 4px rgba(0,0,0,.35)")
        // what to do, in a white box under the board
        val msg = when (scene.trainWhat) { "stripe" -> "Swap to line up 4 flowers: you make a Striped bloom!"; "wrap" -> "Swap to make an L or T shape: you make a Bouquet!"
            "bee" -> "Swap to make a 2×2 square: you make a Busy bee!"; "bomb" -> "Swap to line up 5 flowers: you make a Rainbow flower!"
            else -> if (scene.trainWhat == "use" && scene.game.forcedSwap?.let { s -> s.any { (r, c) -> scene.game.board.grid[r][c]?.type == "bomb" } } == true) "Swap the Rainbow flower with the flower next to it!" else "Now use it: swap to match it!" }
        val tf = Css.Font(Css.BALOO, 19f, 800); val bw = min(W - 32f, Css.measure(msg, tf) + 36f)
        val tb = Box { text = msg; font = tf; color = "#5a2e44"; lineH = 24f; textAlign = "center"; p(12f, 18f, 12f, 18f); bg = "#fff"; radius = 18f; shadow = "0 8px 22px rgba(0,0,0,.3)" }
        val (_, th) = tb.measure(bw); val bTop = boardY - 12f - th; val bBot = boardY + scene.game.board.rows * C + 12f
        tb.place((W - bw) / 2, if (bBot + th < H - 12f || bTop <= 8f) bBot else bTop, bw, th); tb.draw(ctx, t)
    }
}
