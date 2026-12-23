package com.alxmobileapps.flowerfever.ui

import kotlin.math.*

/**
 * Text with inline bold parts and the coin / diamond pictures, wrapped like the browser (greedy, at spaces).
 * Markup: [B] toggles bold, [COIN] and [GEM] are the pictures (1.1em), "\n" breaks the line.
 */
object Rich { const val B = "\u0001"; const val COIN = "\uE000"; const val GEM = "\uE001"; fun b(s: Any) = "$B$s$B" }

class RichBox(val src: String, var rf: Css.Font, var bf: Css.Font, var col: String, var boldCol: String? = null, var lh: Float = rf.size * 1.4f, var align: String = "center") : Box() {
    private class Seg(val s: String, val bold: Boolean, val icon: Int)   // icon 0 none, 1 coin, 2 gem
    private class Word(val segs: List<Seg>, val w: Float)
    private var lines: List<List<Word>> = emptyList()
    private fun segW(g: Seg) = if (g.icon > 0) rf.size * 1.1f + 2f else Css.measure(g.s, if (g.bold) bf else rf)
    private fun words(): List<Any> {   // Word or "\n"
        val out = ArrayList<Any>(); var bold = false; var cur = ArrayList<Seg>(); val sb = StringBuilder()
        fun flushText() { if (sb.isNotEmpty()) { cur.add(Seg(sb.toString(), bold, 0)); sb.clear() } }
        fun flushWord() { flushText(); if (cur.isNotEmpty()) { out.add(Word(cur, cur.sumOf { segW(it).toDouble() }.toFloat())); cur = ArrayList() } }
        for (ch in src) when (ch) {
            '\u0001' -> { flushText(); bold = !bold }
            '\uE000' -> { flushText(); cur.add(Seg("", bold, 1)) }
            '\uE001' -> { flushText(); cur.add(Seg("", bold, 2)) }
            ' ' -> flushWord()
            '\n' -> { flushWord(); out.add("\n") }
            else -> sb.append(ch)
        }
        flushWord(); return out
    }
    private fun wrap(maxW: Float): List<List<Word>> {
        val sp = Css.measure(" ", rf); val res = ArrayList<List<Word>>(); var line = ArrayList<Word>(); var w = 0f
        for (x in words()) { if (x == "\n") { res.add(line); line = ArrayList(); w = 0f; continue }
            val wd = x as Word; val add = if (line.isEmpty()) wd.w else sp + wd.w
            if (line.isNotEmpty() && w + add > maxW + .5f) { res.add(line); line = arrayListOf(wd); w = wd.w } else { line.add(wd); w += add } }
        if (line.isNotEmpty() || res.isEmpty()) res.add(line); return res
    }
    private fun lineW(l: List<Word>) = l.sumOf { it.w.toDouble() }.toFloat() + Css.measure(" ", rf) * max(0, l.size - 1)
    override fun measure(availW: Float): Pair<Float, Float> {
        if (!visible) return 0f to 0f
        val outer = (width ?: availW).coerceIn(minW, maxW); val inner = max(0f, outer - pad[1] - pad[3])
        lines = wrap(inner); val cw = if (width != null) inner else min(inner, lines.maxOf { lineW(it) })
        return (width ?: (cw + pad[1] + pad[3])) to max(minH, height ?: (lines.size * lh + pad[0] + pad[2]))
    }
    override fun place(x: Float, y: Float, w: Float, h: Float) { frame.set(x, y, x + w, y + h); measure(w) }
    override fun draw(ctx: Ctx, t: Long) {
        if (!visible) return
        ctx.save(); if (opacity < 1f) ctx.globalAlpha = ctx.globalAlpha * opacity
        if (bg != null || shadow != null) Css.box(ctx, frame.left, frame.top, frame.width(), frame.height(), radius, bg, shadow, border, borderColor)
        val ix = frame.left + pad[3]; val iw = frame.width() - pad[1] - pad[3]; var top = frame.top + pad[0]; val sp = Css.measure(" ", rf)
        for (l in lines) { var x = when (align) { "center" -> ix + (iw - lineW(l)) / 2; "right" -> ix + iw - lineW(l); else -> ix }
            l.forEachIndexed { i, wd -> if (i > 0) x += sp
                for (g in wd.segs) { val sw = segW(g)
                    when (g.icon) { 1 -> Cards.drawCoin(ctx, x + 1f, top + (lh - rf.size * 1.1f) / 2 + rf.size * .08f, rf.size * 1.1f)
                        2 -> Css.icon(ctx, Cards.GEM, x + 1f, top + (lh - rf.size * 1.1f) / 2 + rf.size * .08f, rf.size * 1.1f, rf.size * 1.1f, 24f, 24f)
                        else -> Css.text(ctx, g.s, x, top, lh, if (g.bold) bf else rf, if (g.bold) (boldCol ?: col) else col, "left") }
                    x += sw } }
            top += lh }
        ctx.restore()
    }
}
