package com.alxmobileapps.flowerfever.game

/**
 * Everything the game rules ask the screen to show or play. The rules (Game.kt) never draw anything themselves:
 * they call these, and the renderer turns them into the same animations and sounds as the current game.
 * The default does nothing and takes no time, which is what the unit tests use.
 */
open class Fx {
    /** real time in ms (T() in the original) */
    open fun now(): Long = clock
    /** game time in ms (gameNow() in the original: stops while the game is paused) */
    open fun gameNow(): Long = clock
    var clock = 0L
    open suspend fun sleep(ms: Long) { clock += ms }
    /** waits until every flower has finished moving */
    open suspend fun settle() {}
    open fun moveTween(p: Piece, r: Int, c: Int, dur: Long) { p.px = c.toFloat(); p.py = r.toFloat() }
    /** a piece was cleared (dying animation in the original) */
    open fun dying(p: Piece) {}

    open fun sfx(name: String, n: Int = 1) {}
    open fun haptic(kind: String) {}
    open fun shake(power: Int) {}
    open fun sparkle(r: Int, c: Int, n: Int) {}
    open fun burst(r: Float, c: Float, color: Int, n: Int = 7, speed: Float = 1f) {}
    open fun dirt(r: Int, c: Int, ice: Boolean) {}
    open fun crack(r: Int, c: Int) {}
    open fun popup(r: Float, c: Float, points: Int, color: Int) {}
    open fun popupText(x: Float, y: Float, text: String, color: String) {}
    /** Level 1 training: the swap to make ([cells], null = none) and what it makes ("stripe", "wrap", "bee", "bomb", "use") */
    open fun trainHint(cells: List<IntArray>?, what: String?, lit: List<IntArray>?) {}
    /** Level 1 training: a power-up was made at (r, c) — pause on a note that says what it does, until OK */
    open suspend fun teach(kind: String, r: Int, c: Int) {}
    /** Level 1 training is over */
    open fun trainDone() {}
    open fun beam(dir: Char, index: Int, color: Int, width: Int = 1) {}
    open fun ring(r: Int, c: Int, radius: Int, color: Int) {}
    open fun bolt(r: Int, c: Int, tr: Int, tc: Int, delay: Long = 0) {}
    open fun tornado(x: Float, y: Float, maxR: Double, dur: Long) {}
    open fun boardPetals(r: Float, c: Float, n: Int) {}
    open fun celebrate(level: Int) {}
    open fun celebrateEnd() {}
    open fun praise(text: String) {}
    open fun bigPraise(text: String) {}
    open fun flyIcon(goal: Goal, r: Float, c: Float) {}
    open fun renderGoal(goal: Goal) {}
    open fun hud() {}
    open fun beeFlight(sr: Int, sc: Int, er: Float, ec: Float, color: Int, ms: Long): Any = Unit
    open fun beeLanded(flight: Any) {}
    open fun tongue(fr: Int, fc: Int, x: Float, y: Float, color: Int): Any = Unit
    open fun tongueDone(t: Any) {}
    open fun frogSwell(r: Int, c: Int, on: Boolean) {}
    open fun hiveCracked(h: Hive) {}
    open fun spore(sr: Int, sc: Int, er: Int, ec: Int, ms: Long, frog: Boolean) {}
    open fun sporeShow(on: Boolean, cells: List<IntArray>) {}
    open fun fanBlow(f: Fan) {}
    /** the end-of-level shower waits for the effect before it to finish (waitForShowerBeat) */
    open suspend fun showerBeat() {}
    open fun showerEffect() {}
    /** the shower begins (Skip and Fast buttons appear) */
    open fun showerStart() {}
    /** the finale burst of flowers; false if it was skipped (turbo) */
    open fun showerFinale(): Boolean = false
    /** the shower is over (Skip and Fast buttons hide; a turbo skip clears its effects) */
    open fun showerDone() {}
}
