package com.alxmobileapps.flowerfever.ui

import android.content.Context
import android.graphics.*
import com.alxmobileapps.flowerfever.game.Fan
import com.alxmobileapps.flowerfever.game.Hive
import com.alxmobileapps.flowerfever.game.Piece
import kotlin.math.*

class FlowerColor(val name: String, val main: String, val light: String, val dark: String)

/**
 * The board art, ported line by line from the current game (index.html: makeFlower, drawStriped, drawWrap, drawBomb,
 * drawBee, drawSoil, hiveSprite, drawBigHive, drawFans, drawSwamp, haloSprite, sparkSprite, mushSprite, drawFrog,
 * drawRock, drawIce, drawPiece, tileLayer, nightFrame, drawChutes, drawPartBadges). The pictures are the same files.
 */
class Art(ctx: Context) {
    companion object {
        val COLORS = listOf(
            FlowerColor("Rose", "#ec3a62", "#ff9ab1", "#a3143a"), FlowerColor("Tulip", "#ff8a1f", "#ffc580", "#b6500a"),
            FlowerColor("Sunflower", "#ffd22e", "#fff3a6", "#c78a00"), FlowerColor("Clover", "#3fbf4f", "#a6f2ab", "#1b7428"),
            FlowerColor("Blue daisy", "#3b8eff", "#acd2ff", "#164fb0"), FlowerColor("Violet", "#a64dff", "#dcb5ff", "#5c16a8"))
        const val FLOWER_PAD = 1.2f
        val CHUTE_COLORS = listOf("#ff4f9a", "#ffb81f", "#2fa8ff", "#a35cff", "#30c97a", "#ff7a2f", "#e8344a", "#19c2c2")
        val HIVE_COLS = listOf(listOf("#ffe68a", "#f6b92c", "#9a6a12"), listOf("#ffc37a", "#f08a22", "#9c4f0c"), listOf("#d8a77c", "#9a5a2c", "#4f2c12"), listOf("#ff9a8a", "#e23a2a", "#7e1410"))
        fun col(i: Int) = COLORS.getOrElse(i) { COLORS[4] }
    }
    private val am = ctx.assets
    private fun img(name: String): Bitmap? = try { am.open("art/$name").use { BitmapFactory.decodeStream(it) } } catch (e: Exception) { null }
    val sprites: Map<String, Bitmap> = (listOf("0", "1", "2", "3", "4", "5", "rainbow")).mapNotNull { k -> img("sprite_src_$k.webp")?.let { k to it } }.toMap()
    val frogImg = listOf(img("frog_img_0.webp"), img("frog_img_1.webp"))
    val frogSheet = img("frog_sheet.webp")
    val mushSheet = img("mush_sheet.webp")
    val baloo800: Typeface = try { Typeface.createFromAsset(am, "fonts/baloo-2-latin-800-normal.ttf") } catch (e: Exception) { Typeface.DEFAULT_BOLD }
    val nunito900: Typeface = try { Typeface.createFromAsset(am, "fonts/nunito-latin-900-normal.ttf") } catch (e: Exception) { Typeface.DEFAULT_BOLD }

    /** CELL in dp and the screen density: the same pair the original uses (CELL css px, DPR) */
    var CELL = 48f; var DPR = 2f
    var reduceMotion = false

    private fun canvasOf(w: Int, h: Int): Pair<Bitmap, Ctx> { val b = Bitmap.createBitmap(max(1, w), max(1, h), Bitmap.Config.ARGB_8888); return b to Ctx(Canvas(b)) }

