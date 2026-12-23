package com.alxmobileapps.flowerfever.game

import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.WindowInsets
import android.widget.EditText
import com.alxmobileapps.flowerfever.ui.GameFlow
import com.alxmobileapps.flowerfever.ui.GameView
import com.alxmobileapps.flowerfever.ui.Sound

/**
 * Development build only (installs as a separate test app beside the real one): the native play screen with its
 * popups (start, pause, out of moves, win). Home and the level map are not ported yet: "Home" opens a level picker.
 */
class MainActivity : Activity() {
    private lateinit var view: GameView
    private lateinit var flow: GameFlow
    private var sound: Sound? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Levels.load(this)
        val save = Save(this)
        sound = Sound(this).also { it.soundOn = save.getKv("petalpop.sound") != "0" }
        view = GameView(this, Levels.all.map { it.raw }, sound)
        view.setOnApplyWindowInsetsListener { v, ins ->
            if (Build.VERSION.SDK_INT >= 30) { val b = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); view.insetTop = b.top; view.insetBottom = b.bottom }
            else @Suppress("DEPRECATION") { view.insetTop = ins.systemWindowInsetTop; view.insetBottom = ins.systemWindowInsetBottom }
            v.requestLayout(); ins
        }
        flow = GameFlow(view, save, object : GameFlow.Host {
            override fun home() = pickLevel()
            override fun map(back: () -> Unit) = back()
        })
        setContentView(view)
        view.post { flow.startLevel((save.unlocked - 1).coerceIn(0, Levels.all.size - 1)); sound?.music(true) }
    }
    private fun pickLevel() {
        val e = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText((flow.levelIdx + 1).toString()) }
        AlertDialog.Builder(this).setTitle("Play level (1–2000) — test build").setView(e).setPositiveButton("Play") { _, _ -> e.text.toString().toIntOrNull()?.let { flow.startLevel((it - 1).coerceIn(0, Levels.all.size - 1)) } }.setNegativeButton("Back") { _, _ -> flow.showStart() }.setCancelable(false).show()
    }
    override fun onPause() { super.onPause(); sound?.pause() }
    override fun onResume() { super.onResume(); sound?.resume() }
}
