package com.alxmobileapps.flowerfever.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import kotlin.math.*

/**
 * The windows the current app shows while Google is busy ("Ads loading... Please wait." and "Opening Google Play..."),
 * and its short "No ad is ready" note. Laid over everything; while a window is up, taps do not reach the game.
 */
class WaitView(ctx: Context) : View(ctx) {
    private var kind: String? = null; private var t0 = 0L; private var note: String? = null; private var noteT = 0L
    private val c2 = Ctx(Canvas()); private val closeR = android.graphics.RectF()
    var onClose: (() -> Unit)? = null
    val busy get() = kind != null
    private var onUpdate: (() -> Unit)? = null; private val updR = android.graphics.RectF()
    /** the "Update available" window that stays until the new version is installed */
    fun update(go: () -> Unit) { onUpdate = go; kind = "update"; invalidate() }
    fun show(k: String?) { kind = k; t0 = System.currentTimeMillis(); invalidate() }
    fun toast(s: String) { note = s; noteT = System.currentTimeMillis(); invalidate() }
    override fun onDraw(canvas: Canvas) {
        val d = resources.displayMetrics.density; val W = width / d; val H = height / d; val now = System.currentTimeMillis()
        c2.reset(canvas); c2.setTransform(d, 0f, 0f, d, 0f, 0f)
        val k = kind
        if (k == "update") {
            c2.fillStyle = "rgba(60,20,40,.55)"; c2.fillRect(0, 0, W, H)
            val cw = min(W * .84f, 340f); val mb = RichBox("A new version of Flower Fever is ready. Please update to keep playing.", Css.Font(Css.NUNITO, 15f, 700), Css.Font(Css.NUNITO, 15f, 700), "#6b3a52", lh = 21f); val (_, mh) = mb.measure(cw - 44f)
            val ch = 26f + 4f + 28f + 8f + mh + 18f + 46f + 26f; val x = (W - cw) / 2; val y = (H - ch) / 2
            Css.box(c2, x, y, cw, ch, 22f, "#fff7fb", "0 10px 30px rgba(0,0,0,.25)")
            Css.text(c2, "Update available", W / 2, y + 30f, 28f, Css.Font(Css.NUNITO, 22f, 900), "#4a1430", "center")
            mb.place(x + 22f, y + 66f, cw - 44f, mh); mb.draw(c2, now)
            val bf = Css.Font(Css.NUNITO, 17f, 900); val bw = Css.measure("Update now", bf) + 60f; updR.set(W / 2 - bw / 2, y + 66f + mh + 18f, W / 2 + bw / 2, y + 66f + mh + 64f)
            Css.box(c2, updR.left, updR.top, bw, 46f, 999f, "linear-gradient(#ff7eb3,#e8457f)", "0 4px 0 #b52d63"); Css.text(c2, "Update now", W / 2, updR.top + 12f, 22f, bf, "#fff", "center")
            return
        }
        if (k != null) {
            c2.fillStyle = "rgba(60,20,40,.6)"; c2.fillRect(0, 0, W, H)
            val slow = k == "pay" && now - t0 > 20000; val title = if (k == "pay") "Opening Google Play..." else "Ads loading..."
            val msg = if (slow) "This is taking longer than usual. You can close this and try again." else "Please wait."
            val cw = min(300f, W - 32f); val mb = RichBox(msg, Css.Font(Css.NUNITO, 16f, 700), Css.Font(Css.NUNITO, 16f, 700), "#8a6a7a", lh = 21f); val (_, mh) = mb.measure(cw - 56f)
            val ch = 24f + 46f + 14f + 28f + 4f + mh + (if (slow) 16f + 44f else 0f) + 24f; val x = (W - cw) / 2; val y = (H - ch) / 2
            Css.box(c2, x, y, cw, ch, 24f, "#fff", "0 18px 40px rgba(0,0,0,.35)")
            val cx = W / 2; val cy = y + 24f + 23f; c2.lineWidth = 5f; c2.strokeStyle = "#fcd3e3"; c2.beginPath(); c2.arc(cx, cy, 20.5f, 0, TAU); c2.stroke()
            val a = (now % 800) / 800f * TAU; c2.strokeStyle = "#e8467e"; c2.beginPath(); c2.arc(cx, cy, 20.5f, a - PI.toFloat() / 4 - PI.toFloat() / 2, a + PI.toFloat() / 4 - PI.toFloat() / 2); c2.stroke()
            Css.text(c2, title, cx, y + 84f, 28f, Css.Font(Css.NUNITO, 21f, 900), "#5a2e44", "center")
            mb.place(x + 28f, y + 116f, cw - 56f, mh); mb.draw(c2, now)
            if (slow) { val bw = Css.measure("Close", Css.Font(Css.NUNITO, 17f, 800)) + 60f; closeR.set(cx - bw / 2, y + 116f + mh + 16f, cx + bw / 2, y + 116f + mh + 60f)
                Css.box(c2, closeR.left, closeR.top, bw, 44f, 999f, "linear-gradient(#ff7eb3,#e8457f)", "0 4px 0 #b52d63"); Css.text(c2, "Close", cx, closeR.top + 12f, 20f, Css.Font(Css.NUNITO, 17f, 800), "#fff", "center") } else closeR.setEmpty()
            postInvalidateOnAnimation()
        }
        val n = note
        if (n != null) { if (now - noteT > 3500) note = null else {
            val nb = RichBox(n, Css.Font(Css.NUNITO, 15f, 700), Css.Font(Css.NUNITO, 15f, 700), "#fff", lh = 19.5f).also { it.p(12f, 16f, 12f, 16f); it.bg = "#5a2e44"; it.radius = 14f }
            val (w, h) = nb.measure(W * .8f); nb.place((W - w) / 2, H - 90f - h, w, h); nb.draw(c2, now); postInvalidateDelayed(200) } }
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (kind == null) return false
        val d = resources.displayMetrics.density
        if (kind == "update") { if (e.actionMasked == MotionEvent.ACTION_UP && updR.contains(e.x / d, e.y / d)) onUpdate?.invoke(); return true }
        if (e.actionMasked == MotionEvent.ACTION_UP && !closeR.isEmpty && closeR.contains(e.x / d, e.y / d)) { kind = null; invalidate(); onClose?.invoke() }
        return true
    }
}
