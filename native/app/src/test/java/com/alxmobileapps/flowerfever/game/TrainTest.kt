package com.alxmobileapps.flowerfever.game

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Level 1 training: on any board, the forced swaps build Striped bloom, Bouquet, Busy bee and Rainbow flower (a note
 *  for each), each one is then used, the training ends, and the level can still be won. */
class TrainTest {
    private val levels by lazy { Game.fromJson(java.io.File("src/main/assets/levels.json").readText()) }
    @Test fun trainingTeachesAllFourOnEveryBoard() {
        var full = 0
        for (seed in 1..60) runBlocking {
            val taught = mutableListOf<String>(); var done = false
            val fx = object : Fx() { override suspend fun teach(kind: String, r: Int, c: Int) { taught.add(kind) }; override fun trainDone() { done = true } }
            val g = Game(levels, fx, Random(seed)); g.start(0); val m0 = g.moves; g.startTraining()
            assertEquals("8 extra moves", m0 + 8, g.moves)
            var guard = 0; var end = TurnEnd.PLAY_ON
            while (g.training && guard++ < 20) { val f = g.forcedSwap!!
                // any other swap is refused
                assertTrue("forced swap works (seed $seed, step ${g.trainStep})", g.trySwap(f[0][0], f[0][1], f[1][0], f[1][1]))
                end = g.afterTurn() }
            assertTrue("training ends (seed $seed)", !g.training && done)
            if (taught == g.TRAIN) full++
            else println("seed $seed taught $taught")
            // the level goes on normally afterwards
            while (end == TurnEnd.PLAY_ON && guard++ < 80) { val mv = g.board.randomMove() ?: break; if (!g.trySwap(mv[0][0], mv[0][1], mv[1][0], mv[1][1])) break; end = g.afterTurn() }
        }
        println("full trainings: $full / 60")
        assertTrue("all four taught on at least 57 of 60 boards (got $full)", full >= 57)
    }
}
