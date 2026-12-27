package com.alxmobileapps.flowerfever.game

import kotlinx.coroutines.runBlocking
import org.junit.Test
import kotlin.random.Random

/** Finds TRAIN_SEEDS: a board seed whose deal already has the first shown match, then for each shown swap a seed for
 *  the flowers that fall in so the next shown match appears by itself. Writes build/screens/train_seeds.txt. */
class TrainDesign {
    private val levels by lazy { Game.fromJson(java.io.File("src/main/assets/levels.json").readText()) }
    /** how many steps play out naturally with these seeds (9 = all, incl. the end) */
    private fun reach(seeds: IntArray): Int = runBlocking {
        val g = Game(levels, Fx(), Random(1)); g.start(0); g.trainSeeds = seeds; g.startTraining(); g.trainBegin()
        if (g.trainShuffles > 0 || g.trainSkips > 0) return@runBlocking 0
        var guard = 0
        while (g.training && guard++ < 20) { val step = g.trainStep; val f = g.forcedSwap ?: return@runBlocking step
            g.trySwap(f[0][0], f[0][1], f[1][0], f[1][1]); g.afterTurn()
            if (g.trainShuffles > 0 || g.trainSkips > 0) return@runBlocking step + 1 }
        9
    }
    @Test fun design() {
        if (System.getenv("TRAIN_DESIGN") == null) return   // run again (TRAIN_DESIGN=1) only if levels.json Level 1 or the rules change
        val seeds = IntArray(9) { 1 }; val log = StringBuilder()
        var s0 = 1; while (s0 < 5000) { seeds[0] = s0; if (reach(seeds) >= 1) break; s0++ }
        log.append("board seed $s0\n")
        for (k in 1..8) { var best = -1; var bestS = 1
            for (s in 1..600) { seeds[k] = s; for (j in k + 1..8) seeds[j] = 1; val r = reach(seeds); if (r > best) { best = r; bestS = s }; if (r >= k + 1) break }
            seeds[k] = bestS; log.append("step $k seed $bestS reach $best\n") }
        log.append("FINAL reach ${reach(seeds)} seeds ${seeds.joinToString(", ")}\n")
        java.io.File("build/screens").mkdirs(); java.io.File("build/screens/train_seeds.txt").writeText(log.toString()); println(log)
    }
}
