package com.alxmobileapps.flowerfever.ui

import android.graphics.*
import android.os.Build
import kotlin.math.*

/**
 * The HTML canvas 2D drawing calls on top of an Android Canvas, with the same rules: path points are fixed by the
 * transform at the time they are added, gradients and line widths follow the transform at fill/stroke time, shadows
 * are in screen pixels, and arcs, ellipses and arcTo follow the HTML definitions. This lets the game's drawing code be
 * ported line by line, so the board looks exactly as it does now.
 */
class Ctx(var canvas: Canvas) {
    sealed class Style
    class Solid(val color: Int) : Style()
    class Grad(val linear: Boolean, val x0: Float, val y0: Float, val r0: Float, val x1: Float, val y1: Float, val r1: Float) : Style() {
        val pos = ArrayList<Float>(); val cols = ArrayList<Int>()
        fun addColorStop(p: Number, c: String) { pos.add(p.toFloat()); cols.add(parseColor(c)) }
        fun stop(p: Number, c: String) = apply { addColorStop(p, c) }
        private var shader: Shader? = null
        fun shader(): Shader {
            shader?.let { return it }
            val n = pos.size
            val ps = FloatArray(max(2, n)); val cs = IntArray(max(2, n))
            if (n == 0) { cs[0] = 0; cs[1] = 0; ps[1] = 1f } else if (n == 1) { cs[0] = cols[0]; cs[1] = cols[0]; ps[1] = 1f } else {
                // stable sort by position (HTML keeps the order of equal stops)
                val idx = (0 until n).sortedBy { pos[it] }
                idx.forEachIndexed { i, k -> ps[i] = pos[k].coerceIn(0f, 1f); cs[i] = cols[k] }
            }
            val s = if (linear) LinearGradient(x0, y0, x1, y1, cs, ps, Shader.TileMode.CLAMP)
            else if (Build.VERSION.SDK_INT >= 31 && (x0 != x1 || y0 != y1 || r0 > 0f)) {
                RadialGradient(x0, y0, r0, x1, y1, max(1e-4f, r1), cs.map { Color.pack(it) }.toLongArray(), ps, Shader.TileMode.CLAMP)
            } else RadialGradient(x1, y1, max(1e-4f, r1), cs, ps, Shader.TileMode.CLAMP)
            shader = s; return s
        }
    }

    private class State(
        val m: Matrix, var fill: Style, var stroke: Style, var lineWidth: Float, var cap: Paint.Cap, var join: Paint.Join,
        var alpha: Float, var comp: PorterDuff.Mode?, var shadowColor: Int, var shadowBlur: Float, var sx: Float, var sy: Float,
        var dash: FloatArray?, var font: Typeface, var fontSize: Float, var align: Paint.Align, var baseline: String,
    ) { fun copy() = State(Matrix(m), fill, stroke, lineWidth, cap, join, alpha, comp, shadowColor, shadowBlur, sx, sy, dash, font, fontSize, align, baseline) }

    private var st = State(Matrix(), Solid(Color.BLACK), Solid(Color.BLACK), 1f, Paint.Cap.BUTT, Paint.Join.MITER, 1f, null, 0, 0f, 0f, 0f, null, Typeface.DEFAULT, 10f, Paint.Align.LEFT, "alphabetic")
    private val stack = ArrayList<State>()
    private val path = Path()            // in device space
    private var hasPt = false; private var cx = 0f; private var cy = 0f; private var sx0 = 0f; private var sy0 = 0f   // current and contour start, device space
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pts = FloatArray(8)
    private val inv = Matrix(); private val tmp = Path(); private val rf = RectF(); private val rs = Rect()

    fun reset(c: Canvas) { canvas = c; stack.clear(); st = State(Matrix(), Solid(Color.BLACK), Solid(Color.BLACK), 1f, Paint.Cap.BUTT, Paint.Join.MITER, 1f, null, 0, 0f, 0f, 0f, null, Typeface.DEFAULT, 10f, Paint.Align.LEFT, "alphabetic"); canvas.setMatrix(st.m); path.rewind(); hasPt = false }

