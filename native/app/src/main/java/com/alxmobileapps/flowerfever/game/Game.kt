package com.alxmobileapps.flowerfever.game

import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*
import kotlin.random.Random

/** One goal of a level, as the round counts it down (goals in the original). */
class Goal(val k: String, val n: Int, val c: Int = -1, val t: String = "", val big: Boolean = false) {
    var left = n; var shown = n
}
class Hive(val id: Int, val big: Boolean, val r: Int, val c: Int) {
    var hp = 3; val sides = HashMap<Char, Int>(); var gone = false
}
class Fan(val r: Int, val a: Int, val b: Int, val dir: Int)
private class PendingBees(val h: Hive, val cells: List<IntArray>, val per: Int)

enum class TurnEnd { PLAY_ON, WON, LOST, NOTHING }

/**
 * The round rules, ported from the current game (index.html): starting a level (genBoard, placeStarters), the swap
 * (trySwap), the match/cascade loop (resolve), power-ups (trigger, blast, doCombo), every obstacle (soil, stone, ice,
 * beehives and bees, swamp, frogs, mushrooms, fans, portals), goals and score, shuffles and the end-of-level Flower
 * Shower. Function names and constants follow the original so each part can be checked against it.
 */
/** a Random whose source can be swapped (the Level 1 training replays fixed seeds) */
class SwitchRandom(var inner: Random) : Random() { override fun nextBits(bitCount: Int) = inner.nextBits(bitCount) }

class Game(val levels: List<JSONObject>, var fx: Fx = Fx(), rng: Random = Random.Default) {
    val rng = SwitchRandom(rng)
    lateinit var board: Board; private set
    lateinit var L: JSONObject; private set
    var levelIdx = 0; private set
    var challenge = false; private set
    val goals = mutableListOf<Goal>()
    var score = 0; var moves = 0; var movesUsed = 0
    var comboLevel = 0; var chainCount = 0; var roundMaxCascade = 0; var unbelievMove = false
    var showerT0 = 0L; var showerSkip = false; var hurried = false; var continued = false
    val hives = mutableListOf<Hive>(); val hiveAt = HashMap<Int, Hive>()
    var fans = listOf<Fan>(); var fanMoves = 0
    private val pendingBees = mutableListOf<PendingBees>()
    private val pendingMush = mutableListOf<IntArray>()
    private val frogBusy = HashMap<Int, Long>()
    private val reserved = HashSet<Int>()
    private var shuffleRefill = false

    private val ROWS get() = board.rows
    private val COLS get() = board.cols
    private val grid get() = board.grid
    private val mask get() = board.mask
    private val ground get() = board.ground
    private val groundType get() = board.groundType
    private var inShower: Boolean get() = board.inShower; set(v) { board.inShower = v }
    private fun inB(r: Int, c: Int) = board.inB(r, c)
    private fun rnd(n: Int) = rng.nextInt(n)
    private fun T() = fx.now()
    private suspend fun sleep(ms: Long) = fx.sleep(ms)
    private fun kindOf(t: String) = if (t == "stripeH" || t == "stripeV") "stripe" else t
    private fun gt(r: Int, c: Int): Char = if (inB(r, c)) groundType[r][c] else 0.toChar()

    companion object {
        const val CHARGE_MS = 260L; const val CASCADE_SPECIAL_DELAY_MS = 250L; const val BEE_MS = 1000L
        val PRAISE = listOf("", "", "Lovely!", "Blooming!", "Gorgeous!", "Dazzling!", "Wow!")
        /** biggest chain of the round: 60+ Phenomenal, 21+ Magnificent, 10+ Amazing */
        /** Level 1 training: the board seed, then one seed per shown swap (found by TrainDesign) */
        val TRAIN_SEEDS = intArrayOf(1, 39, 1, 1, 1, 2, 1, 4, 1)
        val TITLES = listOf(Triple(60, "Phenomenal!", 3), Triple(21, "Magnificent!", 2), Triple(10, "Amazing!", 1))
        fun fromJson(text: String): List<JSONObject> { val a = JSONArray(text); return (0 until a.length()).map { a.getJSONObject(it) } }
    }

    // ---------------- starting a level ----------------
    /** startLevel (the rules part): moves, goals, board. */
    fun start(i: Int, asChallenge: Boolean = false) {
        levelIdx = i; challenge = asChallenge; L = levels[i]
        val lay = L.getJSONArray("layout").let { a -> (0 until a.length()).map { a.getString(it) } }
        board = Board(lay.size, lay[0].length, rng); board.onTween = { p, r, c, d -> fx.moveTween(p, r, c, d) }
        board.palette = L.getJSONArray("colors").let { a -> (0 until a.length()).map { a.getInt(it) } }
        moves = if (challenge) max(8, (L.getInt("moves") * .85).roundToInt()) else L.getInt("moves")
        score = 0; comboLevel = 0; roundMaxCascade = 0; chainCount = 0; movesUsed = 0; board.showerGen = 1.0
        board.antiCascade = if (i < 50) .9 - i * .004 else .75
        continued = false; hurried = false
        goals.clear()
        val g = L.getJSONArray("goals"); for (k in 0 until g.length()) { val o = g.getJSONObject(k)
            goals.add(Goal(o.getString("k"), o.getInt("n"), o.optInt("c", -1), o.optString("t", ""), o.optBoolean("big", false))) }
        genBoard(lay)
    }

    private fun countMoves(limit: Int): Int {
        var n = 0
        for (r in 0 until ROWS) for (c in 0 until COLS) for ((dr, dc) in listOf(0 to 1, 1 to 0)) {
            val r2 = r + dr; val c2 = c + dc; if (!inB(r2, c2)) continue
            val a = grid[r][c] ?: continue; val b = grid[r2][c2] ?: continue; if (a.frozen || b.frozen) continue
            var ok = a.type == "bomb" || b.type == "bomb" || (a.isSpecial && b.isSpecial)
            if (!ok) { grid[r][c] = b; grid[r2][c2] = a; ok = board.findGroups().isNotEmpty(); grid[r][c] = a; grid[r2][c2] = b }
            if (ok && ++n >= limit) return n
        }
        return n
    }

