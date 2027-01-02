package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.*

/**
 * A small CSS flexbox for the game's cards and screens: boxes with padding, margin, gap, row/column direction,
 * flex-grow, align-items / justify-content, absolute children, and the CSS look of Css.box / Css.text.
 * Popups are written as trees of these, element by element like the original HTML, with the browser's values.
 */
open class Box(init: Box.() -> Unit = {}) {
    // layout
    var row = false; var gap = 0f; var wrap = false
    var pad = floatArrayOf(0f, 0f, 0f, 0f)            // top right bottom left
    var margin = floatArrayOf(0f, 0f, 0f, 0f)
    var width: Float? = null; var height: Float? = null; var minW = 0f; var maxW = Float.MAX_VALUE; var minH = 0f
    var grow = 0f; var align = "stretch"; var justify = "start"; var self: String? = null
    var abs: FloatArray? = null                         // absolute: left, top, right, bottom (NaN = unset)
    // look
    var bg: String? = null; var radius = 0f; var shadow: String? = null; var border = 0f; var borderColor: String? = null; var opacity = 1f
    var img: Bitmap? = null; var imgFit = "fill"
    var paintExtra: ((Ctx, RectF, Long) -> Unit)? = null
    // text
    var text: String? = null; var font = Css.Font(Css.NUNITO, 16f, 700); var color = "rgb(74, 43, 23)"; var textAlign = "left"; var lineH: Float? = null
    var textShadow: String? = null; var stroke = 0f; var strokeColor: String? = null; var strokeUnder = false
    // behaviour
    var onTap: (() -> Unit)? = null; var visible = true; var transform: ((Ctx, RectF, Long) -> Unit)? = null
    var id = ""
    /** a scrolling box (overflow:auto with max-height): its height is capped at [maxH] and its content scrolls */
    var maxH: Float? = null; var scrollY = 0f; var contentH = 0f
    /** a row that scrolls sideways (overflow-x:auto): its children keep their natural widths */
    var hscroll = false; var scrollX = 0f; var contentW = 0f
    /** an image box with no size of its own: fills the width, height = width x aspect */
    var aspect: Float? = null
    /** CSS filter grayscale(1) brightness() on the picture */
    var grey: Float? = null
    /** CSS margin collapsing between the children of a column (block flow) */
    var collapse = false
    val kids = ArrayList<Box>()
    val frame = RectF()
    private var layout: StaticLayout? = null

    init { init() }
    fun add(b: Box) = b.also { kids.add(it) }
    fun box(init: Box.() -> Unit) = add(Box(init))
    fun txt(s: String, init: Box.() -> Unit = {}) = add(Box { text = s; init() })
    fun p(all: Float) { pad = floatArrayOf(all, all, all, all) }
    fun p(v: Float, h: Float) { pad = floatArrayOf(v, h, v, h) }
    fun p(t: Float, r: Float, b: Float, l: Float) { pad = floatArrayOf(t, r, b, l) }
    fun m(t: Float, r: Float, b: Float, l: Float) { margin = floatArrayOf(t, r, b, l) }
    fun absAt(l: Float = Float.NaN, t: Float = Float.NaN, r: Float = Float.NaN, b: Float = Float.NaN) { abs = floatArrayOf(l, t, r, b) }
    fun find(id: String): Box? { if (this.id == id) return this; for (k in kids) k.find(id)?.let { return it }; return null }

