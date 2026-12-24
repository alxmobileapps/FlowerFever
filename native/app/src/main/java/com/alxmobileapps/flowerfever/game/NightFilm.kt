package com.alxmobileapps.flowerfever.game

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.VideoView
import com.alxmobileapps.flowerfever.ui.Css

/**
 * "The night gardens open" film after Level 1000 (nightIntro): day music stops, the film plays on a deep night
 * background, the night music comes in at 18 seconds, and Close appears at the end (or if the film stalls).
 */
class NightFilm(val act: Activity, val frame: FrameLayout, val sound: com.alxmobileapps.flowerfever.ui.Sound?, val done: () -> Unit) {
    private val d = act.resources.displayMetrics.density
    private lateinit var root: FrameLayout; private lateinit var video: VideoView; private lateinit var wait: TextView; private lateinit var close: TextView
    private var sung = false; private var last = -1; private var still = 0; private var shown = false
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())
    fun start() {
        sound?.music(false)
        root = FrameLayout(act).apply { setBackgroundColor(Color.parseColor("#140c30")); isClickable = true }
        video = VideoView(act).apply { alpha = 0f }
        val vh = (frame.height).coerceAtLeast(1); val vw = minOf((frame.width * 1.1f).toInt(), (vh * .5625f).toInt())
        root.addView(video, FrameLayout.LayoutParams(vw, (vw / .5625f).toInt(), Gravity.CENTER))
        wait = TextView(act).apply { text = "Please wait..."; textSize = 24f; typeface = Css.face(Css.NUNITO, 900); setTextColor(Color.parseColor("#7a3a52"))
            background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 24 * d; setColor(Color.parseColor("#fff8ec")); setStroke((4 * d).toInt(), Color.parseColor("#f3b6cc")) }
            setPadding((30 * d).toInt(), (22 * d).toInt(), (30 * d).toInt(), (22 * d).toInt()) }
        root.addView(wait, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        close = TextView(act).apply { text = "Close"; textSize = 22f; typeface = Css.face(Css.BALOO, 800); setTextColor(Color.WHITE); gravity = Gravity.CENTER; minWidth = (220 * d).toInt(); minHeight = (60 * d).toInt()
            background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#ff8ab4"), Color.parseColor("#e8467e"))).apply { cornerRadius = 18 * d }
            visibility = android.view.View.GONE; setOnClickListener { finish() } }
        root.addView(close, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = (28 * d).toInt() + (frame.rootWindowInsets?.systemWindowInsetBottom ?: 0) })
        frame.addView(root, FrameLayout.LayoutParams(-1, -1))
        sound?.pick(1000)   // the night music is ready (still silent)
        try { video.setVideoURI(android.net.Uri.parse("android.resource://${act.packageName}/raw/night_opens")) } catch (e: Exception) { canClose() }
        video.setOnPreparedListener { mp -> if (sound?.soundOn == false) mp.setVolume(0f, 0f); video.start() }
        video.setOnCompletionListener { canClose() }
        video.setOnErrorListener { _, _, _ -> canClose(); true }
        beat()
    }
    private fun sing() { if (sung) return; sung = true; sound?.pick(1000); sound?.music(sound.soundOn) }
    private fun canClose() { wait.visibility = android.view.View.GONE; close.visibility = android.view.View.VISIBLE; sing() }
    private fun beat() {
        if (!root.isAttachedToWindow && shown) return
        val p = try { video.currentPosition } catch (e: Exception) { 0 }
        if (!shown && p > 50) { shown = true; video.alpha = 1f; wait.visibility = android.view.View.GONE }
        if (p >= 18000) sing()
        if (close.visibility != android.view.View.VISIBLE) { if (p == last) { if (++still >= (if (shown) 12 else 30) * 10) canClose() } else { still = 0; last = p } }   // a film that can't load never traps the player
        ui.postDelayed({ beat() }, 100)
    }
    fun pause() { try { video.pause() } catch (_: Exception) {} }
    fun resume() { if (close.visibility != android.view.View.VISIBLE) try { video.start() } catch (_: Exception) {} }
    private fun finish() { try { video.stopPlayback() } catch (_: Exception) {}; root.animate().alpha(0f).setDuration(600).withEndAction { frame.removeView(root) }.start(); done() }
}