    /** genBoard: covers, hives, fans, portals, then flowers with no ready-made match and enough moves. */
    private fun genBoard(lay: List<String>) {
        board.loadLayout(lay)
        hives.clear(); hiveAt.clear(); frogBusy.clear(); pendingMush.clear(); pendingBees.clear(); reserved.clear()
        fun ch(r: Int, c: Int) = lay.getOrNull(r)?.getOrNull(c)
        for (r in lay.indices) for (c in lay[r].indices) {
            val x = lay[r][c]
            if (x == 'B') { val h = Hive(hives.size, false, r, c); hives.add(h); hiveAt[r * COLS + c] = h }
            if (x == 'G' && ch(r, c - 1) != 'G' && ch(r - 1, c) != 'G') {
                val h = Hive(hives.size, true, r, c); hives.add(h)
                fun open(y: Int, xx: Int) = ch(y, xx).let { it != null && it != '.' && it != 'R' }
                val nb = mapOf('t' to listOf(r - 1 to c, r - 1 to c + 1), 'b' to listOf(r + 2 to c, r + 2 to c + 1), 'l' to listOf(r to c - 1, r + 1 to c - 1), 'r' to listOf(r to c + 2, r + 1 to c + 2))
                for ((k, cells) in nb) if (cells.none { (y, xx) -> open(y, xx) }) h.sides[k] = 2   // sides that face no flower space are done
                for ((y, xx) in listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1)) hiveAt[(r + y) * COLS + c + xx] = h
            }
        }
        fans = L.optJSONArray("fans")?.let { a -> (0 until a.length()).map { val o = a.getJSONObject(it); Fan(o.getInt("r"), o.getInt("a"), o.getInt("b"), o.getInt("dir")) } } ?: emptyList()
        fanMoves = L.getInt("moves")
        val ns = HashSet<Int>(); for (r in lay.indices) for (c in lay[r].indices) if (lay[r][c] == 'P' || lay[r][c] == 'E') ns.add(r * COLS + c); board.noSpawn = ns
        val ports = L.optJSONArray("portals")?.let { a -> (0 until a.length()).map { val q = a.getJSONArray(it); IntArray(4) { k -> q.getInt(k) } } } ?: emptyList()
        board.portals = ports; board.entryAt = ports.map { it[2] * COLS + it[3] }.toSet()
        computeRegions()
        fun cl(r: Int, c: Int) = if (inB(r, c)) grid[r][c]?.color ?: -9 else -9
        val open4 = L.optBoolean("open4", false)
        for (attempt in 0 until 300) {
            for (r in 0 until ROWS) for (c in 0 until COLS) grid[r][c] = null
            for (r in 0 until ROWS) for (c in 0 until COLS) {
                if (mask[r][c] != 1 || ground[r][c] > 0 || lay[r][c] == 'P') continue
                var col: Int; var n = 0
                do { col = board.randColor(); n++ } while (n < 30 && ((cl(r, c - 1) == col && cl(r, c - 2) == col) || (cl(r - 1, c) == col && cl(r - 2, c) == col) || (cl(r - 1, c) == col && cl(r, c - 1) == col && cl(r - 1, c - 1) == col)))
                val p = Piece(col); p.r = r; p.c = c; p.px = c.toFloat(); p.py = r - ROWS - 1 - (ROWS - r) * .25f - c * .08f; p.falling = true; grid[r][c] = p
                if (lay[r][c] == 'I') p.frozen = true
            }
            val need = if (attempt < 150) (if (open4) 4 else 3) else 1
            if (board.findGroups().isEmpty() && countMoves(min(if (open4) 4 else 3, 3 + if (attempt < 150) 1 else 0)) >= need) { placeStarters(); return }
        }
        placeStarters()
    }

    /** computeRegions: separate parts of the board, so a diagonal slide never jumps into another part. */
    var regions = listOf<List<IntArray>>(); private set
    private fun computeRegions() {
        val id = Array(ROWS) { IntArray(COLS) { -1 } }; var n = 0; val regs = mutableListOf<MutableList<IntArray>>()
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            if (mask[r][c] == 0 || id[r][c] >= 0) continue
            val st = ArrayDeque<IntArray>(); st.add(intArrayOf(r, c)); id[r][c] = n; val reg = mutableListOf<IntArray>(); regs.add(reg)
            while (st.isNotEmpty()) { val (y, x) = st.removeLast(); reg.add(intArrayOf(y, x))
                for ((dy, dx) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) { val ny = y + dy; val nx = x + dx; if (inB(ny, nx) && mask[ny][nx] != 0 && id[ny][nx] < 0) { id[ny][nx] = n; st.add(intArrayOf(ny, nx)) } } }
            n++
        }
        board.regionOf = { r, c -> id[r][c] }; regions = regs
    }

    private fun placeStarters() {
        L.optJSONArray("starterAt")?.let { a -> for (k in 0 until a.length()) { val s = a.getJSONArray(k); val t = s.getString(0); val r = s.getInt(1); val c = s.getInt(2)
            var best: Piece? = null; var bd = 99
            board.eachPiece { p, y, x -> if (p.type == "normal" && !p.frozen) { val d = abs(y - r) + abs(x - c); if (d < bd) { bd = d; best = p } } }
            best?.let { it.type = t; if (t == "bomb") it.color = -1 } } }
        if (levelIdx == 88 && !challenge) {   // Level 89 is hard, so it starts with 1 Rainbow flower in a random spot
            val cells = mutableListOf<Piece>(); board.eachPiece { p, _, _ -> if (p.type == "normal" && !p.frozen) cells.add(p) }
            if (cells.isNotEmpty()) cells[rnd(cells.size)].let { it.type = "bomb"; it.color = -1 }
        }
    }

    // ---------------- goals and score ----------------
    fun goalsDone() = goals.all { if (it.k == "score") score >= it.n else it.left <= 0 }
    fun starsFor(s: Int): Int { val st = L.getJSONArray("stars"); var n = 0; for (k in 0 until st.length()) if (s >= st.getInt(k)) n++; return max(1, n) }
    /** points for one flower: 20 x the cascade number (x1.2 in the Flower Shower), like the live apps. Native extras (Dec 26):
     *  a move that combines 2 stripes, 2 bouquets or 2 bees is x2; rainbow + any power-up (Petal Storm = 2 rainbows too) is x3;
     *  each "Unbelievable!" adds 5,000; the round title multiplies the final score (Amazing x1.1, Magnificent x1.2,
     *  Phenomenal x1.3). scoreRule = 1 is the live apps' rule without the extras, for tests. */
    var scoreRule = 2
    private var moveMult = 1
    private fun startMove(a: String = "normal", b: String = "normal") {
        moveMult = if ((a == "bomb" && b != "normal") || (b == "bomb" && a != "normal")) 3 else if (a == b && a in setOf("stripe", "wrap", "bee")) 2 else 1
    }
    private fun ppp(): Int = (20 * max(1, comboLevel) * (if (scoreRule == 2) moveMult else 1) * (if (inShower) 1.2 else 1.0)).roundToInt()
    /** after the Flower Shower: the round title multiplies the whole score */
    private fun titleBonus() {
        if (scoreRule != 2) return
        val t = roundTitle()?.first ?: return; val k = 1 + t / 10.0
        score = (score * k).roundToInt(); fx.popupText(COLS / 2f, ROWS * .42f, "×" + k, "#c48a00"); fx.hud()
    }
    private fun creditGoal(g: Goal, r: Int, c: Int, immediate: Boolean) { if (immediate) { g.shown = g.left; fx.renderGoal(g) } else fx.flyIcon(g, r.toFloat(), c.toFloat()) }
    private fun collectColor(color: Int, r: Int, c: Int, immediate: Boolean = false) { for (g in goals) if (g.k == "color" && g.c == color && g.left > 0) { g.left--; creditGoal(g, r, c, immediate); return } }
    private fun countGoal(k: String, r: Int, c: Int) { if (inShower) return; for (g in goals) if (g.k == k && g.left > 0) { g.left--; fx.flyIcon(g, r.toFloat(), c.toFloat()); return } }
    private fun countSpecial(t: String, r: Int, c: Int, immediate: Boolean = false) { for (g in goals) if (g.k == "special" && g.t == t && g.left > 0) { g.left--; creditGoal(g, r, c, immediate); return } }
    fun syncIceGoal() {
        var n = 0; board.eachPiece { p, _, _ -> if (p.frozen) n++ }
        for (r in 0 until ROWS) for (c in 0 until COLS) if (groundType[r][c] == 'E' && ground[r][c] > 0) n++
        for (g in goals) if (g.k == "ice" && g.left != n && n < g.left) { g.left = n; g.shown = n; fx.renderGoal(g) }
    }

    // ---------------- destroying and power-ups ----------------
    private fun destroy(p: Piece, noAnim: Boolean = false, silent: Boolean = false) {
        if (inB(p.r, p.c) && grid[p.r][p.c] === p) grid[p.r][p.c] = null
        if (!noAnim) { fx.dying(p); fx.burst(p.r.toFloat(), p.c.toFloat(), p.color) }
        score += ppp()
        if (p.color >= 0 && p.type != "bomb") collectColor(p.color, p.r, p.c, silent)
        if (!silent) fx.sfx("pop", comboLevel)
    }
    private fun mostCommonColor(): Int {
        val cnt = LinkedHashMap<Int, Int>(); board.eachPiece { p, _, _ -> if (p.type != "bomb" && p.color >= 0) cnt[p.color] = (cnt[p.color] ?: 0) + 1 }
        var best = board.palette[0]; var bv = -1; for ((k, v) in cnt.toSortedMap()) if (v > bv) { bv = v; best = k }; return best
    }
    private fun cellsOfColor(col: Int): List<IntArray> { val out = mutableListOf<IntArray>(); board.eachPiece { p, r, c -> if (p.type != "bomb" && p.color == col) out.add(intArrayOf(r, c)) }; return out }
    private fun uniq(cells: List<IntArray>): List<IntArray> { val s = HashSet<Int>(); val out = mutableListOf<IntArray>(); for (a in cells) { val k = a[0] * COLS + a[1]; if (inB(a[0], a[1]) && s.add(k)) out.add(a) }; return out }
    /** lineCells: a line blast sweeps the whole row or column, straight over gaps, holes and rocks. */
    private fun lineCells(r: Int, c: Int, dir: Char): List<IntArray> {
        val out = mutableListOf<IntArray>(); if (!inB(r, c) || mask[r][c] != 1) return out
        val (dr, dc) = if (dir == 'h') 0 to 1 else 1 to 0
        out.add(intArrayOf(r, c))
        for (s in listOf(1, -1)) { var y = r + dr * s; var x = c + dc * s; while (inB(y, x)) { if (mask[y][x] == 1) out.add(intArrayOf(y, x)); y += dr * s; x += dc * s } }
        return out
    }
    private fun beamAlong(dir: Char, cells: List<IntArray>, color: Int, width: Int = 1) { if (cells.isEmpty()) return; fx.beam(dir, if (dir == 'h') cells[0][0] else cells[0][1], color, width) }

    private fun trigger(p: Piece, next: MutableList<IntArray>, bees: MutableList<Deferred<Unit>>, scope: CoroutineScope, finishWrap: Boolean = false) {
        chainCount++; roundMaxCascade = max(roundMaxCascade, chainCount)
        val r = p.r; val c = p.c; val n0 = next.size
        if (inShower) fx.boardPetals(r.toFloat(), c.toFloat(), 36)
        if (!p.armed) countSpecial(p.kind, r, c)
        when (p.type) {
            "stripeH", "stripeV" -> { val d = if (p.type == "stripeH") 'h' else 'v'; p.fired = true; destroy(p); val ln = lineCells(r, c, d); beamAlong(d, ln, p.color); fx.sfx("beam"); next.addAll(ln) }
            "wrap" -> {
                val R = p.radius
                fx.ring(r, c, R, p.color); if (!inShower) fx.burst(r.toFloat(), c.toFloat(), p.color, 14, 1.6f); fx.sfx("boom"); fx.shake(if (R > 1) 10 else 6)
                for (dr in -R..R) for (dc in -R..R) if (dr != 0 || dc != 0) next.add(intArrayOf(r + dr, c + dc))
                if (!p.armed && !finishWrap) p.armed = true else { p.fired = true; destroy(p) }
            }
            "bomb" -> {
                p.fired = true; val col = mostCommonColor(); val ts = cellsOfColor(col)
                (if (inShower) ts.take(1) else ts).forEachIndexed { i, t -> fx.bolt(r, c, t[0], t[1], i * 18L) }; fx.sfx("bomb"); destroy(p)
                next.addAll(ts)
            }
            "bee" -> { p.fired = true; destroy(p, noAnim = true); fx.sparkle(r, c, 6); val col = p.color; bees.add(scope.async { flyBee(r, c, col, null) }) }
        }
        val n = next.size - n0; if (n > 0) fx.popup(r.toFloat(), c.toFloat(), n * ppp(), p.color)
    }

    /** blast: clears cells in waves; power-ups caught in a wave go off one after another (or together after a Rainbow flower). */
    private suspend fun blast(cells: List<IntArray>, together0: Boolean = false, direct: Boolean = false, scoreOnly: List<Piece> = emptyList()): Unit = coroutineScope {
        var together = together0
        val bees = mutableListOf<Deferred<Unit>>()
        if (!inShower && cells.isNotEmpty()) fx.boardPetals(cells.map { it[0] }.average().toFloat(), cells.map { it[1] }.average().toFloat(), 12)
        val groupClear = scoreOnly.isNotEmpty()
        var wave = uniq(cells); var waveNo = 0
        while (wave.isNotEmpty()) {
            if (inShower && showerSkip) break
            val next = mutableListOf<IntArray>(); val charging = mutableListOf<Piece>()
            for ((r, c) in wave) {
                if (ground[r][c] > 0) { damageGround(r, c, 2); continue }   // power-ups hit soil directly for 2
                val p = grid[r][c] ?: continue; if (p.shield || p.charge != 0L || p.queued) continue
                if (p.frozen) { thaw(p); destroy(p, groupClear, groupClear); continue }
                if (p.type != "normal" && !p.fired) charging.add(p) else destroy(p, groupClear, groupClear)
            }
            if (inShower && !together && (waveNo > 0 || !direct) && charging.isNotEmpty()) { charging.forEach { if (it.marked == 0L) it.marked = T() }; charging.clear() }
            if (!inShower && !together && charging.isNotEmpty()) { val keep = if (waveNo == 0) 1 else 0; charging.drop(keep).forEach { if (it.marked == 0L) it.marked = T(); it.later = true }; while (charging.size > keep) charging.removeAt(charging.size - 1) }
            waveNo++
            if (together) {
                if (charging.isNotEmpty()) { val t0 = T(); charging.forEach { it.charge = t0 }; fx.sfx("charge"); sleep(if (inShower) 110 else CHARGE_MS) }
                for (p in charging) { p.charge = 0; if (grid[p.r][p.c] === p && !p.fired) trigger(p, next, bees, this) }
                charging.clear()
            }
            var rainbowFired = false
            charging.forEach { it.queued = true; if (it.marked == 0L) it.marked = T() }
            for (i in charging.indices) {
                val p = charging[i]
                if (inShower && showerSkip) { charging.drop(i).forEach { it.queued = false }; break }
                if (grid[p.r][p.c] !== p || p.fired) { p.queued = false; continue }
                if (i > 0) sleep(if (inShower) 260 else 760)
                p.queued = false; p.charge = T(); fx.sfx("charge")
                sleep(if (direct) 200 else if (charging.size > 1) 380 else CHARGE_MS)
                p.charge = 0
                if (inShower) fx.showerBeat()
                if (inShower && showerSkip) break
                if (grid[p.r][p.c] === p && !p.fired) {
                    if (inShower) fx.showerEffect()
                    if (p.type == "bomb") rainbowFired = true
                    for (tile in scoreOnly) { if (!tile.armed) countSpecial(tile.kind, tile.r, tile.c, true); fx.popup(tile.r.toFloat(), tile.c.toFloat(), ppp(), tile.color); destroy(tile, noAnim = true, silent = true) }
                    trigger(p, next, bees, this, scoreOnly.isNotEmpty())
                }
            }
            together = !inShower && (together || rainbowFired)
            for ((r, c) in next) { val q = if (inB(r, c)) grid[r][c] else null; if (q != null && q.type != "normal" && !q.fired && q.marked == 0L) q.marked = T() }
            if (next.isEmpty()) break
            if (!inShower) sleep(170)
            wave = uniq(next)
        }
        bees.awaitAll()
    }

    // ---------------- obstacles ----------------
    private fun hiveHit(h: Hive?, side0: Char?) {
        if (h == null || h.gone) return
        var side = side0
        val cells = if (h.big) listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1).map { (y, x) -> intArrayOf(h.r + y, h.c + x) } else listOf(intArrayOf(h.r, h.c))
        cells.forEach { fx.crack(it[0], it[1]) }
        if (h.big) {
            val open = listOf('t', 'r', 'b', 'l').filter { (h.sides[it] ?: 0) < 2 }
            if (side == null) side = if (open.isEmpty()) null else open[rnd(open.size)]
            if (side == null || (h.sides[side] ?: 0) >= 2) return
            h.sides[side] = (h.sides[side] ?: 0) + 1; fx.sfx("crack"); fx.hiveCracked(h)
            if (listOf('t', 'r', 'b', 'l').any { (h.sides[it] ?: 0) < 2 }) return
        } else { h.hp--; fx.sfx("crack"); fx.hiveCracked(h); if (h.hp > 0) return }
        h.gone = true
        cells.forEach { fx.burst(it[0].toFloat(), it[1].toFloat(), 4, 12, 1.5f) }
        fx.sfx("boom"); fx.shake(if (h.big) 8 else 4); fx.haptic("boom")
        val cy = if (h.big) h.r + .5f else h.r.toFloat(); val cx = if (h.big) h.c + .5f else h.c.toFloat()
        if (!inShower) for (g in goals) if (g.k == "hive" && g.left > 0 && (!g.big || h.big)) { g.left--; fx.flyIcon(g, cy, cx); break }
        fx.popupText(cx + .5f, cy + .5f, if (h.big) "8 bees!" else "Bees!", "#c48a00")
        pendingBees.add(PendingBees(h, cells, 2))
    }
    private suspend fun releaseBees(): Boolean = coroutineScope {
        val list = pendingBees.toList(); pendingBees.clear(); if (list.isEmpty()) return@coroutineScope false
        if (inShower) { fx.showerBeat(); fx.showerEffect() }
        val all = mutableListOf<Deferred<Unit>>(); var k = 0
        list.forEach { pb -> pb.cells.forEach { (r, c) -> repeat(pb.per) { val d = k++ * 40L; all.add(async { sleep(d); flyBee(r, c, board.palette[rnd(board.palette.size)], null) }) } } }
        sleep((k - 1) * 40L + 260)
        list.forEach { pb -> pb.cells.forEach { (y, x) -> ground[y][x] = 0; groundType[y][x] = 0.toChar(); hiveAt.remove(y * COLS + x); fx.burst(y.toFloat(), x.toFloat(), 4, 8, 1.2f) } }
        fx.sfx("crack")
        all.awaitAll(); true
    }
    private suspend fun scatterSpores(): Unit = coroutineScope {
        val list = pendingMush.toList(); pendingMush.clear(); if (list.isEmpty()) return@coroutineScope
        if (inShower && (showerSkip || board.showerCalm)) return@coroutineScope
        val used = HashSet<Int>(); val ports = board.portals.flatMap { listOf(it[0] * COLS + it[1], it[2] * COLS + it[3]) }.toSet()
        var frogs = groundType.sumOf { row -> row.count { it == 'F' } }
        class Job(val r0: Int, val c0: Int, val r: Int, val c: Int, val type: String, val p: Piece?)
        val jobs = mutableListOf<Job>()
        for ((r0, c0) in list) for (i in 0 until 3) {
            val free = mutableListOf<IntArray>(); board.eachPiece { p, r, c -> if (p.type == "normal" && !p.frozen && !p.shield && !p.fired && (r * COLS + c) !in used) free.add(intArrayOf(r, c)) }
            if (free.isEmpty()) break
            val roll = rng.nextDouble(); var type = if (roll < .05) "bomb" else if (roll < .15) "frog" else listOf("stripe", "wrap", "bee")[rnd(3)]; var pool: List<IntArray> = free
            if (type == "frog") { pool = if (inShower || frogs >= 4) emptyList() else free.filter { (r, c) -> r > 0 && mask[r - 1][c] == 1 && ground[r - 1][c] <= 0 && (r * COLS + c) !in ports }
                if (pool.isNotEmpty()) frogs++ else { type = listOf("stripe", "wrap", "bee")[rnd(3)]; pool = free } }
            val far = pool.filter { (r, c) -> used.none { k -> abs(k / COLS - r) + abs(k % COLS - c) < 2 } }
            val src = if (far.isNotEmpty()) far else pool; val (r, c) = src[rnd(src.size)]; used.add(r * COLS + c); jobs.add(Job(r0, c0, r, c, type, grid[r][c]))
        }
        if (inShower) { fx.showerBeat(); if (showerSkip) return@coroutineScope; fx.showerEffect() }
        val q8 = if (inShower) .6 else 1.0; val fly = (900 * q8).toLong(); fx.sporeShow(true, list)
        sleep((260 * q8).toLong())
        jobs.mapIndexed { i, j -> async {
            sleep((i * 130 * q8).toLong()); fx.spore(j.r0, j.c0, j.r, j.c, fly, j.type == "frog"); fx.sfx("star", i % 3)
            sleep(fly)
            if (grid[j.r][j.c] !== j.p) return@async
            if (j.type == "frog") { grid[j.r][j.c] = null; ground[j.r][j.c] = 1; groundType[j.r][j.c] = 'F'; fx.burst(j.r.toFloat(), j.c.toFloat(), 3, 12, 1.4f); fx.sfx("sting"); fx.popupText(j.c.toFloat(), j.r.toFloat(), "A frog!", "#2f8f2a"); return@async }
            j.p!!.type = if (j.type == "stripe") (if (rng.nextBoolean()) "stripeH" else "stripeV") else j.type; if (j.type == "bomb") j.p.color = -1
            j.p.pop = T(); fx.sparkle(j.r, j.c, if (j.type == "bomb") 22 else 12); fx.sfx("create")
        } }.awaitAll()
        sleep((1000 * q8).toLong()); fx.sporeShow(false, emptyList()); sleep((480 * q8).toLong())
    }
    private fun mushHit(r: Int, c: Int) {
        if (ground[r][c] <= 0) return
        ground[r][c]--; score += 60; fx.burst(r.toFloat(), c.toFloat(), 2, 7, 1f)
        if (ground[r][c] > 0) { fx.crack(r, c); fx.sfx("crack"); return }
        groundType[r][c] = 0.toChar(); pendingMush.add(intArrayOf(r, c)); score += 500
        fx.ring(r, c, 1, 2); fx.burst(r.toFloat(), c.toFloat(), 2, 18, 2.2f); fx.sfx("boom"); fx.shake(7); fx.haptic("boom")
        fx.popupText(c.toFloat(), r.toFloat(), "Boom!", "#c48a00")
    }
    private fun damageGround(r: Int, c: Int, d0: Int) {
        var d = d0
        if (gt(r, c) == 'M') return mushHit(r, c)
        if (gt(r, c) == 'F') {   // only a power-up's blast chases a frog away
            if (d < 2 || ground[r][c] <= 0) return
            ground[r][c] = 0; groundType[r][c] = 0.toChar()
            fx.burst(r.toFloat(), c.toFloat(), 3, 14, 1.6f); fx.sfx("crack"); fx.popupText(c.toFloat(), r.toFloat(), "Bye, frog!", "#2f8f2a"); return
        }
        if (gt(r, c) == 'B' || gt(r, c) == 'G') return hiveHit(hiveAt[r * COLS + c], null)
        val hp = ground[r][c]; if (hp <= 0) return
        val wasSwamp = gt(r, c) == 'W'; if (wasSwamp) d = 1
        ground[r][c] = max(0, hp - d)
        val wasIce = gt(r, c) == 'E'
        fx.dirt(r, c, false)
        fx.sfx(if (wasIce) "ice" else if (ground[r][c] > 0) "crack" else "dirt")
        if (ground[r][c] == 0) {
            groundType[r][c] = 0.toChar()
            val gk = if (wasIce) "ice" else if (wasSwamp) "swamp" else "ground"
            for (g in goals) if (g.k == gk && g.left > 0) { g.left--; fx.flyIcon(g, r.toFloat(), c.toFloat()); break }
            if (wasSwamp && grid[r][c] == null) { val np = Piece(-1, "bomb"); np.r = r; np.c = c; np.px = c.toFloat(); np.py = r.toFloat(); np.pop = T(); np.shield = true; grid[r][c] = np; fx.sparkle(r, c, 22); fx.sfx("create") }
        } else fx.crack(r, c)
    }
    private fun thaw(p: Piece) {
        if (!p.frozen) return
        p.frozen = false; p.thawT = T(); fx.dirt(p.r, p.c, true); fx.sfx("ice")
        for (g in goals) if (g.k == "ice" && g.left > 0) { g.left--; fx.flyIcon(g, p.r.toFloat(), p.c.toFloat()); break }
    }

    // ---------------- bees, gifts and frogs ----------------
    private fun pickBeeTarget(fromR: Int, fromC: Int): IntArray? {
        val want = goals.filter { it.k == "color" && it.left > 0 }.map { it.c }.toSet()
        val pri = mutableListOf<IntArray>(); val any = mutableListOf<IntArray>()
        board.eachPiece { p, r, c ->
            if ((r * COLS + c) in reserved || (r == fromR && c == fromC) || p.shield) return@eachPiece
            val iceWanted = p.frozen && goals.any { it.k == "ice" && it.left > 0 }
            (if (iceWanted || (p.color in want && p.type != "bomb" && !p.frozen)) pri else any).add(intArrayOf(r, c))
        }
        fun open(k: String) = goals.any { it.k == k && it.left > 0 }
        val wantT = buildSet { if (open("ground")) { add('S'); add('H') }; if (open("swamp")) add('W'); if (open("hive")) { add('B'); add('G') }; if (open("ice")) add('E') }
        if (wantT.isNotEmpty()) for (r in 0 until ROWS) for (c in 0 until COLS) if (ground[r][c] > 0 && groundType[r][c] in wantT && (r * COLS + c) !in reserved) pri.add(intArrayOf(r, c))
        val pool = if (pri.isNotEmpty()) pri else any; return if (pool.isEmpty()) null else pool[rnd(pool.size)]
    }
    private fun pickGift(): Goal? {
        val open = goals.filter { (it.k == "special" || it.k == "make" || it.k == "combo") && it.left > 0 }
        if (open.isNotEmpty()) return open[rnd(open.size)]
        val col = goals.filter { it.k == "color" && it.left > 0 }
        if (col.isNotEmpty()) return col[rnd(col.size)]
        return if (goals.any { it.k == "score" && it.left > 0 }) Goal("make", 1) else null
    }
    private fun pickObstacle(fromR: Int, fromC: Int): IntArray? {
        val pool = mutableListOf<IntArray>()
        board.eachPiece { p, r, c -> if (p.frozen && !p.shield && (r * COLS + c) !in reserved && !(r == fromR && c == fromC)) pool.add(intArrayOf(r, c)) }
        for (r in 0 until ROWS) for (c in 0 until COLS) if (ground[r][c] > 0 && groundType[r][c] != 'F' && (r * COLS + c) !in reserved) pool.add(intArrayOf(r, c))
        return if (pool.isEmpty()) null else pool[rnd(pool.size)]
    }
    private fun giftTarget(g: Goal, fromR: Int, fromC: Int): IntArray? {
        val pool = mutableListOf<IntArray>(); val same = mutableListOf<IntArray>()
        board.eachPiece { p, r, c -> if (p.type != "normal" || p.frozen || p.shield || (r * COLS + c) in reserved || (r == fromR && c == fromC)) return@eachPiece
            pool.add(intArrayOf(r, c)); if (g.k == "color" && p.color == g.c) same.add(intArrayOf(r, c)) }
        val src = if (same.isNotEmpty()) same else pool; return if (src.isEmpty()) null else src[rnd(src.size)]
    }
    private fun applyGift(g: Goal, p: Piece) {
        when (g.k) {
            "special" -> if (g.t == "bomb") { p.type = "bomb"; p.color = -1 } else p.type = if (g.t == "stripe") (if (rng.nextBoolean()) "stripeH" else "stripeV") else g.t
            "color" -> { p.color = g.c; p.type = if (rng.nextBoolean()) "stripeH" else "stripeV" }
            else -> p.type = "wrap"
        }
        p.fired = false; p.armed = false; p.pop = T(); p.shield = true
    }
    private fun frogAt(r: Int, c: Int) = inB(r, c) && groundType[r][c] == 'F' && ground[r][c] > 0
    private fun hungryFrog(r: Int, c: Int): IntArray? {
        var best: IntArray? = null; var bd = 1e9
        for (y in 0 until ROWS) for (x in 0 until COLS) if (frogAt(y, x) && (frogBusy[y * COLS + x] ?: 0L) <= fx.gameNow()) { val d = hypot((y - r).toDouble(), (x - c).toDouble()); if (d < bd) { bd = d; best = intArrayOf(y, x) } }
        return best
    }
    private suspend fun frogEats(r: Int, c: Int, color: Int, f: IntArray, carry: String?) {
        val (fr, fc) = f
        frogBusy[fr * COLS + fc] = fx.gameNow() + 1300
        val d = max(.01, hypot((r - fr).toDouble(), (c - fc).toDouble())); val k = min(1.0, 2.2 / d)
        val x = (fc + (c - fc) * k).toFloat(); val y = (fr + (r - fr) * k).toFloat()
        val fl = fx.beeFlight(r, c, y, x, color, 620); fx.sfx("buzz")
        sleep(460)
        val tg = if (frogAt(fr, fc)) fx.tongue(fr, fc, x, y, color) else null
        sleep(170); fx.beeLanded(fl); fx.sfx("sting")
        sleep(330); tg?.let { fx.tongueDone(it) }
        if (carry == null) fx.popupText(fc.toFloat(), fr.toFloat(), "Gulp!", "#2f8f2a")
        if (carry != null && frogAt(fr, fc)) frogPops(fr, fc, color, carry)
    }
    private suspend fun frogPops(r: Int, c: Int, color: Int, carry: String) {
        fx.frogSwell(r, c, true); fx.sfx("charge"); sleep(420); fx.frogSwell(r, c, false)
        if (!frogAt(r, c)) return
        damageGround(r, c, 2)
        val np = Piece(color, if (carry == "stripe") (if (rng.nextBoolean()) "stripeH" else "stripeV") else "wrap")
        np.r = r; np.c = c; np.px = c.toFloat(); np.py = r.toFloat(); grid[r][c] = np
        blast(listOf(intArrayOf(r, c)))
    }
    private suspend fun frogsGrab(): Boolean = coroutineScope {
        if (inShower) return@coroutineScope false
        val used = HashSet<Piece>(); val jobs = mutableListOf<Triple<Int, Int, Piece>>()
        for (r in 0 until ROWS) for (c in 0 until COLS) { if (!frogAt(r, c)) continue
            for ((dr, dc) in listOf(0 to -1, 0 to 1, -1 to 0, 1 to 0, -1 to -1, -1 to 1, 1 to -1, 1 to 1)) { val y = r + dr; val x = c + dc; val p = if (inB(y, x)) grid[y][x] else null
                if (p == null || p.type != "bee" || p.frozen || p.fired || p in used) continue; used.add(p); jobs.add(Triple(r, c, p)); break } }
        if (jobs.isEmpty()) return@coroutineScope false
        sleep(220)
        jobs.map { (r, c, p) -> async {
            val tg = fx.tongue(r, c, p.c.toFloat(), p.r.toFloat(), p.color)
            sleep(170); p.fired = true; destroy(p, noAnim = true); fx.sfx("sting")
            sleep(330); fx.tongueDone(tg); fx.popupText(c.toFloat(), r.toFloat(), "Gulp!", "#2f8f2a")
        } }.awaitAll()
        true
    }
    /** flyBee: a bee flies to a flower or obstacle the goals need; 1 in 3 plain bees help (hit an obstacle or bring a gift). */
    private suspend fun flyBee(r: Int, c: Int, color: Int, carry: String?) {
        if (!inShower) { val f = hungryFrog(r, c); if (f != null) return frogEats(r, c, color, f, carry) }
        val help = carry == null && !inShower && rng.nextDouble() < 1.0 / 3
        val obst = if (help) pickObstacle(r, c) else null
        val gift = if (help && obst == null) pickGift() else null
        val tg = obst ?: gift?.let { giftTarget(it, r, c) } ?: pickBeeTarget(r, c) ?: return
        val k = tg[0] * COLS + tg[1]; reserved.add(k)
        val fl = fx.beeFlight(r, c, tg[0].toFloat(), tg[1].toFloat(), color, BEE_MS); fx.sfx("buzz")
        sleep(BEE_MS)
        fx.ring(tg[0], tg[1], 0, color); if (!inShower) fx.burst(tg[0].toFloat(), tg[1].toFloat(), color, 8, 1.4f); fx.sfx("sting")
        fx.beeLanded(fl); reserved.remove(k)
        var tr = tg[0]; var tc = tg[1]
        if (grid[tr][tc] == null && ground[tr][tc] <= 0) { pickBeeTarget(-1, -1)?.let { tr = it[0]; tc = it[1] } }
        fx.sparkle(tr, tc, 8)
        if (ground[tr][tc] > 0) {
            if (carry == null) { damageGround(tr, tc, 1); return }
            val cells = mutableListOf<IntArray>()
            if (carry == "stripe") { val dir = if (rng.nextBoolean()) 'h' else 'v'; val ln = lineCells(tr, tc, dir); beamAlong(dir, ln, color); fx.sfx("beam"); cells.addAll(ln) }
            else { for (y in tr - 1..tr + 1) for (x in tc - 1..tc + 1) if (inB(y, x) && mask[y][x] == 1) cells.add(intArrayOf(y, x)); fx.sfx("boom") }
            blast(if (cells.isNotEmpty()) cells else listOf(intArrayOf(tr, tc))); return
        }
        val gp = grid[tr][tc]
        if (gift != null && gp != null && gp.type == "normal" && !gp.frozen) {
            applyGift(gift, gp); fx.popupText(tc + .5f, tr + .5f, "Gift!", "#c48a00"); fx.ring(tr, tc, 0, 2); fx.sfx("create"); return
        }
        if (carry != null && grid[tr][tc] != null) {
            val old = grid[tr][tc]!!; if (old.frozen) thaw(old); destroy(old, noAnim = true)
            val np = Piece(color, if (carry == "stripe") (if (rng.nextBoolean()) "stripeH" else "stripeV") else "wrap"); np.r = tr; np.c = tc; np.px = tc.toFloat(); np.py = tr.toFloat(); grid[tr][tc] = np
        }
        blast(listOf(intArrayOf(tr, tc)))
    }

    // ---------------- combos (swapping two power-ups, or a Rainbow flower with anything) ----------------
    private suspend fun doCombo(a: Piece, b: Piece, at: IntArray): Unit = coroutineScope {
        val ka = a.kind; val kb = b.kind; val (r, c) = at
        comboLevel = 1
        run { val t0 = T(); listOf(a, b).forEach { if (it.type != "normal") it.charge = t0 }; fx.sfx("charge"); sleep(CHARGE_MS + 60); a.charge = 0; b.charge = 0 }
        if (ka == "bomb" || kb == "bomb") {
            val bomb = if (ka == "bomb") a else b; val other = if (bomb === a) b else a; val ko = other.kind
            countSpecial("bomb", bomb.r, bomb.c); bomb.fired = true
            if (ko == "bomb") {
                other.fired = true; countSpecial("bomb", other.r, other.c)
                fx.praise("Petal Storm!"); fx.sfx("bomb"); fx.sfx("boom"); destroy(other); destroy(bomb)
                val all = mutableListOf<Triple<Int, Int, Double>>(); for (y in 0 until ROWS) for (x in 0 until COLS) all.add(Triple(y, x, hypot((y - r).toDouble(), (x - c).toDouble())))
                val maxR = all.maxOf { it.third } + 1; val DUR = if (inShower) 1400L else 2200L; val t0 = T()
                fx.tornado(c + .5f, r + .5f, maxR, DUR + 500); fx.shake(8); fx.sfx("buzz")
                all.sortBy { it.third }; var done = 0; val jobs = mutableListOf<Deferred<Unit>>()
                while (done < all.size) {
                    sleep(90)
                    val R = (min(1.0, (T() - t0).toDouble() / DUR)).pow(1.4) * maxR; val batch = mutableListOf<IntArray>()
                    while (done < all.size && all[done].third <= R) { batch.add(intArrayOf(all[done].first, all[done].second)); done++ }
                    if (batch.isNotEmpty()) { fx.sfx("pop", min(9, 1 + done / 8)); jobs.add(async { blast(batch, true) }) }
                    if (T() - t0 > DUR + 200) { val rest = all.drop(done).map { intArrayOf(it.first, it.second) }; jobs.add(async { blast(rest, true) }); break }
                }
                fx.shake(12); sleep(450); jobs.awaitAll(); fx.settle(); return@coroutineScope
            }
            val targets = cellsOfColor(other.color); fx.sfx("bomb")
            if (ko == "normal") {
                targets.forEachIndexed { i, t -> fx.bolt(bomb.r, bomb.c, t[0], t[1], i * 22L) }
                sleep(260L + targets.size * 10); destroy(bomb); blast(targets, true); return@coroutineScope
            }
            fx.praise(if (ko == "stripe") "Gorgeous!" else if (ko == "wrap") "Blooming!" else "Buzzing!")
            targets.forEachIndexed { i, (tr, tc) -> val p = grid[tr][tc]; fx.bolt(bomb.r, bomb.c, tr, tc)
                if (p != null && p.type == "normal") { p.type = if (ko == "stripe") (if (rng.nextBoolean()) "stripeH" else "stripeV") else ko; p.pop = T(); fx.sparkle(tr, tc, 5) }
                fx.sfx("convert", i); sleep(55) }
            sleep(350); destroy(bomb); blast(targets, true); return@coroutineScope
        }
        val set = listOf(ka, kb).sorted().joinToString("+")
        when {
            set == "stripe+stripe" -> {
                a.fired = true; b.fired = true; countSpecial("stripe", r, c); countSpecial("stripe", r, c)
                destroy(a); destroy(b); val lh = lineCells(r, c, 'h'); val lv = lineCells(r, c, 'v'); beamAlong('h', lh, a.color); beamAlong('v', lv, b.color); fx.sfx("beam"); fx.shake(6)
                sleep(80); blast(lh + lv)
            }
            set == "stripe+wrap" -> {
                a.fired = true; b.fired = true; countSpecial("stripe", r, c); countSpecial("wrap", r, c)
                val bq = if (a.kind == "wrap") a else b; bq.spinGrow = T(); fx.sfx("charge"); sleep(if (inShower && showerSkip) 150 else 1000); bq.spinGrow = 0
                destroy(a); destroy(b); fx.praise("Gorgeous!")
                val cells = mutableListOf<IntArray>(); val br = bq.r; val bc = bq.c
                for (d in -1..1) { val lh = lineCells(br + d, bc, 'h'); val lv = lineCells(br, bc + d, 'v'); beamAlong('h', lh, a.color); beamAlong('v', lv, b.color); cells.addAll(lh); cells.addAll(lv) }
                fx.sfx("beam"); fx.sfx("boom"); fx.shake(10); sleep(80); blast(cells)
            }
            set == "wrap+wrap" -> {
                countSpecial("wrap", r, c); countSpecial("wrap", r, c)
                b.fired = true; destroy(b); a.armed = true; a.radius = 2; fx.praise("Blooming!")
                fx.ring(r, c, 2, a.color); fx.burst(r.toFloat(), c.toFloat(), a.color, 20, 2f); fx.sfx("boom"); fx.shake(12)
                val cells = mutableListOf<IntArray>(); for (dr in -2..2) for (dc in -2..2) if (dr != 0 || dc != 0) cells.add(intArrayOf(r + dr, c + dc))
                sleep(100); blast(cells)
            }
            ka == "bee" || kb == "bee" -> {
                val bee = if (ka == "bee") a else b; val other = if (bee === a) b else a; val ko = other.kind
                a.fired = true; b.fired = true; countSpecial("bee", r, c); countSpecial(ko, r, c)
                destroy(a, noAnim = true); destroy(b, noAnim = true); fx.sparkle(r, c, 12)
                if (ko == "bee") { fx.praise("Buzzing!"); (0 until 3).map { async { flyBee(r, c, bee.color, null) } }.awaitAll() }
                else flyBee(r, c, bee.color, ko)
            }
        }
    }

    // ---------------- the cascade loop ----------------
    /** resolve: falls, matches, power-ups and covers, again and again until the board is still. */
    suspend fun resolve(swapCells0: List<IntArray>?) {
        var swapCells = swapCells0
        var cascades = 0; val rt0 = T()
        for (guard in 0 until 160) {
            if (pendingMush.isNotEmpty()) scatterSpores()
            if (pendingBees.isNotEmpty()) releaseBees()
            board.gravity { fx.settle() }
            if (inShower && showerSkip) break
            if (pendingBees.isNotEmpty()) continue
            if (inShower && fx.gameNow() - showerT0 > 6000 + (board.showerGen - 1) * 1500) { board.luckyRefill = 0.0; if (fx.gameNow() - showerT0 > 8000 + (board.showerGen - 1) * 2000) board.showerCalm = true }
            if (!inShower) {
                if (T() - rt0 > 15000) {
                    val rest = mutableListOf<IntArray>(); board.eachPiece { p, _, _ -> if (p.later) { p.later = false; if (!p.fired && !p.frozen && p.type != "normal") rest.add(intArrayOf(p.r, p.c)) } }
                    if (rest.isNotEmpty()) { blast(rest, true); continue }
                }
                var nx: Piece? = null; board.eachPiece { p, _, _ -> if (p.later && !p.fired && !p.frozen && p.type != "normal" && (nx == null || p.marked < nx!!.marked)) nx = p }
                nx?.let { n -> n.later = false; sleep(CASCADE_SPECIAL_DELAY_MS); if (grid[n.r][n.c] === n && !n.fired) blast(listOf(intArrayOf(n.r, n.c)), false, true) }
                if (nx != null) continue
            }
            val armed = mutableListOf<IntArray>(); board.eachPiece { p, r, c -> if (!inShower && p.armed) armed.add(intArrayOf(r, c)) }
            val groups = board.findGroups()
            if (groups.isEmpty() && armed.isEmpty()) { if (frogsGrab()) continue; break }
            if (groups.isNotEmpty()) { cascades++; comboLevel = max(comboLevel, cascades); chainCount += if (swapCells != null) 0 else groups.size; if (!inShower && cascades >= 2) fx.celebrate(min(9, cascades)) }
            val toBlast = armed.toMutableList(); val toThaw = LinkedHashSet<Piece>(); val soilHits = LinkedHashMap<Int, Int>(); val hiveSides = LinkedHashSet<Pair<Int, Char>>()
            for (g in groups) { val hitByThis = HashSet<Int>(); for ((gr, gc) in g.cells) for ((dr, dc) in listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)) {
                val nr = gr + dr; val nc = gc + dc; if (!inB(nr, nc)) continue
                grid[nr][nc]?.let { if (it.frozen) toThaw.add(it) }
                if (ground[nr][nc] > 0 && groundType[nr][nc] == 'G') { hiveAt[nr * COLS + nc]?.let { h -> hiveSides.add(h.id to if (dr == 1) 't' else if (dr == -1) 'b' else if (dc == 1) 'l' else 'r') } }
                else if (ground[nr][nc] > 0 && groundType[nr][nc] != 'F') { val k = nr * COLS + nc; if (hitByThis.add(k)) soilHits[k] = (soilHits[k] ?: 0) + 1 }   // one match = 1 hit
            } }
            for (g in groups) {
                val type = if (inShower && fx.gameNow() - showerT0 > 9000 + (board.showerGen - 1) * 2000) null else board.decide(g)
                val spawn = type?.let { board.pickSpawn(g, it, swapCells) }
                var sr = 0f; var sc = 0f
                for (cl in g.cells) { sr += cl[0]; sc += cl[1]; if (spawn == null || cl[0] != spawn[0] || cl[1] != spawn[1]) toBlast.add(cl) }
                val anyP = grid[g.cells[0][0]][g.cells[0][1]]
                fx.popup(sr / g.cells.size, sc / g.cells.size, g.cells.size * ppp() + if (spawn != null) 60 else 0, anyP?.color ?: -1)
                if (spawn != null) {
                    val old = grid[spawn[0]][spawn[1]]!!
                    val np = Piece(if (type == "bomb") -1 else old.color, type!!); np.r = spawn[0]; np.c = spawn[1]; np.px = old.px; np.py = old.py; np.shield = true; np.pop = T()
                    grid[spawn[0]][spawn[1]] = np; if (training) made.add(np.kind to spawn.copyOf()); score += 60; fx.sparkle(spawn[0], spawn[1], 12); fx.sfx("create"); countGoal("make", spawn[0], spawn[1])
                }
            }
            blast(toBlast)
            toThaw.forEach { if (inB(it.r, it.c) && grid[it.r][it.c] === it) thaw(it) }
            for ((k, n) in soilHits.toList()) { val y = k / COLS; val x = k % COLS; if (groundType[y][x] == 'M') { soilHits.remove(k); repeat(n) { mushHit(y, x) } } }
            soilHits.forEach { (k, n) -> damageGround(k / COLS, k % COLS, if (groundType[k / COLS][k % COLS] == 'B') 1 else n) }
            hiveSides.forEach { (id, side) -> hiveHit(hives[id], side) }
            board.eachPiece { p, _, _ -> p.shield = false }
            fx.hud(); swapCells = null
        }
        if (!inShower && chainCount >= 20 && !unbelievMove) { unbelievMove = true; fx.bigPraise("Unbelievable!")
            if (scoreRule == 2) { score += 5000; fx.popupText(COLS / 2f, ROWS * .6f, "+5,000", "#c48a00"); fx.hud() } }
        else if (cascades >= 2 && !inShower) fx.praise(PRAISE[min(6, cascades)])
        roundMaxCascade = max(roundMaxCascade, chainCount)
        if (!inShower) fx.celebrateEnd()
        fx.hud()
    }

    // ---------------- the player's turn ----------------
    /** trySwap: the player swaps two flowers. Returns false if the swap did nothing (the flowers swap back). */
    suspend fun trySwap(r1: Int, c1: Int, r2: Int, c2: Int, forced: Boolean = false): Boolean {
        val a = grid[r1][c1] ?: return false; val b = grid[r2][c2] ?: return false
        forcedSwap?.let { f -> val ok = (f[0][0] == r1 && f[0][1] == c1 && f[1][0] == r2 && f[1][1] == c2) || (f[0][0] == r2 && f[0][1] == c2 && f[1][0] == r1 && f[1][1] == c1)
            if (!ok) { a.nope = T(); b.nope = T(); fx.sfx("bad"); return false }; trainSeed() }
        if (a.frozen || b.frozen) { (if (a.frozen) a else b).nope = T(); fx.sfx("bad"); return false }
        comboLevel = 0; chainCount = 0; unbelievMove = false
        grid[r1][c1] = b; grid[r2][c2] = a; a.r = r2; a.c = c2; b.r = r1; b.c = c1
        fx.moveTween(a, r2, c2, 160); fx.moveTween(b, r1, c1, 160); fx.sfx("swap"); fx.settle()
        val ka = a.kind; val kb = b.kind
        // Free swap lifeline (Jan 2027, the user's rule): a Rainbow flower only changes place, its power does not go off
        if (forced && (ka == "bomb" || kb == "bomb")) { startMove(); useMove(true); if (board.findGroups().isNotEmpty()) resolve(listOf(intArrayOf(r2, c2), intArrayOf(r1, c1))); return true }
        startMove(ka, kb)
        if (ka == "bomb" || kb == "bomb" || (ka != "normal" && kb != "normal")) {
            useMove(forced); if (ka != "normal" && kb != "normal") countGoal("combo", r2, c2); doCombo(a, b, intArrayOf(r2, c2)); resolve(null)
        } else if (board.findGroups().isEmpty() && !forced) {
            grid[r1][c1] = a; grid[r2][c2] = b; a.r = r1; a.c = c1; b.r = r2; b.c = c2
            fx.moveTween(a, r1, c1, 160); fx.moveTween(b, r2, c2, 160); fx.sfx("bad"); fx.settle(); return false
        } else { useMove(forced); resolve(listOf(intArrayOf(r2, c2), intArrayOf(r1, c1))) }
        return true
    }
    private fun useMove(forced: Boolean) { if (!forced) { moves--; movesUsed++ }; fx.hud() }

    private suspend fun fanStep() {
        for (f in fans) {
            val slots = (f.a..f.b).filter { c -> val p = grid[f.r][c]; mask[f.r][c] == 1 && ground[f.r][c] <= 0 && p != null && !p.frozen }
            if (slots.size < 2) continue
            val ps = slots.map { grid[f.r][it]!! }; val n = ps.size
            fx.fanBlow(f); fx.sfx("swap")
            slots.forEachIndexed { i, c -> val p = ps[((i - f.dir) % n + n) % n]; grid[f.r][c] = p; p.c = c; fx.moveTween(p, f.r, c, 260) }
        }
        sleep(300)
    }
    /** afterTurn: fans blow, then win / lose / shuffle checks. The screen shows the result. */
    suspend fun afterTurn(): TurnEnd {
        if (fans.isNotEmpty() && moves != fanMoves && moves > 0 && !goalsDone()) { fanMoves = moves; fanStep(); resolve(null) }
        syncIceGoal(); fx.hud()
        if (training) { trainAfter(); if (training) return TurnEnd.PLAY_ON }
        if (goalsDone()) { flowerShower(); titleBonus(); return TurnEnd.WON }
        if (moves <= 0) return TurnEnd.LOST
        if (!hurried && !inShower && moves > 0 && moves <= (if (continued) 4 else 5)) { hurried = true; fx.praise("Hurry!"); fx.sfx("hurry") }
        if (board.findMove() == null) { fx.praise("Shuffle!"); sleep(500); shuffleBoard() }
        return TurnEnd.PLAY_ON
    }
    /** the title earned by the biggest chain of the round (0 = none, 1 Amazing, 2 Magnificent, 3 Phenomenal) */
    fun roundTitle(): Pair<Int, String>? = TITLES.firstOrNull { roundMaxCascade >= it.first }?.let { it.third to it.second }

    // ---------------- Level 1 training (new install, Dec 27) ----------------
    // The player builds each power-up with one shown swap, the game pauses on a bubble that says what it does (OK), then
    // the player uses it with one more shown swap. 4 power-ups x 2 moves; the level gets 8 extra moves; the win check
    // waits until the training is over. Nothing is recoloured: the board and the flowers that fall in come from fixed
    // random seeds (TRAIN_SEEDS, found by TrainDesign), so every next match appears through normal falling and cascades.
    // If a phone ever ends up different, the next match comes from an ordinary "Shuffle!".
    val TRAIN = listOf("stripe", "wrap", "bee", "bomb")
    var trainSeeds = TRAIN_SEEDS
    var trainStep = -1; private set
    val training get() = trainStep >= 0
    /** the only swap allowed right now (two cells), or null */
    var forcedSwap: List<IntArray>? = null; private set
    /** the flowers lit during a training step: the swap and the flowers it matches with */
    var trainLit: List<IntArray> = emptyList(); private set
    /** how many times a shown match had to come from a shuffle (0 when the seeds play out as designed) */
    var trainShuffles = 0; private set
    /** how many use steps were skipped (the power-up went off by itself) */
    var trainSkips = 0; private set
    private val made = mutableListOf<Pair<String, IntArray>>()
    fun startTraining() {
        rng.inner = Random(trainSeeds[0]); start(levelIdx); moves += 8
        trainStep = 0; trainShuffles = 0; trainSkips = 0; made.clear(); fx.hud()
    }
    /** the board as dealt has no swap yet: called once the flowers have landed (first turn) */
    suspend fun trainBegin() { if (training && forcedSwap == null) trainSetup() }
    private fun normal(r: Int, c: Int): Boolean { if (r !in 0 until ROWS || c !in 0 until COLS) return false; val p = grid[r][c] ?: return false; return !p.frozen && !p.shield && p.type == "normal" }
    private fun kindIs(k: String, want: String) = k == want || (want == "stripe" && k.startsWith("stripe"))
    private fun pairs(): List<Pair<IntArray, IntArray>> { val out = ArrayList<Pair<IntArray, IntArray>>()
        for (r in 0 until ROWS) for (c in 0 until COLS) { if (c + 1 < COLS) out.add(intArrayOf(r, c) to intArrayOf(r, c + 1)); if (r + 1 < ROWS) out.add(intArrayOf(r, c) to intArrayOf(r + 1, c)) }
        val mr = ROWS / 2.0; val mc = COLS / 2.0; return out.sortedBy { (a, b) -> abs(a[0] + b[0] - 2 * mr) + abs(a[1] + b[1] - 2 * mc) } }
    /** tries swap a<->b (colours only), gives the groups it makes */
    private fun groupsIf(a: IntArray, b: IntArray): List<Group> { val pa = grid[a[0]][a[1]]!!; val pb = grid[b[0]][b[1]]!!
        val t = pa.color; pa.color = pb.color; pb.color = t; val gs = board.findGroups(); pb.color = pa.color; pa.color = t; return gs }
    /** a natural swap on the board for this step, with the flowers it lights; null if there is none */
    fun trainMove(step: Int = trainStep): Pair<List<IntArray>, List<IntArray>>? {
        if (step !in 0 until 8) return null
        val kind = TRAIN[step / 2]
        if (step % 2 == 0) {
            for ((a, b) in pairs()) { if (!normal(a[0], a[1]) || !normal(b[0], b[1]) || grid[a[0]][a[1]]!!.color == grid[b[0]][b[1]]!!.color) continue
                val g = groupsIf(a, b).firstOrNull { g -> g.cells.any { (it[0] == a[0] && it[1] == a[1]) || (it[0] == b[0] && it[1] == b[1]) } && board.decide(g)?.let { kindIs(it, kind) } == true } ?: continue
                // light only the flowers that make the power-up: the line(s) or the square, where they are NOW (the one
                // that will move is lit at its place, not where it goes)
                val sel = when (kind) { "bee" -> g.squares.flatten(); "wrap" -> g.runs.flatMap { it.cells }; else -> g.runs.filter { it.cells.size >= (if (kind == "bomb") 5 else 4) }.flatMap { it.cells } }
                return listOf(a, b) to now(sel.ifEmpty { g.cells }, a, b) }
            return null
        }
        val pos = made.lastOrNull { kindIs(it.first, kind) }?.second?.takeIf { (r, c) -> grid[r][c]?.let { kindIs(it.kind, kind) } == true }
            ?: (0 until ROWS).flatMap { r -> (0 until COLS).map { c -> intArrayOf(r, c) } }.firstOrNull { (r, c) -> grid[r][c]?.let { kindIs(it.kind, kind) } == true } ?: return null
        val (r, c) = pos
        if (kind == "bomb") { val nb = listOf(intArrayOf(r, c + 1), intArrayOf(r, c - 1), intArrayOf(r + 1, c), intArrayOf(r - 1, c)).filter { (y, x) -> normal(y, x) }
            .maxByOrNull { (y, x) -> val col = grid[y][x]!!.color; var n = 0; board.eachPiece { p, _, _ -> if (p.type == "normal" && p.color == col) n++ }; n } ?: return null
            return listOf(pos, nb) to listOf(pos, nb) }
        for ((a, b) in pairs()) { if (!normal(a[0], a[1]) || !normal(b[0], b[1]) || grid[a[0]][a[1]]!!.color == grid[b[0]][b[1]]!!.color) continue
            val g = groupsIf(a, b).firstOrNull { g -> g.cells.any { it[0] == r && it[1] == c } } ?: continue
            val run = g.runs.firstOrNull { rn -> rn.cells.any { it[0] == r && it[1] == c } }?.cells ?: g.cells
            return listOf(a, b) to now(run, a, b) }
        return null
    }
    /** cells after the swap a<->b, given as where those flowers are now */
    private fun now(cells: List<IntArray>, a: IntArray, b: IntArray) = (cells.map { x -> if (x[0] == a[0] && x[1] == a[1]) b else if (x[0] == b[0] && x[1] == b[1]) a else x } + listOf(a, b)).distinctBy { it[0] * COLS + it[1] }
    private suspend fun trainSetup() {
        forcedSwap = null; trainLit = emptyList()
        if (trainStep >= 8) { trainEnd(); return }
        var m = trainMove()
        if (m == null && trainStep % 2 == 1) { trainSkips++; trainStep++; return trainSetup() }   // the power-up went off by itself
        var guard = 0
        while (m == null && guard++ < 6) { trainShuffles++; fx.praise("Shuffle!"); sleep(500); trainShuffleFor(); m = trainMove() }
        if (m == null) { trainStep++; return trainSetup() }
        forcedSwap = m.first; trainLit = m.second
        fx.trainHint(forcedSwap, if (trainStep % 2 == 0) TRAIN[trainStep / 2] else "use", trainLit)
    }
    /** an ordinary shuffle that leaves the shown match on the board (only if the seeds didn't play out) */
    private suspend fun trainShuffleFor() {
        val ps = mutableListOf<Piece>(); val pos = mutableListOf<IntArray>(); board.eachPiece { p, r, c -> if (!p.frozen) { ps.add(p); pos.add(intArrayOf(r, c)) } }
        for (tries in 0 until 400) {
            for (i in ps.size - 1 downTo 1) { val j = rnd(i + 1); val t = ps[i]; ps[i] = ps[j]; ps[j] = t }
            ps.forEachIndexed { i, p -> val (r, c) = pos[i]; grid[r][c] = p; p.r = r; p.c = c }
            if (board.findGroups().isEmpty() && trainMove() != null) break
        }
        ps.forEach { fx.moveTween(it, it.r, it.c, 480) }; fx.sfx("swap"); fx.settle()
    }
    /** the shown swap was made: the flowers that fall in now come from this step's seed */
    private fun trainSeed() { rng.inner = Random(trainSeeds.getOrElse(trainStep + 1) { 7 }) }
    private suspend fun trainAfter() {
        val kind = TRAIN[trainStep / 2]
        if (trainStep % 2 == 0) { val m = made.lastOrNull { kindIs(it.first, kind) }
            if (m != null) { fx.trainHint(null, null, null)
                val at = m.second.takeIf { (r, c) -> grid[r][c]?.let { kindIs(it.kind, kind) } == true } ?: (0 until ROWS).flatMap { r -> (0 until COLS).map { c -> intArrayOf(r, c) } }.firstOrNull { (r, c) -> grid[r][c]?.let { kindIs(it.kind, kind) } == true } ?: m.second
                fx.teach(kind, at[0], at[1]); trainStep++ } }
        else trainStep++
        trainSetup()
    }
    private suspend fun trainEnd() { trainStep = -1; forcedSwap = null; trainLit = emptyList(); made.clear(); fx.trainHint(null, null, null); fx.teach("combo", -1, -1); fx.trainDone() }

    // ---------------- lifelines (boosters) ----------------
    /** Garden trowel: clears the tapped flower (useShovel) */
    suspend fun shovel(r: Int, c: Int): TurnEnd {
        if (grid[r][c] == null) return TurnEnd.NOTHING
        chainCount = 0; comboLevel = 1; fx.ring(r, c, 0, 2); fx.sfx("boom"); fx.shake(5)
        startMove(); blast(listOf(intArrayOf(r, c))); resolve(null); return afterTurn()
    }
    /** Instant power-up: the tapped flower becomes a random power-up, 1 in 5 a Rainbow flower (useMagic) */
    suspend fun magic(r: Int, c: Int): Boolean {
        val p = grid[r][c]
        if (p == null || p.type != "normal" || p.frozen) { if (p != null) p.nope = T(); fx.sfx("bad"); return false }
        chainCount = 0
        val type = if (rng.nextDouble() < .2) "bomb" else listOf("stripeH", "stripeV", "wrap", "bee")[rnd(4)]
        val np = Piece(if (type == "bomb") -1 else p.color, type); np.r = r; np.c = c; np.px = p.px; np.py = p.py; np.pop = T()
        grid[r][c] = np; fx.sparkle(r, c, 22); fx.ring(r, c, 0, 2); fx.sfx("create"); fx.haptic("boom")
        if (type == "bomb") fx.praise("Dazzling!")
        sleep(450); fx.hud(); return true
    }
    /** Switch: two flowers anywhere trade places (doSwitch) */
    suspend fun switchPieces(r1: Int, c1: Int, r2: Int, c2: Int): TurnEnd {
        chainCount = 0; comboLevel = 1
        val a = grid[r1][c1] ?: return TurnEnd.NOTHING; val b = grid[r2][c2] ?: return TurnEnd.NOTHING
        grid[r1][c1] = b; grid[r2][c2] = a; a.r = r2; a.c = c2; b.r = r1; b.c = c1
        fx.moveTween(a, r2, c2, 520); fx.moveTween(b, r1, c1, 520); fx.sfx("swap"); fx.haptic("boom")
        fx.sparkle(r1, c1, 10); fx.sparkle(r2, c2, 10); fx.ring(r1, c1, 0, 2); fx.ring(r2, c2, 0, 2)
        sleep(560)
        if (board.findGroups().isNotEmpty()) { startMove(); resolve(listOf(intArrayOf(r2, c2), intArrayOf(r1, c1))) }
        return afterTurn()
    }

    // ---------------- shuffles ----------------
    fun goalMove(): Boolean {
        val open = goals.filter { it.left > 0 }; if (open.isEmpty()) return true
        val want = open.filter { it.k == "color" }.map { it.c }.toSet()
        val iceG = open.any { it.k == "ice" }; val soilG = open.any { it.k == "ground" }
        val makeG = open.any { it.k == "special" || it.k == "make" }; val comboG = open.any { it.k == "combo" }; val scoreG = open.any { it.k == "score" }
        fun near(r: Int, c: Int, test: (Int, Int) -> Boolean) = test(r, c) || listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0).any { (dr, dc) -> inB(r + dr, c + dc) && test(r + dr, c + dc) }
        val iceAt = { r: Int, c: Int -> grid[r][c]?.frozen == true }; val soilAt = { r: Int, c: Int -> ground[r][c] > 0 }
        for (r in 0 until ROWS) for (c in 0 until COLS) for ((dr, dc) in listOf(0 to 1, 1 to 0)) {
            val r2 = r + dr; val c2 = c + dc; if (!inB(r2, c2)) continue
            val a = grid[r][c] ?: continue; val b = grid[r2][c2] ?: continue; if (a.frozen || b.frozen) continue
            if (a.type == "bomb" || b.type == "bomb" || (a.isSpecial && b.isSpecial)) return true
            grid[r][c] = b; grid[r2][c2] = a; val gs = board.findGroups(); grid[r][c] = a; grid[r2][c2] = b
            for (g in gs) {
                if (scoreG) return true
                if (makeG && (g.cells.size >= 4 || g.squares.isNotEmpty())) return true
                for ((y, x) in g.cells) { val p = if (y == r && x == c) b else if (y == r2 && x == c2) a else grid[y][x]
                    if (p != null && p.color in want) return true
                    if (iceG && near(y, x, iceAt)) return true
                    if (soilG && near(y, x, soilAt)) return true }
            }
            if (comboG && a.isSpecial && b.isSpecial) return true
        }
        return false
    }
    fun goodMove(): Boolean {
        val soilLeft = ground.any { row -> row.any { it > 0 } }
        fun soilNear(y: Int, x: Int) = listOf(0 to 0, 0 to 1, 0 to -1, 1 to 0, -1 to 0).any { (dy, dx) -> inB(y + dy, x + dx) && ground[y + dy][x + dx] > 0 }
        for (r in 0 until ROWS) for (c in 0 until COLS) for ((dr, dc) in listOf(0 to 1, 1 to 0)) {
            val r2 = r + dr; val c2 = c + dc; if (!inB(r2, c2)) continue
            val a = grid[r][c] ?: continue; val b = grid[r2][c2] ?: continue; if (a.frozen || b.frozen) continue
            if (a.type == "bomb" || b.type == "bomb" || (a.isSpecial && b.isSpecial)) return true
            grid[r][c] = b; grid[r2][c2] = a; val gs = board.findGroups(); grid[r][c] = a; grid[r2][c2] = b
            for (g in gs) { if (g.cells.size >= 4 || g.squares.isNotEmpty()) return true; if (soilLeft && g.cells.any { (y, x) -> soilNear(y, x) }) return true }
        }
        return false
    }
    /** shuffleBoard: mixes the flowers until there is no ready-made match and there is a move that helps. */
    suspend fun shuffleBoard() {
        val ps = mutableListOf<Piece>(); val pos = mutableListOf<IntArray>(); board.eachPiece { p, r, c -> if (!p.frozen) { ps.add(p); pos.add(intArrayOf(r, c)) } }
        for (tries in 0 until 300) {
            for (i in ps.size - 1 downTo 1) { val j = rnd(i + 1); val t = ps[i]; ps[i] = ps[j]; ps[j] = t }
            if (tries > 200) ps.forEach { if (it.type == "normal") it.color = board.randColor() }
            ps.forEachIndexed { i, p -> val (r, c) = pos[i]; grid[r][c] = p; p.r = r; p.c = c }
            if (board.findGroups().isEmpty() && board.findMove() != null && (tries > 260 || (if (tries > 170) goodMove() else goodMove() && goalMove()))) break
        }
        ps.forEach { fx.moveTween(it, it.r, it.c, 480) }
        fx.sfx("swap"); fx.settle()
        if (board.findMove() == null && !shuffleRefill) {
            board.forceFill = true; val f = board.verticalPass(); board.forceFill = false
            if (f) { fx.settle(); shuffleRefill = true; try { if (board.findMove() == null) shuffleBoard() } finally { shuffleRefill = false } }
        }
    }

    // ---------------- the end-of-level Flower Shower ----------------
    private suspend fun popAllSpecials() {
        for (round in 0 until 160) {
            if (showerSkip) break
            val specials = mutableListOf<Piece>(); board.eachPiece { p, _, _ -> if (p.type != "normal" && !p.frozen && !p.fired) { p.shield = false; specials.add(p) } }
            if (specials.isEmpty()) break
            specials.sortWith(compareBy<Piece> { if (it.marked == 0L) Long.MAX_VALUE else it.marked }.thenBy { it.pop })
            val p = specials[0]; comboLevel = 1
            val mate = listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0).mapNotNull { (dr, dc) -> if (inB(p.r + dr, p.c + dc)) grid[p.r + dr][p.c + dc] else null }.firstOrNull { it !== p && it in specials }
            if (mate != null) {
                p.marked = 0; mate.marked = 0; sleep(CASCADE_SPECIAL_DELAY_MS)
                if (inShower) { fx.showerBeat(); if (showerSkip) break; fx.showerEffect() }
                startMove(p.kind, mate.kind); doCombo(p, mate, intArrayOf(mate.r, mate.c)); resolve(null); continue
            }
            val available = specials.toMutableSet(); available.remove(p); val group = mutableListOf(p); var gi = 0
            while (gi < group.size) { val tile = group[gi++]; for ((dr, dc) in listOf(0 to 1, 0 to -1, 1 to 0, -1 to 0)) { val nb = if (inB(tile.r + dr, tile.c + dc)) grid[tile.r + dr][tile.c + dc] else null; if (nb != null && available.remove(nb)) group.add(nb) } }
            p.marked = 0; sleep(CASCADE_SPECIAL_DELAY_MS)
            startMove(); blast(listOf(intArrayOf(p.r, p.c)), false, true, group.drop(1)); resolve(null)
        }
        board.eachPiece { p, _, _ -> p.marked = 0 }
    }
    private suspend fun frogsBurst() {
        val fs = mutableListOf<IntArray>(); for (r in 0 until ROWS) for (c in 0 until COLS) if (frogAt(r, c)) fs.add(intArrayOf(r, c))
        if (fs.isEmpty()) return
        fs.forEach { fx.frogSwell(it[0], it[1], true) }; fx.sfx("charge"); sleep(420)
        for ((r, c) in fs) { fx.frogSwell(r, c, false); ground[r][c] = 0; groundType[r][c] = 0.toChar(); score += 500; fx.ring(r, c, 1, 3); fx.burst(r.toFloat(), c.toFloat(), 3, 18, 2f); fx.popupText(c.toFloat(), r.toFloat(), "Pop!", "#2f8f2a") }
        fx.sfx("boom"); fx.shake(8); fx.hud(); sleep(260)
        resolve(null)
    }
    /** flowerShower: every move left becomes a line flower and every power-up goes off, for bonus points. */
    suspend fun flowerShower() {
        run { val allowed = movesUsed + moves; val ratio = if (allowed > 0) movesUsed.toDouble() / allowed else 1.0; board.showerGen = if (ratio < 1.0 / 3) 3.0 else 1.0 }
        inShower = true; showerT0 = fx.gameNow(); startMove(); board.showerCalm = false; showerSkip = false; chainCount = 0
        board.luckyRefill = if (board.showerGen == 3.0) .45 else if (board.showerGen == 2.0) .22 else 0.0
        fx.showerStart()
        val left = moves
        sleep(400); if (left > 0) fx.praise("Flower Shower!")
        frogsBurst(); sleep(500); comboLevel = 1; fx.settle()
        popAllSpecials(); fx.showerBeat(); comboLevel = 1
        if (moves > 12 && !showerSkip) { val extra = moves - 12; val bonus = extra * 900; moves = 12; score += bonus; fx.hud(); fx.popupText(COLS / 2f, ROWS * .3f, "+" + "%,d".format(java.util.Locale.US, bonus), "#c48a00"); fx.sfx("create"); sleep(500) }
        while (moves > 0 && !showerSkip) {
            val ns = mutableListOf<Piece>(); board.eachPiece { p, _, _ -> if (p.type == "normal" && !p.frozen) ns.add(p) }
            if (ns.isEmpty()) break
            var spaced = ns.filter { !board.hasNearbySpecial(it.r, it.c) }; if (spaced.isEmpty()) spaced = ns
            val p = spaced[rnd(spaced.size)]; p.type = if (rng.nextBoolean()) "stripeH" else "stripeV"; p.pop = T()
            moves--; score += 300; fx.hud(); fx.sfx("convert", moves); sleep(250)
        }
        popAllSpecials()
        if (!showerSkip) { board.showerCalm = true; resolve(null) }
        for (k in 0 until 6) { if (showerSkip) break; var any = false; board.eachPiece { p, _, _ -> if (p.type != "normal" && !p.frozen) any = true }; if (!any) break; popAllSpecials(); resolve(null) }
        if (showerSkip) {
            var sp = 0; board.eachPiece { p, _, _ -> if (p.type != "normal") sp++ }
            val bonus = moves * 900 + sp * 500; score += bonus; moves = 0
            if (bonus > 0) fx.popupText(COLS / 2f, ROWS / 2f, "+" + "%,d".format(java.util.Locale.US, bonus), "#c48a00")
            fx.hud(); fx.sfx("win")
        }
        fx.showerBeat()
        if (left > 0 && !showerSkip && fx.showerFinale()) fx.showerBeat()
        fx.showerDone()
        inShower = false; board.luckyRefill = 0.0; board.showerCalm = false; fx.celebrateEnd(); fx.hud(); sleep(400)
    }
}
