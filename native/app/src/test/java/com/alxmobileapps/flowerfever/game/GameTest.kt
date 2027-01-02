package com.alxmobileapps.flowerfever.game

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Plays real levels with random moves to check that the ported round rules run to the end. */
class GameTest {
    private val levels by lazy { Game.fromJson(java.io.File("src/main/assets/levels.json").readText()) }

    private fun play(i: Int, seed: Int): Pair<TurnEnd, Game> = runBlocking {
        val g = Game(levels, Fx(), Random(seed)); g.start(i)
        assertTrue("level ${i + 1} has a move at the start", g.board.findMove() != null)
        assertTrue("level ${i + 1} starts with no ready-made match", g.board.findGroups().isEmpty())
        var end = TurnEnd.PLAY_ON; var guard = 0
        while (end == TurnEnd.PLAY_ON && guard++ < 200) {
            val m = g.board.randomMove() ?: run { g.shuffleBoard(); g.board.randomMove() } ?: break
            val did = g.trySwap(m[0][0], m[0][1], m[1][0], m[1][1])
            assertTrue("a found move works", did)
            end = g.afterTurn()
        }
        end to g
    }

    @Test fun noGoalIsListedTwice() { for (l in Levels2.raw()) { val ks = l.second; assertEquals("level ${l.first} lists a goal twice", ks.size, ks.toSet().size) } }

    private object Levels2 { fun raw(): List<Pair<Int, List<String>>> { val a = org.json.JSONArray(java.io.File("src/main/assets/levels.json").readText())
        return (0 until a.length()).map { i -> val o = a.getJSONObject(i); val g = o.getJSONArray("goals"); o.getInt("n") to (0 until g.length()).map { j -> val x = g.getJSONObject(j); "${x.getString("k")} ${x.opt("c")} ${x.opt("t")}" } } } }

    @Test fun level611StartsWithARainbowFlower() { for (seed in 1..5) { val g = Game(levels, Fx(), Random(seed)); runBlocking { g.start(610) }
        var n = 0; g.board.eachPiece { p, _, _ -> if (p.type == "bomb") n++ }; assertEquals(1, n); assertNotNull(g.board.findMove()) } }

    @Test fun levelsPlayToTheEnd() {
        for (i in listOf(0, 1, 4, 9, 24, 36, 88, 120, 250, 499, 610, 611, 750, 999, 1000, 1500, 1999)) for (seed in 1..3) {
            val (end, g) = play(i, seed)
            assertTrue("level ${i + 1} seed $seed ended (${end})", end == TurnEnd.WON || end == TurnEnd.LOST)
            assertTrue(g.score > 0)
            if (end == TurnEnd.WON) assertTrue(g.goalsDone())
            if (end == TurnEnd.LOST) assertEquals(0, g.moves)
        }
    }

    @Test fun level89StartsWithARainbowFlower() {
        val g = Game(levels, Fx(), Random(7)); g.start(88)
        var n = 0; g.board.eachPiece { p, _, _ -> if (p.type == "bomb") n++ }
        assertTrue(n >= 1)
        val g2 = Game(levels, Fx(), Random(7)); g2.start(88, asChallenge = true)
        var n2 = 0; g2.board.eachPiece { p, _, _ -> if (p.type == "bomb") n2++ }
        assertTrue(n2 < n)
    }

    @Test fun manyLevelsStart() {
        for (i in 0 until 2000 step 7) { val g = Game(levels, Fx(), Random(i)); g.start(i); assertNotNull("level ${i + 1}", g.board.findMove()) }
    }
}
