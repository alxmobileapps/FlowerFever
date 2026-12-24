package com.alxmobileapps.flowerfever.ui

import android.content.res.AssetManager
import android.graphics.*
import android.os.Build
import kotlin.math.*

/**
 * The look of the current game's screens (HTML + CSS) on an Android canvas: boxes with CSS backgrounds, rounded
 * corners, borders and box-shadows (outer and inset, blurred like Chrome), text with the game's fonts, text-shadow and
 * -webkit-text-stroke, and SVG icons. Values are written exactly as the browser reports them (getComputedStyle), so
 * each element can be copied 1:1.
 */
object Css {
    // ---------- fonts ----------
    private val faces = HashMap<String, Typeface>()
    lateinit var assets: AssetManager
    fun init(am: AssetManager) { assets = am }
    /** "Baloo 2" (600, 800) and Nunito (700, 900) are the game's fonts; other weights use the nearest file, as the browser does */
    fun face(family: String, weight: Int): Typeface {
        if (family == "mono") return faces.getOrPut("mono") { Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
        if (family.contains("Pacifico", true)) return faces.getOrPut("pacifico") { try { Typeface.createFromAsset(assets, "fonts/pacifico.ttf") } catch (e: Exception) { Typeface.DEFAULT } }
        val f = if (family.contains("Baloo", true)) (if (weight >= 700) "baloo-2-latin-800-normal" else "baloo-2-latin-600-normal") else (if (weight >= 800) "nunito-latin-900-normal" else "nunito-latin-700-normal")
        return faces.getOrPut(f) { try { Typeface.createFromAsset(assets, "fonts/$f.ttf") } catch (e: Exception) { Typeface.DEFAULT_BOLD } }
    }
    const val BALOO = "Baloo 2"; const val NUNITO = "Nunito"

    // ---------- values ----------
    /** an elliptical CSS radial gradient: painted in a unit circle scaled to rx, ry around cx, cy */
    class RadialFill(val g: Ctx.Grad, val cx: Float, val cy: Float, val rx: Float, val ry: Float)
    class Shadow(val inset: Boolean, val dx: Float, val dy: Float, val blur: Float, val spread: Float, val color: Int)
    private val shadowCache = HashMap<String, List<Shadow>>()
    /** a computed box-shadow / text-shadow / drop-shadow list: "rgba(70, 40, 20, 0.12) 0px 4px 14px 0px, ..." */
    fun shadows(s: String?): List<Shadow> {
        if (s == null || s == "none" || s.isBlank()) return emptyList()
        return shadowCache.getOrPut(s) {
            splitTop(s).map { part ->
                val inset = part.contains("inset"); var p = part.replace("inset", "").trim()
                val colM = Regex("(rgba?\\([^)]*\\)|#[0-9a-fA-F]{3,8}|transparent)").find(p)
                val col = colM?.value ?: "rgba(0,0,0,1)"; p = p.replace(col, "").trim()
                val n = p.split(Regex("\\s+")).filter { it.isNotEmpty() }.map { it.removeSuffix("px").toFloatOrNull() ?: 0f }
                Shadow(inset, n.getOrElse(0) { 0f }, n.getOrElse(1) { 0f }, n.getOrElse(2) { 0f }, n.getOrElse(3) { 0f }, Ctx.parseColor(col))
            }
        }
    }
    /** splits on commas that are not inside brackets */
    fun splitTop(s: String): List<String> { val out = ArrayList<String>(); var d = 0; var st = 0; for (i in s.indices) { when (s[i]) { '(' -> d++; ')' -> d--; ',' -> if (d == 0) { out.add(s.substring(st, i).trim()); st = i + 1 } } }; out.add(s.substring(st).trim()); return out.filter { it.isNotEmpty() } }

    /** a CSS background (colour, linear-gradient, radial-gradient(closest-side ...)) as a canvas style for the box x,y,w,h */
    fun background(ctx: Ctx, s: String, x: Float, y: Float, w: Float, h: Float): Any {
        val t = s.trim()
        if (t.startsWith("linear-gradient(") || t.startsWith("repeating-linear-gradient(")) {
            val inner = t.substringAfter("(").removeSuffix(")"); val parts = splitTop(inner)
            var ang = 180.0; var first = 0
            val p0 = parts[0]
            if (p0.endsWith("deg")) { ang = p0.removeSuffix("deg").toDouble(); first = 1 }
            else if (p0.startsWith("to ")) { ang = when (p0) { "to top" -> 0.0; "to right" -> 90.0; "to bottom" -> 180.0; "to left" -> 270.0; "to bottom right" -> 135.0; "to top right" -> 45.0; "to bottom left" -> 225.0; else -> 315.0 }; first = 1 }
            val a = Math.toRadians(ang); val len = (abs(w * sin(a)) + abs(h * cos(a))).toFloat()
            val cx = x + w / 2; val cy = y + h / 2; val dx = (sin(a) * len / 2).toFloat(); val dy = (-cos(a) * len / 2).toFloat()
            val g = ctx.createLinearGradient(cx - dx, cy - dy, cx + dx, cy + dy)
            addStops(g, parts.drop(first), len)
            return g
        }
        if (t.startsWith("radial-gradient(")) {
            val parts = splitTop(t.substringAfter("(").removeSuffix(")"))
            var first = 0; var rx = min(w, h) / 2; var ry = rx; var cx = x + w / 2; var cy = y + h / 2
            val p0 = parts[0]
            if (p0.startsWith("closest-side") || p0.startsWith("circle") || p0.startsWith("ellipse") || p0.contains(" at ") || Regex("^[0-9.]+(%|px)").containsMatchIn(p0)) {
                first = 1
                val size = p0.substringBefore(" at ").trim(); val at = if (p0.contains(" at ")) p0.substringAfter(" at ").trim() else "50% 50%"
                fun len(v: String, ref: Float) = if (v.endsWith("%")) v.dropLast(1).toFloat() / 100f * ref else v.removeSuffix("px").toFloatOrNull() ?: ref / 2
                val ap = at.split(Regex("\\s+")); cx = x + len(ap.getOrElse(0) { "50%" }.replace("center", "50%"), w); cy = y + len(ap.getOrElse(1) { "50%" }.replace("center", "50%"), h)
                when {
                    size.startsWith("closest-side") -> { rx = min(cx - x, x + w - cx); ry = min(cy - y, y + h - cy); if (p0.startsWith("circle")) { rx = min(rx, ry); ry = rx } }
                    size.contains("farthest-corner") || size == "circle" || size == "ellipse" || size.isEmpty() -> { val fx = max(cx - x, x + w - cx); val fy = max(cy - y, y + h - cy); if (size == "circle") { rx = hypot(fx, fy); ry = rx } else { rx = fx * 1.41421f; ry = fy * 1.41421f } }
                    else -> { val sz = size.split(Regex("\\s+")); rx = len(sz[0], w); ry = if (sz.size > 1) len(sz[1], h) else rx }
                }
            } else if (p0.startsWith("circle")) first = 1
            val g = ctx.createRadialGradient(0, 0, 0, 0, 0, 1f); addStops(g, parts.drop(first), max(rx, 1f))
            return RadialFill(g, cx, cy, max(rx, .01f), max(ry, .01f))
        }
        return t
    }
    private fun addStops(g: Ctx.Grad, stops: List<String>, len: Float) {
        val n = stops.size; val pos = FloatArray(n) { Float.NaN }; val cols = ArrayList<String>()
        stops.forEachIndexed { i, s -> val m = Regex("^(rgba?\\([^)]*\\)|#[0-9a-fA-F]{3,8}|transparent|white|black)\\s*(.*)$").find(s.trim())
            val col = m?.groupValues?.get(1) ?: s; val p = m?.groupValues?.get(2)?.trim() ?: ""
            cols.add(col); if (p.isNotEmpty()) pos[i] = if (p.endsWith("%")) p.dropLast(1).toFloat() / 100f else p.removeSuffix("px").toFloat() / len }
        if (pos[0].isNaN()) pos[0] = 0f; if (pos[n - 1].isNaN()) pos[n - 1] = 1f
        var i = 0; while (i < n) { if (pos[i].isNaN()) { var j = i; while (pos[j].isNaN()) j++; for (k in i until j) pos[k] = pos[i - 1] + (pos[j] - pos[i - 1]) * (k - i + 1) / (j - i + 1) }; i++ }
        for (k in 1 until n) if (pos[k] < pos[k - 1]) pos[k] = pos[k - 1]
        for (k in 0 until n) g.addColorStop(pos[k], cols[k])
    }

    // ---------- boxes ----------
    fun roundRect(ctx: Ctx, x: Float, y: Float, w: Float, h: Float, r0: Float) {
        val r = min(r0, min(w, h) / 2).coerceAtLeast(0f)
        if (r <= 0f) { ctx.beginPath(); ctx.rect(x, y, w, h); return }
        ctx.rrect(x, y, w, h, r)
    }
    private fun rrPath(x: Float, y: Float, w: Float, h: Float, r0: Float): Path { val r = min(r0, min(w, h) / 2).coerceAtLeast(0f); return Path().apply { addRoundRect(RectF(x, y, x + w, y + h), r, r, Path.Direction.CW) } }
    private val bmpCache = object : LinkedHashMap<String, Pair<Bitmap, PointF>>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Pair<Bitmap, PointF>>) = size > 160 }

    /**
     * Paints a CSS box: outer shadows, background, border, inset shadows (the browser's order).
     * [radius] in px (50% = pass a big number), [bg] colour or gradient text, [shadow] the computed box-shadow text.
     */
    fun box(ctx: Ctx, x: Float, y: Float, w: Float, h: Float, radius: Float, bg: String?, shadow: String? = null, border: Float = 0f, borderColor: String? = null) {
        val sh = shadows(shadow); val r = min(radius, min(w, h) / 2)
        for (s in sh.reversed()) if (!s.inset) outer(ctx, x, y, w, h, r, s)
        if (bg != null && bg != "none") { val b = background(ctx, bg, x, y, w, h)
            if (b is RadialFill) { ctx.save(); roundRect(ctx, x, y, w, h, r); ctx.clip(); ctx.translate(b.cx, b.cy); ctx.scale(b.rx, b.ry); ctx.fillStyle = b.g; ctx.fillRect((x - b.cx) / b.rx, (y - b.cy) / b.ry, w / b.rx, h / b.ry); ctx.restore() }
            else { roundRect(ctx, x, y, w, h, r); ctx.fillStyle = b; ctx.fill() } }
        if (border > 0f && borderColor != null) { roundRect(ctx, x + border / 2, y + border / 2, w - border, h - border, max(0f, r - border / 2)); ctx.strokeStyle = borderColor; ctx.lineWidth = border; ctx.stroke() }
        if (sh.any { it.inset }) { ctx.save(); roundRect(ctx, x + border, y + border, w - 2 * border, h - 2 * border, max(0f, r - border)); ctx.clip()
            for (s in sh.reversed()) if (s.inset) inset(ctx, x + border, y + border, w - 2 * border, h - 2 * border, max(0f, r - border), s)
            ctx.restore() }
    }
    private fun scaleOf(ctx: Ctx) = ctx.scaleNow
    private fun outer(ctx: Ctx, x: Float, y: Float, w: Float, h: Float, r: Float, s: Shadow) {
        val sx = x - s.spread + s.dx; val sy = y - s.spread + s.dy; val sw = w + 2 * s.spread; val shh = h + 2 * s.spread; val sr = if (r > 0) max(0f, r + s.spread) else 0f
        ctx.save()
        clipOut(ctx, rrPath(x, y, w, h, r))
        if (s.blur <= 0f) { roundRect(ctx, sx, sy, sw, shh, sr); ctx.fillStyle = s.color; ctx.fill() }
        else drawBlurred(ctx, "o|$sr|${s.blur}|${s.color}", sx, sy, sw, shh, s.blur) { c, ox, oy -> c.drawPath(rrPath(ox, oy, sw, shh, sr), Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.color }) }
        ctx.restore()
    }
    private fun inset(ctx: Ctx, x: Float, y: Float, w: Float, h: Float, r: Float, s: Shadow) {
        // a thick frame around the box, with a hole the size of the box (shrunk by spread, moved by the offset), blurred
        val hx = x + s.dx + s.spread; val hy = y + s.dy + s.spread; val hw = w - 2 * s.spread; val hh = h - 2 * s.spread; val hr = max(0f, r - s.spread)
        val pad = s.blur * 2 + abs(s.dx) + abs(s.dy) + 2
        if (s.blur <= 0f) {
            val p = Path(); p.fillType = Path.FillType.EVEN_ODD; p.addRect(x - pad, y - pad, x + w + pad, y + h + pad, Path.Direction.CW); p.addPath(rrPath(hx, hy, hw, hh, hr))
            ctx.fillPath(p, s.color); return
        }
        drawBlurred(ctx, "i|$r|${s.dx}|${s.dy}|${s.spread}|${s.blur}|${s.color}", x - pad, y - pad, w + 2 * pad, h + 2 * pad, s.blur) { c, ox, oy ->
            val p = Path(); p.fillType = Path.FillType.EVEN_ODD; p.addRect(ox, oy, ox + w + 2 * pad, oy + h + 2 * pad, Path.Direction.CW); p.addPath(rrPath(ox + pad + s.dx + s.spread, oy + pad + s.dy + s.spread, hw, hh, hr))
            c.drawPath(p, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = s.color })
        }
    }
    private fun clipOut(ctx: Ctx, p: Path) { if (Build.VERSION.SDK_INT >= 26) ctx.canvas.clipOutPath(p) else @Suppress("DEPRECATION") ctx.canvas.clipPath(p, Region.Op.DIFFERENCE) }
    /** draws a shape (painted in a w x h area from 0,0) blurred like Chrome (sigma = 0.289 * blur + 0.5), at screen resolution, cached */
    fun drawBlurred(ctx: Ctx, key: String, x: Float, y: Float, w: Float, h: Float, blur: Float, paint: (Canvas, Float, Float) -> Unit) {
        // the scale is rounded to steps of about 19%, so a shadow on something that grows or shrinks (a pop-in, the map close-up)
        // is blurred a few times in all instead of on every frame
        val kRaw = scaleOf(ctx); val k0 = if (kRaw > 0f) 2f.pow((ln(kRaw) / ln(2f) * 4f).roundToInt() / 4f) else kRaw
        val sigma0 = (.288675f * blur + .5f) * k0
        // a wide blur looks the same worked out on a smaller picture and stretched back up, and is many times faster
        val ds = if (sigma0 > 6f) 6f / sigma0 else 1f; val k = k0 * ds; val sigma = sigma0 * ds; val m = ceil(sigma * 3).toInt() + 2
        val (bmp, o) = bmpCache.getOrPut("$key|$w|$h|$k0") {
            val b = Bitmap.createBitmap(max(1, ceil(w * k).toInt() + 2 * m), max(1, ceil(h * k).toInt() + 2 * m), Bitmap.Config.ARGB_8888)
            val c = Canvas(b); c.translate(m.toFloat(), m.toFloat()); c.scale(k, k); paint(c, 0f, 0f); Blur.gauss(b, sigma)
            b to PointF(m.toFloat(), m.toFloat())
        }
        ctx.save(); ctx.translate(x, y); ctx.scale(1 / k, 1 / k); ctx.drawImage(bmp, -o.x, -o.y, bmp.width, bmp.height); ctx.restore()
    }

    // ---------- text ----------
    class Font(val family: String, val size: Float, val weight: Int, val letterSpacing: Float = 0f, val italic: Boolean = false)
    fun paintFor(f: Font): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = if (f.family == "system") Typeface.DEFAULT else face(f.family, f.weight); textSize = f.size; if (f.letterSpacing != 0f) letterSpacing = f.letterSpacing / f.size; if (f.italic) textSkewX = -.2f }
    fun measure(text: String, f: Font): Float = paintFor(f).measureText(text)
    /** the baseline of a line of text in a CSS line box of height [lineH] whose top is [top] */
    fun baseline(f: Font, top: Float, lineH: Float): Float { val fm = paintFor(f).fontMetrics; val content = fm.descent - fm.ascent; return top + (lineH - content) / 2 - fm.ascent }
    /**
     * Draws text like the browser: [x] is the left edge (or centre / right with [align]), [top] the line box top,
     * text-shadow list, -webkit-text-stroke (drawn under the fill, as Chrome paints a stroke centred on the outline).
     */
    fun text(ctx: Ctx, s: String, x: Float, top: Float, lineH: Float, f: Font, color: String, align: String = "left", shadow: String? = null, stroke: Float = 0f, strokeColor: String? = null, under: Boolean = false) {
        val y = baseline(f, top, lineH)
        ctx.font(if (f.family == "system") Typeface.DEFAULT else face(f.family, f.weight), f.size); ctx.textAlign = align; ctx.textBaseline = "alphabetic"
        ctx.letterSpacing = f.letterSpacing; ctx.textSkew = if (f.italic) -.2f else 0f
        for (sh in shadows(shadow).reversed()) {
            ctx.save(); ctx.shadowColor = argb(sh.color); ctx.shadowBlur = sh.blur * ctx.scaleNow; ctx.shadowOffsetX = sh.dx * ctx.scaleNow; ctx.shadowOffsetY = sh.dy * ctx.scaleNow
            if (sh.blur <= 0f) { ctx.shadowColor = "transparent"; ctx.fillStyle = argb(sh.color); ctx.fillText(s, x + sh.dx, y + sh.dy); if (stroke > 0) { ctx.strokeStyle = argb(sh.color); ctx.lineWidth = stroke; ctx.strokeText(s, x + sh.dx, y + sh.dy) } }
            else { ctx.fillStyle = argb(sh.color); ctx.translate(-10000f, 0f); ctx.shadowOffsetX = (sh.dx + 10000f) * ctx.scaleNow; ctx.fillText(s, x, y) }
            ctx.restore()
        }
        if (under && stroke > 0f && strokeColor != null) { ctx.strokeStyle = strokeColor; ctx.lineWidth = stroke; ctx.lineJoin = "round"; ctx.strokeText(s, x, y) }   // paint-order: stroke fill
        ctx.fillStyle = color; ctx.fillText(s, x, y)
        if (!under && stroke > 0f && strokeColor != null) { ctx.strokeStyle = strokeColor; ctx.lineWidth = stroke; ctx.lineJoin = "round"; ctx.strokeText(s, x, y) }
        ctx.letterSpacing = 0f; ctx.textSkew = 0f
    }
    fun argb(c: Int) = "rgba(${Color.red(c)},${Color.green(c)},${Color.blue(c)},${Color.alpha(c) / 255f})"

    // ---------- SVG ----------
    /** adds an SVG path ("M3.5 11 12 4l8.5 7") to the canvas path, in the current transform */
    fun svgPath(ctx: Ctx, d: String) {
        val toks = Regex("[MmLlHhVvCcSsQqTtAaZz]|-?(?:\\d+\\.?\\d*|\\.\\d+)(?:[eE][-+]?\\d+)?").findAll(d).map { it.value }.toList()
        var i = 0; var cmd = 'M'; var x = 0f; var y = 0f; var sx = 0f; var sy = 0f; var lcx = 0f; var lcy = 0f; var lastCmd = ' '
        fun num(): Float = toks[i++].toFloat()
        fun isNum() = i < toks.size && toks[i][0].let { it.isDigit() || it == '-' || it == '.' }
        while (i < toks.size) {
            if (!isNum()) { cmd = toks[i++][0] }
            val rel = cmd.isLowerCase()
            when (cmd.uppercaseChar()) {
                'M' -> { var nx = num(); var ny = num(); if (rel) { nx += x; ny += y }; ctx.moveTo(nx, ny); x = nx; y = ny; sx = x; sy = y; cmd = if (rel) 'l' else 'L' }
                'L' -> { var nx = num(); var ny = num(); if (rel) { nx += x; ny += y }; ctx.lineTo(nx, ny); x = nx; y = ny }
                'H' -> { var nx = num(); if (rel) nx += x; ctx.lineTo(nx, y); x = nx }
                'V' -> { var ny = num(); if (rel) ny += y; ctx.lineTo(x, ny); y = ny }
                'C' -> { var a = num(); var b = num(); var c = num(); var e = num(); var nx = num(); var ny = num(); if (rel) { a += x; b += y; c += x; e += y; nx += x; ny += y }; ctx.bezierCurveTo(a, b, c, e, nx, ny); lcx = c; lcy = e; x = nx; y = ny }
                'S' -> { var c = num(); var e = num(); var nx = num(); var ny = num(); if (rel) { c += x; e += y; nx += x; ny += y }
                    val (a, b) = if (lastCmd.uppercaseChar() in "CS") (2 * x - lcx) to (2 * y - lcy) else x to y
                    ctx.bezierCurveTo(a, b, c, e, nx, ny); lcx = c; lcy = e; x = nx; y = ny }
                'Q' -> { var a = num(); var b = num(); var nx = num(); var ny = num(); if (rel) { a += x; b += y; nx += x; ny += y }; ctx.quadraticCurveTo(a, b, nx, ny); lcx = a; lcy = b; x = nx; y = ny }
                'T' -> { var nx = num(); var ny = num(); if (rel) { nx += x; ny += y }
                    val (a, b) = if (lastCmd.uppercaseChar() in "QT") (2 * x - lcx) to (2 * y - lcy) else x to y
                    ctx.quadraticCurveTo(a, b, nx, ny); lcx = a; lcy = b; x = nx; y = ny }
                'A' -> { val rx = num(); val ry = num(); val rot = num(); val large = num() != 0f; val sweep = num() != 0f; var nx = num(); var ny = num(); if (rel) { nx += x; ny += y }
                    arcTo(ctx, x, y, rx, ry, rot, large, sweep, nx, ny); x = nx; y = ny }
                'Z' -> { ctx.closePath(); x = sx; y = sy }
            }
            lastCmd = cmd
        }
    }
    private fun arcTo(ctx: Ctx, x1: Float, y1: Float, rx0: Float, ry0: Float, rotDeg: Float, large: Boolean, sweep: Boolean, x2: Float, y2: Float) {
        if (rx0 == 0f || ry0 == 0f) { ctx.lineTo(x2, y2); return }
        val phi = Math.toRadians(rotDeg.toDouble()); val cp = cos(phi); val sp = sin(phi)
        val dx = (x1 - x2) / 2.0; val dy = (y1 - y2) / 2.0
        val x1p = cp * dx + sp * dy; val y1p = -sp * dx + cp * dy
        var rx = abs(rx0.toDouble()); var ry = abs(ry0.toDouble())
        val lam = x1p * x1p / (rx * rx) + y1p * y1p / (ry * ry); if (lam > 1) { rx *= sqrt(lam); ry *= sqrt(lam) }
        val num = rx * rx * ry * ry - rx * rx * y1p * y1p - ry * ry * x1p * x1p; val den = rx * rx * y1p * y1p + ry * ry * x1p * x1p
        var co = sqrt(max(0.0, num / den)); if (large == sweep) co = -co
        val cxp = co * rx * y1p / ry; val cyp = -co * ry * x1p / rx
        val cx = cp * cxp - sp * cyp + (x1 + x2) / 2.0; val cy = sp * cxp + cp * cyp + (y1 + y2) / 2.0
        fun ang(ux: Double, uy: Double, vx: Double, vy: Double): Double { val a = atan2(ux * vy - uy * vx, ux * vx + uy * vy); return a }
        val t1 = ang(1.0, 0.0, (x1p - cxp) / rx, (y1p - cyp) / ry)
        var dt = ang((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry)
        if (!sweep && dt > 0) dt -= 2 * PI else if (sweep && dt < 0) dt += 2 * PI
        ctx.ellipse(cx, cy, rx, ry, phi, t1, t1 + dt, !sweep)
    }
    /** an icon from SVG markup: list of (path d, fill or null, stroke or null, stroke width) in a viewBox */
    class Shape(val d: String, val fill: String? = null, val stroke: String? = null, val width: Float = 0f, val cap: String = "butt", val join: String = "miter", val opacity: Float = 1f)
    fun icon(ctx: Ctx, shapes: List<Shape>, x: Float, y: Float, w: Float, h: Float, vbW: Float, vbH: Float) {
        ctx.save(); ctx.translate(x, y); ctx.scale(w / vbW, h / vbH)
        for (s in shapes) { ctx.save(); ctx.globalAlpha = ctx.globalAlpha * s.opacity; ctx.beginPath(); svgPath(ctx, s.d)
            if (s.fill != null) { ctx.fillStyle = s.fill; ctx.fill() }
            if (s.stroke != null) { ctx.strokeStyle = s.stroke; ctx.lineWidth = s.width; ctx.lineCap = s.cap; ctx.lineJoin = s.join; ctx.stroke() }
            ctx.restore() }
        ctx.restore()
    }
}

