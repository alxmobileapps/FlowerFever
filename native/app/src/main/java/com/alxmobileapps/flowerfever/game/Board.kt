package com.alxmobileapps.flowerfever.game

import kotlin.random.Random

/**
 * Board rules, ported 1:1 from the current game (index.html): matching (findGroups/decide), finding a move
 * (findMove/randomMove), falling and refilling (verticalPass), diagonal slides under blockers (diagStep) and
 * the gravity loop. Animation state (px/py/falling) is kept so the renderer can draw the same motion.
 * JS function names are kept in the comments so each part can be checked against the original.
 */
class Piece(var color: Int, var type: String = "normal") {
    val id = nextId++
    var r = 0; var c = 0
    var px = 0f; var py = 0f; var vy = 0f
    var falling = false
    var armed = false; var fired = false; var shield = false
    var frozen = false        // the flower is locked in ice
    var radius = 1
    // timing marks used by the turn flow (ms of the game clock, 0 = not set), same names as the original
    var marked = 0L; var later = false; var queued = false; var charge = 0L; var pop = 0L; var spinGrow = 0L; var nope = 0L; var thawT = 0L
    var land = 0L                       // when it landed after a fall (squash and hop)
    var tw: FloatArray? = null          // a move tween: sx, sy, ex, ey, t0, dur
    val kind get() = if (type == "stripeH" || type == "stripeV") "stripe" else type
    val isSpecial get() = type != "normal"
    companion object { var nextId = 1 }
}

class Group(val cells: MutableList<IntArray> = mutableListOf(), val set: MutableSet<Int> = mutableSetOf(),
            val runs: MutableList<Run> = mutableListOf(), val squares: MutableList<List<IntArray>> = mutableListOf())
class Run(val dir: Char, val cells: List<IntArray>)

class Board(val rows: Int = 10, val cols: Int = 9, val rng: Random = Random.Default) {
    val grid: Array<Array<Piece?>> = Array(rows) { arrayOfNulls<Piece>(cols) }
    /** 0 = no cell (a hole in the board shape), 1 = a cell, 2 = an unbreakable rock ("R") */
    var mask: Array<IntArray> = Array(rows) { IntArray(cols) { 1 } }
    /** hit points of what covers a cell (soil, stone, ice block, hive, swamp, frog, mushroom); 0 = nothing */
    var ground: Array<IntArray> = Array(rows) { IntArray(cols) }
    var groundType: Array<CharArray> = Array(rows) { CharArray(cols) }
    var palette: List<Int> = listOf(0, 1, 2, 3, 4)
    var entryAt: Set<Int> = emptySet()
    var noSpawn: Set<Int> = emptySet()
    var portals: List<IntArray> = emptyList()   // [er, ec, nr, nc]
    var regionOf: ((Int, Int) -> Int)? = null
    var onTween: ((Piece, Int, Int, Long) -> Unit)? = null   // the slide animation (moveTween)
    var inShower = false
    var forceFill = false
    var luckyRefill = 0.0; var luckyLeft = 0
    var antiCascade = 0.0; var showerCalm = false; var showerGen = 1.0

    fun inB(r: Int, c: Int) = r in 0 until rows && c in 0 until cols
    fun rnd(n: Int) = rng.nextInt(n)
    fun randColor() = palette[rnd(palette.size)]
    inline fun eachPiece(f: (Piece, Int, Int) -> Unit) { for (r in 0 until rows) for (c in 0 until cols) grid[r][c]?.let { f(it, r, c) } }

    /** Sets up the board shape and covers from a level layout (startLevel in the original). */
    fun loadLayout(lay: List<String>) {
        mask = Array(rows) { r -> IntArray(cols) { c -> when (lay.getOrNull(r)?.getOrNull(c)) { '.', null -> 0; 'R' -> 2; else -> 1 } } }
        ground = Array(rows) { r -> IntArray(cols) { c -> when (lay.getOrNull(r)?.getOrNull(c)) { 'S', 'F', 'E', 'G' -> 1; 'H', 'B' -> 2; 'W', 'M' -> 3; else -> 0 } } }
        groundType = Array(rows) { r -> CharArray(cols) { c -> lay.getOrNull(r)?.getOrNull(c)?.takeIf { it in "SHEBGWFM" } ?: 0.toChar() } }
    }

    // ---------------- Matching ----------------
    private fun mcol(r: Int, c: Int): Int { val p = if (inB(r, c)) grid[r][c] else null; return if (p == null || p.type == "bomb" || p.armed) -1 else p.color }

