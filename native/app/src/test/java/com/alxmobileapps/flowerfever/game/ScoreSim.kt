package com.alxmobileapps.flowerfever.game

import kotlinx.coroutines.runBlocking
import kotlin.math.*
import kotlin.random.Random

/** Fx with a clock that also counts the time flowers take to fall (same physics as BoardScene) and diagonal slides. */
class SimFx : Fx() {
    lateinit var g: Game
    private val G = .000061875f; private val VMAX = .0225f
    override suspend fun settle() {
        var d = 0f
        g.board.eachPiece { p, _, _ -> if (p.falling) { d = max(d, p.r - p.py); p.py = p.r.toFloat(); p.falling = false } }
        val d1 = VMAX * VMAX / (2 * G)
        val t = if (d <= 0f) 150f else if (d <= d1) sqrt(2 * d / G) else VMAX / G + (d - d1) / VMAX
        sleep(t.toLong() + 40)
    }
    override fun moveTween(p: Piece, r: Int, c: Int, dur: Long) { p.px = c.toFloat(); p.py = r.toFloat() }
}

private fun play(levels: List<org.json.JSONObject>, i: Int, seed: Int, rule: Int): Pair<String, Int> = runBlocking {
    val fx = SimFx(); val g = Game(levels, fx, Random(seed)); fx.g = g; g.scoreRule = rule; g.start(i)
    var end = TurnEnd.PLAY_ON; var guard = 0
    while (end == TurnEnd.PLAY_ON && guard++ < 200) {
        val m = g.board.randomMove() ?: run { g.shuffleBoard(); g.board.randomMove() } ?: break
        if (!g.trySwap(m[0][0], m[0][1], m[1][0], m[1][1])) break
        end = g.afterTurn()
    }
    end.name to g.score
}

/** Star calibration (runs only when SIM_FROM is set, from native-sim.yml): the same games under the old and the new score rule. */
class ScoreSim {
    @org.junit.Test fun run() {
        val from = System.getenv("SIM_FROM")?.toInt() ?: return
        val to = System.getenv("SIM_TO")!!.toInt(); val seeds = System.getenv("SIM_SEEDS")!!.toInt()
        val levels = Game.fromJson(java.io.File("src/main/assets/levels.json").readText())
        val out = java.io.File(System.getenv("SIM_OUT")!!).printWriter()
        for (i in from until to) for (s in 1..seeds) {
            val (e1, a) = play(levels, i, s, 1); val (e2, b) = play(levels, i, s, 2)
            out.println("$i,$s,$e1,$e2,$a,$b"); out.flush()
        }
        out.close()
    }
}