    // ---------- state ----------
    var fillStyle: Any get() = st.fill; set(v) { st.fill = toStyle(v) }
    var strokeStyle: Any get() = st.stroke; set(v) { st.stroke = toStyle(v) }
    var lineWidth: Float get() = st.lineWidth; set(v) { if (v > 0 && v.isFinite()) st.lineWidth = v }
    var lineCap: String get() = ""; set(v) { st.cap = when (v) { "round" -> Paint.Cap.ROUND; "square" -> Paint.Cap.SQUARE; else -> Paint.Cap.BUTT } }
    var lineJoin: String get() = ""; set(v) { st.join = when (v) { "round" -> Paint.Join.ROUND; "bevel" -> Paint.Join.BEVEL; else -> Paint.Join.MITER } }
    var globalAlpha: Float get() = st.alpha; set(v) { if (v.isFinite()) st.alpha = v.coerceIn(0f, 1f) }
    var globalCompositeOperation: String get() = ""; set(v) { st.comp = when (v) { "source-atop" -> PorterDuff.Mode.SRC_ATOP; "destination-out" -> PorterDuff.Mode.DST_OUT; "destination-in" -> PorterDuff.Mode.DST_IN; "lighter" -> PorterDuff.Mode.ADD; else -> null } }
    var shadowColor: String get() = ""; set(v) { st.shadowColor = parseColor(v) }
    var shadowBlur: Float get() = st.shadowBlur; set(v) { st.shadowBlur = v }
    var shadowOffsetX: Float get() = st.sx; set(v) { st.sx = v }
    var shadowOffsetY: Float get() = st.sy; set(v) { st.sy = v }
    var textAlign: String get() = ""; set(v) { st.align = when (v) { "center" -> Paint.Align.CENTER; "right", "end" -> Paint.Align.RIGHT; else -> Paint.Align.LEFT } }
    var textBaseline: String get() = st.baseline; set(v) { st.baseline = v }
    fun font(face: Typeface, px: Float) { st.font = face; st.fontSize = px }
    /** CSS letter-spacing in px */
    var letterSpacing = 0f
    /** synthetic italic (the browser slants a font that has no italic) */
    var textSkew = 0f
    fun setLineDash(d: FloatArray) { st.dash = if (d.isEmpty()) null else d }
    var lineDashOffset = 0f

    fun save() { stack.add(st.copy()); canvas.save() }
    fun restore() { if (stack.isEmpty()) return; st = stack.removeAt(stack.size - 1); canvas.restore(); canvas.setMatrix(st.m) }
    fun translate(x: Float, y: Float) { st.m.preTranslate(x, y); canvas.setMatrix(st.m) }
    fun scale(x: Float, y: Float) { st.m.preScale(x, y); canvas.setMatrix(st.m) }
    fun translate(x: Double, y: Double) = translate(x.toFloat(), y.toFloat())
    fun rotate(a: Double) = rotate(a.toFloat())
    fun rotate(a: Float) { st.m.preRotate(Math.toDegrees(a.toDouble()).toFloat()); canvas.setMatrix(st.m) }
    fun setTransform(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) { st.m.setValues(floatArrayOf(a, c, e, b, d, f, 0f, 0f, 1f)); canvas.setMatrix(st.m) }
    fun transform(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) { val t = Matrix(); t.setValues(floatArrayOf(a, c, e, b, d, f, 0f, 0f, 1f)); st.m.preConcat(t); canvas.setMatrix(st.m) }
    val scaleNow: Float get() { val v = FloatArray(9); st.m.getValues(v); return sqrt(abs(v[0] * v[4] - v[1] * v[3])).takeIf { it > 0 } ?: 1f }