    /** findGroups: runs of 3+ in a row or column and 2x2 squares, joined into groups that touch. */
    fun findGroups(): List<Group> {
        val runs = mutableListOf<Run>(); val squares = mutableListOf<List<IntArray>>()
        for (r in 0 until rows) { var c = 0; while (c < cols) { val col = mcol(r, c); var e = c + 1; if (col >= 0) while (e < cols && mcol(r, e) == col) e++; if (col >= 0 && e - c >= 3) runs.add(Run('h', (c until e).map { intArrayOf(r, it) })); c = e } }
        for (c in 0 until cols) { var r = 0; while (r < rows) { val col = mcol(r, c); var e = r + 1; if (col >= 0) while (e < rows && mcol(e, c) == col) e++; if (col >= 0 && e - r >= 3) runs.add(Run('v', (r until e).map { intArrayOf(it, c) })); r = e } }
        for (r in 0 until rows - 1) for (c in 0 until cols - 1) { val col = mcol(r, c); if (col >= 0 && mcol(r, c + 1) == col && mcol(r + 1, c) == col && mcol(r + 1, c + 1) == col) squares.add(listOf(intArrayOf(r, c), intArrayOf(r, c + 1), intArrayOf(r + 1, c), intArrayOf(r + 1, c + 1))) }
        if (runs.isEmpty() && squares.isEmpty()) return emptyList()
        val par = LinkedHashMap<Int, Int>()
        fun id(a: IntArray) = a[0] * cols + a[1]
        fun find(x0: Int): Int { var x = x0; while (par[x] != x) { par[x] = par[par[x]!!]!!; x = par[x]!! }; return x }
        fun add(x: Int) { if (!par.containsKey(x)) par[x] = x }
        fun unite(a: Int, b: Int) { add(a); add(b); val ra = find(a); val rb = find(b); if (ra != rb) par[ra] = rb }
        for (cells in runs.map { it.cells } + squares) { val f = id(cells[0]); add(f); for (cl in cells) unite(f, id(cl)) }
        val comps = LinkedHashMap<Int, Group>()
        fun comp(root: Int) = comps.getOrPut(root) { Group() }
        for (x in par.keys.toList()) { val g = comp(find(x)); g.set.add(x); g.cells.add(intArrayOf(x / cols, x % cols)) }
        for (rn in runs) comp(find(id(rn.cells[0]))).runs.add(rn)
        for (sq in squares) comp(find(id(sq[0]))).squares.add(sq)
        return comps.values.toList()
    }

    /** decide: which power-up a group makes. 5 in a line = Rainbow flower ("bomb"), L/T = Bouquet ("wrap"),
     *  4 in a line = Striped bloom (vertical stripe for a horizontal run), 2x2 = Busy bee. */
    fun decide(g: Group): String? {
        val h = g.runs.filter { it.dir == 'h' }; val v = g.runs.filter { it.dir == 'v' }
        val maxLen = g.runs.maxOfOrNull { it.cells.size } ?: 0
        if (maxLen >= 5) return "bomb"
        if (h.isNotEmpty() && v.isNotEmpty()) return "wrap"
        if (maxLen == 4) return if (h.any { it.cells.size == 4 }) "stripeV" else "stripeH"
        if (g.squares.isNotEmpty()) return "bee"
        return null
    }

    fun hasNearbySpecial(r: Int, c: Int): Boolean {
        for (dr in -1..1) for (dc in -1..1) { if (dr == 0 && dc == 0) continue; val n = if (inB(r + dr, c + dc)) grid[r + dr][c + dc] else null; if (n != null && n.type != "normal") return true }
        return false
    }

    /** pickSpawn: the cell where the new power-up appears (the swapped cell if it is in the group, else the crossing or the middle of the longest run). */
    fun pickSpawn(g: Group, type: String, swapCells: List<IntArray>?): IntArray? {
        fun ok(a: IntArray) = grid[a[0]][a[1]]?.let { it.type == "normal" && !it.frozen } ?: false
        fun inG(a: IntArray) = g.set.contains(a[0] * cols + a[1])
        val cands = mutableListOf<IntArray>()
        swapCells?.forEach { if (inG(it)) cands.add(it) }
        if (type == "wrap") for (a in g.runs) if (a.dir == 'h') for (b in g.runs) if (b.dir == 'v') for (x in a.cells) for (y in b.cells) if (x[0] == y[0] && x[1] == y[1]) cands.add(x)
        if (g.runs.isNotEmpty()) { val lr = g.runs.reduce { a, b -> if (b.cells.size > a.cells.size) b else a }; cands.add(lr.cells[lr.cells.size / 2]) }
        cands.addAll(g.cells)
        return cands.firstOrNull { ok(it) && (!inShower || !hasNearbySpecial(it[0], it[1])) }
    }

