package com.alxmobileapps.flowerfever.ui

import com.alxmobileapps.flowerfever.game.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlin.math.*
import kotlin.random.Random

/**
 * Everything that moves on the board, and how it is drawn each frame: update() and draw() of the current game,
 * with its effect lists (parts, fx, popups, shocks, dying, flyers, tongues, spores). It is also the game's Fx, so the
 * ported rules (Game.kt) trigger exactly the same effects at the same moments.
 */
class BoardScene(val art: Art, val game: Game) : Fx() {
    // ---- the clock (T() and gameNow() of the original) ----
    private val t0 = System.nanoTime()
    var gameOff = 0L
    override fun now(): Long = (System.nanoTime() - t0) / 1_000_000
    override fun gameNow(): Long = now() + gameOff
    var fastFwd = false; var showerTurbo = false
    val SHOWER_FAST_SPEED = 3
    var quality = 2
    private val QF = floatArrayOf(.3f, .55f, 1f)
    fun qf() = QF[quality] * (if (game.board.inShower) .7f else 1f)
    private fun rnd() = Random.nextDouble().toFloat()
    private fun rndI(n: Int) = Random.nextInt(n)

    /** the screen around the board: HUD, praise words, goal icons, the big party layer, sounds */
    interface Screen {
        fun sfx(name: String, n: Int) {}
        fun haptic(kind: String) {}
        fun shake(mag: Int) {}
        fun praise(text: String) {}
        fun bigPraise(text: String) {}
        fun flyIcon(g: Goal, r: Float, c: Float) { g.shown = g.left; renderGoal(g) }
        fun renderGoal(g: Goal) {}
        fun hud() {}
        fun celebrate(level: Int) {}
        fun celebrateEnd() {}
        fun boardPetals(r: Float, c: Float, n: Int) {}
        fun showerStart() {}
        fun showerFinale() {}
        fun showerDone() {}
    }
    var screen: Screen = object : Screen {}

    // ---- effect lists ----
    class Part(var x: Float, var y: Float, var vx: Float, var vy: Float, var rot: Float, var vr: Float, var life: Float, val max: Float, val kind: String, val col: String, val size: Float, val g: Float? = null)
    class Effect(val k: String, val t0: Long, val dur: Long) {
        var dir = 'h'; var idx = 0; var color = 0; var width = 1; var a = 0; var b = 0
        var x = 0f; var y = 0f; var R = 0f; var thin = false; var maxR = 0f
        var x1 = 0f; var y1 = 0f; var x2 = 0f; var y2 = 0f
    }
    class Popup(val x: Float, val y: Float, val text: String, val color: String, val t0: Long)
    class Shock(val t0: Long, val speed: Float = .011f, val width: Float = 1.3f, val str: Float = .26f, val maxR: Float = 4.5f, val line: Char? = null, val idx: Int = 0, val r: Int = 0, val c: Int = 0)
    class Dying(val p: Piece, val t0: Long, val x: Float, val y: Float)
    class Flyer(val sx: Float, val sy: Float, val ex: Float, val ey: Float, val t0: Long, val dur: Long, val color: Int) { val trail = ArrayList<FloatArray>(); var side = 0f }
    class Tongue(val r: Int, val c: Int, val x: Float, val y: Float, val t0: Long, val color: Int)
    class Spore(val sx: Int, val sy: Int, val ex: Int = 0, val ey: Int = 0, val t0: Long, val dur: Long = 0, val frog: Boolean = false, val flash: Boolean = false, val small: Boolean = false, val lit: Boolean = false)
    class SporeShow(val t0: Long) { var end = 0L }

    val parts = ArrayList<Part>(); val fxl = ArrayList<Effect>(); val popups = ArrayList<Popup>(); val shocks = ArrayList<Shock>()
    val dying = ArrayList<Dying>(); val flyers = ArrayList<Flyer>(); val tongues = ArrayList<Tongue>(); val spores = ArrayList<Spore>()
    var sporeShowS: SporeShow? = null
    val crackT = HashMap<Int, Long>(); val frogSwellT = HashMap<Int, Long>(); val liftT = HashMap<Int, Long>()
    val fanDraw = ArrayList<Art.FanDraw>()
    private val settleWaiters = ArrayList<CompletableDeferred<Unit>>()
    var showerEffectAt = Long.MIN_VALUE / 2
    val SHOWER_EFFECT_MS = 500L

    // ---- input state drawn by the board (set by the view) ----
    class Down(val r: Int, val c: Int) { var ox = 0f; var oy = 0f; var moved = false }
    var down: Down? = null; var selected: IntArray? = null; var busy = false
    var hint: List<IntArray>? = null; var hintT = 0L; var hintOff = false; var lastInput = 0L; var lastNoMoveCheck = 0L
    var night = false

    fun reset() {
        parts.clear(); fxl.clear(); popups.clear(); shocks.clear(); dying.clear(); flyers.clear(); tongues.clear(); spores.clear(); sporeShowS = null
        crackT.clear(); frogSwellT.clear(); liftT.clear(); hint = null; lastInput = now()
        fanDraw.clear(); for (f in game.fans) fanDraw.add(Art.FanDraw(if (f.dir == 1) f.a - 1 else f.b + 1, f.r, f.dir, f.a, f.b))
        night = game.L.optInt("n") > 1000
    }

