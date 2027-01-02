package com.alxmobileapps.flowerfever.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import com.alxmobileapps.flowerfever.game.Game
import com.alxmobileapps.flowerfever.game.Goal
import com.alxmobileapps.flowerfever.game.TurnEnd
import kotlinx.coroutines.*
import org.json.JSONObject
import kotlin.math.*
import kotlin.math.roundToInt

/**
 * The play screen as one hardware-accelerated view: GameScreen draws it each frame (in dp), touches on the board
 * become swaps exactly like the original pointer handlers, taps on the HUD go to [onMenu] / [onGoals] / [onLifeline].
 */
@SuppressLint("ViewConstructor")
class GameView(context: Context, levels: List<JSONObject>, val sound: Sound?) : View(context) {
    val art = Art(context).also { Css.init(context.assets) }
    val game = Game(levels)
    val scene = BoardScene(art, game).also { game.fx = it }
    private val bmpCache = HashMap<String, Bitmap?>()
    val screen = GameScreen(art, scene) { name -> bmpCache.getOrPut(name) { try { context.assets.open(name).use { BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } }
    val scope = MainScope()
    private val c2 = Ctx(Canvas())
    private var last = 0L
    var onTurnEnd: ((TurnEnd) -> Unit)? = null
    var onMenu: (() -> Unit)? = null; var onGoals: (() -> Unit)? = null; var onLifeline: (() -> Unit)? = null
    /** system bars (px) */
    var insetTop = 0; var insetBottom = 0
    private var started = false
    /** an active lifeline: shovel, swap, magic or switch (null = normal play) */
    var boosterMode: String? = null; private var swapFirst: IntArray? = null
    var onBoosterDone: ((String) -> Unit)? = null; var onSwitchPaid: (() -> Unit)? = null
    val overlay = Overlay()
    /** the Home screen, drawn instead of the game while open */
    var home: HomeScreen? = null
    var homeOpen = false
    fun openHome(h: HomeScreen) { home = h; homeOpen = true; overlay.hide(); val d = resources.displayMetrics.density; h.build(width / d, (height - insetTop - insetBottom) / d); invalidate() }
    fun closeHome() { homeOpen = false }
    /** the level map, drawn over everything while open */
    var map: MapScreen? = null
    fun openMap(m: MapScreen, page: Int? = null) { map?.release(); map = m; overlay.hide(); val d = resources.displayMetrics.density; m.open(width / d, (height - insetTop - insetBottom) / d, page); invalidate() }
    fun closeMap() { map?.release(); map = null }
    /** My Garden, drawn over everything while open (the diamond shop can still pop up over it) */
    var garden: com.alxmobileapps.flowerfever.garden.GardenScreen? = null
    fun openGarden(g: com.alxmobileapps.flowerfever.garden.GardenScreen) { garden = g; overlay.hide(); val d = resources.displayMetrics.density; overlay.W = width / d; overlay.H = (height - insetTop - insetBottom) / d; g.open(width / d, (height - insetTop - insetBottom) / d); invalidate() }
    fun closeGarden() { garden = null }
    private var gDownX = 0f; private var gLastX = 0f; private var gDownY = 0f; private var gLastY = 0f; private var gDrag = false
    private var mapLastY = 0f; private var mapDownY = 0f; private var mapDownX = 0f; private var mapDrag = false; private var mapT = 0L; private var mapV = 0f
    private var needBackdrop = false

    init {
        // drawn straight to the screen: an extra full-screen layer every frame only cost speed
        overlay.onOpen = { needBackdrop = true }
        scene.screen = object : BoardScene.Screen {
            override fun sfx(name: String, n: Int) { sound?.sfx(name, n) }
            override fun haptic(kind: String) { sound?.haptic(kind) }
            override fun shake(mag: Int) = screen.shake(mag, scene.now())
            override fun praise(text: String) { praiseQueue(text) }
            override fun bigPraise(text: String) { clearPraise(); showPraise(text, true); praiseUntil = max(praiseUntil, scene.now() + 2000); screen.shake(if (text == "Phenomenal!") 12 else if (text == "Amazing!") 6 else 9, scene.now()); sound?.haptic("big") }
            override fun flyIcon(g: Goal, r: Float, c: Float) { screen.flyIcon(g, r, c, scene.now()) { g.shown = max(g.left, g.shown - 1); screen.bumpT[g] = scene.now() } }
            override fun renderGoal(g: Goal) {}
            override fun hud() = screen.hudChanged(scene.now())
            override fun celebrate(level: Int) { screen.celebrate(level, scene.now()); val nn = min(level, 9)
                if (level >= 4 && screen.pops.size < 100) for (k in 0 until ceil(min(4, nn - 2) * .75).toInt()) {
                    val cx = screen.frame.left + screen.frame.width() * (.15f + kotlin.random.Random.nextFloat() * .7f); val cy = screen.frame.top + screen.frame.height() * (.1f + kotlin.random.Random.nextFloat() * .6f)
                    screen.popBurst(cx, cy, 12, .25f, .2f, .12f, 16f, 12f, 1300f, k * 140f) }
                if (level >= 4) screen.shake(min(14, (6 + nn * 1.2f).toInt()), scene.now())
                if (level >= 3) sound?.sfx("fever", level) }
            override fun celebrateEnd() = screen.celebrateEnd(scene.now())
            override fun boardPetals(r: Float, c: Float, n: Int) = screen.boardPetals(r, c, n)
            override fun showerStart() { screen.ffOn = false; screen.cover = false; screen.showerBtnsAt = scene.now() + 600 }
            override fun showerDone() { screen.showerBtnsAt = 0L; screen.ffOn = false; screen.cover = false }
            override fun showerFinale() { val cx = screen.frame.centerX(); val cy = screen.frame.top + screen.frame.height() * .3f; screen.popBurst(cx, cy, 12, .28f, .22f, .14f, 20f, 16f, 500f) }
        }
    }

    // ---- praise queue (praise / showPraise / nextPraise of the original) ----
    private var praiseUntil = 0L; private val praiseQ = ArrayList<String>(); private var praiseJob: Job? = null; private var praiseWord = ""
    private fun praiseQueue(text: String) {
        val now = scene.now()
        if (now < praiseUntil || praiseQ.isNotEmpty()) {
            if (praiseQ.contains(text) || (praiseWord == text && now < praiseUntil)) return
            praiseQ.add(text); if (praiseQ.size > 2) praiseQ.removeAt(0)
            if (praiseJob == null) praiseJob = scope.launch { delay(max(30L, praiseUntil - now)); nextPraise() }
            return
        }
        showPraise(text, false)
    }
    private fun nextPraise() { praiseJob = null; if (praiseQ.isNotEmpty()) showPraise(praiseQ.removeAt(0), false); if (praiseQ.isNotEmpty()) praiseJob = scope.launch { delay(max(30L, praiseUntil - scene.now())); nextPraise() } }
    private fun clearPraise() { praiseQ.clear(); praiseJob?.cancel(); praiseJob = null; praiseUntil = 0 }
    private fun showPraise(text: String, big: Boolean) {
        val vd = sound?.voiceDuration(text)?.let { if (it > 0) it + 150 else 0 } ?: 0
        praiseUntil = scene.now() + max(1400L, vd); praiseWord = text
        screen.showPraise(text, big, scene.now()); sound?.sfx("praise", 1); sound?.say(text)
    }

    fun startLevel(i: Int, challenge: Boolean = false) {
        boosterMode = null; swapFirst = null; screen.lifeImage = null; screen.showerBtnsAt = 0L; screen.cover = false; screen.ffOn = false; scene.showerTurbo = false; scene.fastFwd = false
        game.start(i, challenge); scene.reset(); scene.busy = false; started = true
        screen.background(i); relayout(); screen.hudChanged(scene.now()); screen.fillShown = 0f
        invalidate()
    }
    private fun relayout() { if (width == 0 || !started) return; val d = resources.displayMetrics.density; art.DPR = d; screen.layout(width / d, (height - insetTop - insetBottom) / d); screen.extTop = insetTop / d; screen.extBottom = insetBottom / d; overlay.W = screen.W; overlay.H = screen.H; overlay.place() }
    // the real screen size (the game screen is only laid out once a level has started, so cards opened from Home used a default size)
    fun show(card: Box) { if (width > 0) { val d = resources.displayMetrics.density; overlay.W = width / d; overlay.H = (height - insetTop - insetBottom) / d; overlay.extTop = insetTop / d; overlay.extBottom = insetBottom / d } else { overlay.W = screen.W; overlay.H = screen.H }
        overlay.show(card, scene.now()); invalidate() }
    fun hide() { overlay.hide() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) = relayout()
    /** the system bars were hidden or shown: lay the open screen out again */
    fun insetsChanged() { voidTouch(); relayout(); val hm = home; if (homeOpen && hm != null && width > 0) { val d = resources.displayMetrics.density; hm.build(width / d, (height - insetTop - insetBottom) / d); overlay.W = width / d; overlay.H = (height - insetTop - insetBottom) / d; overlay.place() }; invalidate() }

    override fun onDraw(canvas: Canvas) {
        garden?.let { gd ->
            val d = resources.displayMetrics.density; art.DPR = d; val t = scene.now()
            c2.reset(canvas); c2.setTransform(d, 0f, 0f, d, 0f, insetTop.toFloat()); gd.draw(c2, t); if (overlay.open) overlay.draw(c2, t)
            postInvalidateOnAnimation(); return
        }
        map?.let { mp ->
            val d = resources.displayMetrics.density; art.DPR = d
            c2.reset(canvas); c2.setTransform(d, 0f, 0f, d, 0f, insetTop.toFloat()); mp.draw(c2, scene.now())
            postInvalidateOnAnimation(); return
        }
        val hm = home
        if (homeOpen && hm != null) {
            val d = resources.displayMetrics.density; art.DPR = d
            c2.reset(canvas); c2.setTransform(d, 0f, 0f, d, 0f, insetTop.toFloat()); val t = scene.now()
            hm.draw(c2, t); if (overlay.open) overlay.draw(c2, t)
            postInvalidateOnAnimation(); return
        }
        if (!started) return
        val pf0 = if (screen.perfOn) System.nanoTime() else 0L
        val t = scene.now(); val dt = min(100L, t - last).toFloat().coerceAtLeast(0f); last = t
        if (scene.showerTurbo) repeat(30) { scene.gameOff += 40; scene.update(t, 40f) } else scene.update(t, if (scene.fastFwd) dt * scene.SHOWER_FAST_SPEED else dt)
        val pfU = if (screen.perfOn) System.nanoTime() - pf0 else 0L
        val d = art.DPR
        if (overlay.open && needBackdrop) {   // a picture of the screen behind the card, blurred once
            needBackdrop = false
            val bw = max(1, (screen.W * d).roundToInt()); val bh = max(1, (screen.H * d).roundToInt())
            val shot = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888); val sc = Ctx(Canvas(shot))
            sc.setTransform(d, 0f, 0f, d, 0f, 0f); screen.draw(sc, t); overlay.backdrop = Overlay.blurred(shot, d); shot.recycle()
        }
        c2.reset(canvas)
        c2.setTransform(d, 0f, 0f, d, 0f, insetTop.toFloat())
        if (overlay.open && overlay.backdrop != null) overlay.draw(c2, t) else { screen.draw(c2, t); if (overlay.open) overlay.draw(c2, t) }
        if (screen.perfOn) { perfFrame(System.nanoTime() - pf0, pfU); if (com.alxmobileapps.flowerfever.BuildConfig.DEBUG) perfDraw(canvas) }
        postInvalidateOnAnimation()
    }
    // test copy only: every 2 s, how long a frame took to draw (ms) and where the time went
    private var pfN = 0; private var pfTot = 0L; private var pfUpd = 0L; private var pfMax = 0L; private var pfSlow = 0; private var pfLast = 0L; private var pfGap = 0; private var pfAt = 0L
    private fun perfLog(line: String) { android.util.Log.i("FFPERF", line); try { java.io.File(context.filesDir, "perf.txt").appendText(line + "\n") } catch (_: Exception) {} }
    private var pfShow = ""; private val pfPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private fun perfDraw(canvas: Canvas) {
        if (pfShow.isEmpty()) return; val d = resources.displayMetrics.density
        pfPaint.textSize = 11 * d; pfPaint.color = 0xCC000000.toInt(); val w = pfPaint.measureText(pfShow)
        canvas.drawRect(0f, insetTop.toFloat(), w + 12 * d, insetTop + 18 * d, pfPaint)
        pfPaint.color = 0xFFFFFF66.toInt(); canvas.drawText(pfShow, 6 * d, insetTop + 13 * d, pfPaint)
    }
    private fun perfFrame(tot: Long, upd: Long) {
        val now = System.nanoTime(); if (pfLast != 0L && now - pfLast > 25_000_000L) pfGap++; pfLast = now
        pfN++; pfTot += tot; pfUpd += upd; pfMax = max(pfMax, tot); if (tot > 8_000_000L) pfSlow++
        if (pfAt == 0L) pfAt = now
        if (now - pfAt > 2_000_000_000L) {
            val p = screen.perf; val n = pfN.toDouble(); fun ms(v: Long) = "%.2f".format(v / 1e6 / n)
            perfLog("frames=$pfN gaps>25ms=$pfGap draw>8ms=$pfSlow avg=${ms(pfTot)} max=${"%.1f".format(pfMax / 1e6)} update=${ms(pfUpd)} cover=${ms(p[0])} rays=${ms(p[1])} glow=${ms(p[2])} board=${ms(p[3])} praise=${ms(p[4])} hud=${ms(p[5])} party=${ms(p[6])} flies=${ms(p[7])} btns=${ms(p[8])} pops=${screen.pops.size} busy=${scene.busy}")
            // test copy: the same numbers on screen, so a phone or tablet test shows where the time goes
            val names = arrayOf("cover", "rays", "glow", "board", "praise", "hud", "party", "flies", "btns")
            val top = p.indices.sortedByDescending { p[it] }.take(3).joinToString(" ") { "${names[it]} ${ms(p[it])}" }
            pfShow = "${"%.0f".format(pfN / ((now - pfAt) / 1e9))} fps · draw ${ms(pfTot)} ms · $top · ${width}x$height ${if (isHardwareAccelerated) "GPU" else "CPU!"}"
            pfN = 0; pfTot = 0; pfUpd = 0; pfMax = 0; pfSlow = 0; pfGap = 0; pfAt = now; p.fill(0)
        }
    }

    private var ovDownY = 0f; private var ovLastY = 0f; private var ovDrag = false
    private fun overlayTouch(e: MotionEvent, py: Float, px: Float) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { ovDownY = py; ovLastY = py; ovDrag = false; overlay.down(px, py) }
            MotionEvent.ACTION_MOVE -> { if (abs(py - ovDownY) > 8) ovDrag = true; if (ovDrag) { overlay.drag(py - ovLastY); invalidate() }; ovLastY = py }
            MotionEvent.ACTION_UP -> if (!ovDrag) overlay.tap(px, py)
        }
    }
    private fun cellAt(x: Float, y: Float): IntArray { val d = art.DPR; return intArrayOf(floor(((y - insetTop) / d - screen.boardY) / art.CELL).toInt(), floor((x / d - screen.boardX) / art.CELL).toInt()) }
    private var downX = 0f; private var downY = 0f

    @SuppressLint("ClickableViewAccessibility")
    private var homeDownX = 0f; private var homeLastX = 0f; private var homeDrag = false
    /** A tap counts only if the finger stayed put. Swiping up from the bottom edge to bring back Android's buttons
     *  (the bars are hidden) pressed the Home buttons under the finger (Dec 27 video). So: a touch that starts on the
     *  bottom edge, moves more than 10 dp, or is still down when the system bars appear, is never a tap. */
    private var tX = 0f; private var tY = 0f; private var tMoved = false; private var tVoid = false
    fun voidTouch() { tVoid = true }
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val dn = resources.displayMetrics.density
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { tX = e.x; tY = e.y; tMoved = false; tVoid = e.y > height - 24 * dn }
            MotionEvent.ACTION_MOVE -> if (hypot(e.x - tX, e.y - tY) > 10 * dn) tMoved = true
            MotionEvent.ACTION_POINTER_DOWN -> tVoid = true
        }
        if (e.actionMasked == MotionEvent.ACTION_UP && (tVoid || tMoved) && !(map != null && mapDrag && !tVoid)) {
            val c = MotionEvent.obtain(e); c.action = MotionEvent.ACTION_CANCEL; route(c); c.recycle(); return true
        }
        return route(e)
    }
    private fun route(e: MotionEvent): Boolean {
        garden?.let { gd ->
            val d = resources.displayMetrics.density; val px = e.x / d; val py = (e.y - insetTop) / d
            if (overlay.open) { overlayTouch(e, py, px); return true }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { gDownY = py; gLastY = py; gDownX = px; gLastX = px; gDrag = false; gd.down(px, py) }
                MotionEvent.ACTION_MOVE -> { if (abs(py - gDownY) > 8 || abs(px - gDownX) > 8) gDrag = true; if (gDrag) gd.drag(px - gLastX, py - gLastY); gLastY = py; gLastX = px }
                MotionEvent.ACTION_UP -> if (!gDrag) gd.tap(px, py)
            }
            return true
        }
        map?.let { mp ->
            val d = resources.displayMetrics.density; val px = e.x / d; val py = (e.y - insetTop) / d; val now = scene.now()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { mapDownY = py; mapDownX = px; mapLastY = py; mapDrag = false; mapT = now; mapV = 0f; mp.fling(0f) }
                MotionEvent.ACTION_MOVE -> { if (abs(py - mapDownY) > 8) mapDrag = true; if (mapDrag) { val dt = max(1L, now - mapT); mapV = (py - mapLastY) / dt; mp.drag(py - mapLastY) }; mapLastY = py; mapT = now }
                MotionEvent.ACTION_UP -> if (!mapDrag) mp.tap(px, py) else mp.fling(mapV)
            }
            return true
        }
        val hm = home
        if (homeOpen && hm != null) {
            val d = resources.displayMetrics.density; val px = e.x / d; val py = (e.y - insetTop) / d
            if (overlay.open) { overlayTouch(e, py, px); return true }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { homeDownX = px; homeLastX = px; homeDrag = false; if (hm.mapRect().contains(px, py)) hm.stopIntro() }
                MotionEvent.ACTION_MOVE -> { if (hm.mapRect().contains(homeDownX, py) || homeDrag) { if (abs(px - homeDownX) > 8) homeDrag = true; if (homeDrag) hm.drag(px - homeLastX) }; homeLastX = px }
                MotionEvent.ACTION_UP -> if (!homeDrag) hm.tap(px, py)
            }
            return true
        }
        if (!started) return true
        val b = game.board; val d = art.DPR; val px = e.x / d; val py = (e.y - insetTop) / d
        if (overlay.open) { overlayTouch(e, py, px); return true }
        // Level 1 training: while the power-up bubble is up, only its OK answers
        if (screen.teach != null) { if (e.actionMasked == MotionEvent.ACTION_UP) { screen.teachTap(px, py); invalidate() }; return true }
        // Level 1 training: only the board answers (the rest is dimmed); the game itself allows only the shown swap
        if (game.training && scene.forcedHint != null) { val (cr, cc) = cellAt(e.x, e.y); if (cr !in 0 until b.rows || cc !in 0 until b.cols) return true }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (screen.showerBtnsAt != 0L && screen.ffRect.contains(px, py)) { scene.fastFwd = !scene.fastFwd; screen.ffOn = scene.fastFwd; sound?.haptic("tap"); return true }
                if (screen.showerBtnsAt != 0L && screen.skipRect.contains(px, py)) { scene.showerTurbo = true; scene.fastFwd = false; screen.ffOn = false; screen.showerBtnsAt = 0L; screen.cover = true; sound?.haptic("tap"); return true }
                if (screen.menuBtn.contains(px, py)) { onMenu?.invoke(); return true }
                if (screen.lifeBtn.contains(px, py)) { onLifeline?.invoke(); return true }
                if (screen.goalsArea.contains(px, py) || screen.helpBtn.contains(px, py)) { onGoals?.invoke(); return true }
                if (scene.busy) return true
                val (r, c) = cellAt(e.x, e.y).toList(); if (!b.inB(r, c) || b.mask[r][c] != 1) return true
                scene.lastInput = scene.now(); scene.hint = null
                when (boosterMode) {
                    "shovel" -> { val m = "shovel"; boosterMode = null; scene.busy = true; scope.launch { val end = game.shovel(r, c); scene.busy = end == TurnEnd.WON || end == TurnEnd.LOST; scene.lastInput = scene.now(); onBoosterDone?.invoke(m); onTurnEnd?.invoke(end) }; return true }
                    "magic" -> { scene.busy = true; scope.launch { val ok = game.magic(r, c); if (ok) { boosterMode = null; onBoosterDone?.invoke("magic") }; scene.busy = false; scene.lastInput = scene.now() }; return true }
                    "switch" -> { val p = b.grid[r][c]; if (p == null || p.frozen) { if (p != null) p.nope = scene.now(); sound?.sfx("bad"); return true }
                        val f = swapFirst; if (f == null) { swapFirst = intArrayOf(r, c); scene.selected = intArrayOf(r, c); sound?.sfx("pick"); return true }
                        if (f[0] == r && f[1] == c) { swapFirst = null; scene.selected = null; return true }
                        swapFirst = null; scene.selected = null; boosterMode = null; scene.busy = true
                        scope.launch { onSwitchPaid?.invoke(); onBoosterDone?.invoke("switch"); val end = game.switchPieces(f[0], f[1], r, c); scene.busy = end == TurnEnd.WON || end == TurnEnd.LOST; scene.lastInput = scene.now(); onTurnEnd?.invoke(end) }; return true }
                    "swap" -> { val f = swapFirst; if (f != null && abs(f[0] - r) + abs(f[1] - c) == 1) { swapFirst = null; scene.selected = null; boosterMode = null; onBoosterDone?.invoke("swap"); swap(f[0], f[1], r, c, true) } else { swapFirst = intArrayOf(r, c); scene.selected = intArrayOf(r, c) }; return true }
                }
                scene.down = BoardScene.Down(r, c); downX = e.x; downY = e.y; sound?.sfx("pick")
            }
            MotionEvent.ACTION_MOVE -> {
                val dn = scene.down ?: return true; if (dn.moved || scene.busy) return true
                val dx = (e.x - downX) / d; val dy = (e.y - downY) / d; val S = art.CELL
                if (abs(dx) > abs(dy)) { dn.ox = (dx / S).coerceIn(-.28f, .28f); dn.oy = 0f } else { dn.oy = (dy / S).coerceIn(-.28f, .28f); dn.ox = 0f }
                if (max(abs(dx), abs(dy)) < S * .35f) return true
                dn.moved = true
                val (dr, dc) = if (abs(dx) > abs(dy)) 0 to sign(dx).toInt() else sign(dy).toInt() to 0
                val r2 = dn.r + dr; val c2 = dn.c + dc
                if (b.inB(r2, c2)) swap(dn.r, dn.c, r2, c2)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val dd = scene.down ?: return true; scene.down = null
                if (dd.moved || scene.busy || e.actionMasked == MotionEvent.ACTION_CANCEL) return true
                val s = scene.selected
                if (s != null && abs(s[0] - dd.r) + abs(s[1] - dd.c) == 1) { scene.selected = null; swap(s[0], s[1], dd.r, dd.c) }
                else if (s != null && s[0] == dd.r && s[1] == dd.c) scene.selected = null
                else scene.selected = intArrayOf(dd.r, dd.c)
            }
        }
        return true
    }

    fun swap(r1: Int, c1: Int, r2: Int, c2: Int, forced: Boolean = false) {
        if (scene.busy) return
        scene.busy = true; scene.selected = null
        scope.launch {
            val did = game.trySwap(r1, c1, r2, c2, forced)
            val end = if (did) game.afterTurn() else TurnEnd.NOTHING
            scene.busy = end == TurnEnd.WON || end == TurnEnd.LOST
            scene.lastInput = scene.now()
            if (did) onTurnEnd?.invoke(end)
        }
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); scope.cancel() }
}