    private fun swapMakesMove(r: Int, c: Int, r2: Int, c2: Int): Boolean {
        val a = grid[r][c] ?: return false; val b = grid[r2][c2] ?: return false
        if (a.frozen || b.frozen) return false
        if (a.type == "bomb" || b.type == "bomb" || (a.isSpecial && b.isSpecial)) return true
        grid[r][c] = b; grid[r2][c2] = a
        val ok = findGroups().isNotEmpty()
        grid[r][c] = a; grid[r2][c2] = b
        return ok
    }

    /** findMove: the first swap that does something, or null if the board needs a shuffle. */
    fun findMove(): List<IntArray>? {
        for (r in 0 until rows) for (c in 0 until cols) for ((dr, dc) in listOf(0 to 1, 1 to 0)) {
            val r2 = r + dr; val c2 = c + dc; if (!inB(r2, c2)) continue
            if (swapMakesMove(r, c, r2, c2)) return listOf(intArrayOf(r, c), intArrayOf(r2, c2))
        }
        return null
    }

    /** randomMove: any one of the possible swaps (used for the hint). */
    fun randomMove(): List<IntArray>? {
        val all = mutableListOf<List<IntArray>>()
        for (r in 0 until rows) for (c in 0 until cols) for ((dr, dc) in listOf(0 to 1, 1 to 0)) {
            val r2 = r + dr; val c2 = c + dc; if (!inB(r2, c2)) continue
            if (swapMakesMove(r, c, r2, c2)) all.add(listOf(intArrayOf(r, c), intArrayOf(r2, c2)))
        }
        return if (all.isEmpty()) null else all[rnd(all.size)]
    }

    // ---------------- Falling and refill ----------------
    fun blockedCell(r: Int, c: Int): Boolean { if (mask[r][c] != 1 || ground[r][c] > 0) return true; return grid[r][c]?.frozen == true }
    fun staysInShower(p: Piece?) = inShower && p != null && p.type != "normal"

    /** refillColor: the color of a new flower (lucky refills help a follow-up cascade; calm refills avoid ready-made matches). */
    fun refillColor(y: Int, c: Int): Int {
        if (luckyLeft > 0) {
            fun col(r: Int, x: Int): Int { val q = if (inB(r, x)) grid[r][x] else null; return if (q != null && q.type == "normal") q.color else -9 }
            val opts = mutableListOf<Int>()
            if (col(y + 1, c) == col(y + 2, c)) opts.add(col(y + 1, c))
            if (col(y, c - 1) == col(y, c - 2)) opts.add(col(y, c - 1))
            if (col(y, c + 1) == col(y, c + 2)) opts.add(col(y, c + 1))
            if (col(y, c - 1) == col(y, c + 1)) opts.add(col(y, c - 1))
            val ok = opts.filter { it >= 0 && it in palette }
            if (ok.isNotEmpty()) { luckyLeft--; return ok[rnd(ok.size)] }
        }
        if (showerCalm || (if (inShower) rng.nextDouble() < .72 / showerGen else antiCascade > 0 && rng.nextDouble() < antiCascade)) {
            fun col(r: Int, x: Int): Int { val q = if (inB(r, x)) grid[r][x] else null; return if (q != null && q.type != "bomb") q.color else -9 }
            val bad = mutableSetOf<Int>()
            if (col(y + 1, c) == col(y + 2, c)) bad.add(col(y + 1, c))
            if (col(y, c - 1) == col(y, c - 2)) bad.add(col(y, c - 1))
            if (col(y, c + 1) == col(y, c + 2)) bad.add(col(y, c + 1))
            if (col(y, c - 1) == col(y, c + 1)) bad.add(col(y, c - 1))
            for ((dy, dx) in listOf(1 to -1, 1 to 1)) if (col(y + dy, c) == col(y, c + dx) && col(y, c + dx) == col(y + dy, c + dx)) bad.add(col(y + dy, c))
            val ok = palette.filter { it !in bad }
            if (ok.isNotEmpty()) return ok[rnd(ok.size)]
        }
        return randColor()
    }

