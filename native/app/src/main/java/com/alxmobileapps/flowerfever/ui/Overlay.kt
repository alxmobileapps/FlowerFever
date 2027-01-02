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

    fun show(c: Box, t: Long) { val first = card == null; card = c; if (first) { t0 = 0L; scroll = 0f; backdrop = null; onOpen?.invoke() }; place() }   // a card replaced in place (a setting changed) does not pop in again
    fun hide() { card = null; backdrop = null; top = null }
    /** a second card over the first one (the garden promo over the win card), with its own veil */
    var top: Box? = null; private var topT0 = 0L
    fun showTop(c: Box, t: Long) { top = c; topT0 = t; val cw = min(c.maxW, W - 32f); c.width = cw; val (_, h) = c.measure(cw); c.place((W - cw) / 2, max(16f, (H - h) / 2), cw, h) }
    fun place() {
        val c = card ?: return
        val cw0 = min(c.maxW, W - 32f); c.width = cw0; val (mw, h) = c.measure(cw0); val cw = max(cw0, mw)   // a card whose content is wider still sits in the middle
        // every card sits in the middle; a tall one is shrunk to fit the screen (down to 75%), and only scrolls if it still does not fit
        val avail = H - 30f - 24f; fit = if (h <= avail) 1f else max(.75f, avail / h); val vh = h * fit
        val cy = if (vh <= avail) 30f + avail / 2 else 30f + vh / 2
        c.place((W - cw) / 2, cy - h / 2, cw, h)
        maxScroll = max(0f, (vh + 30f + 70f - H) / fit); scroll = scroll.coerceIn(0f, maxScroll)   // room for the card's bottom edge and shadow
    }
    /** how much a tall card is shrunk to fit (1 = full size) */
    var fit = 1f; private set
    /** how far the card is moved up while the keyboard is open, so the text box and the button under it stay visible */
    var lift = 0f
    var extTop = 0f; var extBottom = 0f
    /** where a point of the card is on the screen (for a text field laid over it) */
    fun mapRect(r: android.graphics.RectF): android.graphics.RectF { val c = card ?: return r; if (fit == 1f && scroll == 0f && lift == 0f) return r
        val cx = c.frame.centerX(); val cy = c.frame.centerY()
        return android.graphics.RectF(cx + (r.left - cx) * fit, cy + (r.top - scroll - cy) * fit - lift, cx + (r.right - cx) * fit, cy + (r.bottom - scroll - cy) * fit - lift) }
    fun owns(r: android.graphics.RectF) = card?.frame?.contains(r.centerX(), r.centerY()) == true
    /** a card taller than the screen scrolls (the page scroll of the current game) */
    var scroll = 0f; private var maxScroll = 0f
    /** the list inside the card (the friends list) that the finger went down on: a swipe there moves the list, not the card */
    private var list: Box? = null
    fun down(x: Float, y: Float) { list = null; val c = card ?: return; if (top != null) return
        val cx = c.frame.centerX(); val cy = c.frame.centerY(); list = c.scroller(cx + (x - cx) / fit, cy + (y + lift - cy) / fit + scroll) }
    fun drag(dy: Float) {
        list?.let { l -> val was = l.scrollY; l.scrollBy(dy / fit); if (l.scrollY != was) return }   // at the end of the list the card itself moves
        scroll = (scroll - dy / fit).coerceIn(0f, maxScroll)
    }
    private var placedAt = 0L
    fun draw(ctx: Ctx, t: Long) {
        val c = card ?: return
        // content that arrives later (a friends list, prices, a rank) changes the card's size: keep it in the middle
        if (t - placedAt > 200) { placedAt = t; place() }
        // the blurred picture and the veil also cover the margins above and below the game
        backdrop?.let { ctx.drawImage(it, 0, -extTop, W, H + extTop + extBottom) }
        ctx.fillStyle = "rgba(20,52,50,.6)"; ctx.fillRect(0, -extTop, W, H + extTop + extBottom)
        if (t0 == 0L) { ctx.save(); ctx.globalAlpha = 0f; c.draw(ctx, t); ctx.restore(); t0 = t }   // first frame: prepare the card's pictures, then the pop-in starts from here
        val k = max(0f, min(1f, (t - t0) / 400f)); val e = ease(k)
        ctx.save(); ctx.globalAlpha = e
        val s = (.6f + .4f * e) * fit; val cx = c.frame.centerX(); val cy = c.frame.centerY(); ctx.translate(0f, -lift); ctx.translate(cx, cy); ctx.scale(s, s); ctx.translate(-cx, -cy)
        ctx.translate(0f, -scroll); c.draw(ctx, t); ctx.restore()
        top?.let { tc -> val q = min(1f, (t - topT0) / 350f); ctx.save(); ctx.globalAlpha = q; ctx.fillStyle = "rgba(60,20,40,.45)"; ctx.fillRect(0, -extTop, W, H + extTop + extBottom); ctx.restore()
            val k = min(1f, (t - topT0) / 450f); var u = k; var lo = 0f; var hi = 1f; repeat(20) { val bx = 3 * (1 - u) * (1 - u) * u * .3f + 3 * (1 - u) * u * u * .5f + u * u * u; if (bx < k) lo = u else hi = u; u = (lo + hi) / 2 }
            val e = 3 * (1 - u) * (1 - u) * u * 1.5f + 3 * (1 - u) * u * u + u * u * u
            ctx.save(); val sx = tc.frame.centerX(); val sy = tc.frame.centerY(); ctx.translate(sx, sy); val sc = .6f + .4f * e; ctx.scale(sc, sc); ctx.translate(-sx, -sy); ctx.globalAlpha = min(1f, k * 2); tc.draw(ctx, t); ctx.restore() }
    }
    /** CSS "ease" */
    private fun ease(x: Float): Float { var lo = 0f; var hi = 1f; var u = x; repeat(20) { val bx = 3 * (1 - u) * (1 - u) * u * .25f + 3 * (1 - u) * u * u * .25f + u * u * u; if (bx < x) lo = u else hi = u; u = (lo + hi) / 2 }; return 3 * (1 - u) * (1 - u) * u * .1f + 3 * (1 - u) * u * u * 1f + u * u * u }
    fun tap(x: Float, y: Float): Boolean { top?.let { it.hit(x, y)?.onTap?.invoke(); return true }; val c = card ?: return false
        val cx = c.frame.centerX(); val cy = c.frame.centerY(); c.hit(cx + (x - cx) / fit, cy + (y + lift - cy) / fit + scroll)?.onTap?.invoke(); return true }

    companion object {
        /** blurs a picture of the screen: CSS blur(4px) is a Gaussian with sigma = 4 css px */
        fun blurred(src: Bitmap, density: Float): Bitmap {
            val sc = .25f; val w = max(1, (src.width * sc).roundToInt()); val h = max(1, (src.height * sc).roundToInt())
            val small = Bitmap.createScaledBitmap(src, w, h, true).copy(Bitmap.Config.ARGB_8888, true)
            Blur.gauss(small, 4f * density * sc); return small
        }
    }
}