    // ================= Fx: the hooks the rules call =================
    override suspend fun sleep(ms: Long) {
        if (showerTurbo) { gameOff += ms; return }
        delay(if (fastFwd) ms / SHOWER_FAST_SPEED else ms)
    }
    override suspend fun settle() {
        val d = CompletableDeferred<Unit>(); settleWaiters.add(d)
        if (showerTurbo) { var i = 0; while (i++ < 400 && settleWaiters.isNotEmpty()) update(now(), 40f) }
        d.await()
    }
    override fun moveTween(p: Piece, r: Int, c: Int, dur: Long) { p.tw = floatArrayOf(p.px, p.py, c.toFloat(), r.toFloat(), now().toFloat(), dur.toFloat()) }
    override fun dying(p: Piece) { dying.add(Dying(p, now(), p.px, p.py)) }
    override fun sfx(name: String, n: Int) = screen.sfx(name, n)
    override fun haptic(kind: String) = screen.haptic(kind)
    override fun shake(power: Int) = screen.shake(power)
    override fun sparkle(r: Int, c: Int, n: Int) = sparkleAt(r.toFloat(), c.toFloat(), n)
    fun sparkleAt(r: Float, c: Float, n0: Int) {
        if (parts.size > 500 * qf()) return; val n = max(1, (n0 * qf()).roundToInt())
        for (i in 0 until n) { val a = rnd() * TAU; parts.add(Part(c + .5f, r + .5f, cos(a) * .004f, sin(a) * .004f, 0f, 0f, 0f, 500f, "spark", if (i % 2 == 1) "#fff" else "#fff3a6", .14f)) }
    }
    override fun burst(r: Float, c: Float, color: Int, n: Int, speed: Float) {
        if (parts.size > 500 * qf()) return
        val col = if (color >= 0) Art.COLORS.getOrNull(color) else null
        val nn = max(2, (n * qf()).roundToInt())
        for (i in 0 until nn) { val a = rnd() * TAU; val v = (.002f + rnd() * .004f) * speed
            parts.add(Part(c + .5f, r + .5f, cos(a) * v, sin(a) * v - .002f, rnd() * TAU, (rnd() - .5f) * .02f, 0f, 600 + rnd() * 400, "petal", if (col != null) (if (i % 3 != 0) col.main else col.light) else Art.COLORS[rndI(6)].main, .1f + rnd() * .08f)) }
        for (i in 0 until 3) parts.add(Part(c + .5f + (rnd() - .5f) * .6f, r + .5f + (rnd() - .5f) * .6f, 0f, -.0008f, 0f, 0f, 0f, 450f, "spark", "#fff", .12f + rnd() * .1f))
    }
    override fun dirt(r: Int, c: Int, ice: Boolean) {
        if (!ice) { val cols = listOf("#8a5a30", "#a8743f", "#5e3b1d", "#c99a62"); var i = 0
            while (i < 9 * qf()) { val a = rnd() * TAU; val v = .002f + rnd() * .004f; parts.add(Part(c + .5f, r + .5f, cos(a) * v, sin(a) * v - .002f, rnd() * TAU, (rnd() - .5f) * .03f, 0f, 600f, "petal", cols[i % 4], .1f + rnd() * .08f)); i++ } }
        else for (i in 0 until 12) { val a = rnd() * TAU; val v = .002f + rnd() * .004f; parts.add(Part(c + .5f, r + .5f, cos(a) * v, sin(a) * v - .002f, rnd() * TAU, (rnd() - .5f) * .03f, 0f, 650f, "petal", if (i % 3 != 0) "rgba(200,238,255,.95)" else "#ffffff", .1f + rnd() * .08f)) }
    }
    override fun crack(r: Int, c: Int) { crackT[r * game.board.cols + c] = now() }
    override fun hiveCracked(h: Hive) { val cells = if (h.big) listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1).map { (y, x) -> (h.r + y) * game.board.cols + h.c + x } else listOf(h.r * game.board.cols + h.c); cells.forEach { crackT[it] = now() } }
    override fun popup(r: Float, c: Float, points: Int, color: Int) { popups.add(Popup(c + .5f, r + .5f, points.toString(), if (color >= 0) Art.col(color).dark else "#8a2550", now())) }
    // ---- Level 1 training: the forced swap glows and a hand shows it; the note card comes from the game flow ----
    var forcedHint: List<IntArray>? = null; var onTeach: (suspend (String) -> Unit)? = null; var onTrainDone: (() -> Unit)? = null
    override fun trainHint(cells: List<IntArray>?, what: String?) { forcedHint = cells; hint = null }
    override suspend fun teach(kind: String) { onTeach?.invoke(kind) }
    override fun trainDone() { onTrainDone?.invoke() }
    override fun popupText(x: Float, y: Float, text: String, color: String) { popups.add(Popup(x, y, text, color, now())) }
    private fun addShock(s: Shock) { shocks.add(s) }
    override fun beam(dir: Char, index: Int, color: Int, width: Int) {
        val COLS = game.board.cols; val ROWS = game.board.rows
        addShock(Shock(now(), line = dir, idx = index, str = .3f, maxR = 3.5f))
        fxl.add(Effect("beam", now(), 880).also { it.dir = dir; it.idx = index; it.color = color; it.width = width; it.a = 0; it.b = (if (dir == 'h') COLS else ROWS) - 1 })
        val col = Art.COLORS.getOrNull(color) ?: Art.COLORS[4]
        for (i in 0 until (if (game.board.inShower) 11 else 22)) { val L = (if (dir == 'h') COLS else ROWS).toFloat(); val u = rnd() * L; val x = if (dir == 'h') u else index + .5f; val y = if (dir == 'h') index + .5f else u; val sp = (rnd() - .5f) * .008f
            val out = (if (u < L / 2) -1 else 1) * (.004f + rnd() * .005f)
            parts.add(Part(x, y, if (dir == 'h') out else sp * .6f, if (dir == 'h') sp * .6f else out, rnd() * TAU, (rnd() - .5f) * .08f, 0f, 700 + rnd() * 400, "petal", if (i % 3 != 0) col.main else col.light, .14f + rnd() * .1f)) }
        for (i in 0 until 18) { val x = if (dir == 'h') rnd() * COLS else index + .5f; val y = if (dir == 'h') index + .5f else rnd() * ROWS; parts.add(Part(x, y, (rnd() - .5f) * .004f, (rnd() - .5f) * .004f, 0f, 0f, 0f, 400f, "spark", "#fff", .16f)) }
    }
    override fun ring(r: Int, c: Int, radius: Int, color: Int) {
        addShock(Shock(now(), r = r, c = c, str = .3f + radius * .06f, maxR = 3.2f + radius * 1.5f, speed = .01f + radius * .002f))
        fxl.add(Effect("ring", now(), 560).also { it.x = c + .5f; it.y = r + .5f; it.R = radius + .8f; it.color = color })
        if (!game.board.inShower) fxl.add(Effect("ring", now() + 90, 520).also { it.x = c + .5f; it.y = r + .5f; it.R = radius + 1.4f; it.color = color; it.thin = true })
        burst(r.toFloat(), c.toFloat(), color, 16, 2.2f)
    }
    override fun bolt(r: Int, c: Int, tr: Int, tc: Int, delay: Long) {
        if (shocks.none { it.line == null && it.r == r && it.c == c && now() - it.t0 < 200 }) addShock(Shock(now(), r = r, c = c, str = .34f, maxR = 6f, speed = .013f))
        pendingSparkles.add(longArrayOf(now() + delay + 60, tr.toLong(), tc.toLong()))
        fxl.add(Effect("bolt", now() + delay, 520).also { it.x1 = c + .5f; it.y1 = r + .5f; it.x2 = tc + .5f; it.y2 = tr + .5f })
    }
    private val pendingSparkles = ArrayList<LongArray>()
    override fun tornado(x: Float, y: Float, maxR: Double, dur: Long) { fxl.add(Effect("tornado", now(), dur).also { it.x = x; it.y = y; it.maxR = maxR.toFloat() }) }
    override fun boardPetals(r: Float, c: Float, n: Int) = screen.boardPetals(r, c, n)
    override fun celebrate(level: Int) = screen.celebrate(level)
    override fun celebrateEnd() = screen.celebrateEnd()
    override fun praise(text: String) = screen.praise(text)
    override fun bigPraise(text: String) = screen.bigPraise(text)
    override fun flyIcon(goal: Goal, r: Float, c: Float) = screen.flyIcon(goal, r, c)
    override fun renderGoal(goal: Goal) = screen.renderGoal(goal)
    override fun hud() = screen.hud()
    override fun beeFlight(sr: Int, sc: Int, er: Float, ec: Float, color: Int, ms: Long): Any = Flyer(sc.toFloat(), sr.toFloat(), ec, er, now(), ms, color).also { flyers.add(it) }
    override fun beeLanded(flight: Any) { flyers.remove(flight) }
    override fun tongue(fr: Int, fc: Int, x: Float, y: Float, color: Int): Any = Tongue(fr, fc, x, y, now(), color).also { tongues.add(it) }
    override fun tongueDone(t: Any) { tongues.remove(t) }
    override fun frogSwell(r: Int, c: Int, on: Boolean) { val k = r * game.board.cols + c; if (on) frogSwellT[k] = now() else frogSwellT.remove(k); if (on) tongues.clear() }
    override fun sporeShow(on: Boolean, cells: List<IntArray>) {
        if (on) { sporeShowS = SporeShow(now()); cells.forEach { (r, c) -> spores.add(Spore(c, r, t0 = now(), dur = 650, flash = true)) } }
        else { sporeShowS?.end = now(); pendingSporeEnd = now() + (480 * (if (game.board.inShower) .6 else 1.0)).toLong() }
    }
    private var pendingSporeEnd = 0L
    private val sporeFlights = ArrayList<Pair<Spore, Long>>()
    override fun spore(sr: Int, sc: Int, er: Int, ec: Int, ms: Long, frog: Boolean) { val s = Spore(sc, sr, ec, er, now(), ms, frog); spores.add(s); sporeFlights.add(s to now() + ms) }
    override fun fanBlow(f: Fan) { fanDraw.find { it.r == f.r }?.blow = now() }
    override suspend fun showerBeat() {
        if (showerTurbo || game.showerSkip) return
        val speed = if (fastFwd) SHOWER_FAST_SPEED else 1
        val remaining = showerEffectAt + SHOWER_EFFECT_MS / speed - now()
        if (remaining <= 0) return
        val started = gameNow(); sleep(remaining * speed); game.showerT0 += gameNow() - started
    }
    override fun showerEffect() { showerEffectAt = now() }
    override fun showerStart() { showerEffectAt = Long.MIN_VALUE / 2; showerTurbo = false; screen.showerStart() }
    override fun showerFinale(): Boolean { if (showerTurbo) return false; showerEffect(); screen.showerFinale(); screen.sfx("fever", 3); return true }
    override fun showerDone() { if (showerTurbo) { showerTurbo = false; fxl.clear(); flyers.clear(); parts.clear(); screen.sfx("win", 1) }; fastFwd = false; screen.showerDone() }

    // ================= update: the animation step =================
    val G = .000061875f; val VMAX = .0225f
    fun update(t: Long, dt: Float) {
        val b = game.board; var moving = false
        for (r in 0 until b.rows) for (c in 0 until b.cols) {
            val p = b.grid[r][c] ?: continue
            p.tw?.let { tw ->
                val k = if (showerTurbo) 1f else min(1f, (t - tw[4]) / tw[5]); val e = if (k < .5f) 2 * k * k else 1 - (-2 * k + 2).pow(2) / 2
                p.px = tw[0] + (tw[2] - tw[0]) * e; p.py = tw[1] + (tw[3] - tw[1]) * e
                if (k >= 1) { p.tw = null; p.px = p.c.toFloat(); p.py = p.r.toFloat() } else moving = true
            }
            if (p.falling) {
                p.px = p.c.toFloat(); p.vy = min(VMAX, p.vy + G * dt); p.py += p.vy * dt
                if (p.py >= p.r) { p.py = p.r.toFloat(); p.falling = false; p.vy = 0f; p.land = t } else moving = true
            }
        }
        for (i in parts.indices.reversed()) {
            val q = parts[i]; q.life += dt
            if (q.life >= q.max) { parts.removeAt(i); continue }
            q.vy += (q.g ?: if (q.kind == "petal") .000006f else 0f) * dt; q.x += q.vx * dt; q.y += q.vy * dt; q.rot += q.vr * dt
            if (q.kind == "petal") q.vx += sin((q.life + i * 50) / 200) * .000004f * dt
        }
        dying.removeAll { t - it.t0 >= 260 }
        fxl.removeAll { t - it.t0 >= it.dur }
        popups.removeAll { t - it.t0 >= 900 }
        shocks.removeAll { (t - it.t0) * it.speed >= it.maxR + it.width }
        pendingSparkles.removeAll { if (t >= it[0]) { sparkleAt(it[1].toFloat(), it[2].toFloat(), 4); true } else false }
        sporeFlights.removeAll { (s, end) -> if (t >= end) { spores.remove(s); spores.add(Spore(s.ex, s.ey, t0 = t, dur = 420, frog = s.frog, flash = true, small = true)); spores.add(Spore(s.ex, s.ey, t0 = t, frog = s.frog, lit = true)); true } else false }
        if (pendingSporeEnd > 0 && t >= pendingSporeEnd) { pendingSporeEnd = 0; spores.clear(); sporeShowS = null }
        if (!moving && settleWaiters.isNotEmpty()) { val w = ArrayList(settleWaiters); settleWaiters.clear(); w.forEach { it.complete(Unit) } }
        val fh = forcedHint
        if (fh != null) { if (busy) hint = null else if (hint !== fh) { hint = fh; hintT = t } }
        else {
        if (!busy && !hintOff && hint == null && t - lastInput > 5000) { hint = b.randomMove() ?: emptyList(); hintT = t; if (hint!!.isNotEmpty()) screen.sfx("hint", 1) }
        if (hint != null && t - hintT > 2000) { hint = null; lastInput = t } }
    }

    // ================= draw: one frame of the board =================
    private fun shockOffset(p: Piece, t: Long): FloatArray {
        var ox = 0f; var oy = 0f; var sc = 0f
        for (k in shocks) {
            val front = (t - k.t0) * k.speed; if (front < 0) continue
            val d: Float; val dx: Float; val dy: Float
            if (k.line == 'h') { d = abs(p.py - k.idx); dx = 0f; dy = sign(p.py - k.idx) }
            else if (k.line == 'v') { d = abs(p.px - k.idx); dx = sign(p.px - k.idx); dy = 0f }
            else { val vx = p.px - k.c; val vy = p.py - k.r; d = hypot(vx, vy); if (d < .01f) continue; dx = vx / d; dy = vy / d }
            if (d < .5f) continue
            val off = abs(d - front); if (off > k.width) continue
            val a = k.str * (1 - off / k.width) * max(0f, 1 - front / k.maxR) * sin((1 - off / k.width) * PI.toFloat() / 2)
            ox += dx * a; oy += dy * a; sc += a
        }
        val limit = min(1f, 1 / (max(hypot(ox, oy), sc) * art.CELL).let { if (it == 0f) 1e-9f else it })
        return floatArrayOf(ox * limit, oy * limit, sc * limit)
    }
    private fun beePath(fl: Flyer, k: Float): FloatArray {
        val side = sign(fl.ex - fl.sx).let { if (it == 0f) (if (Random.nextBoolean()) 1f else -1f) else it }
        if (fl.side == 0f) fl.side = side
        val sd = fl.side; val up = .8f
        if (k < .16f) { val u = k / .16f; val e = u * u; return floatArrayOf(fl.sx + sin(u * 9) * .05f, fl.sy - up * e) }
        val u = (k - .16f) / .84f; val e = if (u < .5f) 2 * u * u else 1 - (-2 * u + 2).pow(2) / 2
        val p0x = fl.sx; val p0y = fl.sy - up; val p1x = fl.sx + sd * 1.6f; val p1y = fl.sy - 2.8f; val p2x = fl.ex - sd * 1.3f; val p2y = fl.ey - 2.6f; val p3x = fl.ex; val p3y = fl.ey
        val m = 1 - e
        var x = m * m * m * p0x + 3 * m * m * e * p1x + 3 * m * e * e * p2x + e * e * e * p3x
        var y = m * m * m * p0y + 3 * m * m * e * p1y + 3 * m * e * e * p2y + e * e * e * p3y
        if (u > .22f && u < .55f) { val ph = (u - .22f) / .33f * TAU; x += sin(ph) * .55f * sd; y -= (1 - cos(ph)) * .55f }
        x += sin(u * 34) * .05f * (1 - u); y += cos(u * 27) * .05f * (1 - u)
        return floatArrayOf(x, y)
    }

    /**
     * Draws the board with its top-left at (0,0) in dp, S = CELL. [lift] draws the lifted / charging / marked pieces
     * on top of everything (the original's separate lift layer); the caller has set the transform (DPR).
     */
    fun draw(ctx: Ctx, tl: Long) {
        val t = tl.toFloat()
        val b = game.board; val ROWS = b.rows; val COLS = b.cols; val grid = b.grid; val mask = b.mask; val ground = b.ground; val groundType = b.groundType
        val S = art.CELL; val W = S * COLS; val H = S * ROWS; val DPR = art.DPR
        if (night) { ctx.save(); art.nightFrame(ctx, S, mask); ctx.restore() }
        val tiles = art.tileLayer(S, mask, night)
        ctx.drawImage(tiles.bmp, 0, 0, W, H)
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val hp = ground[r][c]; if (hp <= 0) continue
            val ty = groundType[r][c]; val ck = crackT[r * COLS + c] ?: 0L; val sh = if (ck > 0 && t - ck < 250) sin((t - ck) / 20) * S * .04f else 0f
            when (ty) {
                'E' -> { ctx.save(); ctx.translate((c + .5f) * S + sh, (r + .5f) * S); ctx.scale(S, S); ctx.fillStyle = "rgba(190,230,255,.55)"; ctx.rrect(-.46, -.46, .92, .92, .16); ctx.fill(); art.drawIce(ctx, t, 0); ctx.restore() }
                'B' -> { val h = game.hiveAt[r * COLS + c]; ctx.drawImage(art.hiveSprite(if (h != null) intArrayOf(3, 3, 1, 0)[h.hp.coerceIn(0, 3)] else 0, (S * DPR).roundToInt()), c * S + sh, r * S, S, S) }
                'G' -> { val h = game.hiveAt[r * COLS + c]; if (h != null && h.r == r && h.c == c) art.drawBigHive(ctx, h, S, sh) }
                'F' -> { val q = tongues.find { it.r == r && it.c == c }; art.drawFrog(ctx, r, c, COLS, S, t, sh, q?.x, frogSwellT[r * COLS + c] ?: 0L) }
                'M' -> art.drawMush(ctx, r, c, S, t, sh, hp)
                'W' -> ctx.drawImage(art.swampSprite(hp, (S * DPR).roundToInt()), c * S + sh, r * S, S, S)
                else -> ctx.drawImage(art.soilSprite(ty, ty == 'H' && hp == 1, (S * DPR).roundToInt()), c * S + sh, r * S, S, S)
            }
        }
        val sel = selected
        val liftKeys = HashSet<Int>()
        down?.let { if (!it.moved && !busy) liftKeys.add(it.r * COLS + it.c) }
        if (sel != null) liftKeys.add(sel[0] * COLS + sel[1])
        if (b.inShower) for (r in 0 until ROWS) for (c in 0 until COLS) { val q = grid[r][c]
            if (q != null && q.type != "normal" && !q.falling && q.tw == null && q.charge == 0L && !q.fired && q.spinGrow == 0L && abs(q.py - r) < .01f && abs(q.px - c) < .01f) liftKeys.add(r * COLS + c) }
        liftT.keys.retainAll(liftKeys); liftKeys.forEach { if (it !in liftT) liftT[it] = tl }
        val liftedNow = ArrayList<Piece>(); val spinNow = ArrayList<Piece>(); val markedNow = ArrayList<Piece>(); val chargingNow = ArrayList<Piece>()
        ctx.save(); ctx.clip(tiles.clip)
        val hint = hint?.takeIf { it.isNotEmpty() }
        val hintSet = hint?.map { it[0] * COLS + it[1] }?.toSet()
        val jelly = HashSet<Piece>()
        fun sp(p: Piece?) = p != null && p.type != "normal" && !p.frozen && p.charge == 0L && !p.falling && p.tw == null
        for (r in 0 until ROWS) for (c in 0 until COLS) { val p = grid[r][c]; if (!sp(p)) continue
            if (c + 1 < COLS && sp(grid[r][c + 1])) { jelly.add(p!!); jelly.add(grid[r][c + 1]!!) }
            if (r + 1 < ROWS && sp(grid[r + 1][c])) { jelly.add(p!!); jelly.add(grid[r + 1][c]!!) } }
        val jph = (t % 1000) / 1000; val jk = min(1f, jph / .6f); val jamp = if (jph < .6f) .22f * (1 - jk) * sin(jk * PI.toFloat() * 4) else 0f
        var hintN = 0f
        if (hint != null) {
            val ph = ((t - hintT) % 1500) / 1500
            hintN = if (ph < .5f) abs(sin(ph / .5f * TAU)) else 0f
            val glow = .45f + .35f * sin((t - hintT) / 160)
            for ((hr, hc) in hint.map { it[0] to it[1] }) {
                val cx = (hc + .5f) * S; val cy = (hr + .5f) * S
                ctx.fillStyle = ctx.rg(cx, cy, S * .72f, 0 to rgba(255, 236, 140, glow), .55 to rgba(255, 190, 40, glow * .6f), 1 to "rgba(255,190,40,0)")
                ctx.circle(cx, cy, S * .72f); ctx.fill()
                ctx.rrect(hc * S + 3, hr * S + 3, S - 6, S - 6, S * .2f)
                ctx.strokeStyle = rgba(230, 150, 0, .55f + glow * .45f); ctx.lineWidth = 4f; ctx.stroke()
                ctx.strokeStyle = "rgba(255,255,255,.95)"; ctx.lineWidth = 1.5f; ctx.stroke()
            }
        }
        val fhd = forcedHint
        if (fhd != null && hint === fhd) {   // training: a hand slides from the flower to move to where it goes
            val k = (((t - hintT) % 1400) / 1400f).let { if (it < .7f) it / .7f else 1f }; val e = k * k * (3 - 2 * k)
            val hx = (fhd[0][1] + .5f + (fhd[1][1] - fhd[0][1]) * e) * S + S * .18f; val hy = (fhd[0][0] + .5f + (fhd[1][0] - fhd[0][0]) * e) * S + S * .22f
            Css.text(ctx, "👆", hx, hy, S * .7f, Css.Font(Css.NUNITO, S * .62f, 800), "#000", "center")
        }
        for (pass in 0 until 2) for (r in 0 until ROWS) for (c in 0 until COLS) {
            val p = grid[r][c] ?: continue
            if ((p.type == "bomb") != (pass == 1)) continue
            if (liftKeys.contains(r * COLS + c) && p.charge == 0L && !p.falling && p.tw == null) { if (pass == 0 || p.type == "bomb") liftedNow.add(p); continue }
            if (p.spinGrow != 0L) spinNow.add(p)
            if (p.charge != 0L) { chargingNow.add(p); continue }
            if (p.marked != 0L && !p.fired && p.type != "normal" && !p.falling && p.tw == null) { markedNow.add(p); continue }
            var s = S; var cx = (p.px + .5f) * S; var cy = (p.py + .5f) * S
            if (shocks.isNotEmpty()) { val (ox, oy, sc) = shockOffset(p, tl).toList(); cx += ox * S; cy += oy * S; s *= 1 + sc * .5f }
            if (p.pop != 0L) { val k = (t - p.pop) / 320; if (k < 1) s *= .4f + .6f * (1 + sin(k * PI.toFloat()) * .35f) * min(1f, k * 1.6f) }
            if (hintSet != null && hintSet.contains(r * COLS + c)) {
                val o = if (hint!![0][0] == r && hint[0][1] == c) hint[1] else hint[0]
                cx += (o[1] - c) * .16f * hintN * S; cy += (o[0] - r) * .16f * hintN * S; s *= 1 + .12f * hintN
            }
            val jl = jelly.contains(p)
            if (jl) {
                ctx.fillStyle = ctx.rg(cx, cy, S * .7f, 0 to rgba(255, 255, 255, .35f + abs(jamp) * 2), 1 to "rgba(255,255,255,0)"); ctx.circle(cx, cy, S * .7f); ctx.fill()
                ctx.save(); ctx.translate(cx, cy + S * .42f); ctx.scale(1 + jamp, 1 - jamp); ctx.translate(-cx, -cy - S * .42f)
            }
            if (p.land != 0L && t - p.land < 360) { val k = (t - p.land) / 360
                val sq = if (k < .3f) sin(k / .3f * PI.toFloat()) else 0f; val hop = if (k >= .3f) sin((k - .3f) / .7f * PI.toFloat()) * (1 - k).pow(.6f) else 0f
                ctx.save(); ctx.translate(cx, cy + S * .5f - hop * S * .12f); ctx.scale(1 + .1f * sq - .03f * hop, 1 - .12f * sq + .04f * hop); ctx.translate(-cx, -cy - S * .5f); art.drawPiece(ctx, p, cx, cy, s, t); ctx.restore() }
            else art.drawPiece(ctx, p, cx, cy, s, t)
            if (jl) ctx.restore()
            if (p.frozen) { ctx.save(); ctx.translate(cx, cy); ctx.scale(S, S); art.drawIce(ctx, t, p.nope); ctx.restore() }
            else if (p.thawT != 0L && t - p.thawT < 300) { val k = (t - p.thawT) / 300; ctx.save(); ctx.globalAlpha = 1 - k; ctx.translate(cx, cy); ctx.scale(S * (1 + k * .35f), S * (1 + k * .35f)); art.drawIce(ctx, t, p.nope); ctx.restore() }
        }
        ctx.restore(); ctx.save()
        art.drawChutes(ctx, t, S, b.portals); art.drawPartBadges(ctx, S, game.regions, b.portals)
        for (d in dying) {
            val k = (t - d.t0) / 260; ctx.globalAlpha = 1 - k
            art.drawPiece(ctx, d.p, (d.x + .5f) * S, (d.y + .5f) * S, S * (1 + .35f * sin(min(1f, k * 1.6f) * PI.toFloat() / 2)) * (1 - k * .6f), t)
            ctx.globalAlpha = 1f
        }
        ctx.restore()
        for (f in fxl) {
            val k = (t - f.t0) / f.dur; if (k < 0) continue
            when (f.k) {
                "beam" -> {
                    val col = Art.COLORS.getOrNull(f.color) ?: Art.COLORS[4]; val fade = 1 - max(0f, (k - .45f) / .55f); val th = S * .95f * f.width
                    val p0 = f.a * S; val p1 = (f.b + 1) * S; val len = p1 - p0; val mid = (p0 + p1) / 2; val c0 = (f.idx + .5f) * S
                    val reach = min(1f, k * 1.9f) * len / 2
                    fun P(u: Float, v: Float) = if (f.dir == 'h') floatArrayOf(u, c0 + v) else floatArrayOf(c0 + v, u)
                    ctx.save(); ctx.globalAlpha = fade; ctx.lineCap = "round"
                    val tint = if (f.dir == 'h') ctx.createLinearGradient(0, c0 - th, 0, c0 + th) else ctx.createLinearGradient(c0 - th, 0, c0 + th, 0)
                    tint.addColorStop(0, "rgba(255,255,255,0)"); tint.addColorStop(.5, col.light + "55"); tint.addColorStop(1, "rgba(255,255,255,0)")
                    ctx.fillStyle = tint
                    if (f.dir == 'h') ctx.fillRect(mid - reach, c0 - th, reach * 2, th * 2) else ctx.fillRect(c0 - th, mid - reach, th * 2, reach * 2)
                    val core = if (f.dir == 'h') ctx.createLinearGradient(0, c0 - th * .5f, 0, c0 + th * .5f) else ctx.createLinearGradient(c0 - th * .5f, 0, c0 + th * .5f, 0)
                    core.addColorStop(0, "rgba(255,255,255,0)"); core.addColorStop(.35, col.light + "aa"); core.addColorStop(.5, "rgba(255,255,255,.95)"); core.addColorStop(.65, col.light + "aa"); core.addColorStop(1, "rgba(255,255,255,0)")
                    ctx.fillStyle = core; val cw = th * (.55f - .3f * k)
                    if (f.dir == 'h') ctx.fillRect(mid - reach, c0 - cw / 2, reach * 2, cw) else ctx.fillRect(c0 - cw / 2, mid - reach, cw, reach * 2)
                    val lanes = listOf(-.36f to .55f, -.2f to .8f, -.06f to .45f, .1f to .7f, .24f to .5f, .38f to .65f)
                    for (side in listOf(-1, 1)) lanes.forEachIndexed { i, (off, lenK) ->
                        val head = reach - S * (i % 3) * .25f; val ln = max(0f, reach * lenK)
                        if (head <= 0 || ln <= 0) return@forEachIndexed
                        val a = P(mid + side * max(0f, head - ln), th * off); val bb = P(mid + side * head, th * off)
                        val gr = ctx.createLinearGradient(a[0], a[1], bb[0], bb[1]); gr.addColorStop(0, "rgba(255,255,255,0)"); gr.addColorStop(1, if (i % 2 == 1) "rgba(255,255,255,.95)" else col.light)
                        ctx.strokeStyle = gr; ctx.lineWidth = S * (if (i % 2 == 1) .06f else .045f) * (1.15f - k * .5f)
                        ctx.beginPath(); ctx.moveTo(a[0], a[1]); ctx.lineTo(bb[0], bb[1]); ctx.stroke()
                    }
                    for (side in listOf(-1, 1)) { val h = P(mid + side * reach, 0f); ctx.fillStyle = ctx.rg(h[0], h[1], S * .45f, 0 to "rgba(255,255,255,.95)", .4 to col.light + "88", 1 to "rgba(255,255,255,0)"); ctx.beginPath(); ctx.arc(h[0], h[1], S * .45f, 0, TAU); ctx.fill() }
                    ctx.restore()
                }
                "tornado" -> {
                    val grow = min(1f, k * 1.25f); val R = max(.6f, grow.pow(1.4f) * f.maxR) * S; val fade = if (k > .8f) 1 - (k - .8f) / .2f else 1f; val cx = f.x * S; val cy = f.y * S; val spin = t / 120
                    ctx.save(); ctx.globalAlpha = fade; ctx.lineCap = "round"
                    ctx.fillStyle = ctx.rg(cx, cy, R, 0 to "rgba(255,255,255,.55)", .5 to "rgba(220,200,255,.25)", 1 to "rgba(200,180,255,0)"); ctx.circle(cx, cy, R); ctx.fill()
                    val cols = listOf("#ff8ab4", "#ffd23a", "#7fd3ff", "#b78cff", "#ffffff", "#7fe08a")
                    for (arm in 0 until 6) {
                        ctx.beginPath()
                        for (i in 0..40) { val u = i / 40f; val rad = u * R; val a = spin + arm * TAU / 6 + u * 4.2f; val x = cx + cos(a) * rad; val y = cy + sin(a) * rad; if (i > 0) ctx.lineTo(x, y) else ctx.moveTo(x, y) }
                        ctx.strokeStyle = cols[arm]; ctx.globalAlpha = fade * .85f; ctx.lineWidth = S * (.14f - .06f * grow); ctx.stroke()
                    }
                    ctx.globalAlpha = fade
                    for (i in 0 until 26) { val u = ((i * .37f + t / 900) % 1); val a = spin * 1.3f + i * 2.4f + u * 5; val rad = u * R; ctx.fillStyle = cols[i % 6]; ctx.beginPath(); ctx.ellipse(cx + cos(a) * rad, cy + sin(a) * rad, S * .09f, S * .05f, a, 0, TAU); ctx.fill() }
                    ctx.fillStyle = ctx.rg(cx, cy, S * .7f, 0 to "#fff", 1 to "rgba(255,255,255,0)"); ctx.circle(cx, cy, S * .7f); ctx.fill()
                    ctx.restore()
                }
                "ring" -> {
                    val col = Art.COLORS.getOrNull(f.color) ?: Art.COLORS[2]; val R = f.R * S * (.25f + .75f * sqrt(k))
                    ctx.save(); ctx.globalAlpha = 1 - k
                    if (!f.thin) { ctx.fillStyle = ctx.rg(f.x * S, f.y * S, R, 0 to "rgba(255,255,255,1)", .35 to "rgba(255,250,210,.9)", .7 to col.main + "aa", 1 to "rgba(255,255,255,0)"); ctx.circle(f.x * S, f.y * S, R); ctx.fill() }
                    ctx.lineWidth = (if (f.thin) 6 else 16) * (1 - k) + 2; ctx.strokeStyle = col.light; ctx.circle(f.x * S, f.y * S, R * .95f); ctx.stroke()
                    ctx.lineWidth = (if (f.thin) 3 else 7) * (1 - k) + 1; ctx.strokeStyle = "#fff"; ctx.stroke()
                    ctx.restore()
                }
                "bolt" -> {
                    ctx.save(); ctx.globalAlpha = 1 - k; ctx.lineCap = "round"; ctx.lineJoin = "round"
                    val x1 = f.x1 * S; val y1 = f.y1 * S; val x2 = f.x2 * S; val y2 = f.y2 * S; val segs = 7
                    val pts = ArrayList<FloatArray>(); pts.add(floatArrayOf(x1, y1)); for (i in 1 until segs) { val u = i.toFloat() / segs; pts.add(floatArrayOf(x1 + (x2 - x1) * u + (rnd() - .5f) * S * .35f, y1 + (y2 - y1) * u + (rnd() - .5f) * S * .35f)) }; pts.add(floatArrayOf(x2, y2))
                    for ((lw, cl) in listOf(18f to "rgba(255,230,140,.35)", 10f to "rgba(200,150,255,.6)", 4f to "#fff")) { ctx.lineWidth = lw; ctx.strokeStyle = cl; ctx.beginPath(); pts.forEachIndexed { i, q -> if (i > 0) ctx.lineTo(q[0], q[1]) else ctx.moveTo(q[0], q[1]) }; ctx.stroke() }
                    ctx.restore()
                }
            }
        }
        for (q in parts) {
            val a = 1 - q.life / q.max; ctx.globalAlpha = min(1f, a * 1.5f)
            if (q.kind == "petal") { ctx.save(); ctx.translate(q.x * S, q.y * S); ctx.rotate(q.rot); ctx.fillStyle = q.col; ctx.beginPath(); ctx.ellipse(0, 0, q.size * S * .5f, q.size * S * .25f, 0, 0, TAU); ctx.fill(); ctx.restore() }
            else { val sz = q.size * S * (0.5f + a * .5f); ctx.fillStyle = q.col; ctx.save(); ctx.translate(q.x * S, q.y * S); ctx.rotate(q.life / 200); ctx.beginPath(); for (i in 0 until 8) { val rr = if (i % 2 == 1) sz * .25f else sz * .6f; val an = i / 8f * TAU; ctx.lineTo(cos(an) * rr, sin(an) * rr) }; ctx.fill(); ctx.restore() }
        }
        ctx.globalAlpha = 1f
        art.drawFans(ctx, t, S, fanDraw)
        for (fl in flyers) {
            val k = min(1f, (t - fl.t0) / fl.dur)
            val xy = beePath(fl, k); val xy0 = beePath(fl, max(0f, k - .02f)); val x = xy[0]; val y = xy[1]
            var dx = x - xy0[0]; var dy = y - xy0[1]; if (abs(dx) + abs(dy) < 1e-4f) { dx = if (fl.side != 0f) fl.side else 1f; dy = 0f }
            val right = dx >= 0; val rot = (if (right) atan2(dy, dx) else atan2(-dy, -dx)).coerceIn(-.7f, .7f)
            val zoom = 1.05f + .55f * sin(PI.toFloat() * k)
            fl.trail.add(floatArrayOf(x, y)); if (fl.trail.size > 26) fl.trail.removeAt(0)
            val gy = fl.sy + (fl.ey - fl.sy) * k; val lift = max(0f, gy - y)
            ctx.fillStyle = rgba(20, 50, 35, .22f / (1 + lift * .6f)); ctx.beginPath(); ctx.ellipse((x + .5f) * S, (gy + .85f) * S, S * .3f / (1 + lift * .3f), S * .09f / (1 + lift * .3f), 0, 0, TAU); ctx.fill()
            fl.trail.forEachIndexed { i, tp -> if (i % 2 == 1) return@forEachIndexed; val a = i.toFloat() / fl.trail.size; ctx.fillStyle = rgba(255, 255, 255, a * .85f); ctx.circle((tp[0] + .5f) * S, (tp[1] + .5f) * S, S * (.025f + a * .05f)); ctx.fill() }
            ctx.save(); ctx.translate((x + .5f) * S, (y + .5f) * S); ctx.rotate(atan2(dy, dx))
            ctx.strokeStyle = "rgba(255,255,255,.7)"; ctx.lineWidth = 2f; ctx.lineCap = "round"
            for (o in listOf(-.18f, 0f, .18f)) { val L = S * (.3f + .25f * sin(t / 40 + o * 10)); ctx.beginPath(); ctx.moveTo(-S * .45f, o * S); ctx.lineTo(-S * .45f - L, o * S); ctx.stroke() }
            ctx.restore()
            ctx.save(); ctx.translate((x + .5f) * S, (y + .5f) * S); ctx.rotate(rot); ctx.scale(S * zoom, S * zoom); art.drawBee(ctx, fl.color, t * 1.6f, right); ctx.restore()
            if (rnd() < .6f) parts.add(Part(x + .5f, y + .5f, (rnd() - .5f) * .001f, .0005f, 0f, 0f, 0f, 420f, "spark", if (rnd() < .5f) "#fff3a6" else "#fff", .1f))
        }
        sporeShowS?.let { ss ->
            val a = min(1f, (t - ss.t0) / 220) * (if (ss.end > 0) max(0f, 1 - (t - ss.end) / 450) else 1f) * .5f
            val lit = spores.filter { it.lit }.map { it.sy * COLS + it.sx }.toSet()
            if (a > .01f) { ctx.fillStyle = rgba(6, 10, 34, a); for (r in 0 until ROWS) for (c in 0 until COLS) if (mask[r][c] > 0 && (r * COLS + c) !in lit) ctx.fillRect(c * S, r * S, S, S) }
        }
        for (q in spores) {
            val orb = art.sparkSprite(q.frog)
            fun put(x: Float, y: Float, w: Float, al: Float, rot: Float = 0f) { ctx.save(); ctx.globalAlpha = al.coerceIn(0f, 1f); ctx.translate(x, y); if (rot != 0f) ctx.rotate(rot); ctx.drawImage(orb, -w / 2, -w / 2, w, w); ctx.restore() }
            if (q.lit) {
                val ss = sporeShowS; val on = min(1f, (t - q.t0) / 160) * (if (ss != null && ss.end > 0) max(0f, 1 - (t - ss.end) / 450) else 1f); val bb = .5f + .5f * sin((t - q.t0) / 95); val w = S * (2.15f + bb * .5f)
                ctx.save(); ctx.globalAlpha = on * (.8f + bb * .2f); ctx.translate((q.sx + .5f) * S, (q.sy + .5f) * S); ctx.drawImage(art.haloSprite(q.frog), -w / 2, -w / 2, w, w); ctx.rotate((t - q.t0) / 700); ctx.drawImage(art.haloSprite(q.frog, true), -w * .62f, -w * .62f, w * 1.24f, w * 1.24f); ctx.restore(); continue
            }
            if (q.flash) { val k = min(1f, (t - q.t0) / q.dur); val w = S * (if (q.small) 1.2f + k * 1.6f else 1.6f + k * 4); put((q.sx + .5f) * S, (q.sy + .5f) * S, w, (1 - k) * 1.1f, k); continue }
            fun at(u: Float): FloatArray { val e = if (u < .5f) 2 * u * u else 1 - (2 - 2 * u) * (2 - 2 * u) / 2; return floatArrayOf((q.sx + .5f + (q.ex - q.sx) * e) * S, (q.sy + .5f + (q.ey - q.sy) * e) * S - sin(u * PI.toFloat()) * S * 1.5f) }
            val u = ((t - q.t0) / q.dur).coerceIn(0f, 1f)
            for (i in 12 downTo 1) { val v = u - i * .028f; if (v <= 0) continue; val p = at(v); put(p[0], p[1], S * (1.15f - i * .07f), .75f - i * .055f) }
            val p = at(u); put(p[0], p[1], S * (1.75f + sin(t / 45) * .22f), 1f, t / 260); put(p[0], p[1], S * 1.05f, 1f, -t / 200)
        }
        for (q in tongues) {
            val e = t - q.t0; val k = if (e < 170) e / 170 else max(0f, 1 - (e - 170) / 330); val dir = if (q.x > q.c) 1 else -1
            val x0 = (q.c + .5f + dir * .24f) * S; val y0 = (q.r + .5f) * S; val x1 = x0 + ((q.x + .5f) * S - x0) * k; val y1 = y0 + ((q.y + .5f) * S - y0) * k
            ctx.lineCap = "round"
            for ((w, col) in listOf(.17f to "#7d1034", .11f to "#f23f7c")) { ctx.strokeStyle = col; ctx.lineWidth = S * w; ctx.beginPath(); ctx.moveTo(x0, y0); ctx.lineTo(x1, y1); ctx.stroke() }
            ctx.fillStyle = "#7d1034"; ctx.circle(x1, y1, S * .16f); ctx.fill(); ctx.fillStyle = "#f23f7c"; ctx.circle(x1, y1, S * .12f); ctx.fill()
            if (e >= 170 && k > .12f) { ctx.save(); ctx.translate(x1, y1); ctx.scale(S * .85f, S * .85f); art.drawBee(ctx, q.color, t * 1.6f, dir < 0); ctx.restore() }
        }
        ctx.textAlign = "center"; ctx.textBaseline = "middle"
        for (p in popups) {
            val k = (t - p.t0) / 900; ctx.globalAlpha = if (k < .7f) 1f else 1 - (k - .7f) / .3f
            ctx.font(art.baloo800, (S * .46f).roundToInt().toFloat())
            val y = (p.y + .5f - k * .9f) * S; val x = min(W - S * .6f, max(S * .6f, (p.x + .5f) * S))
            ctx.lineWidth = 4f; ctx.strokeStyle = "#fff"; ctx.strokeText(p.text, x, y); ctx.fillStyle = p.color; ctx.fillText(p.text, x, y)
        }
        ctx.globalAlpha = 1f
        // ---- the lift layer: drawn over everything, not clipped to the board ----
        for (p in markedNow) {
            val cx = (p.px + .5f) * S; val cy = (p.py + .5f) * S; val k = min(1f, (t - p.marked) / 180); val pulse = .5f + .5f * sin((t - p.marked) / 110)
            ctx.save(); ctx.globalAlpha = k
            ctx.fillStyle = ctx.rg(cx, cy, S * .85f, 0 to "rgba(255,250,200,.95)", .45 to "rgba(255,210,60,.55)", 1 to "rgba(255,210,60,0)"); ctx.circle(cx, cy, S * (.72f + .08f * pulse)); ctx.fill()
            ctx.strokeStyle = rgba(255, 255, 255, .6f + .4f * pulse); ctx.lineWidth = S * .06f; ctx.rrect(cx - S * .47f, cy - S * .47f, S * .94f, S * .94f, S * .22f); ctx.stroke()
            ctx.strokeStyle = "rgba(255,190,30,.95)"; ctx.lineWidth = S * .03f; ctx.rrect(cx - S * .47f, cy - S * .47f, S * .94f, S * .94f, S * .22f); ctx.stroke()
            ctx.restore()
            art.drawPiece(ctx, p, cx, cy, S * (1 + .08f * pulse * k), t)
            if (p.frozen) { ctx.save(); ctx.translate(cx, cy); ctx.scale(S, S); art.drawIce(ctx, t, p.nope); ctx.restore() }
        }
        for (p in chargingNow) {
            val k = min(1f, (t - p.charge) / Game.CHARGE_MS); val e = 1 - (1 - k).pow(3)
            val cx = (p.px + .5f) * S; val cy = (p.py + .5f) * S; val s = S * (1 + .75f * e + .06f * sin(t / 25) * e)
            ctx.fillStyle = ctx.rg(cx, cy, s * .85f, 0 to rgba(255, 255, 255, .85f * e), .5 to rgba(255, 240, 170, .45f * e), 1 to "rgba(255,255,255,0)")
            ctx.circle(cx, cy, s * .85f); ctx.fill()
            ctx.save(); ctx.translate(cx, cy); ctx.rotate(t / 300)
            ctx.strokeStyle = rgba(255, 255, 255, .9f * e); ctx.lineWidth = 2.5f; ctx.lineCap = "round"
            for (i in 0 until 8) { val an = i / 8f * TAU; val r0 = s * .5f; val r1 = s * (.6f + .12f * sin(t / 60 + i)); ctx.beginPath(); ctx.moveTo(cos(an) * r0, sin(an) * r0); ctx.lineTo(cos(an) * r1, sin(an) * r1); ctx.stroke() }
            ctx.restore()
            art.drawPiece(ctx, p, cx, cy, s, t)
        }
        for (p in spinNow) {
            val k = min(1f, (t - p.spinGrow) / 1000); val e = 1 - (1 - k).pow(2)
            val cx = (p.px + .5f) * S; val cy = (p.py + .5f) * S; val s = S * .9f * (.74f + 1.5f * e)
            ctx.fillStyle = ctx.rg(cx, cy, s * .8f, 0 to rgba(255, 255, 255, .75f * e), .5 to rgba(255, 220, 240, .4f * e), 1 to "rgba(255,255,255,0)")
            ctx.circle(cx, cy, s * .8f); ctx.fill()
            ctx.save(); ctx.translate(cx, cy); ctx.rotate(e * TAU * 2.5f); ctx.scale(s, s)
            ctx.drawImage(art.sprite(p.color), -Art.FLOWER_PAD / 2, -Art.FLOWER_PAD / 2, Art.FLOWER_PAD, Art.FLOWER_PAD); ctx.restore()
        }
        for (p in liftedNow) {
            val k0 = min(1f, (t - (liftT[p.r * COLS + p.c] ?: tl)) / 140); val k = 1 - (1 - k0).pow(3)
            val d = down; val isDown = d != null && d.r == p.r && d.c == p.c
            val cx = (p.px + .5f + (if (isDown) d!!.ox else 0f)) * S; val cy0 = (p.py + .5f + (if (isDown) d!!.oy else 0f)) * S
            val gy = (p.r + .5f) * S
            ctx.rrect(p.c * S + 2.5f, p.r * S + 2.5f, S - 5, S - 5, S * .2f)
            ctx.fillStyle = rgba(255, 236, 150, .28f * k); ctx.fill()
            ctx.lineWidth = 3.5f; ctx.strokeStyle = rgba(255, 200, 40, .95f * k); ctx.stroke()
            ctx.lineWidth = 1.5f; ctx.strokeStyle = rgba(255, 255, 255, .9f * k); ctx.stroke()
            ctx.fillStyle = rgba(0, 18, 24, .38f * k); ctx.beginPath(); ctx.ellipse(cx, gy + S * .36f, S * .32f, S * .08f, 0, 0, TAU); ctx.fill()
            ctx.fillStyle = ctx.rg(cx, cy0, S * .7f, 0 to rgba(255, 248, 200, .6f * k), 1 to "rgba(255,248,200,0)"); ctx.circle(cx, cy0, S * .7f); ctx.fill()
            val bob = if (isDown) 0f else sin(t / 260) * .02f
            art.drawPiece(ctx, p, cx, cy0 - S * (.13f + bob) * k, S * (1 + .17f * k), t)
            if (p.frozen) { ctx.save(); ctx.translate(cx, cy0 - S * .13f * k); ctx.scale(S * (1 + .17f * k), S * (1 + .17f * k)); art.drawIce(ctx, t, p.nope); ctx.restore() }
        }
    }
}