    // ---------- gradients ----------
    fun createLinearGradient(x0: Number, y0: Number, x1: Number, y1: Number) = Grad(true, x0.toFloat(), y0.toFloat(), 0f, x1.toFloat(), y1.toFloat(), 0f)
    fun createRadialGradient(x0: Number, y0: Number, r0: Number, x1: Number, y1: Number, r1: Number) = Grad(false, x0.toFloat(), y0.toFloat(), r0.toFloat(), x1.toFloat(), y1.toFloat(), r1.toFloat())

    // ---------- paths ----------
    private fun map(x: Float, y: Float): Boolean { pts[0] = x; pts[1] = y; st.m.mapPoints(pts, 0, pts, 0, 1); return pts[0].isFinite() && pts[1].isFinite() }
    fun beginPath() { path.rewind(); hasPt = false }
    fun moveTo(x: Number, y: Number) { if (!map(x.toFloat(), y.toFloat())) return; path.moveTo(pts[0], pts[1]); cx = pts[0]; cy = pts[1]; sx0 = cx; sy0 = cy; hasPt = true }
    fun lineTo(x: Number, y: Number) { if (!hasPt) { moveTo(x, y); return }; if (!map(x.toFloat(), y.toFloat())) return; path.lineTo(pts[0], pts[1]); cx = pts[0]; cy = pts[1] }
    fun closePath() { if (hasPt) { path.close(); cx = sx0; cy = sy0 } }
    fun quadraticCurveTo(qx: Number, qy: Number, x: Number, y: Number) {
        if (!hasPt) moveTo(qx, qy)
        pts[0] = qx.toFloat(); pts[1] = qy.toFloat(); pts[2] = x.toFloat(); pts[3] = y.toFloat(); st.m.mapPoints(pts, 0, pts, 0, 2)
        path.quadTo(pts[0], pts[1], pts[2], pts[3]); cx = pts[2]; cy = pts[3]
    }
    fun bezierCurveTo(ax: Number, ay: Number, bx: Number, by: Number, x: Number, y: Number) {
        if (!hasPt) moveTo(ax, ay)
        pts[0] = ax.toFloat(); pts[1] = ay.toFloat(); pts[2] = bx.toFloat(); pts[3] = by.toFloat(); pts[4] = x.toFloat(); pts[5] = y.toFloat(); st.m.mapPoints(pts, 0, pts, 0, 3)
        path.cubicTo(pts[0], pts[1], pts[2], pts[3], pts[4], pts[5]); cx = pts[4]; cy = pts[5]
    }
    fun rect(x: Number, y: Number, w: Number, h: Number) { val X = x.toFloat(); val Y = y.toFloat(); val W = w.toFloat(); val H = h.toFloat(); moveTo(X, Y); lineTo(X + W, Y); lineTo(X + W, Y + H); lineTo(X, Y + H); closePath() }
    fun arc(x: Number, y: Number, r: Number, a0: Number, a1: Number, ccw: Boolean = false) = ellipse(x, y, r, r, 0, a0, a1, ccw)
    /** HTML ellipse(): a line from the current point to the start, then the arc as cubic curves */
    fun ellipse(x0: Number, y0: Number, rx0: Number, ry0: Number, rot0: Number, s0: Number, e0: Number, ccw: Boolean = false) {
        val x = x0.toDouble(); val y = y0.toDouble(); val rx = abs(rx0.toDouble()); val ry = abs(ry0.toDouble()); val rot = rot0.toDouble()
        val s = s0.toDouble(); val e = e0.toDouble(); if (!(x.isFinite() && y.isFinite() && rx.isFinite() && ry.isFinite() && s.isFinite() && e.isFinite())) return
        val TAU = PI * 2
        var sweep = if (!ccw) { if (e - s >= TAU) TAU else { var d = (e - s) % TAU; if (d < 0) d += TAU; d } } else { if (s - e >= TAU) -TAU else { var d = (s - e) % TAU; if (d < 0) d += TAU; -d } }
        val cr = cos(rot); val sr = sin(rot)
        fun px(t: Double) = (x + rx * cos(t) * cr - ry * sin(t) * sr).toFloat()
        fun py(t: Double) = (y + rx * cos(t) * sr + ry * sin(t) * cr).toFloat()
        if (hasPt) lineTo(px(s), py(s)) else moveTo(px(s), py(s))
        if (sweep == 0.0) return
        val n = ceil(abs(sweep) / (PI / 2) - 1e-9).toInt().coerceAtLeast(1); val step = sweep / n
        val k = 4.0 / 3.0 * tan(step / 4)
        var t = s
        repeat(n) {
            val t2 = t + step
            val c1x = cos(t) - k * sin(t); val c1y = sin(t) + k * cos(t)
            val c2x = cos(t2) + k * sin(t2); val c2y = sin(t2) - k * cos(t2)
            fun ex(ux: Double, uy: Double) = (x + rx * ux * cr - ry * uy * sr).toFloat()
            fun ey(ux: Double, uy: Double) = (y + rx * ux * sr + ry * uy * cr).toFloat()
            bezierCurveTo(ex(c1x, c1y), ey(c1x, c1y), ex(c2x, c2y), ey(c2x, c2y), px(t2), py(t2))
            t = t2
        }
    }
    /** HTML arcTo(): in local space, from the current point */
    fun arcTo(x1n: Number, y1n: Number, x2n: Number, y2n: Number, rn: Number) {
        val x1 = x1n.toDouble(); val y1 = y1n.toDouble(); val x2 = x2n.toDouble(); val y2 = y2n.toDouble(); val r = rn.toDouble()
        if (!hasPt) { moveTo(x1, y1); return }
        // the current point back in local space
        st.m.invert(inv); pts[0] = cx; pts[1] = cy; inv.mapPoints(pts, 0, pts, 0, 1); val x0 = pts[0].toDouble(); val y0 = pts[1].toDouble()
        val ax = x0 - x1; val ay = y0 - y1; val bx = x2 - x1; val by = y2 - y1
        val la = hypot(ax, ay); val lb = hypot(bx, by)
        if (r == 0.0 || la < 1e-9 || lb < 1e-9) { lineTo(x1, y1); return }
        val cosA = (ax * bx + ay * by) / (la * lb); val ang = acos(cosA.coerceIn(-1.0, 1.0))
        if (ang < 1e-6 || abs(ang - PI) < 1e-6) { lineTo(x1, y1); return }
        val d = r / tan(ang / 2)
        val t1x = x1 + ax / la * d; val t1y = y1 + ay / la * d; val t2x = x1 + bx / lb * d; val t2y = y1 + by / lb * d
        // centre: along the bisector
        val bisx = ax / la + bx / lb; val bisy = ay / la + by / lb; val bl = hypot(bisx, bisy); val dc = r / sin(ang / 2)
        val ccx = x1 + bisx / bl * dc; val ccy = y1 + bisy / bl * dc
        val a0 = atan2(t1y - ccy, t1x - ccx); val a1 = atan2(t2y - ccy, t2x - ccx)
        val cross = ax * by - ay * bx
        ellipse(ccx, ccy, r, r, 0, a0, a1, cross > 0)
    }