    private fun lh() = lineH ?: (font.size * 1.364f)   // Nunito/Baloo "normal" line height
    private fun textPaint() = TextPaint(Css.paintFor(font))
    /** the size this box wants inside [availW] (content-box sizes come from children / text) */
    open fun measure(availW: Float): Pair<Float, Float> {
        if (!visible) return 0f to 0f
        val outerAvail = max(minW, min(maxW, width ?: availW))
        val innerAvail = max(0f, outerAvail - pad[1] - pad[3])
        var cw: Float; var ch: Float
        val t = text
        if (t != null) {
            val tp = textPaint(); val natural = ceil(Layout.getDesiredWidth(t, tp))
            val w = if (width != null) innerAvail else min(natural, innerAvail)
            val lay = StaticLayout.Builder.obtain(t, 0, t.length, tp, max(1, ceil(w).toInt())).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).build()
            layout = lay; cw = w; ch = lay.lineCount * lh()
        } else if (img != null && kids.isEmpty() && aspect != null && width == null) { cw = innerAvail; ch = cw * aspect!! }
        else if (img != null && kids.isEmpty()) { cw = width?.let { it - pad[1] - pad[3] } ?: img!!.width.toFloat(); ch = height?.let { it - pad[0] - pad[2] } ?: cw * img!!.height / img!!.width }
        else {
            val flow = kids.filter { it.visible && it.abs == null }
            if (row) { val ws = rowWidths(flow, innerAvail); val totalGrow = flow.sumOf { it.grow.toDouble() }.toFloat()
                val free = innerAvail - ws.sum() - flow.sumOf { (it.margin[1] + it.margin[3]).toDouble() }.toFloat() - gap * max(0, flow.size - 1)
                if (totalGrow > 0 && free > 0 && innerAvail < Float.MAX_VALUE / 8) flow.forEachIndexed { i, k -> ws[i] += free * k.grow / totalGrow }
                cw = 0f; ch = 0f; flow.forEachIndexed { i, k -> val (_, h) = k.measure(ws[i]); cw += ws[i] + k.margin[1] + k.margin[3] + (if (i > 0) gap else 0f); ch = max(ch, h + k.margin[0] + k.margin[2]) } }
            else { cw = 0f; ch = 0f; flow.forEachIndexed { i, k -> val (w, h) = k.measure(innerAvail - k.margin[1] - k.margin[3]); cw = max(cw, w + k.margin[1] + k.margin[3]); ch += h + k.margin[0] + k.margin[2] + (if (i > 0) gap else 0f) - (if (collapse && i > 0) min(flow[i - 1].margin[2], k.margin[0]) else 0f) } }
        }
        val w = max(minW, min(maxW, width ?: (cw + pad[1] + pad[3])))
        var h = max(minH, height ?: (ch + pad[0] + pad[2]))
        maxH?.let { h = min(h, it) }
        return (if (hscroll) min(w, availW) else w) to h
    }
    /** CSS min-content: the narrowest this box can get without breaking a word */
    fun minContent(): Float {
        if (!visible) return 0f
        width?.let { return it }
        val t = text; val px = pad[1] + pad[3]
        if (t != null) { val tp = textPaint(); return px + (t.split(' ', '\n').maxOfOrNull { ceil(Layout.getDesiredWidth(it, tp)) } ?: 0f) }
        if (img != null && kids.isEmpty()) return px + (img?.width?.toFloat() ?: 0f).coerceAtMost(0f)
        val flow = kids.filter { it.visible && it.abs == null }
        return px + if (row) flow.sumOf { (it.minContent() + it.margin[1] + it.margin[3]).toDouble() }.toFloat() + gap * max(0, flow.size - 1)
            else (flow.maxOfOrNull { it.minContent() + it.margin[1] + it.margin[3] } ?: 0f)
    }
    /** widths of a row's children: natural sizes, shrunk to fit like CSS flex-shrink (only boxes without a fixed width shrink) */
    private fun rowWidths(flow: List<Box>, avail: Float): FloatArray {
        val nat = FloatArray(flow.size) { if (flow[it].grow > 0f && flow[it].width == null) flow[it].minW else flow[it].measure(Float.MAX_VALUE / 4).first }   // flex: 1 = basis 0
        val used = nat.sum() + flow.sumOf { (it.margin[1] + it.margin[3]).toDouble() }.toFloat() + gap * max(0, flow.size - 1)
        val over = used - avail
        if (over > .5f && !hscroll) { val shrinkable = flow.indices.filter { flow[it].width == null }; val tot = shrinkable.sumOf { nat[it].toDouble() }.toFloat()
            if (tot > 0) for (i in shrinkable) nat[i] = max(max(flow[i].minW, flow[i].minContent()), nat[i] - over * nat[i] / tot) }
        return nat
    }
    /** places this box at x,y with size w,h and lays out its children */
    open fun place(x: Float, y: Float, w: Float, h: Float) {
        val mh = maxH
        if (mh != null) { maxH = null; val nh = max(h, measure(w).second); placeIn(x, y, w, nh); maxH = mh; contentH = nh; frame.set(x, y, x + w, y + h); scrollY = scrollY.coerceIn(0f, max(0f, nh - h)); return }
        placeIn(x, y, w, h)
    }
    private fun placeIn(x: Float, y: Float, w: Float, h: Float) {
        frame.set(x, y, x + w, y + h)
        val ix = x + pad[3]; val iy = y + pad[0]; val iw = max(0f, w - pad[1] - pad[3]); val ih = max(0f, h - pad[0] - pad[2])
        if (text != null) { measure(w); return }
        val flow = kids.filter { it.visible && it.abs == null }
        val sizes = if (row) rowWidths(flow, iw).let { ws -> flow.mapIndexed { i, k -> ws[i] to k.measure(ws[i]).second } } else flow.map { k -> k.measure(iw - k.margin[1] - k.margin[3]) }
        if (row) {
            var used = sizes.sumOf { it.first.toDouble() }.toFloat() + flow.sumOf { (it.margin[1] + it.margin[3]).toDouble() }.toFloat() + gap * max(0, flow.size - 1)
            val totalGrow = flow.sumOf { it.grow.toDouble() }.toFloat(); val free = iw - used
            val ws = flow.mapIndexed { i, k -> sizes[i].first + if (totalGrow > 0 && free > 0) free * k.grow / totalGrow else 0f }
            used = ws.sum() + flow.sumOf { (it.margin[1] + it.margin[3]).toDouble() }.toFloat() + gap * max(0, flow.size - 1)
            val rest = max(0f, iw - used); if (hscroll) { contentW = used; scrollX = scrollX.coerceIn(0f, max(0f, used - iw)) }
            var cx = ix + when (justify) { "center" -> rest / 2; "end" -> rest; else -> 0f }
            val between = if (justify == "between" && flow.size > 1) rest / (flow.size - 1) else 0f
            flow.forEachIndexed { i, k ->
                val a = k.self ?: align; val kh0 = k.measure(ws[i]).second
                val kh = if (a == "stretch" && k.height == null) ih - k.margin[0] - k.margin[2] else kh0
                val ky = iy + k.margin[0] + when (a) { "center" -> (ih - k.margin[0] - k.margin[2] - kh) / 2; "end" -> ih - k.margin[0] - k.margin[2] - kh; else -> 0f }
                k.place(cx + k.margin[3], ky, ws[i], kh); cx += ws[i] + k.margin[1] + k.margin[3] + gap + between
            }
        } else {
            val used = sizes.sumOf { it.second.toDouble() }.toFloat() + flow.sumOf { (it.margin[0] + it.margin[2]).toDouble() }.toFloat() + gap * max(0, flow.size - 1)
            val totalGrow = flow.sumOf { it.grow.toDouble() }.toFloat(); val free = ih - used
            val hs = flow.mapIndexed { i, k -> sizes[i].second + if (totalGrow > 0 && free > 0) free * k.grow / totalGrow else 0f }
            val rest = max(0f, ih - (hs.sum() + flow.sumOf { (it.margin[0] + it.margin[2]).toDouble() }.toFloat() + gap * max(0, flow.size - 1)))
            var cy = iy + when (justify) { "center" -> rest / 2; "end" -> rest; else -> 0f }
            val betweenV = if (justify == "between" && flow.size > 1) rest / (flow.size - 1) else 0f
            flow.forEachIndexed { i, k ->
                val a = k.self ?: align; val kw0 = sizes[i].first
                val kw = if (a == "stretch" && k.width == null) iw - k.margin[1] - k.margin[3] else min(kw0, iw)
                val kx = ix + k.margin[3] + when (a) { "center" -> (iw - k.margin[1] - k.margin[3] - kw) / 2; "end" -> iw - k.margin[1] - k.margin[3] - kw; else -> 0f }
                if (collapse && i > 0) cy -= min(flow[i - 1].margin[2], k.margin[0])
                k.place(kx, cy + k.margin[0], kw, hs[i]); cy += hs[i] + k.margin[0] + k.margin[2] + gap + betweenV
            }
        }
        for (k in kids.filter { it.visible && it.abs != null }) {
            val a = k.abs!!; val (mw, mh) = k.measure(w)
            val kw = if (!a[0].isNaN() && !a[2].isNaN() && k.width == null) w - a[0] - a[2] else mw
            val kh = if (!a[1].isNaN() && !a[3].isNaN() && k.height == null) h - a[1] - a[3] else mh
            val kx = if (!a[0].isNaN()) x + a[0] else if (!a[2].isNaN()) x + w - a[2] - kw else x + (w - kw) / 2
            val ky = if (!a[1].isNaN()) y + a[1] else if (!a[3].isNaN()) y + h - a[3] - kh else y + (h - kh) / 2
            k.place(kx, ky, kw, kh)
        }
    }
    open fun draw(ctx: Ctx, t: Long) {
        if (frame === watch) watchSeen = android.os.SystemClock.uptimeMillis()
        if (!visible) return
        ctx.save(); if (opacity < 1f) ctx.globalAlpha = ctx.globalAlpha * opacity
        transform?.invoke(ctx, frame, t)
        if (bg != null || shadow != null || border > 0f) Css.box(ctx, frame.left, frame.top, frame.width(), frame.height(), radius, bg, shadow, border, borderColor)
        img?.let { b ->
            grey?.let { ctx.cssFilter(1f, it) }
            val ix = frame.left + pad[3]; val iy = frame.top + pad[0]; val iw = frame.width() - pad[1] - pad[3]; val ih = frame.height() - pad[0] - pad[2]
            if (imgFit == "contain") { val s = min(iw / b.width, ih / b.height); ctx.drawImage(b, ix + (iw - b.width * s) / 2, iy + (ih - b.height * s) / 2, b.width * s, b.height * s) }
            else if (imgFit == "cover") { ctx.save(); ctx.beginPath(); ctx.rect(ix, iy, iw, ih); ctx.clip(); val s = max(iw / b.width, ih / b.height); ctx.drawImage(b, ix + (iw - b.width * s) / 2, iy + (ih - b.height * s) / 2, b.width * s, b.height * s); ctx.restore() }
            else ctx.drawImage(b, ix, iy, iw, ih)
            ctx.filter = null
        }
        paintExtra?.invoke(ctx, frame, t)
        text?.let { drawText(ctx, it) }
        if (maxH != null) { ctx.save(); ctx.beginPath(); ctx.rect(frame.left - 4f, frame.top, frame.width() + 8f, frame.height()); ctx.clip(); ctx.translate(0f, -scrollY); for (k in kids) k.draw(ctx, t); ctx.restore() }
        else if (hscroll) { ctx.save(); ctx.beginPath(); ctx.rect(frame.left, frame.top - 2f, frame.width(), frame.height() + 8f); ctx.clip(); ctx.translate(-scrollX, 0f); for (k in kids) k.draw(ctx, t); ctx.restore() }
        else for (k in kids) k.draw(ctx, t)
        ctx.restore()
    }
    private fun drawText(ctx: Ctx, s: String) {
        val lay = layout ?: return
        val ix = frame.left + pad[3]; val iw = frame.width() - pad[1] - pad[3]; var top = frame.top + pad[0]
        for (i in 0 until lay.lineCount) {
            val line = s.substring(lay.getLineStart(i), lay.getLineEnd(i)).trimEnd()
            val x = when (textAlign) { "center" -> ix + iw / 2; "right" -> ix + iw; else -> ix }
            Css.text(ctx, line, x, top, lh(), font, color, textAlign, textShadow, stroke, strokeColor, strokeUnder)
            top += lh()
        }
    }
    /** the innermost scrolling box under (x,y) */
    fun scroller(x: Float, y: Float): Box? {
        if (!visible) return null
        val yy = if (maxH != null) { if (!frame.contains(x, y)) return null; y + scrollY } else y
        for (k in kids.reversed()) k.scroller(x, yy)?.let { return it }
        return if (maxH != null && contentH > frame.height() + .5f) this else null
    }
    fun scrollBy(dy: Float) { scrollY = (scrollY - dy).coerceIn(0f, max(0f, contentH - frame.height())) }
    /** the sideways-scrolling row under (x,y) */
    fun hscroller(x: Float, y: Float): Box? {
        if (!visible) return null
        if (hscroll) return if (frame.contains(x, y) && contentW > frame.width() - pad[1] - pad[3] + .5f) this else null
        val yy = if (maxH != null) { if (!frame.contains(x, y)) return null; y + scrollY } else y
        for (k in kids.reversed()) k.hscroller(x, yy)?.let { return it }
        return null
    }
    fun scrollXBy(dx: Float) { scrollX = (scrollX - dx).coerceIn(0f, max(0f, contentW - (frame.width() - pad[1] - pad[3]))) }
    /** the deepest box with a tap action under (x,y) */
    fun hit(x: Float, y: Float): Box? {
        if (!visible) return null
        if (maxH != null) { if (!frame.contains(x, y)) return null; for (k in kids.reversed()) k.hit(x, y + scrollY)?.let { return it }; return if (onTap != null) this else null }
        if (hscroll) { if (!frame.contains(x, y)) return null; for (k in kids.reversed()) k.hit(x + scrollX, y)?.let { return it }; return if (onTap != null) this else null }
        for (k in kids.reversed()) k.hit(x, y)?.let { return it }
        return if (onTap != null && frame.contains(x, y)) this else null
    }
    companion object {
        /** the box a text field sits on: the field goes away as soon as that box is no longer on screen */
        var watch: RectF? = null; var watchSeen = 0L
    }
}