    // ---------- flowers ----------
    private val boxes = HashMap<String, Rect>()
    private fun spriteBox(ci: String, img: Bitmap): Rect = boxes.getOrPut(ci) {
        val W = img.width; val H = img.height; val px = IntArray(W * H); img.getPixels(px, 0, W, 0, 0, W, H)
        var x0 = W; var y0 = H; var x1 = -1; var y1 = -1
        for (y in 0 until H) for (x in 0 until W) if ((px[y * W + x] ushr 24) > 40) { if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y }
        if (x1 > x0) Rect(x0, y0, x1 + 1, y1 + 1) else Rect(0, 0, W, H)
    }
    fun makeFlower(ci: Int, S: Int): Bitmap {
        val img = sprites[ci.toString()] ?: return canvasOf(S, S).first
        val P = (S * FLOWER_PAD).roundToInt(); val (out, o) = canvasOf(P, P)
        o.shadowColor = "rgba(0,18,22,.5)"; o.shadowBlur = S * .05f; o.shadowOffsetY = S * .035f
        val bb = spriteBox(ci.toString(), img); val side = max(bb.width(), bb.height()); val fit = S * 1f / side
        val dw = bb.width() * fit; val dh = bb.height() * fit
        o.drawImage(img, bb.left, bb.top, bb.width(), bb.height(), (P - dw) / 2, (P - dh) / 2 - S * .015f, dw, dh)
        return out
    }
    private var spriteCache = HashMap<String, Bitmap>(); private var spriteS = -1
    private var stripeCache = HashMap<String, Bitmap>()
    fun sprite(ci: Int): Bitmap {
        val S = max(16, (CELL * DPR).roundToInt())
        if (spriteS != S) { spriteCache = HashMap(); stripeCache = HashMap(); spriteS = S; glowCache = null }
        return spriteCache.getOrPut("$ci:$S") { makeFlower(ci, S) }
    }
    fun stripedSprite(ci: Int, vert: Boolean): Bitmap {
        val base = sprite(ci); val S = base.width; val k = "$ci${if (vert) "v" else "h"}$S"
        stripeCache[k]?.let { return it }
        val (cv, g) = canvasOf(S, S)
        g.drawImage(base, 0, 0)
        g.globalCompositeOperation = "source-atop"
        g.translate(S / 2f, S / 2f); if (vert) g.rotate((PI / 2).toFloat()); g.translate(-S / 2f, -S / 2f)
        for (y in listOf(.5f, .63f)) {
            val y0 = (y - .036f) * S; val h = .072f * S; val gr = g.createLinearGradient(0, y0, 0, y0 + h)
            gr.addColorStop(0, "rgba(255,255,255,.75)"); gr.addColorStop(.2, "#fff"); gr.addColorStop(.8, "#fff"); gr.addColorStop(1, "rgba(255,255,255,.75)")
            g.fillStyle = "rgba(0,0,0,.18)"; g.fillRect(0, y0 + h, S, S * .012f)
            g.fillStyle = gr; g.fillRect(0, y0, S, h)
        }
        stripeCache[k] = cv; return cv
    }
    private fun star4(g: Ctx, sz: Float, k: Float) { g.beginPath(); g.moveTo(0, -sz); g.lineTo(sz * k, 0); g.lineTo(0, sz); g.lineTo(-sz * k, 0); g.closePath(); g.moveTo(-sz, 0); g.lineTo(0, sz * k); g.lineTo(sz, 0); g.lineTo(0, -sz * k); g.fill() }
    fun drawStriped(g: Ctx, p: Piece, t: Float) {
        val c = col(p.color); val pul = .5f + .5f * sin(t / 220)
        g.fillStyle = g.rg(0, 0, .72, 0 to "rgba(255,255,255,1)", .3 to "rgba(255,236,160,.95)", .55 to c.light + "cc", .8 to c.main + "44", 1 to "rgba(255,255,255,0)")
        g.globalAlpha = .8f + .2f * pul; g.circle(0, 0, .72); g.fill(); g.globalAlpha = 1f
        g.drawImage(stripedSprite(p.color, p.type == "stripeV"), -FLOWER_PAD / 2, -FLOWER_PAD / 2, FLOWER_PAD, FLOWER_PAD)
        g.fillStyle = "#fff"
        for (i in 0 until 4) { val a = t / 900 + i * PI.toFloat() / 2; val r = .44f; val sz = .05f + .03f * sin(t / 150 + i * 2)
            g.save(); g.translate(cos(a) * r, sin(a) * r * .9f); star4(g, sz, .3f); g.restore() }
    }
    fun drawWrap(g: Ctx, p: Piece, t: Float) {
        val c = col(p.color)
        val pul = if (p.armed) 1 + .09f * sin(t / 55) else 1 + .035f * sin(t / 260)
        g.scale(pul, pul)
        if (p.armed) { g.fillStyle = g.rg(0, 0, .7, 0 to "rgba(255,255,255,.95)", 1 to "rgba(255,255,255,0)"); g.circle(0, 0, .7); g.fill() }
        g.rrect(-.44, -.44, .88, .88, .22)
        val lg = g.createLinearGradient(0, -.44, 0, .44); lg.addColorStop(0, c.light); lg.addColorStop(1, c.main)
        g.fillStyle = lg; g.fill()
        g.lineWidth = .055f; g.strokeStyle = "rgba(255,255,255,.95)"; g.stroke()
        g.save(); g.rrect(-.44, -.44, .88, .88, .22); g.clip()
        g.fillStyle = "rgba(255,255,255,.35)"; g.fillRect(-.065, -.5, .13, 1); g.fillRect(-.5, -.065, 1, .13)
        g.restore()
        if (p.spinGrow == 0L) { g.save(); g.scale(.74f, .74f); g.drawImage(sprite(p.color), -FLOWER_PAD / 2, -FLOWER_PAD / 2, FLOWER_PAD, FLOWER_PAD); g.restore() }
        g.fillStyle = "rgba(255,255,255,.55)"; g.beginPath(); g.ellipse(-.22, -.27, .13, .06, -.5, 0, TAU); g.fill()
    }
    private var glowCache: Bitmap? = null
    fun rainbowGlow(): Bitmap {
        val S = max(24, (CELL * DPR * 1.6f).roundToInt())
        glowCache?.let { if (it.width == S) return it }
        val (cv, g) = canvasOf(S, S); val rb = sprites["rainbow"]
        g.shadowColor = "rgba(255,196,30,1)"; g.shadowBlur = S * .16f; val o = S * .1875f; val w = S * .625f
        g.drawImage(rb, o, o, w, w); g.drawImage(rb, o, o, w, w)
        g.globalCompositeOperation = "destination-out"; g.shadowBlur = 0f; g.shadowColor = "transparent"; g.drawImage(rb, o, o, w, w)
        glowCache = cv; return cv
    }
    fun drawBomb(g: Ctx, t: Float) {
        val rb = sprites["rainbow"] ?: return
        val pul = .5f + .5f * sin(t / 200)
        g.fillStyle = g.rg(0, 0, .7, 0 to "rgba(255,250,220,1)", .4 to "rgba(255,215,90,.95)", .7 to "rgba(255,180,30,.5)", 1 to "rgba(255,170,20,0)")
        g.globalAlpha = .7f + .3f * pul; g.circle(0, 0, .7); g.fill(); g.globalAlpha = 1f
        g.save(); g.rotate(t / 1100); val sc = .97f + .09f * sin(t / 260); g.scale(sc, sc)
        g.globalAlpha = .75f + .25f * pul; g.drawImage(rainbowGlow(), -.8, -.8, 1.6, 1.6); g.globalAlpha = 1f
        g.drawImage(rb, -.5, -.5, 1, 1); g.restore()
        g.fillStyle = "#fff"
        for (i in 0 until 5) { val a = -t / 800 + i * TAU / 5; val r = .46f; val sz = .045f + .035f * max(0f, sin(t / 120 + i * 1.7f))
            g.save(); g.translate(cos(a) * r, sin(a) * r); star4(g, sz, .28f); g.restore() }
    }
    fun drawBee(g: Ctx, ci: Int, t: Float, flip: Boolean) {
        val c = col(ci)
        if (flip) g.scale(-1f, 1f)
        val flap = .35f + .65f * abs(sin(t / 26))
        g.strokeStyle = "#3a2a24"; g.lineWidth = .022f; g.lineCap = "round"
        for (i in 0 until 3) { val lx = -.08f + i * .12f; val sw = sin(t / 120 + i) * .03f; g.beginPath(); g.moveTo(lx, .26); g.quadraticCurveTo(lx + .02f + sw, .34, lx + .05f + sw, .38); g.stroke() }
        for ((x, r) in listOf(-.02f to -.45f, .12f to .35f)) {
            g.save(); g.translate(x, -.14f); g.rotate(r)
            g.fillStyle = "rgba(255,255,255,.28)"; g.save(); g.scale(1f, 1 - flap * .6f); g.beginPath(); g.ellipse(0, -.1, .12, .18, 0, 0, TAU); g.fill(); g.restore()
            g.scale(1f, flap); g.fillStyle = "rgba(235,248,255,.85)"; g.strokeStyle = "rgba(60,90,130,.55)"; g.lineWidth = .02f
            g.beginPath(); g.ellipse(0, -.1, .11, .17, 0, 0, TAU); g.fill(); g.stroke()
            g.strokeStyle = "rgba(60,90,130,.3)"; g.beginPath(); g.moveTo(0, .02); g.lineTo(0, -.22); g.stroke()
            g.restore()
        }
        g.fillStyle = "#3a2a24"; g.beginPath(); g.moveTo(.36, .04); g.lineTo(.47, .08); g.lineTo(.36, .13); g.fill()
        g.save(); g.beginPath(); g.ellipse(.05, .08, .32, .23, 0, 0, TAU)
        g.fillStyle = g.rg(-.02, -.02, .38, 0 to c.light, .55 to c.main, 1 to c.dark); g.fill(); g.clip()
        g.fillStyle = "rgba(42,26,22,.88)"; g.fillRect(-.06, -.3, .09, .7); g.fillRect(.13, -.3, .09, .7)
        g.fillStyle = g.rg(.05, .3, .4, 0 to "rgba(0,0,0,.35)", 1 to "rgba(0,0,0,0)"); g.fillRect(-.3, -.2, .7, .55)
        g.fillStyle = "rgba(255,255,255,.6)"; g.beginPath(); g.ellipse(-.02, -.07, .13, .05, -.2, 0, TAU); g.fill()
        g.restore()
        g.fillStyle = g.rg2(-.31, -.02, -.27, .04, .16, 0 to "#6b5248", 1 to "#1e1410"); g.circle(-.27, .04, .15); g.fill()
        g.strokeStyle = "#3a2a24"; g.lineWidth = .025f; g.lineCap = "round"
        g.beginPath(); g.moveTo(-.3, -.08); g.quadraticCurveTo(-.36, -.2, -.42, -.24); g.stroke()
        g.beginPath(); g.moveTo(-.22, -.09); g.quadraticCurveTo(-.22, -.22, -.28, -.28); g.stroke()
        g.fillStyle = "#3a2a24"; g.circle(-.42, -.24, .03); g.fill(); g.circle(-.28, -.28, .03); g.fill()
        g.fillStyle = "#fff"; g.circle(-.32, 0, .05); g.fill(); g.fillStyle = "#111"; g.circle(-.335, .005, .025); g.fill()
        g.fillStyle = "rgba(255,140,170,.8)"; g.circle(-.24, .1, .03); g.fill()
    }
    fun drawPiece(g: Ctx, p: Piece, cx: Float, cy: Float, s: Float, t: Float) {
        g.save(); g.translate(cx, cy); g.scale(s * .9f, s * .9f)
        when (p.type) {
            "bomb" -> drawBomb(g, t)
            "bee" -> {
                val a = t / 620 + p.id * 1.7f; val ox = sin(a) * .1f; val oy = sin(2 * a) * .055f - .03f
                g.fillStyle = "rgba(20,50,35,.22)"; g.beginPath(); g.ellipse(ox * .6f, .38, .2f - oy * .4f, .05, 0, 0, TAU); g.fill()
                g.translate(ox, oy); g.rotate(.14f * cos(2 * a))
                drawBee(g, p.color, t + p.id * 97, cos(a) > 0)
            }
            "wrap" -> drawWrap(g, p, t)
            else -> if (p.type == "stripeH" || p.type == "stripeV") drawStriped(g, p, t)
                else g.drawImage(sprite(p.color), -FLOWER_PAD / 2, -FLOWER_PAD / 2, FLOWER_PAD, FLOWER_PAD)
        }
        g.restore()
    }