    private fun localPath(): Path { tmp.set(path); st.m.invert(inv); tmp.transform(inv); return tmp }
    private fun prep(style: Style, stroke: Boolean) {
        paint.reset(); paint.isAntiAlias = true; paint.isFilterBitmap = true
        when (style) { is Solid -> { paint.color = style.color }; is Grad -> { paint.color = Color.BLACK; paint.shader = style.shader() } }
        paint.alpha = ((if (style is Solid) Color.alpha(style.color) else 255) * st.alpha).roundToInt().coerceIn(0, 255)
        if (stroke) { paint.style = Paint.Style.STROKE; paint.strokeWidth = st.lineWidth; paint.strokeCap = st.cap; paint.strokeJoin = st.join; st.dash?.let { paint.pathEffect = DashPathEffect(if (it.size % 2 == 1) it + it else it, lineDashOffset) } }
        else paint.style = Paint.Style.FILL
        st.comp?.let { paint.xfermode = PorterDuffXfermode(it) }
        shadow()
    }
    private fun shadow() {
        if (Color.alpha(st.shadowColor) == 0 || (st.shadowBlur <= 0f && st.sx == 0f && st.sy == 0f)) return
        val k = scaleNow   // HTML shadows are in screen pixels; Android's follow the transform
        // Chrome turns shadowBlur b into a blur radius of b/2 (sigma = 0.577 * b/2 + 0.5), the same radius Android takes
        paint.setShadowLayer(max(.01f, st.shadowBlur / 2f / k), st.sx / k, st.sy / k, st.shadowColor)
    }
    fun fill() { if (path.isEmpty) return; prep(st.fill, false); canvas.drawPath(localPath(), paint) }
    fun stroke() { if (path.isEmpty) return; prep(st.stroke, true); canvas.drawPath(localPath(), paint) }
    fun clip() { canvas.clipPath(localPath()) }
    fun clip(p: Path) { canvas.clipPath(p) }
    /** fills an Android path given in local coordinates */
    fun fillPath(p: Path, color: Int) { paint.reset(); paint.isAntiAlias = true; paint.color = color; paint.alpha = (Color.alpha(color) * st.alpha).roundToInt(); canvas.drawPath(p, paint) }
    fun fillRect(x: Number, y: Number, w: Number, h: Number) { prep(st.fill, false); canvas.drawRect(x.toFloat(), y.toFloat(), x.toFloat() + w.toFloat(), y.toFloat() + h.toFloat(), paint) }
    fun strokeRect(x: Number, y: Number, w: Number, h: Number) { prep(st.stroke, true); canvas.drawRect(x.toFloat(), y.toFloat(), x.toFloat() + w.toFloat(), y.toFloat() + h.toFloat(), paint) }
    fun clearRect(x: Number, y: Number, w: Number, h: Number) { paint.reset(); paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR); canvas.drawRect(x.toFloat(), y.toFloat(), x.toFloat() + w.toFloat(), y.toFloat() + h.toFloat(), paint) }

    private fun imgPaint() { paint.reset(); paint.isAntiAlias = true; paint.isFilterBitmap = true; paint.alpha = (st.alpha * 255).roundToInt(); st.comp?.let { paint.xfermode = PorterDuffXfermode(it) } ; filter?.let { paint.colorFilter = it } }
    private val shPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    /** blurred image shadows already made, by picture + size + blur + colour + mirror. Making one costs a new bitmap and a
     *  software blur, and the garden draws the house and every visitor with a shadow each frame (Dec 27: laggy gardens). */
    private val shCache = object : LinkedHashMap<String, Bitmap>(96, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Bitmap>?) = size > 96 }
    /**
     * HTML image shadows: the picture's own outline in the shadow colour, blurred like Chrome (sigma = 0.577 * b/2 + 0.5,
     * in screen pixels) and offset in screen pixels. Done in software so it looks the same on every phone.
     */
    private fun imgShadow(b: Bitmap, src: Rect?, dst: RectF) {
        if (Color.alpha(st.shadowColor) == 0 || (st.shadowBlur <= 0f && st.sx == 0f && st.sy == 0f)) return
        val dev = RectF(dst); st.m.mapRect(dev)
        val sigma = if (st.shadowBlur > 0f) .57735f * st.shadowBlur / 2f + .5f else 0f
        val m = ceil(sigma * 3).toInt() + 2
        val w = ceil(dev.width()).toInt() + 2 * m; val h = ceil(dev.height()).toInt() + 2 * m
        if (w <= 0 || h <= 0 || w * h > 16_000_000) return
        // mirrored pictures (a visitor walking the other way) get a mirrored shadow
        val v = floatArrayOf(1f, 0f, 0f, 0f); st.m.mapVectors(v); val flip = v[0] < 0f
        val key = "${System.identityHashCode(b)}:${src?.flattenToString()}:$w:$h:$flip:${(sigma * 10).roundToInt()}:${st.shadowColor or (0xFF shl 24)}"
        val off = (if (shadowCacheOn) shCache[key] else null) ?: run {
            val o = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888); val oc = Canvas(o)
            shPaint.reset(); shPaint.isAntiAlias = true; shPaint.isFilterBitmap = true
            shPaint.colorFilter = PorterDuffColorFilter(st.shadowColor or (0xFF shl 24), PorterDuff.Mode.SRC_IN)
            val r = RectF(m.toFloat(), m.toFloat(), m + dev.width(), m + dev.height())
            if (flip) { oc.save(); oc.scale(-1f, 1f, w / 2f, h / 2f) }
            oc.drawBitmap(b, src, r, shPaint); if (flip) oc.restore()
            if (sigma > .6f) blurAlpha(o, sigma)
            shCache[key] = o; o }
        shPaint.reset(); shPaint.isFilterBitmap = true
        shPaint.alpha = (Color.alpha(st.shadowColor) * st.alpha).roundToInt().coerceIn(0, 255)
        st.comp?.let { shPaint.xfermode = PorterDuffXfermode(it) }
        canvas.save(); canvas.setMatrix(Matrix())
        canvas.drawBitmap(off, floor(dev.left) - m + st.sx, floor(dev.top) - m + st.sy, shPaint)
        canvas.restore(); canvas.setMatrix(st.m)
    }
    /** a Gaussian blur of the picture (three box blurs, each pass horizontal then vertical) */
    private fun blurAlpha(bm: Bitmap, sigma: Float) {
        val w = bm.width; val h = bm.height; val px = IntArray(w * h); bm.getPixels(px, 0, w, 0, 0, w, h)
        val col = px.firstOrNull { (it ushr 24) != 0 }?.and(0xFFFFFF) ?: 0
        var a = IntArray(w * h) { px[it] ushr 24 }; var t = IntArray(w * h)
        // box sizes for 3 passes (Kovesi)
        val n = 3; val wIdeal = sqrt(12.0 * sigma * sigma / n + 1); var wl = floor(wIdeal).toInt(); if (wl % 2 == 0) wl--; val wu = wl + 2
        val mIdeal = (12.0 * sigma * sigma - n * wl * wl - 4 * n * wl - 3 * n) / (-4 * wl - 4); val mm = Math.round(mIdeal).toInt()
        for (i in 0 until n) {
            val r = ((if (i < mm) wl else wu) - 1) / 2; if (r <= 0) continue
            val dv = 2 * r + 1
            for (y in 0 until h) { var sum = 0; val row = y * w
                for (x in -r..r) sum += a[row + x.coerceIn(0, w - 1)]
                for (x in 0 until w) { t[row + x] = sum / dv; sum += a[row + (x + r + 1).coerceAtMost(w - 1)] - a[row + (x - r).coerceAtLeast(0)] } }
            for (x in 0 until w) { var sum = 0
                for (y in -r..r) sum += t[y.coerceIn(0, h - 1) * w + x]
                for (y in 0 until h) { a[y * w + x] = sum / dv; sum += t[(y + r + 1).coerceAtMost(h - 1) * w + x] - t[(y - r).coerceAtLeast(0) * w + x] } }
        }
        for (i in px.indices) px[i] = (a[i] shl 24) or col
        bm.setPixels(px, 0, w, 0, 0, w, h)
    }
    /** CSS filter on images: grayscale(g) brightness(br), or null */
    var filter: android.graphics.ColorMatrixColorFilter? = null
    fun cssFilter(gray: Float, bright: Float) { val m = android.graphics.ColorMatrix(); m.setSaturation(1 - gray); m.postConcat(android.graphics.ColorMatrix().apply { setScale(bright, bright, bright, 1f) }); filter = android.graphics.ColorMatrixColorFilter(m) }
    fun drawImage(b: Bitmap?, x: Number, y: Number) { if (b == null) return; drawImage(b, x, y, b.width, b.height) }
    fun drawImage(b: Bitmap?, x: Number, y: Number, w: Number, h: Number) {
        if (b == null || b.width == 0) return; rf.set(x.toFloat(), y.toFloat(), x.toFloat() + w.toFloat(), y.toFloat() + h.toFloat())
        imgShadow(b, null, rf); imgPaint(); canvas.drawBitmap(b, null, rf, paint)
    }
    fun drawImage(b: Bitmap?, sx: Number, sy: Number, sw: Number, sh: Number, x: Number, y: Number, w: Number, h: Number) {
        if (b == null || b.width == 0) return
        rs.set(sx.toFloat().roundToInt(), sy.toFloat().roundToInt(), (sx.toFloat() + sw.toFloat()).roundToInt(), (sy.toFloat() + sh.toFloat()).roundToInt())
        rf.set(x.toFloat(), y.toFloat(), x.toFloat() + w.toFloat(), y.toFloat() + h.toFloat()); imgShadow(b, rs, rf); imgPaint(); canvas.drawBitmap(b, rs, rf, paint)
    }

    // ---------- text ----------
    private fun textPaint(style: Style, stroke: Boolean) { prep(style, stroke); paint.typeface = st.font; paint.textSize = st.fontSize; paint.textAlign = st.align; paint.letterSpacing = letterSpacing / st.fontSize; paint.textSkewX = textSkew }
    private fun baseY(y: Float): Float { val fm = paint.fontMetrics; return when (st.baseline) { "middle" -> y - (fm.ascent + fm.descent) / 2f; "top", "hanging" -> y - fm.ascent; "bottom", "ideographic" -> y - fm.descent; else -> y } }
    fun fillText(s: String, x: Number, y: Number) { textPaint(st.fill, false); canvas.drawText(s, x.toFloat(), baseY(y.toFloat()), paint) }
    fun strokeText(s: String, x: Number, y: Number) { textPaint(st.stroke, true); canvas.drawText(s, x.toFloat(), baseY(y.toFloat()), paint) }
    fun measureText(s: String): Float { paint.reset(); paint.typeface = st.font; paint.textSize = st.fontSize; paint.letterSpacing = letterSpacing / st.fontSize; paint.textSkewX = textSkew; return paint.measureText(s) }

    companion object {
        /** tests switch the image-shadow cache off to measure the old way */
        var shadowCacheOn = true
        private val cache = HashMap<String, Int>()
        fun toStyle(v: Any): Style = when (v) { is Style -> v; is String -> Solid(parseColor(v)); is Int -> Solid(v); else -> Solid(Color.BLACK) }
        /** CSS colours: #rgb #rgba #rrggbb #rrggbbaa rgb() rgba() hsl() hsla() and names used by the game */
        fun parseColor(s0: String): Int {
            cache[s0]?.let { return it }
            val s = s0.trim().lowercase()
            val c: Int = try {
                when {
                    s.startsWith("#") -> { val h = s.substring(1)
                        when (h.length) {
                            3 -> Color.rgb(h[0].digitToInt(16) * 17, h[1].digitToInt(16) * 17, h[2].digitToInt(16) * 17)
                            4 -> Color.argb(h[3].digitToInt(16) * 17, h[0].digitToInt(16) * 17, h[1].digitToInt(16) * 17, h[2].digitToInt(16) * 17)
                            6 -> (0xFF000000 or h.toLong(16)).toInt()
                            8 -> { val v = h.toLong(16); Color.argb((v and 0xFF).toInt(), ((v shr 24) and 0xFF).toInt(), ((v shr 16) and 0xFF).toInt(), ((v shr 8) and 0xFF).toInt()) }
                            else -> Color.BLACK } }
                    s.startsWith("rgb") -> { val n = s.substringAfter("(").substringBefore(")").split(",", " ", "/").filter { it.isNotBlank() }.map { it.trim() }
                        fun ch(t: String) = if (t.endsWith("%")) (t.dropLast(1).toFloat() * 2.55f).roundToInt() else t.toFloat().roundToInt()
                        val a = if (n.size > 3) (if (n[3].endsWith("%")) n[3].dropLast(1).toFloat() / 100f else n[3].toFloat()) else 1f
                        Color.argb((a.coerceIn(0f, 1f) * 255).roundToInt(), ch(n[0]).coerceIn(0, 255), ch(n[1]).coerceIn(0, 255), ch(n[2]).coerceIn(0, 255)) }
                    s.startsWith("hsl") -> { val n = s.substringAfter("(").substringBefore(")").split(",").map { it.trim() }
                        val hh = ((n[0].toFloat() % 360f) + 360f) % 360f; val ss = n[1].removeSuffix("%").toFloat() / 100f; val ll = n[2].removeSuffix("%").toFloat() / 100f
                        val a = if (n.size > 3) n[3].toFloat() else 1f
                        val col = Color.HSVToColor(floatArrayOf(hh, if (ll + ss * min(ll, 1 - ll) == 0f) 0f else 2 * (1 - ll / (ll + ss * min(ll, 1 - ll))), ll + ss * min(ll, 1 - ll)))
                        Color.argb((a.coerceIn(0f, 1f) * 255).roundToInt(), Color.red(col), Color.green(col), Color.blue(col)) }
                    s == "transparent" -> 0
                    s == "white" -> Color.WHITE; s == "black" -> Color.BLACK
                    else -> Color.BLACK
                }
            } catch (e: Exception) { Color.BLACK }
            if (cache.size < 4000) cache[s0] = c
            return c
        }
    }
}

