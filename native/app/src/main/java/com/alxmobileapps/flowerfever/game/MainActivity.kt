package com.alxmobileapps.flowerfever.game

import android.app.Activity
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.alxmobileapps.flowerfever.ui.Art
import com.alxmobileapps.flowerfever.ui.BoardScene
import com.alxmobileapps.flowerfever.ui.BoardView

/**
 * Development build only (installs as "Flower Fever" .nativedev beside the real app): plays any level on the native
 * board, to check the gameplay and the board art. The real Home, map, HUD and popups are being ported next.
 */
class MainActivity : Activity() {
    private lateinit var board: BoardView
    private lateinit var info: TextView
    private var level = 0
    private var sound: com.alxmobileapps.flowerfever.ui.Sound? = null
    override fun onPause() { super.onPause(); sound?.pause() }
    override fun onResume() { super.onResume(); sound?.resume() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Levels.load(this)
        val levels = Levels.all.map { it.raw }
        val art = Art(this)
        board = BoardView(this, art, levels)
        val sound = com.alxmobileapps.flowerfever.ui.Sound(this); this.sound = sound
        board.scene.screen = object : BoardScene.Screen {
            override fun hud() = showInfo(); override fun renderGoal(g: Goal) = showInfo()
            override fun sfx(name: String, n: Int) = sound.sfx(name, n); override fun haptic(kind: String) = sound.haptic(kind)
            override fun praise(text: String) { sound.sfx("praise", 1); sound.say(text) }
            override fun bigPraise(text: String) { sound.say(text); sound.haptic("big") }
        }
        board.onTurnEnd = { end -> showInfo(when (end) { TurnEnd.WON -> "Level complete! ${board.game.starsFor(board.game.score)} stars"; TurnEnd.LOST -> "Out of moves"; else -> null }) }
        level = getPreferences(MODE_PRIVATE).getInt("lv", 0)

        val root = FrameLayout(this)
        try { assets.open("bg/g01.webp").use { root.background = BitmapDrawable(resources, BitmapFactory.decodeStream(it)) } } catch (_: Exception) { root.setBackgroundColor(Color.rgb(159, 211, 168)) }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        info = TextView(this).apply { textSize = 16f; setTextColor(Color.WHITE); setShadowLayer(4f, 0f, 1f, Color.BLACK); gravity = Gravity.CENTER; setPadding(16, 60, 16, 8) }
        val bar = LinearLayout(this).apply { gravity = Gravity.CENTER }
        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }.also { bar.addView(it) }
        btn("◀ Level") { go(level - 1) }; btn("Restart") { go(level) }; btn("Level ▶") { go(level + 1) }; btn("+10") { go(level + 10) }
        col.addView(info); col.addView(bar)
        col.addView(board, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(col)
        setContentView(root)
        board.post { go(level) }
    }
    private fun go(i: Int) {
        level = i.coerceIn(0, Levels.all.size - 1); getPreferences(MODE_PRIVATE).edit().putInt("lv", level).apply()
        board.startLevel(level); sound?.pick(level); sound?.music(true); showInfo()
    }
    private fun showInfo(extra: String? = null) {
        val g = board.game
        val goals = g.goals.joinToString("   ") { (if (it.k == "color") Art.col(it.c).name else it.k) + " " + (if (it.k == "score") maxOf(0, it.n - g.score) else it.left).let { n -> if (n > 0) n.toString() else "✓" } }
        info.text = "Level ${level + 1}   ·   Moves ${g.moves}   ·   Score ${g.score}\n$goals" + (extra?.let { "\n$it" } ?: "")
    }
}