    // ---------- covers ----------
    fun drawSoil(g: Ctx, type: Char, cracked: Boolean) {
        val hard = type == 'H'
        g.rrect(-.45, -.45, .9, .9, .16)
        g.fillStyle = if (hard) g.rg2(-.15, -.2, 0, 0, .7, 0 to "#8a6240", .6 to "#5e3e24", 1 to "#3e2714") else g.rg2(-.15, -.2, 0, 0, .7, 0 to "#c08a52", .6 to "#94602f", 1 to "#6c4220")
        g.fill(); g.lineWidth = .03f; g.strokeStyle = if (hard) "rgba(30,15,5,.55)" else "rgba(60,30,10,.45)"; g.stroke()
        g.save(); g.rrect(-.45, -.45, .9, .9, .16); g.clip()
        val rnd = mulberry(if (hard) 7 else 3)
        for (i in 0 until 26) { val x = rnd() * .9 - .45; val y = rnd() * .9 - .45; val r = .012 + rnd() * .03; g.fillStyle = if (rnd() < .5) "rgba(40,20,5,.35)" else "rgba(255,225,170,.22)"; g.circle(x, y, r); g.fill() }
        if (hard) for ((x, y, r) in listOf(Triple(-.22f, -.18f, .09f), Triple(.2f, -.05f, .11f), Triple(-.05f, .22f, .1f), Triple(.25f, .27f, .07f), Triple(-.28f, .18f, .06f))) {
            g.fillStyle = g.rg2(x - r * .3f, y - r * .4f, x, y, r * 1.2f, 0 to "#d8d2c8", .6 to "#9c958a", 1 to "#5e5850"); g.circle(x, y, r); g.fill()
        }
        g.fillStyle = "rgba(255,240,210,.18)"; g.fillRect(-.45, -.45, .9, .12)
        if (cracked) { g.strokeStyle = "rgba(255,240,220,.85)"; g.lineWidth = .03f; g.lineJoin = "round"; g.beginPath(); g.moveTo(-.38, -.1); g.lineTo(-.12, .02); g.lineTo(-.02, -.2); g.lineTo(.16, .05); g.lineTo(.4, -.02); g.moveTo(-.02, -.2); g.lineTo(.05, -.42); g.moveTo(.16, .05); g.lineTo(.1, .38); g.stroke() }
        g.restore()
        if (!hard) { g.strokeStyle = "#3f9a3a"; g.lineWidth = .025f; g.lineCap = "round"; g.beginPath(); g.moveTo(.22, -.28); g.quadraticCurveTo(.25, -.36, .3, -.4); g.stroke(); g.fillStyle = "#6cc95a"; g.beginPath(); g.ellipse(.31, -.4, .05, .025, -.6, 0, TAU); g.fill() }
    }
    private val soilCache = HashMap<String, Bitmap>()
    fun soilSprite(type: Char, cracked: Boolean, S: Int): Bitmap = soilCache.getOrPut("$type${if (cracked) 1 else 0}:$S") {
        val (cv, g) = canvasOf(S, S); g.translate(S / 2f, S / 2f); g.scale(S.toFloat(), S.toFloat()); drawSoil(g, type, cracked); cv }
    private val hiveCache = HashMap<String, Bitmap>()
    fun hiveSprite(level0: Int, S: Int): Bitmap {
        val level = level0.coerceIn(0, 3)
        return hiveCache.getOrPut("${level}_$S") {
            val (cv, g) = canvasOf(S, S); val (hi, mid, dark) = HIVE_COLS[level]; val cx = S * .5f
            g.strokeStyle = "#7a4a22"; g.lineCap = "round"; g.lineWidth = S * .07f
            g.beginPath(); g.moveTo(S * .1f, S * .07f); g.quadraticCurveTo(S * .5f, S * .02f, S * .92f, S * .1f); g.stroke()
            g.lineWidth = S * .045f; g.beginPath(); g.moveTo(cx, S * .055f); g.lineTo(cx, S * .17f); g.stroke()
            g.fillStyle = "#5cb848"; g.strokeStyle = "#2f7a26"; g.lineWidth = S * .012f
            for ((x, y, a) in listOf(Triple(S * .14f, S * .04f, -.6f), Triple(S * .2f, S * .1f, .5f))) { g.save(); g.translate(x, y); g.rotate(a); g.beginPath(); g.ellipse(0, 0, S * .07f, S * .03f, 0, 0, TAU); g.fill(); g.stroke(); g.restore() }
            val widths = listOf(.2f, .33f, .41f, .45f, .42f, .33f); val top = S * .15f; val bh = S * .13f
            for (i in widths.indices) {
                val w = S * widths[i]; val y = top + i * bh * .97f
                val gr = g.createLinearGradient(0, y, 0, y + bh); gr.addColorStop(0, hi); gr.addColorStop(.55, mid); gr.addColorStop(1, dark)
                g.fillStyle = gr; g.rrect(cx - w, y, w * 2, bh * 1.04f, bh * .52f); g.fill()
                g.strokeStyle = dark; g.lineWidth = S * .016f; g.stroke()
                g.fillStyle = "rgba(255,255,255,.35)"; g.rrect(cx - w * .7f, y + bh * .14f, w * 1.1f, bh * .2f, bh * .1f); g.fill()
            }
            val dx = cx - S * .12f; val dy = top + bh * 3.55f
            g.fillStyle = "#3a1c06"; g.beginPath(); g.moveTo(dx - S * .085f, dy + S * .2f); g.lineTo(dx - S * .085f, dy + S * .07f); g.ellipse(dx, dy + S * .07f, S * .085f, S * .085f, 0, PI, 0); g.lineTo(dx + S * .085f, dy + S * .2f); g.closePath(); g.fill()
            g.strokeStyle = dark; g.lineWidth = S * .014f; g.stroke()
            cv
        }
    }
    fun drawBigHive(ctx: Ctx, h: Hive, S: Float, sh: Float) {
        val x = h.c * S + sh; val y = h.r * S; val W = S * 2
        val hits = listOf('t', 'r', 'b', 'l').sumOf { h.sides[it] ?: 0 }
        ctx.drawImage(hiveSprite(if (hits >= 7) 3 else if (hits >= 5) 2 else if (hits >= 2) 1 else 0, (W * DPR).roundToInt()), x, y, W, W)
        ctx.save(); ctx.lineCap = "round"
        val seg = linkedMapOf('t' to floatArrayOf(x + S * .2f, y + S * .06f, x + W - S * .2f, y + S * .06f), 'b' to floatArrayOf(x + S * .2f, y + W - S * .06f, x + W - S * .2f, y + W - S * .06f),
            'l' to floatArrayOf(x + S * .06f, y + S * .2f, x + S * .06f, y + W - S * .2f), 'r' to floatArrayOf(x + W - S * .06f, y + S * .2f, x + W - S * .06f, y + W - S * .2f))
        for ((k, v) in seg) {
            val n = h.sides[k] ?: 0
            if (n >= 2) { ctx.strokeStyle = "#e8302a"; ctx.shadowColor = "#ff6a5a"; ctx.shadowBlur = S * .25f; ctx.lineWidth = S * .11f; ctx.setLineDash(floatArrayOf()) }
            else if (n > 0) { ctx.strokeStyle = "#ffb300"; ctx.shadowColor = "#ffd34d"; ctx.shadowBlur = S * .25f; ctx.lineWidth = S * .1f; ctx.setLineDash(floatArrayOf()) }
            else { ctx.strokeStyle = "rgba(255,255,255,.85)"; ctx.shadowBlur = 0f; ctx.lineWidth = S * .05f; ctx.setLineDash(floatArrayOf(S * .06f, S * .1f)) }
            ctx.beginPath(); ctx.moveTo(v[0], v[1]); ctx.lineTo(v[2], v[3]); ctx.stroke()
        }
        ctx.restore()
    }
    /** fans of a level: where the housing sits (the board edge cell) and the row span they push */
    class FanDraw(val fc: Int, val r: Int, val dir: Int, val a: Int?, val b: Int?, var blow: Long = 0)
    fun drawFans(ctx: Ctx, t: Float, S: Float, list: List<FanDraw>) {
        for (f in list) {
            val cy = (f.r + .5f) * S; val hx = if (f.dir == 1) (f.fc + 1) * S - S * .2f else f.fc * S + S * .2f
            val blow = f.blow > 0 && t - f.blow < 600; val sp = t / (if (blow) 60 else 260)
            val span = if (f.a != null && f.b != null) (f.b - f.a + 1) * S else S * 1.2f; val x0 = hx + f.dir * S * .2f
            ctx.save(); ctx.lineCap = "round"
            val band = ctx.createLinearGradient(0, cy - S * .45f, 0, cy + S * .45f)
            band.addColorStop(0, "rgba(255,255,255,0)"); band.addColorStop(.5, "rgba(200,240,255,${if (blow) .45 else .28})"); band.addColorStop(1, "rgba(255,255,255,0)")
            ctx.fillStyle = band; ctx.fillRect(if (f.dir == 1) x0 else x0 - span, cy - S * .45f, span, S * .9f)
            val n = max(5, (span / S * 2.2f).roundToInt()); ctx.shadowColor = "rgba(90,170,220,.9)"; ctx.shadowBlur = S * .12f
            for (i in 0 until n) {
                val ph = ((t / (if (blow) 420 else 1500) + i.toFloat() / n + (i % 3) * .13f) % 1f); val len = S * (.35f + (i % 3) * .15f)
                val sx = x0 + f.dir * ph * span; val yy = cy + sin(i * 2.1f) * S * .3f + sin(t / 300 + i) * S * .04f
                val fade = sin(ph * PI.toFloat())
                ctx.strokeStyle = rgba(255, 255, 255, (if (blow) 1f else .85f) * fade); ctx.lineWidth = max(1.5f, S * (.04f + (i % 2) * .015f))
                ctx.beginPath(); ctx.moveTo(sx, yy); ctx.quadraticCurveTo(sx + f.dir * len * .5f, yy - S * .03f, sx + f.dir * len, yy); ctx.stroke()
            }
            ctx.restore()
            val R = S * .34f
            ctx.fillStyle = "rgba(0,20,25,.3)"; ctx.beginPath(); ctx.arc(hx, cy + 2, R, 0, TAU); ctx.fill()
            val bg = ctx.createRadialGradient(hx - R * .3f, cy - R * .3f, 1, hx, cy, R); bg.addColorStop(0, "#ffffff"); bg.addColorStop(1, "#cfe3ea")
            ctx.fillStyle = bg; ctx.beginPath(); ctx.arc(hx, cy, R, 0, TAU); ctx.fill()
            ctx.strokeStyle = "#5aa0b8"; ctx.lineWidth = max(1.5f, S * .045f); ctx.stroke()
            ctx.save(); ctx.translate(hx, cy); ctx.rotate(sp * f.dir)
            for (k in 0 until 4) { ctx.rotate(TAU / 4); ctx.fillStyle = listOf("#ff7aa8", "#ffc21a", "#5ec8f0", "#7bd65a")[k]; ctx.beginPath(); ctx.ellipse(R * .42f, 0, R * .4f, R * .2f, .35, 0, TAU); ctx.fill() }
            ctx.fillStyle = "#fff"; ctx.beginPath(); ctx.arc(0, 0, R * .16f, 0, TAU); ctx.fill(); ctx.restore()
            ctx.fillStyle = "#3d8aa5"; val ax = hx + f.dir * (R + S * .05f); ctx.beginPath(); ctx.moveTo(ax, cy - S * .07f); ctx.lineTo(ax + f.dir * S * .1f, cy); ctx.lineTo(ax, cy + S * .07f); ctx.fill()
        }
    }
    private val swampCache = HashMap<String, Bitmap>()
    fun swampSprite(hp: Int, S: Int): Bitmap = swampCache.getOrPut("$hp:$S") { val (cv, g) = canvasOf(S, S); g.translate(S / 2f, S / 2f); g.scale(S.toFloat(), S.toFloat()); drawSwamp(g, hp); cv }
    fun drawSwamp(g: Ctx, hp0: Int) {
        val hp = hp0.coerceIn(1, 3).let { if (hp0 == 0) 3 else it }
        g.rrect(-.45, -.45, .9, .9, .18)
        g.fillStyle = when (hp) { 3 -> g.rg2(-.12, -.18, 0, 0, .72, 0 to "#5fa58c", .55 to "#2f6f5c", 1 to "#1d4a3c"); 2 -> g.rg2(-.12, -.18, 0, 0, .72, 0 to "#78a982", .55 to "#4a7a5a", 1 to "#30553d"); else -> g.rg2(-.12, -.18, 0, 0, .72, 0 to "#a0a877", .55 to "#76804e", 1 to "#4f5632") }
        g.fill()
        g.lineWidth = .03f; g.strokeStyle = "rgba(10,40,30,.55)"; g.stroke()
        g.save(); g.clip()
        g.strokeStyle = "rgba(220,255,240,.35)"; g.lineWidth = .025f
        listOf(Triple(-.18f, -.2f, .16f), Triple(.16f, .1f, .12f), Triple(-.12f, .22f, .1f)).forEachIndexed { i, (x, y, rr) -> if (i < hp) { g.beginPath(); g.ellipse(x, y, rr, rr * .45f, 0, 0, TAU); g.stroke() } }
        g.fillStyle = if (hp == 1) "#8fa04a" else "#5dbb4a"; g.beginPath(); g.moveTo(.22, -.08); g.arc(.22, -.08, .15, .35, TAU - .35f); g.closePath(); g.fill()
        g.strokeStyle = "rgba(20,70,20,.6)"; g.lineWidth = .015f; g.beginPath(); g.moveTo(.22, -.08); g.lineTo(.33, -.13); g.stroke()
        g.strokeStyle = "#3e6a2a"; g.lineWidth = .03f; g.lineCap = "round"
        for (q in listOf(floatArrayOf(-.34f, .4f, -.38f, .02f), floatArrayOf(-.27f, .4f, -.24f, .1f))) { g.beginPath(); g.moveTo(q[0], q[1]); g.quadraticCurveTo(q[0] - .02f, (q[1] + q[3]) / 2, q[2], q[3]); g.stroke() }
        g.fillStyle = "#7a4a22"; for ((x, y) in listOf(-.38f to .02f, -.24f to .1f)) { g.beginPath(); g.ellipse(x, y + .05f, .025, .06, 0, 0, TAU); g.fill() }
        if (hp < 3) {
            g.strokeStyle = "rgba(40,30,10,.75)"; g.lineWidth = .028f
            val cr = if (hp == 2) listOf(listOf(-.05f to -.42f, .02f to -.18f, -.06f to .02f)) else listOf(listOf(-.05f to -.42f, .02f to -.18f, -.06f to .02f, .05f to .2f), listOf(.42f to .15f, .2f to .2f, .08f to .36f), listOf(-.42f to -.1f, -.22f to -.04f, -.12f to .1f))
            cr.forEach { pts -> g.beginPath(); pts.forEachIndexed { i, (x, y) -> if (i > 0) g.lineTo(x, y) else g.moveTo(x, y) }; g.stroke() }
        }
        g.restore()
    }
    private val sparkCache = HashMap<String, Bitmap>()
    fun haloSprite(frog: Boolean, rays: Boolean = false): Bitmap = sparkCache.getOrPut("h${if (frog) 1 else 0}${if (rays) "r" else ""}") {
        val N = 256; val (cv, g) = canvasOf(N, N); val a = if (frog) "170,255,110" else "255,238,120"; val b = if (frog) "70,220,40" else "255,190,20"; g.translate(N / 2f, N / 2f)
        if (rays) { for (i in 0 until 8) { g.rotate(TAU / 8); val q = g.createLinearGradient(N * .2f, 0, N * .48f, 0); q.addColorStop(0, "rgba($a,0)"); q.addColorStop(.3, "rgba($a,.9)"); q.addColorStop(1, "rgba($b,0)"); g.fillStyle = q; g.beginPath(); g.moveTo(N * .2f, -N * .035f); g.lineTo(N * .48f, 0); g.lineTo(N * .2f, N * .035f); g.fill() }; return@getOrPut cv }
        val q = g.createRadialGradient(0, 0, 0, 0, 0, N / 2f); q.addColorStop(0, "rgba($a,.12)"); q.addColorStop(.3, "rgba($a,.2)"); q.addColorStop(.43, "rgba(255,255,235,.95)"); q.addColorStop(.5, "rgba($a,.9)"); q.addColorStop(.68, "rgba($b,.45)"); q.addColorStop(1, "rgba($b,0)")
        g.fillStyle = q; g.beginPath(); g.arc(0, 0, N / 2f, 0, TAU); g.fill(); cv
    }
    fun sparkSprite(frog: Boolean): Bitmap = sparkCache.getOrPut(if (frog) "1" else "0") {
        val N = 192; val (cv, g) = canvasOf(N, N); g.translate(N / 2f, N / 2f)
        val (a, b) = if (frog) "150,255,90" to "60,210,30" else "255,236,110" to "255,180,0"; val q = g.createRadialGradient(0, 0, 0, 0, 0, N / 2f)
        q.addColorStop(0, "rgba(255,255,255,1)"); q.addColorStop(.16, "rgba(255,255,240,1)"); q.addColorStop(.3, "rgba($a,.95)"); q.addColorStop(.55, "rgba($b,.45)"); q.addColorStop(1, "rgba($b,0)")
        g.fillStyle = q; g.beginPath(); g.arc(0, 0, N / 2f, 0, TAU); g.fill()
        g.fillStyle = "rgba(255,255,255,.95)"; g.beginPath(); for (i in 0 until 8) { val w = i / 8f * TAU; val l = N * (if (i % 2 == 1) .07f else .47f); g.lineTo(cos(w) * l, sin(w) * l) }; g.closePath(); g.fill()
        cv
    }
    private val mushCache = HashMap<String, Bitmap>()
    fun mushSprite(f: Int, hp: Int, px: Int): Bitmap {
        val id = "$f/$hp/$px"; mushCache[id]?.let { return it }
        val W = (px * 1.4f).roundToInt(); val (cv, g) = canvasOf(W, W); val n = 144; val sheet = mushSheet ?: return cv
        val s = px * .88f; val o = (W - s) / 2
        fun put() = g.drawImage(sheet, f % 5 * n, f / 5 * n, n, n, o, o, s, s)
        g.shadowColor = "rgba(255,214,40,1)"; g.shadowBlur = px * .2f; put(); put(); g.shadowBlur = px * .11f; put(); put(); put(); g.shadowColor = "rgba(255,240,130,.95)"; g.shadowBlur = px * .04f; put(); g.shadowColor = "transparent"; put()
        fun crack(pts: List<Pair<Float, Float>>) { for ((cl, w) in listOf("rgba(255,245,170,.95)" to .075f, "#2a1150" to .036f)) { g.strokeStyle = cl; g.lineWidth = px * w; g.lineCap = "round"; g.lineJoin = "round"; g.beginPath(); pts.forEachIndexed { i, (a, b) -> if (i > 0) g.lineTo(o + a * s, o + b * s) else g.moveTo(o + a * s, o + b * s) }; g.stroke() } }
        if (hp < 3) crack(listOf(.5f to .04f, .44f to .17f, .55f to .27f, .47f to .42f))
        if (hp < 2) { crack(listOf(.2f to .2f, .31f to .27f, .27f to .38f, .37f to .46f)); crack(listOf(.82f to .22f, .71f to .28f, .77f to .4f, .66f to .47f)); crack(listOf(.44f to .66f, .52f to .76f, .46f to .9f)) }
        mushCache[id] = cv; return cv
    }
    fun drawMush(ctx: Ctx, r: Int, c: Int, S: Float, t: Float, sh: Float, hp: Int) {
        val k = ((t / (if (hp == 1) 55 else 95) + (r * 7 + c * 3) * 2) % 24f); val f = if (reduceMotion) 0 else (if (k < 12) k else 24 - k).roundToInt()
        val z = 1 + (if (reduceMotion) 0f else sin(t / (if (hp == 1) 130 else 420) + c) * (if (hp == 1) .035f else .018f))
        val W = S * 1.4f * z; ctx.drawImage(mushSprite(min(12, f), hp, (S * DPR).roundToInt()), (c + .5f) * S + sh - W / 2, (r + .5f) * S - W / 2, W, W)
    }
    private val frogSeq: List<Pair<Int, Int>> = buildList {
        fun up(n: Int) { for (i in 0..16) add((n + i) to (if (i > 0) 60 else 160)); for (i in 15 downTo 0) add((n + i) to (if (i > 0) 60 else 160)) }
        up(0); listOf(17, 18, 19).forEach { add(it to 85) }; up(20); listOf(19, 18, 17).forEach { add(it to 85) }
    }
    private val frogLoop = frogSeq.sumOf { it.second }
    fun frogFrame(ms0: Double): Int { var ms = ((ms0 % frogLoop) + frogLoop) % frogLoop; for ((f, d) in frogSeq) { if (ms < d) return f; ms -= d }; return 0 }
    private val frogBody = HashMap<String, Bitmap>()
    /** [tongueTo]: the x of the bee its tongue is after, or null; [swellT]: when it began to swell, or 0 */
    fun drawFrog(ctx: Ctx, r: Int, c: Int, cols: Int, S: Float, t: Float, sh: Float, tongueTo: Float?, swellT: Long) {
        val k = r * cols + c; val q = tongueTo != null; val px = (S * DPR).roundToInt(); val im = (if (q) frogImg[1] else frogSheet) ?: return
        val f = if (reduceMotion) (if (c < cols / 2f - .5f) 20 else 0) else frogFrame(t * (.86 + (k * 37 % 10) * .028) + k * 1733)
        val id = (if (q) "o" else f.toString()) + "/" + px
        val body = frogBody.getOrPut(id) { val (cv, g) = canvasOf(px, px); val n = 144; if (q) g.drawImage(im, 0, 0, px, px) else g.drawImage(im, f % 8 * n, f / 8 * n, n, n, 0, 0, px, px); cv }
        val sx = if (q) (if (tongueTo!! > c) -1f else 1f) else 1f; val sw = if (swellT > 0) min(1f, (t - swellT) / 420f) else 0f
        val shk = if (sw > 0) sin(t / 18) * S * .04f * sw else 0f; val z = 1 + sw * .35f; val Z = if (q) .96f else 1f
        ctx.save(); ctx.translate((c + .5f) * S + sh + shk, (r + .9f) * S); ctx.scale(sx * z, z)
        ctx.drawImage(body, -S * Z / 2, -S * (if (q) .88f else 1f), S * Z, S * Z); ctx.restore()
    }
    fun drawRock(g: Ctx) {
        g.fillStyle = "rgba(10,30,20,.3)"; g.beginPath(); g.ellipse(0, .34, .4, .09, 0, 0, TAU); g.fill()
        val pts = listOf(-.42f to .12f, -.38f to -.18f, -.16f to -.38f, .14f to -.4f, .38f to -.2f, .43f to .08f, .32f to .3f, -.02f to .36f, -.3f to .31f)
        g.beginPath(); pts.forEachIndexed { i, (x, y) -> val (nx, ny) = pts[(i + 1) % pts.size]; val mx = (x + nx) / 2; val my = (y + ny) / 2; if (i > 0) g.quadraticCurveTo(x, y, mx, my) else g.moveTo(mx, my) }
        g.quadraticCurveTo(pts[0].first, pts[0].second, (pts[0].first + pts[1].first) / 2, (pts[0].second + pts[1].second) / 2); g.closePath()
        g.fillStyle = g.rg2(-.15, -.2, 0, 0, .55, 0 to "#e4ded3", .45 to "#a49d91", 1 to "#5f5951"); g.fill()
        g.strokeStyle = "rgba(40,30,20,.45)"; g.lineWidth = .02f; g.stroke()
        g.strokeStyle = "rgba(50,40,30,.45)"; g.lineWidth = .022f; g.lineCap = "round"
        g.beginPath(); g.moveTo(.05, -.38); g.lineTo(.0, -.18); g.lineTo(.09, -.05); g.stroke()
        g.beginPath(); g.moveTo(-.3, .1); g.lineTo(-.14, .16); g.stroke()
        g.fillStyle = "rgba(255,255,255,.45)"; g.beginPath(); g.ellipse(-.16, -.22, .12, .05, -.5, 0, TAU); g.fill()
        for ((x, y, r) in listOf(Triple(-.3f, -.14f, .06f), Triple(-.22f, -.24f, .05f), Triple(.26f, -.28f, .05f), Triple(.34f, -.18f, .04f), Triple(-.36f, .0f, .04f))) { g.fillStyle = g.rg(x, y, r, 0 to "#9be07c", 1 to "#3f8f3a"); g.circle(x, y, r); g.fill() }
    }
    fun drawIce(g: Ctx, t: Float, nope: Long) {
        val k = if (nope > 0 && t - nope < 300) sin((t - nope) / 25) * .04f * (1 - (t - nope) / 300) else 0f
        g.translate(k, 0f)
        g.rrect(-.47, -.47, .94, .94, .17)
        val lg = g.createLinearGradient(-.47, -.47, .47, .47); lg.addColorStop(0, "rgba(235,250,255,.62)"); lg.addColorStop(.5, "rgba(170,220,250,.38)"); lg.addColorStop(1, "rgba(120,190,240,.55)")
        g.fillStyle = lg; g.fill()
        g.lineWidth = .045f; g.strokeStyle = "rgba(255,255,255,.95)"; g.stroke()
        g.rrect(-.4, -.4, .8, .8, .12); g.lineWidth = .02f; g.strokeStyle = "rgba(110,180,230,.55)"; g.stroke()
        g.save(); g.rrect(-.47, -.47, .94, .94, .17); g.clip()
        g.fillStyle = "rgba(255,255,255,.55)"; g.beginPath(); g.moveTo(-.47, -.12); g.lineTo(-.12, -.47); g.lineTo(.02, -.47); g.lineTo(-.47, .02); g.fill()
        val sh = ((t / 1800) % 1) * 2.4f - 1.2f; g.fillStyle = "rgba(255,255,255,.35)"; g.beginPath(); g.moveTo(sh - .1f, .5); g.lineTo(sh + .4f, -.5); g.lineTo(sh + .5f, -.5); g.lineTo(sh, .5); g.fill()
        g.strokeStyle = "rgba(255,255,255,.75)"; g.lineWidth = .016f; g.lineCap = "round"
        g.beginPath(); g.moveTo(.47, .1); g.lineTo(.26, .18); g.lineTo(.2, .34); g.moveTo(.26, .18); g.lineTo(.12, .14); g.stroke()
        g.restore()
        g.fillStyle = "#fff"; for ((x, y, r) in listOf(Triple(-.36f, .34f, .03f), Triple(.34f, -.36f, .025f), Triple(.38f, .38f, .02f))) { g.circle(x, y, r); g.fill() }
    }

