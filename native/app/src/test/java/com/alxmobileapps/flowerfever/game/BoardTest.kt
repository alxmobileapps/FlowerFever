package com.alxmobileapps.flowerfever.game

import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Checks the ported board rules against what the current game does. */
class BoardTest {
    private fun board(rows: List<String>): Board {
        // digits = flower colors, '#' = rock, '.' = no cell, 's' = soil, ' ' = empty cell
        val b = Board(rows.size, rows[0].length, Random(1))
        b.loadLayout(rows.map { row -> row.map { ch -> when (ch) { '#' -> 'R'; '.' -> '.'; 's' -> 'S'; else -> 'X' } }.joinToString("") })
        rows.forEachIndexed { r, row -> row.forEachIndexed { c, ch -> if (ch.isDigit()) b.grid[r][c] = Piece(ch - '0').also { it.r = r; it.c = c } } }
        return b
    }

    @Test fun fiveInARowMakesRainbow() {
        val b = board(listOf("11111", "23232", "32323"))
        val g = b.findGroups(); assertEquals(1, g.size); assertEquals("bomb", b.decide(g[0]))
    }
    @Test fun fourInARowMakesVerticalStripe() {
        val b = board(listOf("1111", "2323", "3232"))
        assertEquals("stripeV", b.decide(b.findGroups()[0]))
    }
    @Test fun lShapeMakesBouquet() {
        val b = board(listOf("1112", "1323", "1232"))
        assertEquals("wrap", b.decide(b.findGroups()[0]))
    }
    @Test fun squareMakesBee() {
        val b = board(listOf("1123", "1132", "2323"))
        assertEquals("bee", b.decide(b.findGroups()[0]))
    }
    @Test fun findsAMove() {
        val b = board(listOf("1213", "2322", "3131"))
        assertNotNull(b.findMove())
    }
    @Test fun noNewFlowerUnderRockWhenNeighboursCanSlide() {
        // a hole under a rock fills by a diagonal slide, not by a new flower out of the rock
        val b = board(listOf("121", "2#3", "3 1", "123"))
        b.verticalPass()
        assertNull(b.grid[2][1])
        assertTrue(b.diagStep()); assertNotNull(b.grid[2][1])
    }
    @Test fun gravityFillsTheTop() = runBlocking {
        val b = board(listOf("   ", "123", "231"))
        b.gravity(); for (c in 0 until 3) assertNotNull(b.grid[0][c])
    }
    @Test fun allLevelsParse() {
        val text = java.io.File("src/main/assets/levels.json").readText()
        val arr = org.json.JSONArray(text); assertEquals(2000, arr.length())
        val b = Board(); b.loadLayout(List(10) { r -> arr.getJSONObject(88).getJSONArray("layout").getString(r) })
        assertTrue(b.mask.sumOf { it.count { v -> v == 1 } } > 40)
    }
}
