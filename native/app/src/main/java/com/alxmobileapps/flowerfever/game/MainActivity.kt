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
import com.alxmobileapps.flowerfever.ui.HomeScreen
import org.json.JSONArray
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
        sound = Sound(this).also { it.soundOn = save.getKv("petalpop.sound") != "0"; it.musicOn = save.getKv("petalpop.music") != "0"; it.hapticsOn = save.getKv("petalpop.haptics") != "0"; save.getKv("petalpop.voice")?.let { v -> if (v in listOf("calm", "emotion", "female", "male")) it.voiceStyle = v } }
        view = GameView(this, Levels.all.map { it.raw }, sound)
        view.setOnApplyWindowInsetsListener { v, ins ->
            if (Build.VERSION.SDK_INT >= 30) { val b = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()); view.insetTop = b.top; view.insetBottom = b.bottom }
            else @Suppress("DEPRECATION") { view.insetTop = ins.systemWindowInsetTop; view.insetBottom = ins.systemWindowInsetBottom }
            v.requestLayout(); ins
        }
        this.save = save
        flow = GameFlow(view, save, object : GameFlow.Host {
            override fun home() = showHome()
            override fun map(back: () -> Unit) = openMap(null, back)
            override fun garden(back: () -> Unit) = openGarden(back)
            override fun gemShop(need: Int, done: (Boolean) -> Unit) = menus.gems(done, need)
            override fun mapWin(won: Int, play: () -> Unit) { openMap(won / 25, { showHome() }, won) }
        })
        setContentView(view)
        view.post { save.migrate { showHome() }; sound?.music(true) }
    }
    private lateinit var save: Save
    private val gardens by lazy { JSONArray(assets.open("gardens.json").bufferedReader().readText()) }
    private val bmps = HashMap<String, android.graphics.Bitmap?>()
    private fun showHome() {
        val h = HomeScreen(save, Levels.all.size, { n -> bmps.getOrPut(n) { try { assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } }, gardens)
        h.actions = object : HomeScreen.Actions {
            override fun play(level: Int) { view.closeHome(); flow.startLevel(level) }
            override fun weekly(level: Int) { view.closeHome(); flow.startLevel(level, true) }
            override fun map() = openMap(null, { showHome() })
            override fun garden() = openGarden { showHome() }
            override fun friends() = soon("Friends' Gardens")
            override fun gems() = menus.gems({ _ -> view.hide() })
            override fun settings() = menus.settings { view.hide() }
            override fun profile() = soon("Profile")
            override fun collect(): Boolean { val ok = menus.dailyGift() > 0; if (ok) sound?.sfx("create"); showHome(); return ok }
            override fun adGems() = soon("Video for diamonds")
            override fun shop() = menus.gems({ _ -> view.hide() })
        }
        view.openHome(h)
    }
    private fun dailyGift(): Boolean {
        if (save.s.optString("daily") == save.todayKey() || !save.clockOK()) return false
        val y = java.util.Calendar.getInstance(); y.add(java.util.Calendar.DAY_OF_MONTH, -1); val yk = "${y.get(java.util.Calendar.YEAR)}-${y.get(java.util.Calendar.MONTH) + 1}-${y.get(java.util.Calendar.DAY_OF_MONTH)}"
        val streak = if (save.s.optString("daily") == yk) save.s.optInt("streak") else 0; val n = intArrayOf(1, 1, 2, 2, 3, 3, 5)[streak % 7]
        save.s.put("streak", streak + 1); save.s.put("daily", save.todayKey()); save.addGems(n); sound?.sfx("create"); return true
    }
    private val menus by lazy { com.alxmobileapps.flowerfever.ui.Menus({ b -> view.show(b) }, { view.hide() }, save, sound) }
    private val sprites by lazy { com.alxmobileapps.flowerfever.ui.Art(this).sprites }
    private fun openMap(page: Int?, back: () -> Unit, won: Int? = null) {
        val m = com.alxmobileapps.flowerfever.ui.MapScreen(save, Levels.all.size, sprites, gardens, resources.displayMetrics.density); m.sound = sound
        m.onClose = { view.closeMap(); back() }
        m.onPick = { i -> view.closeMap(); view.closeHome(); flow.startLevel(i) }
        view.openMap(m, page)
        if (won != null) m.playWin(won)
    }
    private fun openGarden(back: () -> Unit) {
        com.alxmobileapps.flowerfever.garden.Farm.load(assets); com.alxmobileapps.flowerfever.garden.Bouquets.load(assets)
        val g = com.alxmobileapps.flowerfever.garden.GardenScreen(save, sound, { n -> bmps.getOrPut(n) { try { assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } }, (Levels.all.size + 24) / 25,
            object : com.alxmobileapps.flowerfever.garden.GardenScreen.Host {
                override fun play() { view.closeGarden(); back() }
                override fun home() { view.closeGarden(); showHome() }
                override fun gems(need: Int, done: (Boolean) -> Unit) = menus.gems({ ok -> view.hide(); done(ok) }, need)
            })
        view.closeHome(); view.openGarden(g)
    }
    private fun soon(what: String) { AlertDialog.Builder(this).setTitle(what).setMessage("This screen is being moved to the native app next.").setPositiveButton("OK", null).show() }
    private fun pickLevel() {
        val e = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText((flow.levelIdx + 1).toString()) }
        AlertDialog.Builder(this).setTitle("Play level (1–2000) — test build").setView(e).setPositiveButton("Play") { _, _ -> e.text.toString().toIntOrNull()?.let { view.closeHome(); flow.startLevel((it - 1).coerceIn(0, Levels.all.size - 1)) } }.setNegativeButton("Back", null).show()
    }
    override fun onPause() { super.onPause(); sound?.pause() }
    override fun onResume() { super.onResume(); sound?.resume() }
}
