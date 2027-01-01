package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.alxmobileapps.flowerfever.game.Goal
import com.alxmobileapps.flowerfever.game.Save
import com.alxmobileapps.flowerfever.game.TurnEnd
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.*

/**
 * The round's screens and rules around the board, ported from the current game: showStart, the Play button (a life
 * is used), showPause, showLose (continue +7 moves with diamonds or an ad), confirmRestart / confirmLeave, showWin
 * (stars, score, coins and water, gift levels, best score) and the next level.
 * Things not ported yet are passed to [host] (Home, map, garden, ads, diamond shop).
 */
class GameFlow(val v: GameView, val save: Save, val host: Host) {
    interface Host {
        fun home() {}
        fun map(back: () -> Unit) { back() }
        fun mapWin(won: Int, play: () -> Unit) { play() }
        fun garden(back: () -> Unit) { back() }
        fun watchAd(kind: String, done: (Boolean) -> Unit) { done(false) }
        fun gemShop(need: Int, done: (Boolean) -> Unit) { done(false) }
        fun share(level: Int, stars: Int, score: Int) {}
        fun track(name: String, params: Map<String, Any?>) {}
        fun openStore() {}
        fun nightIntro() {}
        /** a level was won (invites: report reaching Level 5) */
        fun won(level: Int) {}
        /** share the invite link */
        fun invite() {}
    }
    val game get() = v.game
    var levelIdx = 0; var challenge = false
    /** a level has been started (the banner may show), and the win card is up (it may not) */
    var playing = false; var winOpen = false
    var social: com.alxmobileapps.flowerfever.social.Social? = null
    /** opens a Top 3 player's garden (view only), then back */
    var visitTop: ((String, () -> Unit) -> Unit)? = null
    private val SIL = listOf(Css.Shape("M7.7 8.6a4.3 4.3 0 1 0 8.6 0a4.3 4.3 0 1 0 -8.6 0z", fill = "#8b8b8b"), Css.Shape("M3.6 22c.3-5 3.9-8 8.4-8s8.1 3 8.4 8z", fill = "#8b8b8b"))
    /** the level's Top 3 in the start window (startTop) */
    private fun topBox(i: Int): Box {
        val box = Box { minH = 52f; m(6f, 0f, 0f, 0f) }; val so = social ?: return box
        so.scope.launch {
            val d = try { so.topChapter(i / 25) } catch (e: Exception) { box.visible = false; v.overlay.place(); return@launch }
            if (levelIdx != i) return@launch
            val l = so.topClean(d.opt("a${i % 25}")).filter { !so.isBlocked(it.p) }
            val tf = Css.Font(Css.NUNITO, 12f, 800)
            if (l.isEmpty()) box.add(Box { text = "🏆 Be the first in this level's Top 3!"; font = tf; color = "#7a3a55"; lineH = 17.4f; textAlign = "center"; p(14f, 0f, 0f, 0f); m(0f, 0f, 4f, 0f) })
            else { box.add(Box { text = "🏆 Top 3 on this level"; font = tf; color = "#7a3a55"; lineH = 17.4f; textAlign = "center"; m(0f, 0f, 4f, 0f) })
                box.add(Box { row = true; justify = "center"; gap = 6f
                    l.forEachIndexed { r, x -> val me = x.p == so.pid; val fr = so.isFriend(x.p); val nm = if (me) "You" else if (fr) x.n else com.alxmobileapps.flowerfever.social.Social.firstName(x.n)
                        box { row = true; align = "center"; gap = 5f; bg = "#fff"; radius = 999f; p(3f, 8f, 3f, 3f); shadow = if (me) "0 0 0 2px #ffd23a,0 3px 0 #f3d6e2" else "0 2px 0 #f3d6e2"; maxW = 110f
                            box { width = 28f; height = 28f; radius = 14f; border = 2f; borderColor = if (fr) "#ff5c9a" else "#fff"
                                bg = listOf("radial-gradient(circle at 35% 30%,#fff3b0,#f2c230 60%,#c99500)", "radial-gradient(circle at 35% 30%,#fff,#cfd6de 60%,#9aa4ae)", "radial-gradient(circle at 35% 30%,#ffd9b8,#d08a4f 60%,#9c5b2a)")[r]
                                paintExtra = { ctx, rr, _ -> ctx.save(); Css.roundRect(ctx, rr.left + 2f, rr.top + 2f, 24f, 24f, 12f); ctx.clip(); Css.icon(ctx, SIL, rr.left + 14f - 11.04f, rr.top + 2f + 24f * .14f, 22.08f, 22.08f, 24f, 24f); ctx.restore() } }
                            box { grow = 0f; txt(nm) { font = Css.Font(Css.NUNITO, 9.6f, 800); color = "#7a3a55"; lineH = 10.56f }; txt(String.format(java.util.Locale.US, "%,d", x.sc)) { font = Css.Font(Css.NUNITO, 8.8f, 700); color = "#8a5e6e"; lineH = 9.7f } }
                            if (!me) onTap = { v.hide(); visitTop?.invoke(x.p) { startLevel(i) } } } } }) }
            v.overlay.place(); v.invalidate()
        }
        return box
    }
    private var lifeHeld = false; private var continued = 0; private var roundCounted = false
    private val CONT_GEMS = intArrayOf(3, 9, 15, 20)
    private val icons = HashMap<String, Bitmap?>()
    private fun asset(n: String) = icons.getOrPut(n) { try { v.context.assets.open(n).use { BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }
    private fun goalIcon(g: Goal): Bitmap? = asset("icons/" + when (g.k) { "color" -> "flower${g.c}"; "special" -> g.t; "make", "combo" -> g.k; else -> g.k } + ".png")
    private fun T() = v.scene.now()
    private val COLORS get() = Art.COLORS
    private fun plural(w: String) = if (w.endsWith("y")) w.dropLast(1) + "ies" else w + "s"
    private val SP_NAME = mapOf("stripe" to "Striped bloom", "wrap" to "Bouquet", "bee" to "Busy bee", "bomb" to "Rainbow flower")

    /** Level 1 training: the speech bubble that pauses the game when a power-up is made (OK goes on) */
    private suspend fun teachCard(kind: String, r: Int, c: Int) = kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
        val (name, how, what) = when (kind) {
            "stripe" -> Triple("Striped bloom", "You matched 4 in a line!", "Match it with 2 more of its colour and it clears a whole row or column.")
            "wrap" -> Triple("Bouquet", "You matched in an L shape!", "Match it and it bursts twice, clearing the flowers all around it.")
            "bee" -> Triple("Busy bee", "You matched a 2×2 square!", "Match it and it flies off to a flower you still need. Remember, the Busy bee always helps you complete your goal!")
            "bomb" -> Triple("Rainbow flower", "You matched 5 in a line!", "Swap it with any flower to clear every flower of that kind.")
            else -> Triple("Combine power-ups!", "Two power-ups next to each other?", "Swap them together for a much bigger blast, and more points!") }
        v.post { v.sound?.sfx("create"); v.screen.showTeach(kind, r, c, name, listOf(how, what)) { if (cont.isActive) cont.resume(Unit) {} }; v.invalidate() }
    }
    init {
        v.scene.onTeach = { kind, r, c -> teachCard(kind, r, c) }
        v.scene.onTrainDone = { save.s.put("trained", true); save.persist() }
        v.onTurnEnd = { end -> when (end) { TurnEnd.WON -> v.scope.launch { roundTitle(); showWin() }; TurnEnd.LOST -> showLose(false); else -> {} } }
        v.onMenu = { if (!v.overlay.open && !v.scene.busy) showPause() }
        v.onLifeline = { openLifeline() }
        v.onGoals = { showGoals() }
        v.onBoosterDone = { m -> if (m == "magic") takeMagicPay(); lifelineCredit(false); v.screen.lifeImage = null }
        v.onSwitchPaid = { switchPaid() }
    }

    // ---------- starting ----------
    /** asks for the player's name once after Level 10 (nameDue / nameWindow); true when it took over */
    var nameCheck: ((() -> Unit) -> Boolean)? = null
    fun startLevel(i: Int, asChallenge: Boolean = false) {
        if (i >= 1000 && !asChallenge && save.nightDue()) { host.nightIntro(); return }
        if (nameCheck?.invoke { startLevel(i, asChallenge) } == true) return
        playing = true; winOpen = false
        levelIdx = i; challenge = asChallenge; lifeHeld = false; continued = 0; roundCounted = false; lifePaidUses = 0; adLifeUsed = false; switchUsed = false
        v.startLevel(i, asChallenge); v.sound?.pick(i)
        // a new install plays Level 1 as a training: build each power-up, read what it does, use it
        if (i == 0 && !asChallenge && save.unlocked <= 1 && save.stars(0) <= 0 && !(save.s.optBoolean("trained") || save.s.optInt("trained") != 0)) game.startTraining()
        v.scene.busy = true; showStart()
    }
    private fun mmss(ms: Long): String { val m = ms / 60000; val s = (ms / 1000) % 60; return "$m:${s.toString().padStart(2, '0')}" }
    fun goalText(): String = game.goals.joinToString(" and ") { g -> when (g.k) {
        "score" -> "score ${"%,d".format(g.n)} points"
        "color" -> "collect ${g.n} ${if (g.n > 1) plural(COLORS[g.c].name) else COLORS[g.c].name}"
        "ice" -> "thaw all ${g.n} frozen flowers"; "ground" -> "clear all ${g.n} soil spaces"; "make" -> "build ${g.n} power-ups of any kind"
        "hive" -> if (g.big) "free the big beehive" else if (g.n > 1) "break all ${g.n} beehives" else "break a beehive"
        "swamp" -> if (g.n > 1) "dry all ${g.n} swamps" else "dry the swamp"
        "combo" -> "combine power-ups ${g.n} time${if (g.n > 1) "s" else ""}"
        else -> "make and pop ${g.n} ${SP_NAME[g.t]}${if (g.n > 1) "s" else ""}" } }
    fun showStart() {
        val L = game.L; val first = levelIdx == 0 && save.stars(0) == 0
        val fails = save.s.optJSONObject("fails")?.optInt(levelIdx.toString(), 0) ?: 0
        val lives = save.lives()
        v.show(Cards.card {
            add(Cards.ribbon("Level ${levelIdx + 1}"))
            if (L.optInt("reward") == 2) add(diff("Chapter finale 🎁"))
            if (challenge) add(diff("🏆 Weekly challenge · win 10 diamonds"))
            else add(Cards.lifechip("❤ $lives / ${save.MAX_LIVES}" + if (lives < save.MAX_LIVES) " · next in ${mmss(save.nextLifeMs())}" else ""))
            add(Cards.h2("${game.moves} moves to bloom"))
            add(Cards.p("Goal: ${goalText()}."))
            add(Cards.focus(L.optString("focus")))
            if (fails >= 2) add(Cards.tipbox(levelTip()))
            add(Cards.goals(game.goals, game.score, ::goalIcon))
            if (!challenge && social != null) add(topBox(levelIdx))
            add(Cards.btns {
                add(Cards.btn("Play") { play() })
                if (!first) add(Cards.btn("Power-ups guide", "alt") { guide { showStart() } })
                add(Cards.btn("🏠 Home", "alt") { host.home() })
            })
        })
    }
    private fun diff(s: String) = Box { text = s; font = Css.Font(Css.NUNITO, 14f, 800); color = "#5a3d00"; textAlign = "center"; lineH = 18f; self = "center"; p(4f, 12f); radius = 12f; bg = "linear-gradient(180deg,#ffd84a,#e0a800)"; shadow = "0 2px 0 rgba(0,0,0,.12)"; m(0f, 0f, 6f, 0f) }
    private fun levelTip(): String {
        if (game.goals.any { it.k == "ground" && it.left > 0 }) return "Match right beside the soil, and save line flowers and bouquets for hard soil: they clear it in one hit. Bees fly to soil too, and two bees break hard soil."
        if (game.goals.any { it.k == "ice" && it.left > 0 }) return "Work on the frozen flowers first. A match next to them thaws them, and a thawed area gives you more room to move."
        val c = game.goals.find { it.k == "color" }
        return if (c != null) "Make line flowers and bouquets near the ${plural(COLORS[c.c].name)}: one blast collects a whole row of them." else "Look for 4- and 5-matches before taking the first easy match."
    }
    /** test copy only (speed test): starts the round without the start card or a life */
    fun benchPlay() { v.hide(); v.scene.busy = false; v.scene.lastInput = T() }
    private fun play() {
        if (!challenge && save.lives() <= 0) { outOfLives(); return }
        if (!challenge) { save.addLives(-1); lifeHeld = true }
        host.track("level_start", mapOf("level" to levelIdx + 1, "attempt" to (save.s.optJSONObject("fails")?.optInt(levelIdx.toString()) ?: 0) + 1, "challenge" to challenge))
        v.hide(); v.scene.busy = false; v.scene.lastInput = T()
        if (game.training) v.scope.launch { v.scene.busy = true; game.trainBegin(); v.scene.busy = false }
        v.scope.launch { delay(550); v.sound?.say("Let's bloom!") }
    }
    private fun outOfLives() {
        v.show(Cards.card {
            add(Cards.ribbon("Out of lives"))
            add(Cards.h2("❤ ${save.lives()}"))
            add(Cards.p("Lives refill over time: one every 30 minutes.\nNext life in ${mmss(save.nextLifeMs())}"))
            add(Cards.btns {
                add(Cards.btn("Refill for ${save.REFILL_GEMS} 💎") { if (save.gems >= save.REFILL_GEMS) { save.addGems(-save.REFILL_GEMS); save.addLives(save.MAX_LIVES); showStart() } else host.gemShop(save.REFILL_GEMS) { showStart() } })
                if (save.adLeft("life") > 0) add(Cards.btn("▶ Watch ad: +1 life", "alt") { host.watchAd("life") { ok -> if (ok) { save.adUsed("life"); save.addLives(1) }; showStart() } })
                add(Cards.btn("🏠 Home", "alt") { host.home() })
            })
        })
    }
    fun guide(back: () -> Unit) {
        v.show(Cards.card {
            add(Cards.ribbon("Power-ups")); add(Cards.h2("Make them, then combine them"))
            add(legend()); add(Cards.p("Swap two power-ups together for a bigger blast. Power-ups sitting side by side wobble to remind you."))
            add(Cards.btns { add(Cards.btn("Back") { back() }) })
        })
    }
    private fun legend() = Box {
        p(10f, 12f); radius = 16f; bg = "#fff"; shadow = "inset 0 -2px 0 #f3d6e2,0 2px 6px rgba(160,40,90,.08)"; gap = 8f; m(0f, 0f, 12f, 0f)
        for ((t, n, d) in listOf(Triple("stripe", "Striped bloom", "Match 4 in a line. Clears a whole row or column."), Triple("wrap", "Bouquet", "Match in an L or T. Bursts twice, 3×3."), Triple("bee", "Busy bee", "Match a 2×2 square. Flies off to a flower you still need."), Triple("bomb", "Rainbow flower", "Match 5 in a line. Swap with a flower to clear every one of that kind.")))
            box { row = true; gap = 10f; align = "center"; box { width = 34f; height = 34f; img = asset("icons/$t.png") }; txt("$n  $d") { font = Css.Font(Css.NUNITO, 13f, 700); color = "rgb(122, 58, 85)"; lineH = 18f; grow = 1f } }
    }

    // ---------- lifelines ----------
    private var lifePaidUses = 0; private var adLifeUsed = false; private var switchUsed = false
    private val LIFE_STEPS = intArrayOf(3, 5, 8); private val LIFE_FREE_LEVELS = 10; private val SWITCH_COST = 25
    private fun lifePrice() = LIFE_STEPS[min(lifePaidUses, LIFE_STEPS.size - 1)]
    private fun lifelineCredit() = save.s.optBoolean("lifeCredit", false) || save.s.optInt("lifeCredit", 0) == 1
    private fun lifelineCredit(v: Boolean) { save.s.put("lifeCredit", v); save.persist() }
    private val BOOST_NAME = mapOf("switch" to "Switch", "shovel" to "Garden trowel", "swap" to "Free swap", "magic" to "Instant power-up")
    private val BOOST_DESC = mapOf("switch" to "Swap any two flowers anywhere on the board. Once per level.", "shovel" to "Clear any one flower you tap.", "swap" to "Swap any two neighbouring flowers, even without a match.", "magic" to "Tap any flower to turn it into a random power-up. 1 in 5 chance it becomes a Rainbow flower!")
    private fun lifeImg(k: String) = asset(if (k == "shovel" || k == "swap") "icons/life_$k.webp" else "icons/life_$k.png")
    fun openLifeline() {
        if (v.scene.busy || v.overlay.open) return
        if (v.boosterMode != null) { v.boosterMode = null; v.screen.lifeImage = null; magicPay = null; return }
        v.scene.busy = true
        val freeNow = (levelIdx < LIFE_FREE_LEVELS && !challenge) || lifelineCredit() || save.freeLives() > 0
        val price = if (lifelineCredit()) "Your lifeline is already paid for 🎁" else if (levelIdx < LIFE_FREE_LEVELS && !challenge) "🎁 Free in your first $LIFE_FREE_LEVELS levels" else if (save.freeLives() > 0) "🎁 You have ${save.freeLives()} free lifeline${if (save.freeLives() > 1) "s" else ""}" else "This use: 💎 ${lifePrice()} diamonds" + (if (save.gems < lifePrice() && !adLifeUsed && save.adLeft("lifeline") > 0) ", or watch an ad" else "")
        var pick: String? = null
        fun render() { v.show(Cards.card {
            add(Cards.ribbon("Lifeline")); if (!freeNow) add(gemBal()); add(Cards.h2("Pick a lifeline"))
            box { gap = 8f; m(0f, 0f, 10f, 0f)
                for (k in listOf("shovel", "swap", "magic", "switch")) box {
                    row = true; gap = 10f; align = "center"; p(8f, 12f); radius = 16f; bg = if (pick == k) "linear-gradient(180deg,#fff3b0,#ffe27a)" else "#fff"
                    shadow = if (pick == k) "inset 0 0 0 3px #ffb21f" else "inset 0 -2px 0 #f3d6e2,0 2px 6px rgba(160,40,90,.08)"
                    if (k == "switch" && switchUsed) opacity = .6f
                    box { width = 44f; height = 44f; img = lifeImg(k); imgFit = "contain" }
                    box { grow = 1f; txt(BOOST_NAME[k]!! + if (k == "switch") "  SPECIAL" else "") { font = Css.Font(Css.BALOO, 17f, 800); color = Cards.INK; lineH = 19f }
                        txt(BOOST_DESC[k]!!) { font = Css.Font(Css.NUNITO, 12.5f, 700); color = "rgb(138, 94, 110)"; lineH = 16f }
                        if (k == "switch") txt(if (switchUsed) "Used this level" else "💎 $SWITCH_COST diamonds") { font = Css.Font(Css.NUNITO, 12.5f, 800); color = "#7a3a55"; lineH = 16f } }
                    onTap = { pick = k; v.sound?.sfx("pick"); render() }
                }
            }
            add(Cards.p(price))
            add(Cards.btns { add(Cards.btn("OK") { val k = pick ?: return@btn; v.hide(); v.scene.busy = false; if (k == "switch") pickSwitch() else useBooster(k) }.also { if (pick == null) it.opacity = .55f })
                add(Cards.btn("Not now", "alt") { v.hide(); v.scene.busy = false; v.scene.lastInput = T() }) })
        }) }
        render()
    }
    /** Instant power-up (Jan 2027, the user's rule): the diamonds or the free lifeline are taken only when a flower really
     *  becomes a power-up — tapping a flower that already is one does nothing and costs nothing. */
    private var magicPay: String? = null
    private fun takeMagicPay() { when (magicPay) { "gem" -> { save.addGems(-minOf(save.gems, lifePrice())); lifePaidUses++ }; "free" -> { save.s.put("freeLife", maxOf(0, save.freeLives() - 1)); save.persist() } }; magicPay = null }
    private fun useBooster(m: String) {
        magicPay = null
        val starterFree = levelIdx < LIFE_FREE_LEVELS && !challenge
        val activate = { v.hide(); v.scene.busy = false; v.scene.lastInput = T(); v.boosterMode = m; v.screen.lifeImage = lifeImg(m) }
        if (lifelineCredit() || starterFree) { activate(); return }
        v.scene.busy = true
        val gems = save.gems; val free = save.freeLives()
        v.show(Cards.card {
            add(Cards.ribbon(BOOST_NAME[m]!!)); add(gemBal()); add(Cards.h2("Use your lifeline?")); add(Cards.p(BOOST_DESC[m]!!))
            if (free == 0 && gems < lifePrice()) add(Cards.p(if (gems > 0) "You need ${lifePrice()} diamonds." else "You're out of diamonds."))
            add(Cards.btns {
                val pay = { how: String -> if (m == "magic") { magicPay = how; activate() } else { when (how) { "gem" -> { save.addGems(-lifePrice()); lifePaidUses++ }; "free" -> { save.s.put("freeLife", save.freeLives() - 1); save.persist() } }; lifelineCredit(true); activate() } }
                if (free > 0) add(Cards.btn("🎁 Use a free lifeline ($free left)") { pay("free") })
                else if (gems >= lifePrice()) add(Cards.btn("💎 Use ${lifePrice()} diamonds") { pay("gem") })
                else { add(Cards.btn("💎 Get diamonds") { host.gemShop(lifePrice()) { ok -> if (ok && save.gems >= lifePrice()) pay("gem") else { v.hide(); v.scene.busy = false } } })
                    if (!adLifeUsed && save.adLeft("lifeline") > 0) add(Cards.btn("▶ Watch an ad", "alt") { host.watchAd(m) { ok -> if (ok) { adLifeUsed = true; save.adUsed("lifeline"); lifelineCredit(true); activate() } else { v.hide(); v.scene.busy = false } } }) }
                add(Cards.btn("Not now", "alt") { v.hide(); v.scene.busy = false; v.scene.lastInput = T() })
            })
        })
    }
    private fun pickSwitch() {
        v.scene.busy = true
        if (switchUsed) { v.show(Cards.card { add(Cards.ribbon("Switch")); add(Cards.h2("Already used")); add(Cards.p("You can use Switch once per level.")); add(Cards.btns { add(Cards.btn("OK") { v.hide(); v.scene.busy = false }) }) }); return }
        v.show(Cards.card {
            add(Cards.ribbon("Switch")); add(gemBal()); add(Cards.h2("Switch two flowers?")); add(Cards.p(BOOST_DESC["switch"]!!))
            add(Cards.btns {
                val go = { v.hide(); v.scene.busy = false; v.scene.lastInput = T(); v.boosterMode = "switch"; v.screen.lifeImage = lifeImg("switch") }
                if (save.gems >= SWITCH_COST) add(Cards.btn("💎 Use $SWITCH_COST diamonds") { go() })
                else { add(Cards.p("You need $SWITCH_COST diamonds.")); add(Cards.btn("💎 Get diamonds") { host.gemShop(SWITCH_COST) { ok -> if (ok && save.gems >= SWITCH_COST) go() else { v.hide(); v.scene.busy = false } } }) }
                add(Cards.btn("Not now", "alt") { v.hide(); v.scene.busy = false })
            })
        })
    }
    /** the switch costs its diamonds when the two flowers are chosen (doSwitch) */
    fun switchPaid() { save.addGems(-SWITCH_COST); switchUsed = true }

    // ---------- goals detail ----------
    fun showGoals() {
        if (v.overlay.open || v.scene.busy) return
        v.scene.busy = true
        v.show(Cards.card {
            add(Cards.ribbon("Goals")); add(Cards.h2("Level ${levelIdx + 1}")); add(Cards.p("Finish every goal within ${game.moves} move${if (game.moves == 1) "" else "s"}."))
            box { gap = 8f; m(0f, 0f, 12f, 0f)
                for (g in game.goals) box { row = true; gap = 10f; align = "center"; p(8f, 10f); radius = 14f; bg = "#fff"; shadow = "inset 0 -2px 0 #f3d6e2,0 2px 6px rgba(160,40,90,.08)"
                    box { width = 34f; height = 34f; img = goalIcon(g) }
                    val left = if (g.k == "score") max(0, g.n - game.score) else g.left
                    box { grow = 1f; txt(goalTitle(g)) { font = Css.Font(Css.BALOO, 16f, 800); color = Cards.INK; lineH = 18f }
                        txt(if (left <= 0) "✓ Done" else if (g.k == "score") "${"%,d".format(left)} points to go" else "$left to go") { font = Css.Font(Css.NUNITO, 13f, 800); color = if (left <= 0) "#2f8f3a" else "#c11d5c"; lineH = 17f } } }
            }
            add(Cards.btns { add(Cards.btn("Got it") { v.hide(); v.scene.busy = false; v.scene.lastInput = T() }) })
        })
    }
    private fun goalTitle(g: Goal) = when (g.k) {
        "color" -> "Collect ${g.n} ${plural(COLORS[g.c].name)}"; "score" -> "Score ${"%,d".format(g.n)} points"; "ice" -> "Thaw ${g.n} frozen flowers"; "ground" -> "Clear ${g.n} soil spaces"
        "make" -> "Build ${g.n} power-ups"; "hive" -> if (g.big) "Free the big beehive" else "Break ${g.n} beehive${if (g.n > 1) "s" else ""}"; "swamp" -> "Dry ${g.n} swamp${if (g.n > 1) "s" else ""}"; "combo" -> "Combine power-ups ${g.n} time${if (g.n > 1) "s" else ""}"
        else -> "Make and pop ${g.n} ${SP_NAME[g.t]}${if (g.n > 1) "s" else ""}" }

    // ---------- pause ----------
    fun showPause() {
        v.scene.busy = true
        val resume = { v.hide(); v.scene.busy = false; v.scene.lastInput = T() }
        v.show(Cards.card {
            add(Cards.ribbon("Menu")); add(Cards.h2("Level ${levelIdx + 1}")); add(Cards.p("Take a breather. Your board will wait."))
            add(Cards.btns {
                add(Cards.btn("Resume") { resume() })
                val snd = v.sound
                add(Cards.btn("Sound: ${if (snd?.soundOn != false) "On" else "Off"}", "alt") { snd?.let { it.soundOn = !it.soundOn; it.music(it.soundOn); save.setKv("petalpop.sound", if (it.soundOn) "1" else "0"); if (it.soundOn) it.sfx("praise") }; showPause() })
                add(Cards.btn("Power-ups guide", "alt") { guide { showPause() } })
                add(Cards.btn("Level map", "alt") { host.map { showPause() } })
                add(Cards.btn("🏠 Home", "alt") { if (levelInProgress()) confirmLeave({ showPause() }, false) else host.home() })
                add(Cards.btn("Restart level", "pink") { confirmRestart({ showPause() }, false) })
            })
        })
    }
    private fun levelInProgress() = !game.board.inShower && game.moves > 0 && game.moves < game.L.getInt("moves")
    fun confirmRestart(back: () -> Unit, canContinue: Boolean) {
        val m = game.moves
        v.show(Cards.card {
            add(Cards.ribbon("Start over?")); add(Cards.h2("Restart Level ${levelIdx + 1}?"))
            add(Cards.p("Your board and everything you've collected on this level will reset" + (if (m > 0) ", and you'll lose your $m remaining move${if (m == 1) "" else "s"}" else "") + "."))
            if (canContinue) add(Cards.focus("Tip: continuing with +7 moves keeps your progress."))
            add(Cards.btns { add(Cards.btn(if (canContinue) "Go back" else "Keep my progress") { back() }); add(Cards.btn("Yes, start over", "pink") { startLevel(levelIdx, challenge) }) })
        })
    }
    fun confirmLeave(back: () -> Unit, canContinue: Boolean) {
        val m = game.moves
        v.show(Cards.card {
            add(Cards.ribbon("Leave level?")); add(Cards.h2("Go back home?"))
            add(Cards.p("Your board and everything you've collected on Level ${levelIdx + 1} will reset" + (if (m > 0) ", and you'll lose your $m remaining move${if (m == 1) "" else "s"}" else "") + "."))
            if (canContinue) add(Cards.focus("Tip: continuing with +7 moves keeps your progress."))
            add(Cards.btns { add(Cards.btn("Keep playing") { back() }); add(Cards.btn("🏠 Yes, go home", "pink") { host.home() }) })
        })
    }

    // ---------- out of moves ----------
    private fun nearlyDone(): Boolean { val parts = game.goals.map { g -> if (g.k == "score") max(0, g.n - game.score).toFloat() / max(1, g.n) else max(0, g.left).toFloat() / max(1, g.n) }; return parts.isEmpty() || parts.sum() / parts.size <= .25f }
    private fun countFinishedRound() { if (roundCounted) return; roundCounted = true; if (levelIdx < 20) { save.s.put("adRounds", 0); return }; save.s.put("adRounds", save.s.optInt("adRounds", save.s.optInt("adWins", 0)) + 1) }
    fun showLose(again: Boolean) {
        v.scene.busy = true
        if (!again) { countFinishedRound(); host.track("level_fail", mapOf("level" to levelIdx + 1, "continues" to continued, "challenge" to challenge)); v.sound?.sfx("lose")
            if (nearlyDone()) v.scope.launch { delay(950); v.sound?.say("So close!") }
            val f = save.obj("fails"); f.put(levelIdx.toString(), f.optInt(levelIdx.toString()) + 1); save.persist() }
        val left = game.goals.mapNotNull { g -> if (g.k == "score") "${"%,d".format(max(0, g.n - game.score))} points" else if (g.left > 0) "${g.left} " + when (g.k) {
            "color" -> COLORS[g.c].name; "ice" -> "frozen"; "ground" -> "soil"; "make" -> "power-ups"; "hive" -> "beehive"; "swamp" -> if (g.left > 1) "swamps" else "swamp"; "combo" -> if (g.left > 1) "combos" else "combo"
            else -> SP_NAME[g.t] + (if (g.left > 1) "s" else "") } else null }.joinToString(", ")
        val adsLeft = continued == 0; val cost = CONT_GEMS[min(CONT_GEMS.size - 1, continued)]; val haveGems = save.gems >= cost
        v.show(Cards.card {
            add(Cards.ribbon("Out of moves")); add(gemBal())
            add(Cards.h2(if (nearlyDone()) "You are very close!" else "Do you wish to continue?"))
            add(Cards.p("Still needed: $left."))
            if (!adsLeft) add(Cards.focus(if (haveGems) "Your free continue is used. Keep going with diamonds." else "You need $cost diamonds. Tap Continue to get more."))
            add(Cards.btns {
                add(Cards.btn("💎 $cost Continue: +7 moves") { val go = { continued++; game.moves += 7; game.hurried = false; v.screen.hudChanged(T()); v.sound?.sfx("create"); resume() }
                    if (save.gems < cost) host.gemShop(cost) { ok -> if (ok) { save.addGems(-cost); go() } else showLose(true) } else { save.addGems(-cost); go() } })
                if (adsLeft) add(Cards.btn("▶ Watch ad: +7 moves", "alt") { host.watchAd("moves") { ok -> if (!ok) showLose(true) else { continued++; game.moves += 7; game.hurried = false; v.screen.hudChanged(T()); v.sound?.sfx("create"); resume() } } })
                add(Cards.btn("Try again", "alt") { confirmRestart({ showLose(true) }, adsLeft || haveGems) })
                add(Cards.btn("🏠 Home", "alt") { confirmLeave({ showLose(true) }, adsLeft || haveGems) })
            })
        })
    }
    private fun resume() { v.hide(); v.scene.busy = false; v.scene.lastInput = T(); game.continued = true }
    private fun gemBal() = Box { row = true; gap = 4f; align = "center"; self = "center"; p(4f, 10f); radius = 999f; bg = "#fff"; shadow = "inset 0 -1.5px 0 #f3d6e2"; m(0f, 0f, 4f, 0f)
        add(Cards.iconBox(Cards.GEM, 18f)); txt(save.gems.toString()) { font = Css.Font(Css.BALOO, 16f, 800); color = Cards.INK; lineH = 18f } }

    // ---------- won ----------
    private suspend fun roundTitle() {
        val t = com.alxmobileapps.flowerfever.game.Game.TITLES.firstOrNull { game.roundMaxCascade >= it.first } ?: return
        val tt = save.obj("title"); tt.put(levelIdx.toString(), max(tt.optInt(levelIdx.toString()), t.third)); save.persist()
        delay(300); v.scene.bigPraise(t.second); delay(2300)
    }
    fun showWin() {
        winOpen = true
        v.scene.busy = true; v.sound?.sfx("win"); v.scope.launch { delay(250); v.sound?.say("In full bloom!") }
        val st = game.starsFor(game.score)
        if (lifeHeld) { save.addLives(1); lifeHeld = false }
        host.track("level_win", mapOf("level" to levelIdx + 1, "stars" to st, "moves_left" to game.moves, "attempts" to (save.s.optJSONObject("fails")?.optInt(levelIdx.toString()) ?: 0) + 1, "challenge" to challenge))
        val wasCh = challenge; var chGain = 0
        var myRank = 0; var rankT0 = 0L
        if (!wasCh) social?.topSubmit(levelIdx, game.score.toLong()) { r -> myRank = r; rankT0 = T(); v.sound?.sfx("star", 2); v.invalidate() }
        if (challenge) { challenge = false; val wk = save.weekKey(); if (save.s.optString("weekly") != wk) { save.s.put("weekly", wk); save.addGems(10); chGain = 10 } }
        val firstWin = !wasCh && save.stars(levelIdx) <= 0
        if (!wasCh) save.setStars(levelIdx, max(save.stars(levelIdx), st))
        countFinishedRound()
        if (!wasCh) save.unlocked = max(save.unlocked, min(game.levels.size, levelIdx + 2))
        if (!wasCh) save.s.optJSONObject("fails")?.remove(levelIdx.toString())
        var rewardMsg: String? = if (wasCh) "🏆 Weekly challenge complete!\n" + (if (chGain > 0) "+$chGain diamonds added 💎" else "You already claimed this week's diamonds. A new challenge comes next week.") else null
        val rewarded = save.obj("rewarded"); var giftFc = 0; var giftW = 0
        val reward = game.L.optInt("reward")
        if (!wasCh && reward == 2 && !rewarded.has(levelIdx.toString())) {
            val lifeGift = save.freeLives() < 3; if (lifeGift) save.s.put("freeLife", save.freeLives() + 1); rewarded.put(levelIdx.toString(), 1)
            giftW = save.farmReward(100, 3); giftFc = 100; save.obj("planted").put((levelIdx / 25).toString(), 1)
            rewardMsg = "🌷 Chapter complete!\nYour garden gift is added 🌷\n" + (if (lifeGift) "Gift: your next lifeline is free 🎁" else "You already have 3 free lifelines 🎁")
        } else if (!wasCh && reward == 1 && !rewarded.has(levelIdx.toString())) {
            rewarded.put(levelIdx.toString(), 1); giftW = save.farmReward(20, 1); giftFc = 20
            val ch = levelIdx / 25 * 25; val n = (0 until 5).count { save.stars(ch + it * 5 + 4) > 0 }
            rewardMsg = "🎁 Gift $n of 5!\nFinish Level ${ch + 25} for the big gift: garden gift + a free lifeline"
        }
        val best = save.obj("best"); val prevBest = best.optInt(levelIdx.toString()); val newBest = prevBest > 0 && game.score > prevBest
        best.put(levelIdx.toString(), max(prevBest, game.score))
        val fcGain = if (wasCh) 0 else if (firstWin) 15 + 5 * st else 5; var wGain = if (!wasCh && st == 3) 1 else 0
        wGain = if (fcGain > 0) save.farmReward(fcGain, wGain) else 0
        if (firstWin) { val f = save.farm(); f.put("xp", f.optInt("xp") + 1) }
        save.persist(); v.screen.hudChanged(T())
        confetti()
        val coinTot = fcGain + giftFc; val waterTot = wGain + giftW
        val cheer = listOf("You did it!", "Lovely work!", "Perfect bloom!")[st - 1]
        val hasNext = !wasCh && levelIdx < game.levels.size - 1
        val t0 = T(); var again = false; var fcDoubled = false; var bonusDone = false
        fun render() {
            val shownAt = T(); val first = !again; again = true
            v.show(Cards.card {
                // a rosette in the top-left corner when this score made the level's Top 3 (gold 1st, silver 2nd, bronze 3rd)
                add(Box { width = 110f; height = 136f; absAt(l = -18f, t = -26f); paintExtra = { ctx, r, _ -> if (myRank in 1..3) Cards.rosette(ctx, r, myRank, T() - rankT0) } })
                add(Box {
                    add(Cards.ribbon("In full bloom!", top = -40f))
                    add(Cards.winStars(st, shownAt, !first) { i -> v.sound?.sfx("star", i) })
                    txt(cheer) { font = Css.Font("Pacifico", 34f, 400); color = "rgb(232, 70, 126)"; textShadow = "rgb(255, 255, 255) 0px 2px 0px, rgba(232, 70, 126, 0.25) 0px 3px 8px"; lineH = 40.8f; textAlign = "center"; m(2f, 0f, 0f, 0f) }
                    box { m(2f, 0f, 10f, 0f); align = "center"
                        txt("SCORE") { font = Css.Font(Css.NUNITO, 11f, 800, 1.98f); color = "rgb(201, 132, 159)"; lineH = 11f; textAlign = "center" }
                        box { height = 42f; paintExtra = { ctx, r, t -> val k = if (!first) 1f else ((t - shownAt - 250) / 1100f).coerceIn(0f, 1f); val e = 1 - (1 - k).pow(3)
                            Css.text(ctx, "%,d".format((game.score * e).roundToInt()), r.centerX(), r.top, 42f, Css.Font(Css.BALOO, 40f, 800), Cards.INK, "center") } }
                        if (newBest) txt("New best!") { font = Css.Font(Css.NUNITO, 12f, 800); color = "#fff"; textAlign = "center"; lineH = 12f; self = "center"; p(5f, 10f); radius = 10f; bg = "linear-gradient(180deg,#ffb21f,#ff8a00)"; shadow = "0 2px 0 #c46a00" }
                    }
                    if (coinTot > 0 || waterTot > 0) box { row = true; gap = 10f; justify = "center"; align = "center"; m(6f, 0f, 12f, 0f)
                        box { row = true; gap = 6f; align = "center"; p(6f, 12f, 5f, 12f); radius = 14f; bg = "rgb(233, 248, 255)"; shadow = "rgb(159, 220, 245) 0px 0px 0px 2px inset"
                            if (coinTot > 0) { box { width = 15.4f; height = 15.4f; paintExtra = { ctx, r, _ -> Cards.drawCoin(ctx, r.left, r.top, r.width()) } }
                                txt("+${if (fcDoubled) coinTot * 2 else coinTot}" + (if (fcDoubled) " (x2!)" else "")) { font = Css.Font(Css.BALOO, 18f, 800); color = "rgb(26, 127, 176)"; lineH = 18f } }
                            if (coinTot > 0 && waterTot > 0) txt(" · ") { font = Css.Font(Css.NUNITO, 14f, 700); color = "rgb(26, 127, 176)"; lineH = 14f }
                            if (waterTot > 0) txt("💧+$waterTot") { font = Css.Font(Css.NUNITO, 14f, 700); color = "rgb(26, 127, 176)"; lineH = 14f } }
                        if (coinTot > 0 && !bonusDone && save.adLeft("x2") > 0) box { row = true; gap = 5f; align = "center"; height = 40f; p(0f, 10f, 0f, 10f); radius = 20f; bg = "linear-gradient(rgb(127, 208, 104), rgb(76, 175, 62))"; shadow = "rgba(255, 255, 255, 0.45) 0px 1.8px 0px 0px inset, rgb(47, 125, 36) 0px 4px 0px 0px"
                            add(Cards.iconBox(Cards.TV, 26f)); txt("x2") { font = Css.Font(Css.BALOO, 19f, 900); color = "#fff"; textShadow = "rgba(0, 0, 0, 0.15) 0px 1px 0px"; lineH = 30f }
                            box { width = 22f; height = 22f; paintExtra = { ctx, r, _ -> Cards.drawCoin(ctx, r.left, r.top, r.width()) } }
                            onTap = { host.watchAd("bonus") { ok -> if (ok) { save.adUsed("x2"); save.farmReward(coinTot, 0); fcDoubled = true; v.sound?.sfx("create") }; bonusDone = true; render() } } }
                    }
                    rewardMsg?.let { add(Cards.reward(it)) }
                    if (hasNext) add(Box { text = "Continue ▶"; font = Css.Font(Css.BALOO, 22f, 800); color = "#fff"; lineH = 22f; textAlign = "center"; p(15f, 18f, 12f, 18f); radius = 18f; m(0f, -5.3f, 0f, -5.3f)
                        bg = "linear-gradient(rgb(255, 138, 180), rgb(232, 70, 126))"; shadow = "rgba(255, 255, 255, 0.45) 0px 2px 0px 0px inset, rgb(163, 19, 76) 0px 5px 0px 0px, rgba(200, 40, 100, 0.3) 0px 10px 18px 0px"
                        transform = { ctx, r, t -> val k = ((t % 1800) / 1800f); val s = 1 + .035f * (1 - abs(k * 2 - 1)).let { it * it * (3 - 2 * it) }; ctx.translate(r.centerX(), r.centerY()); ctx.scale(s, s); ctx.translate(-r.centerX(), -r.centerY()) }
                        onTap = { next() } })
                    box { m(16f, 0f, 0f, 0f); gap = 12f
                        box { row = true; gap = 12f; add(Cards.wgb("Garden", Box { width = 29f; height = 29f; img = asset("art/home_img_sproutpot.webp") }) { winGarden(wasCh) }); add(Cards.wgb("Home", Cards.iconBox(Cards.icon(Cards.HOME, "rgb(122, 58, 85)"), 29f)) { host.home() }) }
                        box { row = true; gap = 12f; add(Cards.wgb("Share", Cards.iconBox(Cards.icon(Cards.SHARE, "rgb(122, 58, 85)"), 29f)) { host.share(levelIdx + 1, st, game.score) }); add(Cards.wgb("Replay", Cards.iconBox(Cards.icon(Cards.REPLAY, "rgb(122, 58, 85)"), 29f)) { startLevel(levelIdx, wasCh) }) }
                    }
                })
            })
        }
        render()
        if (!wasCh) gardenPromo { winGarden(wasCh) }
        host.won(levelIdx + 1)
        if (!wasCh && (levelIdx + 1) % 25 == 0) invitePromo()
    }
    private fun next() { val won = levelIdx; if (!challenge && save.nightDue()) { host.nightIntro(); return }; if (challenge) startLevel(min(game.levels.size - 1, levelIdx + 1)) else afterRated { host.mapWin(won) { startLevel(min(game.levels.size - 1, won + 1)) } } }
    private var ratingSeen = false
    /** "Leave a review" after Level 16; "Not now" asks again ~30 levels later, 3 times at most; "Rate" never again (afterRatedMilestone) */
    private fun afterRated(next: () -> Unit) {
        if (save.unlocked < 16 || ratingSeen || save.getKv("ff.rated") != null) { next(); return }
        var times = save.getKv("ff.rateTimes")?.toIntOrNull() ?: 0; var laterAt = save.getKv("ff.rateLaterAt")?.toIntOrNull() ?: 0
        if (save.getKv("ff.ratingPromptSeen") != null && times == 0) { times = 1; laterAt = save.unlocked; save.setKv("ff.rateTimes", "1"); save.setKv("ff.rateLaterAt", laterAt.toString()) }
        if (times >= 3 || (times > 0 && save.unlocked < laterAt + 30)) { next(); return }
        ratingSeen = true; save.setKv("ff.ratingPromptSeen", "1"); save.setKv("ff.rateTimes", (times + 1).toString()); save.setKv("ff.rateLaterAt", save.unlocked.toString())
        v.show(Cards.card { add(Cards.ribbon("Rate Flower Fever")); add(Cards.h2("Leave a review")); add(Cards.p("Share your experience on Google Play."))
            add(Cards.btns { add(Cards.btn("Rate in Play Store") { save.setKv("ff.rated", "1"); host.openStore(); next() }); add(Cards.btn("Not now", "alt") { next() }) }) })
    }
    /** "Plant, harvest and arrange flowers in your garden!" once, over the win card after Level 10 (gardenPromo) */
    /** the win card's Garden button (#wGarden through leaveWin) */
    private fun winGarden(wasCh: Boolean) { val nx = if (wasCh) min(save.unlocked - 1, game.levels.size - 1) else min(game.levels.size - 1, levelIdx + 1)
        if (!wasCh && save.nightDue()) host.nightIntro() else if (wasCh) host.garden { startLevel(nx) } else afterRated { host.garden { startLevel(nx) } } }
    /** every 25 levels: invite friends for 10 free diamonds each (when they reach Level 5) */
    private fun invitePromo() {
        v.postDelayed({ if (!winOpen || !v.overlay.open || v.overlay.top != null) return@postDelayed
            v.sound?.sfx("pick"); host.track("invite_promo_show", emptyMap())
            v.overlay.showTop(Box { maxW = 340f; bg = "#fffaf3"; radius = 26f; p(18f, 16f, 18f, 16f); shadow = "0 18px 44px rgba(60,20,40,.4)"; align = "center"
                add(Box { text = "🎁"; font = Css.Font("system", 56f, 400); lineH = 64f; textAlign = "center" })
                add(Box { text = "Invite your friends and get 10 free diamonds!"; font = Css.Font(Css.BALOO, 22f, 800); color = "#5a2e44"; lineH = 26.4f; textAlign = "center"; m(6f, 6f, 6f, 6f) })
                add(RichBox("You get ${Rich.GEM}${Rich.b("10")} for every friend who installs Flower Fever and reaches Level 5.", Css.Font(Css.NUNITO, 15f, 700), Css.Font(Css.NUNITO, 15f, 900), "#7a4a5e", "#5a2e44", 20f, "center").also { it.m(0f, 4f, 12f, 4f) })
                box { gap = 8f; self = "stretch"; add(Cards.btn("📤 Invite friends") { v.overlay.top = null; host.track("invite_promo_share", emptyMap()); host.invite() }); add(Cards.btn("Later", "alt") { v.overlay.top = null }) } }, v.scene.now())
        }, 1800)
    }
    private fun gardenPromo(openGarden: () -> Unit) {
        if (levelIdx < 9 || save.s.optInt("gardenPromo") == 1 || save.s.optJSONObject("farm")?.optInt("seen") == 1) return
        save.s.put("gardenPromo", 1); save.persist()
        v.postDelayed({ if (!winOpen || !v.overlay.open) return@postDelayed
            v.sound?.sfx("pick"); host.track("garden_promo_show", emptyMap())
            v.overlay.showTop(Box { maxW = 340f; bg = "#fffaf3"; radius = 26f; p(16f, 16f, 18f, 16f); shadow = "0 18px 44px rgba(60,20,40,.4)"
                box { height = 170f; radius = 18f; shadow = "inset 0 0 0 3px #fff,0 4px 12px rgba(60,40,20,.2)"; img = asset("garden/overview.webp"); imgFit = "cover"
                    paintExtra = null }
                add(Box { text = "Plant, harvest and arrange flowers in your garden!"; font = Css.Font(Css.BALOO, 22f, 800); color = "#5a2e44"; lineH = 26.4f; textAlign = "center"; m(14f, 6f, 12f, 6f) })
                box { gap = 8f; add(Cards.btn("🌷 Visit garden") { v.overlay.top = null; host.track("garden_promo_go", emptyMap()); openGarden() }); add(Cards.btn("Do it later", "alt") { v.overlay.top = null; host.track("garden_promo_later", emptyMap()) }) } }, v.scene.now()) }, 1400)
    }
    private fun confetti() { val sc = v.scene; repeat(30) { sc.parts.add(BoardScene.Part(kotlin.random.Random.nextFloat() * game.board.cols, -kotlin.random.Random.nextFloat() * 3, (kotlin.random.Random.nextFloat() - .5f) * .003f, .002f + kotlin.random.Random.nextFloat() * .004f, kotlin.random.Random.nextFloat() * TAU, (kotlin.random.Random.nextFloat() - .5f) * .02f, 0f, 2200 + kotlin.random.Random.nextFloat() * 1200, "petal", COLORS[kotlin.random.Random.nextInt(6)].main, .14f + kotlin.random.Random.nextFloat() * .1f, .000002f)) } }
}
