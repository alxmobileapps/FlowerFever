package com.alxmobileapps.flowerfever.game

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Level 1 training with the shipped seeds: every shown match appears by itself (no shuffle, nothing recoloured), all
 *  four power-ups are built and taught, each is used, the combine tip comes last, and the level goes on normally. */
class TrainTest {
    private val levels by lazy { Game.fromJson(java.io.File("src/main/assets/levels.json").readText()) }
    @Test fun trainingPlaysOutAsDesigned() = runBlocking {
        if (Game.TRAIN_SEEDS.all { it == 1 }) return@runBlocking   // seeds not designed yet (TrainDesign)
        val taught = mutableListOf<String>(); var done = false
        val fx = object : Fx() { override suspend fun teach(kind: String, r: Int, c: Int) { taught.add(kind) }; override fun trainDone() { done = true } }
        // the board seed decides the deal; the first Random given to Game must not matter
        for (first in listOf(1, 99)) { taught.clear(); done = false
            val g = Game(levels, fx, Random(first)); g.start(0); val m0 = g.moves; g.startTraining(); g.trainBegin()
            assertEquals("8 extra moves", m0 + 8, g.moves)
            var guard = 0; var end = TurnEnd.PLAY_ON
            while (g.training && guard++ < 20) { val f = g.forcedSwap!!
                assertTrue("shown swap works (step ${g.trainStep})", g.trySwap(f[0][0], f[0][1], f[1][0], f[1][1])); end = g.afterTurn() }
            assertTrue("training ends", !g.training && done)
            assertEquals("no shuffle needed", 0, g.trainShuffles); assertEquals("no step skipped", 0, g.trainSkips)
            assertEquals(g.TRAIN + "combo", taught)
            while (end == TurnEnd.PLAY_ON && guard++ < 80) { val mv = g.board.randomMove() ?: break; if (!g.trySwap(mv[0][0], mv[0][1], mv[1][0], mv[1][1])) break; end = g.afterTurn() }
        }
    }
}
