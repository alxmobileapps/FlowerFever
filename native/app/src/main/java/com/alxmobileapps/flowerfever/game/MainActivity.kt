package com.alxmobileapps.flowerfever.game

import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.WindowInsets
import android.widget.EditText
import com.alxmobileapps.flowerfever.ui.GameView
import com.alxmobileapps.flowerfever.ui.Sound

/**
 * Development build only (installs as a separate test app beside the real one): the native play screen for any
 * level. Tap the menu (☰) to pick a level. Home, map and popups are being ported next.
 */
class MainActivity : Activity() {
    private lateinit var view: GameView
    private var sound: Sound? = null
    private var level = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Levels.load(this)
        sound = Sound(this)
        view = GameView(this, Levels.all.map { it.raw }, sound)
        view.setOnApplyWindowInsetsListener { v, ins ->
            if (Build.VERSION.SDK_INT >= 30) { val b = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); view.insetTop = b.top; view.insetBottom = b.bottom }
            else @Suppress("DEPRECATION") { view.insetTop = ins.systemWindowInsetTop; view.insetBottom = ins.systemWindowInsetBottom }
            v.requestLayout(); ins
        }
        view.onMenu = { menu() }
        view.onTurnEnd = { end -> when (end) {
            TurnEnd.WON -> AlertDialog.Builder(this).setTitle("Level ${level + 1} complete!").setMessage("${view.game.starsFor(view.game.score)} stars · ${view.game.score} points").setPositiveButton("Next level") { _, _ -> go(level + 1) }.setNegativeButton("Replay") { _, _ -> go(level) }.setCancelable(false).show()
            TurnEnd.LOST -> AlertDialog.Builder(this).setTitle("Out of moves").setPositiveButton("Try again") { _, _ -> go(level) }.setNegativeButton("Next level") { _, _ -> go(level + 1) }.setCancelable(false).show()
            else -> {}
        } }
        level = getPreferences(MODE_PRIVATE).getInt("lv", 0)
        setContentView(view)
        view.post { go(level) }
    }
    private fun menu() {
        AlertDialog.Builder(this).setTitle("Level ${level + 1} (native test)").setItems(arrayOf("Restart", "Next level", "Previous level", "Go to level…")) { _, w ->
            when (w) { 0 -> go(level); 1 -> go(level + 1); 2 -> go(level - 1); 3 -> {
                val e = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText((level + 1).toString()) }
                AlertDialog.Builder(this).setTitle("Level (1–2000)").setView(e).setPositiveButton("Play") { _, _ -> e.text.toString().toIntOrNull()?.let { go(it - 1) } }.show() } }
        }.show()
    }
    private fun go(i: Int) {
        level = i.coerceIn(0, Levels.all.size - 1); getPreferences(MODE_PRIVATE).edit().putInt("lv", level).apply()
        view.startLevel(level); sound?.pick(level); sound?.music(true)
    }
    override fun onPause() { super.onPause(); sound?.pause() }
    override fun onResume() { super.onResume(); sound?.resume() }
}