    // ---------- the board backing ----------
    class Tiles(val bmp: Bitmap, val clip: Path, val key: String)
    private var tileCache: Tiles? = null
    /** tileLayer: the board's teal backing that follows its shape, the checker, the grid lines and the rocks */
    fun tileLayer(S: Float, mask: Array<IntArray>, night: Boolean): Tiles {
        val ROWS = mask.size; val COLS = mask[0].size
        val key = "$S/$DPR/$night/" + mask.joinToString("") { it.joinToString("") }
        tileCache?.let { if (it.key == key) return it }
        val (cv, g) = canvasOf((S * COLS * DPR).roundToInt(), (S * ROWS * DPR).roundToInt()); g.scale(DPR, DPR)
        val clip = Path()
        fun on(r: Int, c: Int) = r in 0 until ROWS && c in 0 until COLS && mask[r][c] > 0
        fun cellPath(r: Int, c: Int, inset: Float) {
            val R = S * .26f; val x0 = c * S; val y0 = r * S; val x1 = x0 + S; val y1 = y0 + S
            val u = !on(r - 1, c); val d = !on(r + 1, c); val lf = !on(r, c - 1); val rt = !on(r, c + 1)
            val ix0 = x0 + (if (lf) inset else 0f); val iy0 = y0 + (if (u) inset else 0f); val ix1 = x1 - (if (rt) inset else 0f); val iy1 = y1 - (if (d) inset else 0f)
            val tl = if (u && lf) R else 0f; val tr = if (u && rt) R else 0f; val br = if (d && rt) R else 0f; val bl = if (d && lf) R else 0f
            g.moveTo(ix0 + tl, iy0); g.lineTo(ix1 - tr, iy0); if (tr > 0) g.arcTo(ix1, iy0, ix1, iy0 + tr, tr) else g.lineTo(ix1, iy0)
            g.lineTo(ix1, iy1 - br); if (br > 0) g.arcTo(ix1, iy1, ix1 - br, iy1, br) else g.lineTo(ix1, iy1)
            g.lineTo(ix0 + bl, iy1); if (bl > 0) g.arcTo(ix0, iy1, ix0, iy1 - bl, bl) else g.lineTo(ix0, iy1)
            g.lineTo(ix0, iy0 + tl); if (tl > 0) g.arcTo(ix0, iy0, ix0 + tl, iy0, tl) else g.lineTo(ix0, iy0); g.closePath()
        }
        fun shape(inset: Float) { g.beginPath(); for (r in 0 until ROWS) for (c in 0 until COLS) if (on(r, c)) cellPath(r, c, inset) }
        shape(0f); g.fillStyle = if (night) "#20365C" else "#a8e3dc"; g.fill()
        shape(S * .05f); g.fillStyle = if (night) "#20365C" else "#6fbdb6"; g.fill()
        g.save(); g.translate(0f, -S * .03f); shape(S * .07f); g.restore()
        val bg = g.createLinearGradient(0, 0, 0, S * ROWS); bg.addColorStop(0, "#58b2b0"); bg.addColorStop(1, "#3f9a9b"); g.fillStyle = if (night) Ctx.toStyle("#20365C") else bg; g.fill()
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            if (mask[r][c] == 0) continue
            if (mask[r][c] == 1) clip.addRect(c * S, r * S, (c + 1) * S, (r + 1) * S, Path.Direction.CW)
            val alt = (r + c) % 2; val ins = S * .07f; val x = c * S + (if (on(r, c - 1)) 0f else ins); val y = r * S + (if (on(r - 1, c)) 0f else ins)
            val x2 = (c + 1) * S - (if (on(r, c + 1)) 0f else ins); val y2 = (r + 1) * S - (if (on(r + 1, c)) 0f else ins)
            if (!night) { g.fillStyle = if (alt == 1) "rgba(255,255,255,.16)" else "rgba(255,255,255,.06)"; g.fillRect(x, y, x2 - x, y2 - y) }
            g.strokeStyle = if (night) "#8096CA" else "rgba(255,255,255,.3)"; g.lineWidth = 1f
            if (on(r, c + 1)) { g.beginPath(); g.moveTo((c + 1) * S, y); g.lineTo((c + 1) * S, y2); g.stroke() }
            if (on(r + 1, c)) { g.beginPath(); g.moveTo(x, (r + 1) * S); g.lineTo(x2, (r + 1) * S); g.stroke() }
            if (mask[r][c] == 2) { g.save(); g.translate((c + .5f) * S, (r + .5f) * S); g.scale(S, S); drawRock(g); g.restore() }
        }
        clip.op(clip, Path.Op.UNION)
        return Tiles(cv, clip, key).also { tileCache = it }
    }
    /** nightFrame: the gold outline, warm glow and navy shadow behind a night board (M = 44 dp margin) */
    fun nightFrame(g: Ctx, S: Float, mask: Array<IntArray>) {
        val ROWS = mask.size; val COLS = mask[0].size
        fun on(r: Int, c: Int) = r in 0 until ROWS && c in 0 until COLS && mask[r][c] > 0
        val o = 3f; val path = Path()
        for (r in 0 until ROWS) for (c in 0 until COLS) { if (!on(r, c)) continue
            val u = !on(r - 1, c); val d = !on(r + 1, c); val l = !on(r, c - 1); val t = !on(r, c + 1); val R = S * .26f + o
            val x0 = c * S - (if (l) o else 0f); val y0 = r * S - (if (u) o else 0f); val x1 = (c + 1) * S + (if (t) o else 0f); val y1 = (r + 1) * S + (if (d) o else 0f)
            fun q(a: Boolean, b: Boolean) = if (a && b) R else 0f
            val rad = floatArrayOf(q(u, l), q(u, l), q(u, t), q(u, t), q(d, t), q(d, t), q(d, l), q(d, l))
            path.addRoundRect(RectF(x0, y0, x1, y1), rad, Path.Direction.CW) }
        path.op(path, Path.Op.UNION)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); p.color = Ctx.parseColor("#FFD978")
        p.setShadowLayer(sigR(20f), 0f, 8f, Ctx.parseColor("rgba(6,12,36,.7)")); g.canvas.drawPath(path, p)
        p.setShadowLayer(sigR(16f), 0f, 0f, Ctx.parseColor("rgba(255,217,120,.6)")); g.canvas.drawPath(path, p)
        p.clearShadowLayer(); g.canvas.drawPath(path, p)
    }
    private fun sigR(blur: Float) = max(.01f, (blur / 2f - .5f) / .57735f)

    fun drawChutes(ctx: Ctx, t: Float, S: Float, portals: List<IntArray>) {
        if (portals.isEmpty()) return
        val order = portals.indices.sortedWith(compareBy<Int> { portals[it][1] }.thenBy { portals[it][0] })
        ctx.save()
        order.forEachIndexed { k, i ->
            val (er, ec, nr, nc) = portals[i].toList(); val col = CHUTE_COLORS[k % CHUTE_COLORS.size]
            for ((x, edge, send) in listOf(Triple((ec + .5f) * S, (er + 1) * S.toFloat(), true), Triple((nc + .5f) * S, nr * S, false))) {
                val w = S * .74f; val h = S * .34f; val dir = if (send) 1 else -1; val y0 = edge - dir * S * .04f; val y1 = edge + dir * (h - S * .04f)
                val R = w / 2
                fun shape() { ctx.beginPath(); ctx.moveTo(x - R, y0); val cr = min(R, h * .85f); ctx.lineTo(x - R, y1 - dir * cr)
                    ctx.quadraticCurveTo(x - R, y1, x - R + cr, y1); ctx.lineTo(x + R - cr, y1); ctx.quadraticCurveTo(x + R, y1, x + R, y1 - dir * cr); ctx.lineTo(x + R, y0); ctx.closePath() }
                ctx.save(); ctx.translate(0f, dir * 2f); ctx.fillStyle = "rgba(0,20,25,.3)"; shape(); ctx.fill(); ctx.restore()
                val fr = ctx.createLinearGradient(0, min(y0, y1), 0, max(y0, y1)); fr.addColorStop(0, "#ffffff"); fr.addColorStop(.35, col); fr.addColorStop(1, col)
                ctx.fillStyle = fr; shape(); ctx.fill()
                ctx.strokeStyle = "rgba(0,0,0,.25)"; ctx.lineWidth = max(1f, S * .02f); shape(); ctx.stroke()
                val wy = (y0 + y1) / 2 + dir * h * .06f; val ww = w * .62f; val wh = h * .56f
                ctx.save(); ctx.rrect(x - ww / 2, wy - wh / 2, ww, wh, wh * .5f); ctx.clip()
                val bg = ctx.createRadialGradient(x, wy, 1, x, wy, ww * .6f); bg.addColorStop(0, "#3a1d6e"); bg.addColorStop(1, "#090418")
                ctx.fillStyle = bg; ctx.fillRect(x - ww / 2, wy - wh / 2, ww, wh)
                val spin = t / 700 * (if (send) 1 else -1) + k; val gr = wh * .62f
                for (arm in 0 until 3) for (j in 0 until 14) {
                    val u = j / 13f; val ang = spin + arm * 2.094f + u * 3.2f; val rr = gr * (.08f + u * .92f)
                    val px = x + cos(ang) * rr * 1.25f; val py = wy + sin(ang) * rr * .55f
                    ctx.fillStyle = "hsla(${(arm * 120 + u * 140 + t / 20) % 360},95%,${70 - u * 15}%,${1 - u * .55f})"
                    ctx.beginPath(); ctx.arc(px, py, max(.6f, S * .018f * (1.2f - u * .7f)), 0, TAU); ctx.fill()
                }
                val core = ctx.createRadialGradient(x, wy, 0, x, wy, gr * .35f); core.addColorStop(0, "#fff"); core.addColorStop(1, "rgba(255,255,255,0)")
                ctx.fillStyle = core; ctx.beginPath(); ctx.arc(x, wy, gr * .35f, 0, TAU); ctx.fill()
                ctx.restore()
                ctx.strokeStyle = "rgba(255,255,255,.85)"; ctx.lineWidth = max(1f, S * .02f); ctx.rrect(x - ww / 2, wy - wh / 2, ww, wh, wh * .5f); ctx.stroke()
            }
        }
        ctx.restore()
    }
    fun drawPartBadges(ctx: Ctx, S: Float, regions: List<List<IntArray>>, portals: List<IntArray>) {
        if (regions.size < 2 || portals.isEmpty()) return
        ctx.save()
        for (g in regions) {
            var r0 = 99; var c0 = 99; var r1 = -1; var c1 = -1; g.forEach { (y, x) -> r0 = min(r0, y); c0 = min(c0, x); r1 = max(r1, y); c1 = max(c1, x) }
            ctx.strokeStyle = "rgba(255,255,255,.8)"; ctx.globalAlpha = .85f; ctx.lineWidth = 2.5f
            ctx.rrect(c0 * S + 1.5f, r0 * S + 1.5f, (c1 - c0 + 1) * S - 3, (r1 - r0 + 1) * S - 3, S * .22f); ctx.stroke(); ctx.globalAlpha = 1f
        }
        ctx.restore()
    }
}