const val TAU = (PI * 2).toFloat()
fun Ctx.circle(x: Number, y: Number, r: Number) { beginPath(); arc(x, y, r, 0, TAU) }
fun Ctx.rg(x: Number, y: Number, r: Number, vararg stops: Pair<Number, String>) = createRadialGradient(x, y, 0, x, y, r).also { g -> stops.forEach { g.addColorStop(it.first, it.second) } }
fun Ctx.rg2(hx: Number, hy: Number, x: Number, y: Number, r: Number, vararg stops: Pair<Number, String>) = createRadialGradient(hx, hy, 0, x, y, r).also { g -> stops.forEach { g.addColorStop(it.first, it.second) } }
fun Ctx.rrect(x0: Number, y0: Number, w0: Number, h0: Number, r0: Number) {
    val x = x0.toFloat(); val y = y0.toFloat(); val w = w0.toFloat(); val h = h0.toFloat(); val r = r0.toFloat()
    beginPath(); moveTo(x + r, y); arcTo(x + w, y, x + w, y + h, r); arcTo(x + w, y + h, x, y + h, r); arcTo(x, y + h, x, y, r); arcTo(x, y, x + w, y, r); closePath()
}
fun Ctx.petal(w: Float, h: Float) { beginPath(); moveTo(0, h / 2); bezierCurveTo(-w, h / 2, -w * .9f, -h * .15f, 0, -h / 2); bezierCurveTo(w * .9f, -h * .15f, w, h / 2, 0, h / 2); closePath() }
fun Ctx.outline(a: Float = .3f, w: Float = .016f) { strokeStyle = "rgba(40,10,25,$a)"; lineWidth = w; lineJoin = "round"; stroke() }
fun rgba(r: Int, g: Int, b: Int, a: Number) = "rgba($r,$g,$b,${a.toFloat().coerceIn(0f, 1f)})"
/** a JS-style seeded random (mulberry32) so drawn textures match the original */
fun mulberry(seed0: Int): () -> Double { var a = seed0; return { a += 0x6D2B79F5; var t = (a xor (a ushr 15)) * (1 or a); t = (t + (t xor (t ushr 7)) * (61 or t)) xor t; ((t xor (t ushr 14)).toLong() and 0xFFFFFFFFL).toDouble() / 4294967296.0 } }