    /** verticalPass: flowers fall straight down inside each open segment; new flowers drop in only at the top of the
     *  board or under a hole in the board shape (and under a rock only when nothing can slide in). Portals move a flower. */
    fun verticalPass(): Boolean {
        var moved = false; val spawnK = IntArray(cols); val teleK = IntArray(portals.size)
        luckyLeft = if (luckyRefill > 0 && rng.nextDouble() < luckyRefill) 1 else 0
        for (it in 0 until 40) {
            var ch = false
            for (c in 0 until cols) {
                var r = rows - 1
                while (r >= 0) {
                    if (blockedCell(r, c)) { r--; continue }
                    val bottom = r; var top = r; while (top - 1 >= 0 && !blockedCell(top - 1, c)) top--
                    var write = bottom
                    for (y in bottom downTo top) {
                        val p = grid[y][c]; if (p == null || staysInShower(p)) continue
                        while (staysInShower(grid[write][c])) write--
                        if (y != write) { grid[write][c] = p; grid[y][c] = null; p.r = write; p.falling = true; moved = true; ch = true }
                        write--
                    }
                    val k = top * cols + c
                    // a hole inside the board (board cells above it in this column) works like a garden stone: the cells under it
                    // fill by diagonal slides from the next columns, and new flowers drop out of it only when nothing can slide in
                    val innerHole = top > 0 && mask[top - 1][c] == 0 && (0 until top - 1).any { mask[it][c] != 0 }
                    val spawnHere = forceFill || top == 0 || (mask[top - 1][c] == 0 && !innerHole) ||
                        ((mask[top - 1][c] == 2 || innerHole) && listOf(c - 1, c + 1).none { x -> x in 0 until cols && !blockedCell(top - 1, x) })
                    if (k !in entryAt && k !in noSpawn && spawnHere) {
                        for (y in write downTo top) { if (staysInShower(grid[y][c])) continue
                            val p = Piece(refillColor(y, c)); grid[y][c] = p; p.r = y; p.c = c; p.px = c.toFloat(); p.py = top - 1 - spawnK[c]++ * 1.15f; p.falling = true; moved = true; ch = true }
                    }
                    r = top - 1
                }
            }
            portals.forEachIndexed { i, (er, ec, nr, nc) ->
                var sr = er; while (sr > 0 && staysInShower(grid[sr][ec]) && !blockedCell(sr, ec)) sr--
                var dr = nr; while (dr < rows - 1 && staysInShower(grid[dr][nc]) && !blockedCell(dr, nc)) dr++
                if (blockedCell(sr, ec) || blockedCell(dr, nc)) return@forEachIndexed
                val src = grid[sr][ec]
                if (src == null || src.frozen || staysInShower(src) || grid[dr][nc] != null) return@forEachIndexed
                grid[sr][ec] = null; grid[dr][nc] = src; src.r = dr; src.c = nc; src.px = nc.toFloat(); src.py = nr - 1 - teleK[i]++ * 1.15f
                src.vy = 0f; src.falling = true; moved = true; ch = true
            }
            if (!ch) break
        }
        return moved
    }

    /** diagStep: a flower slides diagonally into an empty cell under a blocker, from the next column, when it can't fall straight. */
    fun diagStep(): Boolean {
        var moved = false; val used = mutableSetOf<Int>()
        for (r in rows - 1 downTo 1) for (c in 0 until cols) {
            if (mask[r][c] != 1 || ground[r][c] > 0 || grid[r][c] != null || !blockedCell(r - 1, c)) continue
            for (dc in if (rng.nextBoolean()) listOf(-1, 1) else listOf(1, -1)) {
                val sc = c + dc; if (sc < 0 || sc >= cols) continue
                val p = grid[r - 1][sc]; if (p == null || p.frozen || staysInShower(p) || p.id in used) continue
                val reg = regionOf; if (reg != null && reg(r, c) != reg(r - 1, sc)) continue   // never into another board part
                if (!blockedCell(r, sc) && grid[r][sc] == null) continue
                grid[r][c] = p; grid[r - 1][sc] = null; p.r = r; p.c = c; p.falling = false; p.vy = 0f; onTween?.invoke(p, r, c, 147L); used.add(p.id); moved = true; break
            }
        }
        return moved
    }

    /** gravity: falls and slides until nothing moves. [settle] waits for the animation between steps. */
    suspend fun gravity(settle: suspend () -> Unit = {}): Boolean {
        var any = false
        for (i in 0 until 80) {
            val v = verticalPass(); if (v) { any = true; settle() }
            if (diagStep()) { any = true; settle(); continue }
            if (!v) break
        }
        return any
    }
}
