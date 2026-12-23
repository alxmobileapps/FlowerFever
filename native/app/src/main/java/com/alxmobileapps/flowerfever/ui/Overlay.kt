package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import kotlin.math.*

/**
 * The popup layer (#overlay .card of the original): the screen behind is blurred 4px under a teal veil, the card
 * pops in (cardIn .4s: scale .6 → 1, fade in) and sits in the middle. Cards are Box trees built with Cards.kt.
 */
class Overlay {
    var card: Box? = null; private set
    private var t0 = 0L
    var backdrop: Bitmap? = null
    var W = 393f; var H = 851f
    val open get() = card != null
    /** called when a card is shown, so the screen behind can be captured for the blur */
    var onOpen: (() -> Unit)? = null

    fun show(c: Box, t: Long) { val first = card == null; card = c; t0 = t; if (first) { backdrop = null; onOpen?.invoke() }; place() }
    fun hide() { card = null; backdrop = null }
    fun place() {
        val c = card ?: return
        val cw = min(c.maxW, W - 32f); c.width = cw; val (_, h) = c.measure(cw)
        c.place((W - cw) / 2, max(16f, (H - h) / 2), cw, h)
    }
    fun draw(ctx: Ctx, t: Long) {
        val c = card ?: return
        backdrop?.let { ctx.drawImage(it, 0, 0, W, H) }
        ctx.fillStyle = "rgba(20,52,50,.6)"; ctx.fillRect(0, 0, W, H)
        val k = min(1f, (t - t0) / 400f); val e = ease(k)
        ctx.save(); ctx.globalAlpha = e
        val s = .6f + .4f * e; val cx = c.frame.centerX(); val cy = c.frame.centerY(); ctx.translate(cx, cy); ctx.scale(s, s); ctx.translate(-cx, -cy)
        c.draw(ctx, t); ctx.restore()
    }
    /** CSS "ease" */
    private fun ease(x: Float): Float { var lo = 0f; var hi = 1f; var u = x; repeat(20) { val bx = 3 * (1 - u) * (1 - u) * u * .25f + 3 * (1 - u) * u * u * .25f + u * u * u; if (bx < x) lo = u else hi = u; u = (lo + hi) / 2 }; return 3 * (1 - u) * (1 - u) * u * .1f + 3 * (1 - u) * u * u * 1f + u * u * u }
    fun tap(x: Float, y: Float): Boolean { val c = card ?: return false; c.hit(x, y)?.onTap?.invoke(); return true }

    companion object {
        /** blurs a picture of the screen: CSS blur(4px) is a Gaussian with sigma = 4 css px */
        fun blurred(src: Bitmap, density: Float): Bitmap {
            val sc = .25f; val w = max(1, (src.width * sc).roundToInt()); val h = max(1, (src.height * sc).roundToInt())
            val small = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
            Blur.gauss(small, 4f * density * sc); return small
        }
    }
}
