package com.alxmobileapps.flowerfever.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import com.alxmobileapps.flowerfever.game.Game
import com.alxmobileapps.flowerfever.game.TurnEnd
import kotlinx.coroutines.*
import kotlin.math.*

/**
 * The play board: draws BoardScene every frame (hardware-accelerated canvas) and turns touches into swaps, exactly
 * like the original's pointer handlers (press lifts the flower, drag past 35% of a tile swaps, tap-tap swaps).
 */
@SuppressLint("ViewConstructor")
class BoardView(context: Context, val art: Art, levels: List<org.json.JSONObject>) : View(context) {
    val game = Game(levels)
    val scene = BoardScene(art, game).also { game.fx = it }
    val scope = MainScope()
    private val c2 = Ctx(Canvas())
    private var last = 0L
    /** board position inside the view (dp) */
    var ox = 0f; var oy = 0f
    var onTurnEnd: ((TurnEnd) -> Unit)? = null
    var maxCell = 64f

    init { setLayerType(LAYER_TYPE_HARDWARE, null) }

    fun startLevel(i: Int, challenge: Boolean = false) {
        game.start(i, challenge); scene.reset(); scene.busy = false; layoutBoard(); invalidate()
    }
    private fun layoutBoard() {
        if (width == 0) return
        val d = resources.displayMetrics.density; art.DPR = d
        val w = width / d; val h = height / d; val cols = game.board.cols; val rows = game.board.rows
        art.CELL = floor(min(min((w - 8) / cols, (h - 8) / rows), maxCell))
        ox = (w - art.CELL * cols) / 2; oy = (h - art.CELL * rows) / 2
    }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { if (runCatching { game.board }.isSuccess) layoutBoard() }

    override fun onDraw(canvas: Canvas) {
        if (runCatching { game.board }.isFailure) return
        val t = scene.now(); val dt = min(100L, t - last).toFloat().coerceAtLeast(0f); last = t
        if (scene.showerTurbo) repeat(30) { scene.gameOff += 40; scene.update(t, 40f) } else scene.update(t, if (scene.fastFwd) dt * scene.SHOWER_FAST_SPEED else dt)
        c2.reset(canvas); val d = art.DPR
        c2.setTransform(d, 0f, 0f, d, ox * d, oy * d)
        scene.draw(c2, t)
        postInvalidateOnAnimation()
    }

    private fun cellAt(x: Float, y: Float): IntArray { val d = art.DPR; return intArrayOf(floor((y / d - oy) / art.CELL).toInt(), floor((x / d - ox) / art.CELL).toInt()) }
    private var downX = 0f; private var downY = 0f

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val b = game.board
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (scene.busy) return true
                val (r, c) = cellAt(e.x, e.y).toList(); if (!b.inB(r, c) || b.mask[r][c] != 1) return true
                scene.lastInput = scene.now(); scene.hint = null
                scene.down = BoardScene.Down(r, c); downX = e.x; downY = e.y; scene.sfx("pick", 1)
            }
            MotionEvent.ACTION_MOVE -> {
                val dn = scene.down ?: return true; if (dn.moved || scene.busy) return true
                val d = art.DPR; val dx = (e.x - downX) / d; val dy = (e.y - downY) / d; val S = art.CELL
                if (abs(dx) > abs(dy)) { dn.ox = (dx / S).coerceIn(-.28f, .28f); dn.oy = 0f } else { dn.oy = (dy / S).coerceIn(-.28f, .28f); dn.ox = 0f }
                if (max(abs(dx), abs(dy)) < S * .35f) return true
                dn.moved = true
                val (dr, dc) = if (abs(dx) > abs(dy)) 0 to sign(dx).toInt() else sign(dy).toInt() to 0
                val r2 = dn.r + dr; val c2 = dn.c + dc
                if (b.inB(r2, c2)) swap(dn.r, dn.c, r2, c2)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val d = scene.down ?: return true; scene.down = null
                if (d.moved || scene.busy || e.actionMasked == MotionEvent.ACTION_CANCEL) return true
                val s = scene.selected
                if (s != null && abs(s[0] - d.r) + abs(s[1] - d.c) == 1) { scene.selected = null; swap(s[0], s[1], d.r, d.c) }
                else if (s != null && s[0] == d.r && s[1] == d.c) scene.selected = null
                else scene.selected = intArrayOf(d.r, d.c)
            }
        }
        return true
    }

    fun swap(r1: Int, c1: Int, r2: Int, c2: Int) {
        if (scene.busy) return
        scene.busy = true; scene.selected = null
        scope.launch {
            val did = game.trySwap(r1, c1, r2, c2)
            val end = if (did) game.afterTurn() else TurnEnd.NOTHING
            scene.busy = end == TurnEnd.WON || end == TurnEnd.LOST
            scene.lastInput = scene.now()
            if (did) onTurnEnd?.invoke(end)
        }
    }

    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); scope.cancel() }
}

