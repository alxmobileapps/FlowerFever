package com.alxmobileapps.flowerfever.game

import android.app.Activity
import kotlinx.coroutines.launch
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
            override fun watchAd(kind: String, done: (Boolean) -> Unit) = ads.showRewarded(done)
        })
        frame = android.widget.FrameLayout(this).also { it.addView(view) }
        waitView = com.alxmobileapps.flowerfever.ui.WaitView(this)
        ads = Ads(this, frame, { k -> waitView.show(k) }, { m -> waitView.toast(m) }, { q -> if (q) sound?.pause() else sound?.resume() })
        billing = Billing(this, save, { k -> waitView.show(k) }) { id -> menus.grant(id) }
        frame.addView(waitView)
        setContentView(frame)
        ads.start(); billing.start()
        menus.buy = { id, done -> billing.buy(id, done) }; menus.restore = { done -> billing.restore(done) }; menus.watchAd = { _, done -> ads.showRewarded(done) }
        menus.pricesOf = { billing.prices }
        bannerTick()
        social = com.alxmobileapps.flowerfever.social.Social(save, Levels.all.size)
        flow.social = social; flow.visitTop = { pid, back -> visitFriend(pid, back, true) }
        save.onPersist = { social.soon() }
        social.scope.launch { social.ensure(); social.publish(); social.claimWater(); social.claimCoins() }
        social.topBackfill()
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
            override fun garden() = openGarden({ showHome() })
            override fun friends() = soon("Friends' Gardens")
            override fun gems() = menus.gems({ _ -> view.hide() })
            override fun settings() = menus.settings { view.hide() }
            override fun profile() = soon("Profile")
            override fun collect(): Boolean { val ok = menus.dailyGift() > 0; if (ok) sound?.sfx("create"); showHome(); return ok }
            override fun adGems() { if (save.adLeft("gems") <= 0) return; ads.showRewarded { ok -> if (ok) { save.adUsed("gems"); save.addGems(1); sound?.sfx("create") }; showHome() } }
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
    /** a friend's (or a Top 3 player's) garden */
    private fun visitFriend(pid: String, back: () -> Unit, only: Boolean) { social.scope.launch {
        val d = try { com.alxmobileapps.flowerfever.social.Fb.get("profiles/$pid") } catch (e: Exception) { null }
        if (d == null) { back(); return@launch }
        val g = try { org.json.JSONObject(d.optString("g", "{}")) } catch (e: Exception) { org.json.JSONObject() }
        val name = d.optString("name", "Gardener").take(16)
        if (!only) { social.addFriend(org.json.JSONObject().put("p", pid).put("n", name).put("lv", d.opt("lv")).put("glv", d.opt("glv")).put("av", d.opt("av"))); save.persist() }
        openGarden(back, com.alxmobileapps.flowerfever.garden.GardenScreen.Visit(pid, name, d.optInt("lv", 1), social.farmFromPublic(g), only))
    } }
    private fun openGarden(back: () -> Unit, visit: com.alxmobileapps.flowerfever.garden.GardenScreen.Visit? = null) {
        com.alxmobileapps.flowerfever.garden.Farm.load(assets); com.alxmobileapps.flowerfever.garden.Bouquets.load(assets)
        val g = com.alxmobileapps.flowerfever.garden.GardenScreen(save, sound, { n -> bmps.getOrPut(n) { try { assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } }, (Levels.all.size + 24) / 25,
            object : com.alxmobileapps.flowerfever.garden.GardenScreen.Host {
                override fun play() { view.closeGarden(); back() }
                override fun home() { view.closeGarden(); showHome() }
                override fun gems(need: Int, done: (Boolean) -> Unit) = menus.gems({ ok -> view.hide(); done(ok) }, need)
                override fun field(r: android.graphics.RectF, text: String, max: Int, hint: String, onChange: (String) -> Unit) = showField(r, text, max, hint, onChange)
                override fun hideField() = this@MainActivity.hideField()
                override fun share(png: android.graphics.Bitmap, file: String, text: String, done: (Boolean) -> Unit) = sharePic(png, file, text, done)
                override fun savePic(png: android.graphics.Bitmap, file: String, done: (Boolean) -> Unit) = savePicture(png, file, done)
            }, visit, social)
        view.closeHome(); view.openGarden(g)
    }
    private lateinit var frame: android.widget.FrameLayout
    private lateinit var waitView: com.alxmobileapps.flowerfever.ui.WaitView
    private lateinit var ads: Ads; private lateinit var billing: Billing
    lateinit var social: com.alxmobileapps.flowerfever.social.Social
    /** the banner is wanted only while a level is being played (from level 11, not on the win card), like syncBanner() */
    private fun bannerTick() {
        val want = !save.s.optBoolean("noAds") && view.garden == null && view.map == null && !view.homeOpen && flow.playing && !flow.winOpen && flow.levelIdx >= 10
        ads.setBanner(want, view.insetBottom + (10 * resources.displayMetrics.density).toInt())
        view.postDelayed({ bannerTick() }, 500)
    }
    private var field: EditText? = null
    /** a real text box (for typing) laid over the drawn screen; [r] is in css px of the screen area */
    fun showField(r: android.graphics.RectF, text: String, max: Int, hint: String, onChange: (String) -> Unit) {
        hideField(); val d = resources.displayMetrics.density
        val e = EditText(this).apply {
            background = null; setPadding((12 * d).toInt(), (10 * d).toInt(), (12 * d).toInt(), (10 * d).toInt())
            typeface = com.alxmobileapps.flowerfever.ui.Css.face(com.alxmobileapps.flowerfever.ui.Css.NUNITO, 700); textSize = 18f; setTextColor(0xFF5A2E44.toInt()); setHintTextColor(0x995A2E44.toInt())
            setText(text); setSelection(text.length); this.hint = hint; filters = arrayOf(android.text.InputFilter.LengthFilter(max)); maxLines = 2; setLineSpacing(0f, 1.35f)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, e: Int) {}; override fun onTextChanged(a: CharSequence?, b: Int, c: Int, e: Int) {}
                override fun afterTextChanged(x: android.text.Editable?) { onChange(x?.toString() ?: "") } })
        }
        val lp = android.widget.FrameLayout.LayoutParams((r.width() * d).toInt(), (r.height() * d).toInt()); lp.leftMargin = (r.left * d).toInt(); lp.topMargin = (r.top * d).toInt() + view.insetTop
        frame.addView(e, lp); field = e
        e.postDelayed({ e.requestFocus(); (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(e, 0) }, 300)
    }
    fun hideField() { field?.let { (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(it.windowToken, 0); frame.removeView(it) }; field = null }
    /** shares a picture through Android's share sheet (FileProvider-free: MediaStore) */
    private fun sharePic(png: android.graphics.Bitmap, file: String, text: String, done: (Boolean) -> Unit) {
        val uri = storePic(png, file) ?: return done(false)
        startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "image/png"; putExtra(android.content.Intent.EXTRA_STREAM, uri); putExtra(android.content.Intent.EXTRA_TEXT, text); addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }, null)); done(true)
    }
    private fun savePicture(png: android.graphics.Bitmap, file: String, done: (Boolean) -> Unit) { done(storePic(png, file) != null) }
    private fun storePic(png: android.graphics.Bitmap, file: String): android.net.Uri? = try {
        val v = android.content.ContentValues().apply { put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, file); put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png"); if (android.os.Build.VERSION.SDK_INT >= 29) put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Flower Fever") }
        contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)?.also { u -> contentResolver.openOutputStream(u)?.use { png.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    } catch (e: Exception) { null }
    private fun soon(what: String) { AlertDialog.Builder(this).setTitle(what).setMessage("This screen is being moved to the native app next.").setPositiveButton("OK", null).show() }
    private fun pickLevel() {
        val e = EditText(this).apply { inputType = InputType.TYPE_CLASS_NUMBER; setText((flow.levelIdx + 1).toString()) }
        AlertDialog.Builder(this).setTitle("Play level (1–2000) — test build").setView(e).setPositiveButton("Play") { _, _ -> e.text.toString().toIntOrNull()?.let { view.closeHome(); flow.startLevel((it - 1).coerceIn(0, Levels.all.size - 1)) } }.setNegativeButton("Back", null).show()
    }
    override fun onPause() { super.onPause(); sound?.pause() }
    override fun onResume() { super.onResume(); sound?.resume() }
}
