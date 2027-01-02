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
        registerBack()
        super.onCreate(savedInstanceState)
        if (com.alxmobileapps.flowerfever.BuildConfig.DEBUG) crashNote()
        // the same 60 frames a second as the current game: on 120 Hz phones the big effects then run evenly instead of jumping between speeds
        try { window.attributes = window.attributes.apply { preferredRefreshRate = 60f } } catch (_: Exception) {}
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(shareRx, android.content.IntentFilter(SHARE_PICKED), android.content.Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") registerReceiver(shareRx, android.content.IntentFilter(SHARE_PICKED))
        Levels.load(this)
        val save = Save(this)
        sound = Sound(this).also { it.soundOn = save.getKv("petalpop.sound") != "0"; it.musicOn = save.getKv("petalpop.music") != "0"; it.hapticsOn = save.getKv("petalpop.haptics") != "0"; save.getKv("petalpop.voice")?.let { v -> if (v in listOf("calm", "emotion", "female", "male")) it.voiceStyle = v } }
        view = GameView(this, Levels.all.map { it.raw }, sound)
        view.setOnApplyWindowInsetsListener { v, ins ->
            val ot = view.insetTop; val ob = view.insetBottom
            // full screen with the bars hidden, but the game keeps a comfortable margin at the top and bottom
            // (right up to the edges looked stretched); a bar that is showing takes its own room
            run { val d = resources.displayMetrics.density
                if (Build.VERSION.SDK_INT >= 30) { val b = ins.getInsets(WindowInsets.Type.systemBars()); view.insetTop = maxOf(b.top, (26 * d).toInt()); view.insetBottom = maxOf(b.bottom, (22 * d).toInt()) }
                else @Suppress("DEPRECATION") { view.insetTop = maxOf(ins.systemWindowInsetTop, (26 * d).toInt()); view.insetBottom = maxOf(ins.systemWindowInsetBottom, (22 * d).toInt()) } }

            if (ot != view.insetTop || ob != view.insetBottom) view.insetsChanged()
            if (Build.VERSION.SDK_INT >= 30) { kbH = ins.getInsets(WindowInsets.Type.ime()).bottom / resources.displayMetrics.density; placeField() }
            v.requestLayout(); ins
        }
        this.save = save
        flow = GameFlow(view, save, object : GameFlow.Host {
            override fun home() = showHome()
            override fun map(back: () -> Unit) = openMap(null, back)
            override fun garden(back: () -> Unit) { openGarden(back) }
            override fun gemShop(need: Int, done: (Boolean) -> Unit) = menus.gems(done, need)
            override fun mapWin(won: Int, play: () -> Unit) { openMap(won / 25, { showHome() }, won) }
            override fun watchAd(kind: String, done: (Boolean) -> Unit) = ads.showRewarded { ok -> if (ok) analytics.track("ad_reward", mapOf("kind" to kind)); done(ok) }
            override fun track(name: String, params: Map<String, Any?>) = analytics.track(name, params)
            override fun nightIntro() = this@MainActivity.nightIntro()
            override fun won(level: Int) { if (level >= com.alxmobileapps.flowerfever.social.Social.INVITE_LEVEL && servicesOn) social.scope.launch { social.inviteReport(this@MainActivity) } }
            override fun invite() { social.scope.launch { social.ensure(); social.publish()
                val t = "Play Flower Fever with me! 🌷\nAndroid: ${social.inviteLink()}\niPhone: https://apps.apple.com/ph/app/flower-fever-match-3/id6835387214\nNew players: tap Profile, then \"Who invited you?\" and enter my Player ID ${com.alxmobileapps.flowerfever.social.Social.pidShow(social.pid)}"
                try { startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, t), null)) } catch (_: Exception) {} } }
            override fun openStore() { try { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(com.alxmobileapps.flowerfever.social.SharePics.PLAY_URL))) } catch (_: Exception) {} }
            override fun share(level: Int, stars: Int, score: Int) { social.scope.launch { social.ensure(); social.publish() }
                val st = "⭐".repeat(stars); sharePic(pics.win(level, stars, score), "flower-fever-level-$level.png", "I finished Level $level in Flower Fever! $st${pics.idText()} 🌷 ${com.alxmobileapps.flowerfever.social.SharePics.PLAY_URL}") { ok -> if (ok) shareReward() } }
        })
        frame = android.widget.FrameLayout(this).also { it.addView(view) }
        waitView = com.alxmobileapps.flowerfever.ui.WaitView(this)
        ads = Ads(this, frame, { k -> waitView.show(k) }, { m -> waitView.toast(m) }, { q -> if (q) sound?.pause() else sound?.resume() })
        billing = Billing(this, save, { k -> waitView.show(k) }) { id -> menus.grant(id) }
        frame.addView(waitView)
        setContentView(frame)
        ads.start()
        menus.buy = { id, done -> billing.buy(id) { ok -> if (ok) analytics.track("purchase", mapOf("id" to id, "price" to (billing.prices[id] ?: ""))); done(ok) } }; menus.restore = { done -> billing.restore(done) }; menus.watchAd = { _, done -> ads.showRewarded(done) }
        menus.pricesOf = { billing.prices }
        bannerTick()
        // garden data first: the public profile and gifts read the plant list
        com.alxmobileapps.flowerfever.garden.Farm.load(assets); com.alxmobileapps.flowerfever.garden.Bouquets.load(assets)
        social = com.alxmobileapps.flowerfever.social.Social(save, Levels.all.size)
        flow.social = social; flow.visitTop = { pid, back -> visitFriend(pid, back, true) }
        social.keptNeed = { id -> com.alxmobileapps.flowerfever.garden.Bouquets.needOf(com.alxmobileapps.flowerfever.garden.Farm.farm(save))[id] ?: 0 }
        socialUi.onRestored = { if (view.homeOpen && !view.overlay.open) showHome() }
        newsTick()
        view.postDelayed({ checkUpdate() }, 1500)
        flow.nameCheck = { then -> if (socialUi.nameDue()) { socialUi.nameWindow(then); true } else false }
        menus.acct = { again -> socialUi.acctBox(again) }
        menus.testNight = {   // test copy only: the night film, then Home revealing the night gardens; progress is put back afterwards
            if (film == null) { val had = save.s.has("nightSeen"); val was = save.s.optInt("nightSeen"); view.hide(); view.closeHome(); view.closeMap()
                film = NightFilm(this, frame, sound) { film = null; save.s.put("nightSeen", 1); revealNext = true; showHome()
                    view.postDelayed({ if (had) save.s.put("nightSeen", was) else save.s.remove("nightSeen") }, 15000) }.also { it.start() } } }
        val benchLv = if (com.alxmobileapps.flowerfever.BuildConfig.DEBUG) intent.getIntExtra("bench", -1) else -1
        if (com.alxmobileapps.flowerfever.BuildConfig.DEBUG) view.screen.perfOn = true   // test copy: speed numbers at the top of the game screen
        view.post { save.migrate { startServices(); if (benchLv >= 0) bench(benchLv) else if (intent.getStringExtra("go") == "valentine") { intent.removeExtra("go"); showHome(); openValentine() }
            else if (com.alxmobileapps.flowerfever.BuildConfig.DEBUG && intent.getStringExtra("go") == "profile") { intent.removeExtra("go"); showHome(); view.postDelayed({ socialUi.profile { view.hide(); showHome() } }, 1500) }
            else showHome() }; sound?.music(true) }
    }
    private lateinit var save: Save
    /** everything that reads or writes the save from outside (purchases, friends, cloud) starts only after the old app's progress has been brought over */
    private var servicesOn = false
    private fun startServices() {
        if (servicesOn) return; servicesOn = true
        billing.start()
        social.readReferrer(this); social.scope.launch { social.ensure(); social.publish(); social.claimWater(); social.claimCoins(); social.claimFlowers(); social.claimInvites(); social.inviteReport(this@MainActivity); social.refreshAsks(); social.watchGifts { social.claimWater(); social.claimCoins(); social.claimFlowers(); social.claimInvites() } }
        social.topBackfill()
        save.onPersist = { social.soon(); socialUi.soon() }
        social.scope.launch { kotlinx.coroutines.delay(2500); if (com.alxmobileapps.flowerfever.social.Fb.user != null) socialUi.sync() }
        com.alxmobileapps.flowerfever.social.Fb.onChange { u -> if (u != null) social.scope.launch { socialUi.sync() } }
    }
    private val gardens by lazy { JSONArray(assets.open("gardens.json").bufferedReader().readText()) }
    private val bmps = HashMap<String, android.graphics.Bitmap?>()
    private var revealNext = false
    private fun showHome() {
        if (save.nightDue()) { nightIntro(); return }
        val h = HomeScreen(save, Levels.all.size, { n -> bmps.getOrPut(n) { try { assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } }, gardens)
        h.friendsBadge = try { social.badge() } catch (e: Exception) { "" }
        h.playingNow = try { social.nowLine() } catch (e: Exception) { "" }
        if (revealNext) { revealNext = false; h.reveal = true; h.onRevealDone = { sound?.pick(1000); sound?.music(sound?.soundOn != false) } }
        h.actions = object : HomeScreen.Actions {
            override fun play(level: Int) { view.closeHome(); flow.startLevel(level) }
            override fun weekly(level: Int) { view.closeHome(); flow.startLevel(level, true) }
            override fun map() = openMap(null, { showHome() })
            override fun garden() { openGarden({ showHome() }) }
            override fun friends() = socialUi.friends { view.hide(); showHome() }
            override fun gems() = menus.gems({ _ -> view.hide() })
            override fun settings() = menus.settings { view.hide() }
            override fun profile() = socialUi.profile { view.hide(); showHome() }
            override fun collect(from: android.graphics.RectF): Boolean { val ok = menus.dailyGift() > 0; if (ok) { analytics.track("daily_gift", emptyMap()); sound?.sfx("star", 2); h.flyGem(from) { view.postDelayed({ showHome() }, 50) } } else showHome(); return ok }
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
        if (com.alxmobileapps.flowerfever.ui.NightArt.frog == null) com.alxmobileapps.flowerfever.ui.NightArt.frog = bmps.getOrPut("art/frog_img_0.webp") { try { assets.open("art/frog_img_0.webp").use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }
        val m = com.alxmobileapps.flowerfever.ui.MapScreen(save, Levels.all.size, sprites, gardens, resources.displayMetrics.density); m.sound = sound
        m.onClose = { view.closeMap(); back() }
        m.onPick = { i -> view.closeMap(); view.closeHome(); flow.startLevel(i) }
        view.openMap(m, page)
        m.isFriend = { p -> social.isFriend(p) }
        m.loadBoard = { cb -> if (!servicesOn) cb(null) else social.scope.launch { val r = try { social.ensure(); social.board() } catch (_: Exception) { null }; cb(r); view.invalidate() } }
        m.onVisitPlayer = { pl -> view.closeMap(); analytics.track("player_visit", mapOf("friend" to social.isFriend(pl.p))); visitFriend(pl.p, { openMap(page, back) }, false) }
        m.onAddPlayer = { pl -> social.addFriend(org.json.JSONObject().put("p", pl.p).put("n", pl.name.take(16)).put("lv", pl.lv).put("glv", pl.glv)); social.dropFriendsCache(); save.persist(); analytics.track("player_add", emptyMap()) }
        m.onReportPlayer = { pl -> val b = save.s.optJSONArray("blocked") ?: org.json.JSONArray(); b.put(pl.p); save.s.put("blocked", b); social.scope.launch { social.block(pl.p, pl.name) }; analytics.track("player_report", emptyMap()) }
        m.onBlockPlayer = { pl -> social.scope.launch { social.block(pl.p, pl.name); social.dropFriendsCache() } }
        social.scope.launch { try {
            val fr = social.friendsNow(); val pl = social.playersNow(); val cur = minOf(save.unlocked - 1, Levels.all.size - 1)
            val list = ArrayList<com.alxmobileapps.flowerfever.ui.MapScreen.Player>()
            fun P(o: org.json.JSONObject, f: Boolean) = com.alxmobileapps.flowerfever.ui.MapScreen.Player(o.optString("p"), o.optString("name"), o.optInt("lv", 1), o.optInt("glv", 1), o.optLong("at"), f)
            for (i in 0 until fr.length()) fr.optJSONObject(i)?.let { if (!social.isBlocked(it.optString("p"))) list.add(P(it, true)) }
            val near = (0 until pl.length()).mapNotNull { pl.optJSONObject(it) }.filter { !social.isFriend(it.optString("p")) && !social.isBlocked(it.optString("p")) && Math.abs(it.optInt("lv", 1) - 1 - cur) <= 40 }.sortedByDescending { it.optLong("at") }.take(5)
            near.forEach { list.add(P(it, false)) }
            if (view.map === m) m.players = list
        } catch (_: Exception) {} }
        if (won != null) m.playWin(won)
    }
    /** a friend's (or a Top 3 player's) garden */
    private fun visitFriend(pid: String, back: () -> Unit, only: Boolean, fail: ((String) -> Unit)? = null) { social.scope.launch {
        if (social.isBlocked(pid)) { view.show(com.alxmobileapps.flowerfever.ui.Cards.card { add(com.alxmobileapps.flowerfever.ui.Cards.ribbon("Friends")); add(com.alxmobileapps.flowerfever.ui.Cards.h2("You blocked this player")); add(com.alxmobileapps.flowerfever.ui.Cards.p("Unblock ${com.alxmobileapps.flowerfever.social.Social.pidShow(pid)} to visit their garden again?"))
            add(com.alxmobileapps.flowerfever.ui.Cards.btns { add(com.alxmobileapps.flowerfever.ui.Cards.btn("Unblock") { val a = save.s.optJSONArray("blocked") ?: org.json.JSONArray(); val k = org.json.JSONArray(); for (i in 0 until a.length()) if (a.optString(i) != pid) k.put(a.optString(i)); save.s.put("blocked", k); save.persist(); visitFriend(pid, back, only, fail) }); add(com.alxmobileapps.flowerfever.ui.Cards.btn("Cancel", "alt") { back() }) }) }); return@launch }
        var err: Exception? = null
        val d = try { com.alxmobileapps.flowerfever.social.Fb.get("profiles/$pid") } catch (e: Exception) { err = e; null }
        if (d == null) { if (only || fail == null) back() else fail(if (err != null) social.why(err) else "No garden found for ${com.alxmobileapps.flowerfever.social.Social.pidShow(pid)}. Check the letters and try again."); return@launch }
        view.hide()
        val g = try { org.json.JSONObject(d.optString("g", "{}")) } catch (e: Exception) { org.json.JSONObject() }
        val name = d.optString("name", "Gardener").take(16)
        if (!only) { social.addFriend(org.json.JSONObject().put("p", pid).put("n", name).put("lv", d.opt("lv")).put("glv", d.opt("glv")).put("av", d.opt("av"))); save.persist() }
        openGarden(back, com.alxmobileapps.flowerfever.garden.GardenScreen.Visit(pid, name, d.optInt("lv", 1), social.farmFromPublic(g), only))
    } }
    private fun openGarden(back: () -> Unit, visit: com.alxmobileapps.flowerfever.garden.GardenScreen.Visit? = null): com.alxmobileapps.flowerfever.garden.GardenScreen {
        com.alxmobileapps.flowerfever.garden.Farm.load(assets); com.alxmobileapps.flowerfever.garden.Bouquets.load(assets)
        val g = com.alxmobileapps.flowerfever.garden.GardenScreen(save, sound, { n -> bmps.getOrPut(n) { try { assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } }, (Levels.all.size + 24) / 25,
            object : com.alxmobileapps.flowerfever.garden.GardenScreen.Host {
                override fun play() { view.closeGarden(); back() }
                override fun home() { view.closeGarden(); showHome() }
                override fun gems(need: Int, done: (Boolean) -> Unit) = menus.gems({ ok -> view.hide(); done(ok) }, need)
                override fun field(r: android.graphics.RectF, text: String, max: Int, hint: String, onChange: (String) -> Unit) = showField(r, text, max, hint, onChange)
                override fun findField(r: android.graphics.RectF, text: String, hint: String, onChange: (String) -> Unit) = showField(r, text, 30, hint, onChange, "find")
                override fun hideField() = this@MainActivity.hideField()
                override fun share(png: android.graphics.Bitmap, file: String, text: String, done: (Boolean) -> Unit) = sharePic(png, file, text, done)
                override fun savePic(png: android.graphics.Bitmap, file: String, done: (Boolean) -> Unit) = savePicture(png, file, done)
            }, visit, social)
        view.closeHome(); view.openGarden(g); return g
    }
    /** from the Feb 14 notification: straight to the free bouquet picker in My Garden */
    private fun openValentine() { view.hide(); view.closeMap(); view.closeGarden(); val g = openGarden({ showHome() }); g.tut?.stop(); g.bq.valentineSheet() }
    override fun onNewIntent(i: android.content.Intent) { super.onNewIntent(i); setIntent(i); if (i.getStringExtra("go") == "valentine" && servicesOn) { i.removeExtra("go"); openValentine() } }
    private lateinit var frame: android.widget.FrameLayout
    private lateinit var waitView: com.alxmobileapps.flowerfever.ui.WaitView
    private lateinit var ads: Ads; private lateinit var billing: Billing
    lateinit var social: com.alxmobileapps.flowerfever.social.Social
    val socialUi by lazy { com.alxmobileapps.flowerfever.ui.SocialUi(view, save, social, object : com.alxmobileapps.flowerfever.ui.SocialUi.Host {
        override fun field(r: android.graphics.RectF, text: String, max: Int, hint: String, style: String, onChange: (String) -> Unit, onEnter: () -> Unit) = showField(r, text, max, hint, onChange, style, onEnter)
        override fun hideField() = this@MainActivity.hideField()
        override fun copy(text: String) { (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).setPrimaryClip(android.content.ClipData.newPlainText("Player ID", text)); waitView.toast("✓ Copied") }
        override fun shareText(text: String) { social.scope.launch { social.ensure(); social.publish() }
            sharePic(pics.garden(), "flower-fever-my-garden.png", "Come see my garden in Flower Fever! 🌷${pics.idText()} ${com.alxmobileapps.flowerfever.social.SharePics.PLAY_URL}") { ok -> if (ok) shareReward() } }
        override fun visit(pid: String, back: () -> Unit, only: Boolean, fail: (String) -> Unit) { hideField(); visitFriend(pid, back, only, fail) }
        override fun signIn(done: (Exception?) -> Unit) { social.scope.launch { try { com.alxmobileapps.flowerfever.social.Fb.signIn(this@MainActivity, getString(com.alxmobileapps.flowerfever.R.string.default_web_client_id)); done(null) } catch (e: Exception) { done(e) } } }
        override fun img(path: String) = bmps.getOrPut(path) { try { assets.open(path).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }
    }) }
    /** the banner is wanted only while a level is being played (from level 11, not on the win card), like syncBanner() */
    private fun bannerTick() {
        val want = !save.s.optBoolean("noAds") && view.garden == null && view.map == null && !view.homeOpen && flow.playing && !flow.winOpen && flow.levelIdx >= 10
        ads.setBanner(want, view.insetBottom + (10 * resources.displayMetrics.density).toInt())
        view.postDelayed({ bannerTick() }, 500)
    }
    private var field: EditText? = null
    /** a real text box (for typing) laid over the drawn screen; [r] is in css px of the screen area */
    fun showField(r0: android.graphics.RectF, text: String, max: Int, hint: String, onChange: (String) -> Unit, style0: String = "msg", onEnter: (() -> Unit)? = null) {
        val style = style0.removeSuffix("!")   // "code!" = a Player ID box the player just tapped: open the keyboard
        hideField(); val d = resources.displayMetrics.density; val Cs = com.alxmobileapps.flowerfever.ui.Css
        val ov = view.overlay; val inCard = ov.open && ov.owns(r0); val r = if (inCard) ov.mapRect(r0) else r0; val fs = if (inCard) ov.fit else 1f
        val e = EditText(this).apply {
            background = null; setPadding((12 * d).toInt(), ((if (style == "msg") 10 else 0) * d).toInt(), (12 * d).toInt(), ((if (style == "msg") 10 else 0) * d).toInt())
            setTextColor(if (style == "msg") 0xFF5A2E44.toInt() else 0xFF7A3A55.toInt()); setHintTextColor(0x667A3A55)
            setText(text); setSelection(text.length); this.hint = hint
            when (style) {
                "code" -> { typeface = Cs.face("mono", 800); textSize = 22f * fs; letterSpacing = .2f; gravity = android.view.Gravity.CENTER; isSingleLine = true
                    filters = arrayOf(android.text.InputFilter.LengthFilter(max), android.text.InputFilter.AllCaps()); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS }
                "name" -> { typeface = Cs.face(Cs.BALOO, 800); textSize = 22f * fs; gravity = android.view.Gravity.CENTER; isSingleLine = true
                    filters = arrayOf(android.text.InputFilter.LengthFilter(max)); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_VARIATION_PERSON_NAME }
                "find" -> { typeface = Cs.face(Cs.NUNITO, 700); textSize = 18f * fs; isSingleLine = true; setPadding(0, 0, 0, 0)
                    filters = arrayOf(android.text.InputFilter.LengthFilter(max)); inputType = InputType.TYPE_CLASS_TEXT }
                else -> { typeface = Cs.face(Cs.NUNITO, 700); textSize = 18f * fs; filters = arrayOf(android.text.InputFilter.LengthFilter(max)); maxLines = 2; setLineSpacing(0f, 1.35f)
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
            }
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE
            setOnEditorActionListener { _, _, _ -> onEnter?.invoke(); onEnter != null }
            addTextChangedListener(object : android.text.TextWatcher { override fun beforeTextChanged(a: CharSequence?, b: Int, c: Int, e: Int) {}; override fun onTextChanged(a: CharSequence?, b: Int, c: Int, e: Int) {}
                override fun afterTextChanged(x: android.text.Editable?) { onChange(x?.toString() ?: "") } })
        }
        val lp = android.widget.FrameLayout.LayoutParams((r.width() * d).toInt(), (r.height() * d).toInt()); lp.leftMargin = (r.left * d).toInt(); lp.topMargin = (r.top * d).toInt() + view.insetTop
        e.includeFontPadding = false; e.minHeight = 0; e.minimumHeight = 0
        if (style == "find") e.gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
        else if (style != "msg") e.gravity = android.view.Gravity.CENTER   // one line, in the middle of the box
        frame.addView(e, lp); field = e; fieldR = r0
        com.alxmobileapps.flowerfever.ui.Box.watch = r0; com.alxmobileapps.flowerfever.ui.Box.watchSeen = android.os.SystemClock.uptimeMillis(); view.postDelayed(fieldTick, 500)
        // like the web: only the name window and the bouquet message open the keyboard by themselves. A Player ID box waits
        // for a tap — a keyboard popping up on its own covered "Back" and the tap typed a letter instead (Dec 27 video)
        if (style0 != "code" && style0 != "find") e.postDelayed({ e.requestFocus(); (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).showSoftInput(e, 0) }, 300)
        else { e.clearFocus(); view.isFocusableInTouchMode = true; view.requestFocus() }
    }
    private val fieldTick: Runnable = object : Runnable { override fun run() {
        if (field == null) return
        if (android.os.SystemClock.uptimeMillis() - com.alxmobileapps.flowerfever.ui.Box.watchSeen > 450) hideField() else { placeField(); view.postDelayed(this, 250) } } }
    private var fieldR: android.graphics.RectF? = null; private var kbH = 0f
    /** keeps the text box exactly on its box (the card can move: centred again, shrunk, lifted above the keyboard) */
    private fun placeField() {
        val e = field ?: run { view.overlay.lift = 0f; return }; val r0 = fieldR ?: return; val ov = view.overlay; val d = resources.displayMetrics.density
        if (ov.open && ov.owns(r0)) { ov.lift = 0f; val c = ov.mapRect(ov.card!!.frame); val room = ov.H - kbH - 10f
            ov.lift = if (kbH <= 0f) 0f else (c.bottom - room).coerceIn(0f, maxOf(0f, c.top - 8f)) }
        val r = if (ov.open && ov.owns(r0)) ov.mapRect(r0) else r0
        val lp = e.layoutParams as android.widget.FrameLayout.LayoutParams; val l = (r.left * d).toInt(); val t = (r.top * d).toInt() + view.insetTop; val w = (r.width() * d).toInt(); val h = (r.height() * d).toInt()
        if (lp.leftMargin != l || lp.topMargin != t || lp.width != w || lp.height != h) { lp.leftMargin = l; lp.topMargin = t; lp.width = w; lp.height = h; e.layoutParams = lp }
        view.invalidate()
    }
    fun hideField() { com.alxmobileapps.flowerfever.ui.Box.watch = null; fieldR = null; view.overlay.lift = 0f; view.removeCallbacks(fieldTick); field?.let { (getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager).hideSoftInputFromWindow(it.windowToken, 0); frame.removeView(it) }; field = null }
    /** shares a picture through Android's share sheet (FileProvider-free: MediaStore) */
    private fun sharePic(png: android.graphics.Bitmap, file: String, text: String, done: (Boolean) -> Unit) {
        val uri = storePic(png, file) ?: return done(false)
        // like the current game: it counts as shared only when an app is picked in the share sheet (closing the sheet gives nothing)
        shareDone?.invoke(false); shareDone = done; sharePicked = false
        val pi = android.app.PendingIntent.getBroadcast(this, 7, android.content.Intent(SHARE_PICKED).setPackage(packageName),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0))
        startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).apply { type = "image/png"; putExtra(android.content.Intent.EXTRA_STREAM, uri); putExtra(android.content.Intent.EXTRA_TEXT, text); addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }, null, pi.intentSender))
    }
    private val SHARE_PICKED = "com.alxmobileapps.flowerfever.SHARE_PICKED"
    private var shareDone: ((Boolean) -> Unit)? = null; private var sharePicked = false
    private val shareRx = object : android.content.BroadcastReceiver() { override fun onReceive(c: android.content.Context, i: android.content.Intent) { sharePicked = true; val d = shareDone; shareDone = null; view.post { d?.invoke(true) } } }
    private fun shareBack() { if (shareDone != null) view.postDelayed({ if (!sharePicked) { val d = shareDone; shareDone = null; d?.invoke(false) } }, 1500) }
    private fun savePicture(png: android.graphics.Bitmap, file: String, done: (Boolean) -> Unit) { done(storePic(png, file) != null) }
    private fun storePic(png: android.graphics.Bitmap, file: String): android.net.Uri? = try {
        val v = android.content.ContentValues().apply { put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, file); put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/png"); if (android.os.Build.VERSION.SDK_INT >= 29) put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Flower Fever") }
        contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)?.also { u -> contentResolver.openOutputStream(u)?.use { png.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } }
    } catch (e: Exception) { null }
    /** "Gifts from friends" appears on Home when friends sent water or coins */
    private fun newsTick() { if (social.news != null && view.homeOpen && !view.overlay.open && view.garden == null && view.map == null) socialUi.waterNews({ view.hide(); showHome() }) { socialUi.friends { view.hide(); showHome() } }
        view.postDelayed({ newsTick() }, 2500) }
    override fun onStop() { super.onStop(); try { Notes.schedule(this, save) } catch (_: Exception) {}; if (servicesOn) social.scope.launch { social.publish(); socialUi.saveNow() } }
    override fun onRestart() { super.onRestart(); if (!updShown) checkUpdate(); if (servicesOn) social.scope.launch { kotlinx.coroutines.delay(1500); social.claimWater(); social.claimCoins(); social.claimFlowers(); social.claimInvites(); social.inviteReport(this@MainActivity); social.refreshAsks() } }
    val analytics by lazy { Analytics(this, save) }
    private val pics by lazy { com.alxmobileapps.flowerfever.social.SharePics(save) { n -> bmps.getOrPut(n) { try { assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } } }
    /** the same once-a-day +1 diamond as sharing a bouquet */
    private fun shareReward() { val f = save.farm(); val today = java.text.SimpleDateFormat("EEE MMM dd yyyy", java.util.Locale.US).format(java.util.Date()); if (f.optString("shareDay") == today) return
        f.put("shareDay", today); save.addGems(1); sound?.sfx("create"); waitView.toast("+1 💎") }
    // ---------- Android back button (FlowerFeverBack) ----------
    private val backWords = Regex("^(back|⬅ back|close|cancel|✕ cancel move|not now|ok|done|got it|keep playing|resume|home|🏠)", RegexOption.IGNORE_CASE)
    private fun label(b: com.alxmobileapps.flowerfever.ui.Box): String = ((b as? com.alxmobileapps.flowerfever.ui.RichBox)?.src ?: b.text ?: b.kids.firstOrNull { it.text != null }?.text ?: "").replace("\u0001", "").trim()
    private fun backButton(root: com.alxmobileapps.flowerfever.ui.Box): com.alxmobileapps.flowerfever.ui.Box? {
        val all = ArrayList<com.alxmobileapps.flowerfever.ui.Box>(); fun walk(b: com.alxmobileapps.flowerfever.ui.Box) { if (!b.visible) return; if (b.onTap != null) all.add(b); b.kids.forEach { walk(it) } }; walk(root)
        return all.reversed().firstOrNull { backWords.containsMatchIn(label(it)) }
    }
    // Android 13+: back comes through the OnBackInvokedDispatcher (from targetSdk 36 onBackPressed is no longer called)
    private var backCb: Any? = null
    private fun registerBack() {
        if (android.os.Build.VERSION.SDK_INT >= 33 && backCb == null) {
            val cb = android.window.OnBackInvokedCallback { handleBack() }
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, cb); backCb = cb
        }
    }
    @Deprecated("system back")
    override fun onBackPressed() { handleBack() }
    private fun handleBack() {
        if (waitView.isShown && waitView.busy) return
        if (view.overlay.open) { view.overlay.card?.let { c -> backButton(c)?.onTap?.invoke() }; return }
        view.garden?.let { g -> val sh = g.sheet
            if (sh != null) { val b = backButton(sh); if (b != null) b.onTap?.invoke() else g.closeSheet(); return }
            if (g.moving) { g.moving = false; g.moveFrom = null; g.render(); return }
            if (g.view >= 0) { g.view = -1; g.render(); return }
            g.close(); return }
        view.map?.let { m -> m.onClose?.invoke(); return }
        if (!view.homeOpen && flow.playing) { view.onMenu?.invoke(); return }
        moveTaskToBack(true)
    }

    // ---------- forced update: a newer version on Google Play must be installed before playing ----------
    private var updShown = false
    private fun checkUpdate() {
        val m = com.google.android.play.core.appupdate.AppUpdateManagerFactory.create(this)
        m.appUpdateInfo.addOnSuccessListener { i ->
            val a = i.updateAvailability()
            if (a != com.google.android.play.core.install.model.UpdateAvailability.UPDATE_AVAILABLE && a != com.google.android.play.core.install.model.UpdateAvailability.DEVELOPER_TRIGGERED_UPDATE_IN_PROGRESS) return@addOnSuccessListener
            updShown = true; waitView.update { goStore(m) }
            if (i.isUpdateTypeAllowed(com.google.android.play.core.install.model.AppUpdateType.IMMEDIATE)) try { m.startUpdateFlow(i, this, com.google.android.play.core.appupdate.AppUpdateOptions.defaultOptions(com.google.android.play.core.install.model.AppUpdateType.IMMEDIATE)) } catch (_: Exception) {}
        }
    }
    private fun goStore(m: com.google.android.play.core.appupdate.AppUpdateManager) {
        m.appUpdateInfo.addOnSuccessListener { i -> if (i.isUpdateTypeAllowed(com.google.android.play.core.install.model.AppUpdateType.IMMEDIATE)) try { m.startUpdateFlow(i, this, com.google.android.play.core.appupdate.AppUpdateOptions.defaultOptions(com.google.android.play.core.install.model.AppUpdateType.IMMEDIATE)); return@addOnSuccessListener } catch (_: Exception) {}
            try { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=com.alxmobileapps.flowerfever"))) } catch (e: Exception) { startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(com.alxmobileapps.flowerfever.social.SharePics.PLAY_URL))) } }
    }
    private var film: NightFilm? = null
    /** "The night gardens open" film, once, after Level 1000 is won */
    private fun nightIntro() {
        if (film != null) return; view.hide(); view.closeHome(); view.closeMap()
        film = NightFilm(this, frame, sound) { film = null; save.s.put("nightSeen", 1); save.unlocked = maxOf(save.unlocked, 1001); save.persist(); revealNext = true; showHome() }.also { it.start() }
    }
    /** full screen like the current app: the status bar and the phone's buttons are hidden, and a swipe from the edge shows them for a moment */
    private fun hideBars() {
        if (Build.VERSION.SDK_INT >= 30) { window.setDecorFitsSystemWindows(false); window.insetsController?.let { c -> c.hide(WindowInsets.Type.systemBars()); c.systemBarsBehavior = android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE } }
        else @Suppress("DEPRECATION") { window.decorView.systemUiVisibility = (android.view.View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or android.view.View.SYSTEM_UI_FLAG_FULLSCREEN or android.view.View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or android.view.View.SYSTEM_UI_FLAG_LAYOUT_STABLE or android.view.View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or android.view.View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION) }
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideBars() }
    override fun onPause() { super.onPause(); sound?.pause(); film?.pause(); view.removeCallbacks(pubTick) }
    override fun onResume() { super.onResume(); hideBars(); shareBack(); sound?.resume(); film?.resume(); view.removeCallbacks(pubTick); view.postDelayed(pubTick, 300000) }
    /** keep "playing now" right while the game is open: publish every 5 minutes */
    private val pubTick: Runnable = object : Runnable { override fun run() { if (servicesOn && social.pid.isNotEmpty()) social.scope.launch { social.publish() }; view.postDelayed(this, 300000) } }
    /** test copy only: if the app closed by itself last time, show why (with Share) so it can be sent to Claude */
    private fun crashNote() {
        val f = java.io.File(filesDir, "crash.txt"); val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e -> try { f.writeText("Flower Fever ${com.alxmobileapps.flowerfever.BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}\n" + android.util.Log.getStackTraceString(e).take(6000)) } catch (_: Exception) {}; prev?.uncaughtException(t, e) }
        if (!f.exists()) return
        val txt = try { f.readText() } catch (_: Exception) { "" }; f.delete()
        android.app.AlertDialog.Builder(this).setTitle("The app closed last time").setMessage(txt.take(1500))
            .setPositiveButton("Share") { _, _ -> startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, txt), "Send to Claude")) }
            .setNegativeButton("Close", null).show()
    }
    /** test copy only: plays a level by itself again and again and logs drawing times (adb ... --ei bench <level>) */
    private fun bench(level: Int) {
        view.screen.perfOn = true; view.closeHome(); flow.startLevel(level)
        val h = android.os.Handler(mainLooper); var waitEnd = 0
        h.postDelayed(object : Runnable { override fun run() {
            if (view.overlay.open) { if (flow.playing && view.game.moves > 0 && !flow.winOpen && waitEnd == 0) flow.benchPlay() else if (++waitEnd > 4) { waitEnd = 0; view.hide(); flow.startLevel(level); h.postDelayed({ flow.benchPlay() }, 800) } }
            else if (!view.scene.busy) { val m = view.game.board.findMove(); if (m != null) view.swap(m[0][0], m[0][1], m[1][0], m[1][1]) }
            h.postDelayed(this, 700) } }, 3000)
    }
}