/** Gaussian blur of a picture's pixels (three box blurs), as used for CSS and canvas shadows */
object Blur {
    fun gauss(bm: Bitmap, sigma: Float) {
        if (sigma < .6f) return
        val w = bm.width; val h = bm.height; val px = IntArray(w * h); bm.getPixels(px, 0, w, 0, 0, w, h)
        // blur premultiplied colour (like the browser), so a coloured glow does not darken towards its transparent edge
        val ch = Array(4) { c -> IntArray(w * h) { val v = (px[it] ushr (c * 8)) and 0xFF; if (c == 3) v else v * (px[it] ushr 24) / 255 } }; val t = IntArray(w * h)
        val n = 3; val wIdeal = sqrt(12.0 * sigma * sigma / n + 1); var wl = floor(wIdeal).toInt(); if (wl % 2 == 0) wl--; val wu = wl + 2
        val mm = Math.round((12.0 * sigma * sigma - n * wl * wl - 4 * n * wl - 3 * n) / (-4 * wl - 4)).toInt()
        for (a in ch) for (pass in 0 until n) {
            val r = ((if (pass < mm) wl else wu) - 1) / 2; if (r <= 0) continue; val dv = 2 * r + 1
            for (y in 0 until h) { var sum = 0; val row = y * w; for (x in -r..r) sum += a[row + x.coerceIn(0, w - 1)]
                for (x in 0 until w) { t[row + x] = sum / dv; sum += a[row + (x + r + 1).coerceAtMost(w - 1)] - a[row + (x - r).coerceAtLeast(0)] } }
            for (x in 0 until w) { var sum = 0; for (y in -r..r) sum += t[y.coerceIn(0, h - 1) * w + x]
                for (y in 0 until h) { a[y * w + x] = sum / dv; sum += t[(y + r + 1).coerceAtMost(h - 1) * w + x] - t[(y - r).coerceAtLeast(0) * w + x] } }
        }
        for (i in px.indices) { val a = ch[3][i]; fun un(v: Int) = if (a == 0) 0 else min(255, v * 255 / a)
            px[i] = (a shl 24) or (un(ch[2][i]) shl 16) or (un(ch[1][i]) shl 8) or un(ch[0][i]) }
        bm.setPixels(px, 0, w, 0, 0, w, h)
    }
}
