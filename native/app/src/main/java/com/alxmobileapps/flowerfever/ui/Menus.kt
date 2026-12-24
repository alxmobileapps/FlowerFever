package com.alxmobileapps.flowerfever.ui

import com.alxmobileapps.flowerfever.game.Save
import java.util.Calendar
import kotlin.math.*

/** Settings, the diamond shop and credits (showSettings, showGems, showCredits of the current game) */
class Menus(val show: (Box) -> Unit, val hide: () -> Unit, val save: Save, val sound: Sound?) {
    var buy: ((id: String, done: (Boolean) -> Unit) -> Unit)? = null
    var restore: ((done: (List<String>?) -> Unit) -> Unit)? = null
    var watchAd: ((kind: String, done: (Boolean) -> Unit) -> Unit)? = null
    var privacy: (() -> Unit)? = null
    /** the Google account box (acctBox) */
    var acct: ((() -> Unit) -> Box)? = null
    /** test copy only: plays the Level 1000 night film and the Home reveal without changing progress */
    var testNight: (() -> Unit)? = null
    var pricesOf: () -> Map<String, String> = { emptyMap() }
    /** gives a pack paid earlier but never delivered (FlowerFeverGrant) */
    fun grant(id: String): Boolean { val p = PACKS.find { it.id == id } ?: return false; save.addGems(p.n); if (p.lives > 0) save.s.put("freeLife", save.freeLives() + p.lives); if (p.starter) save.s.put("starterBought", true); if (p.noAds) save.s.put("noAds", true); save.persist(); return true }
    private val PINK = "rgb(122, 58, 85)"

    private fun toggleRow(icon: String, name: String, on: Boolean, tap: () -> Unit) = Box {
        row = true; gap = 10f; align = "center"; p(12f); radius = 14f; bg = "#fff"; shadow = "rgb(243, 214, 226) 0px -2px 0px 0px inset"
        box { width = 30f; height = 24f; paintExtra = { ctx, r, _ -> Css.text(ctx, icon, r.centerX(), r.top, 24f, Css.Font("system", 20f, 400), "#000", "center") } }
        txt(name) { font = Css.Font(Css.BALOO, 16f, 900); color = Cards.INK; lineH = 19.2f; grow = 1f }
        box { width = 46f; height = 26f; radius = 13f; bg = if (on) "rgb(63, 191, 79)" else "#d9cfd5"
            box { width = 20f; height = 20f; radius = 10f; bg = "#fff"; shadow = "rgba(0, 0, 0, 0.25) 0px 1px 3px 0px"; absAt(l = if (on) 23f else 3f, t = 3f) } }
        onTap = tap
    }
    fun settings(back: () -> Unit) {
        val snd = sound
        show(Cards.card {
            add(Cards.ribbon("Settings"))
            box { gap = 8f; m(6f, 0f, 14f, 0f)
                add(toggleRow("🔔", "Sound effects & voice", snd?.soundOn != false) { snd?.let { it.soundOn = !it.soundOn; save.setKv("petalpop.sound", if (it.soundOn) "1" else "0"); it.music(it.soundOn && it.musicOn); if (it.soundOn) it.sfx("praise") }; settings(back) })
                add(toggleRow("🎵", "Music", snd?.musicOn != false) { snd?.let { it.musicOn = !it.musicOn; save.setKv("petalpop.music", if (it.musicOn) "1" else "0"); it.music(it.musicOn) }; settings(back) })
                add(toggleRow("📳", "Vibration", snd?.hapticsOn != false) { snd?.let { it.hapticsOn = !it.hapticsOn; save.setKv("petalpop.haptics", if (it.hapticsOn) "1" else "0"); if (it.hapticsOn) it.haptic("swap") }; settings(back) })
            }
            box { p(12f); radius = 14f; bg = "#fff"; shadow = "rgb(243, 214, 226) 0px -2px 0px 0px inset"; gap = 8f; m(0f, 0f, 14f, 0f)
                txt("Voice") { font = Css.Font(Css.BALOO, 16f, 800); color = Cards.INK; lineH = 19.2f; textAlign = "left" }
                val voices = listOf("calm" to "Voice 1", "emotion" to "Voice 2", "female" to "Voice 3", "male" to "Voice 4")
                for (rowI in 0 until 2) box { row = true; gap = 8f
                    for ((v, label) in voices.subList(rowI * 2, rowI * 2 + 2)) txt(label) { val sel = snd?.voiceStyle == v
                        font = Css.Font(Css.BALOO, 16f, 800); color = if (sel) "#fff" else PINK; lineH = 21f; textAlign = "center"; p(10f, 8f); radius = 12f; grow = 1f
                        bg = if (sel) "linear-gradient(180deg,#ff8ab4,#e8467e)" else "rgb(255, 248, 236)"; border = 2f; borderColor = if (sel) "#e8467e" else "rgb(239, 216, 225)"
                        onTap = { snd?.let { it.voiceStyle = v; save.setKv("petalpop.voice", v); if (it.soundOn) it.say("Let's bloom!") }; settings(back) } } }
                txt(if (snd?.soundOn != false) "▶ Preview voice" else "Turn sound on to preview") { font = Css.Font(Css.BALOO, 15f, 800); color = PINK; lineH = 20f; textAlign = "center"; p(8f); onTap = { sound?.say("Amazing!") } }
            }
            acct?.let { add(it { settings(back) }) }
            add(Cards.btns {
                add(Cards.btn("Done") { back() })
                add(Cards.btn("Restore purchases", "alt") { val r = restore; if (r == null) result("Restoring works in the app from Google Play.", back) else r { ids ->
                    val msg = if (ids == null) "Restoring works in the app from Google Play." else { val had = save.s.optBoolean("noAds"); if ("noads100" in ids) save.s.put("noAds", true); if ("starter30" in ids) save.s.put("starterBought", true); save.persist()
                        if (save.s.optBoolean("noAds") && !had) "No ads restored. Thank you!" else if (ids.isNotEmpty()) "Your purchases are up to date." else "No purchases found for this account." }
                    result(msg, back) } })
                add(Cards.btn("Privacy policy", "alt") { privacy?.invoke() })
                add(Cards.btn("Credits", "alt") { credits { settings(back) } })
                if (com.alxmobileapps.flowerfever.BuildConfig.DEBUG) add(Cards.btn("🌙 Test: Level 1000 transition", "alt") { hide(); testNight?.invoke() })   // test copy only
                if (com.alxmobileapps.flowerfever.BuildConfig.DEBUG) add(Box { text = "Test build ${com.alxmobileapps.flowerfever.BuildConfig.VERSION_NAME}"; font = Css.Font(Css.NUNITO, 12f, 700); color = "#a07a8c"; lineH = 16f; textAlign = "center"; m(6f, 0f, 0f, 0f) })
            })
        })
    }
    private fun result(msg: String, back: () -> Unit) { show(Cards.card { add(Cards.ribbon("Restore purchases")); add(Cards.h2(msg)); add(Cards.btns { add(Cards.btn("OK") { settings(back) }) }) }) }
    fun credits(back: () -> Unit) {
        show(Cards.card {
            add(Cards.ribbon("Credits")); add(Cards.h2("Thank you"))
            box { gap = 8f; m(0f, 0f, 12f, 0f)
                for ((t, d) in listOf("Music" to "\"Carefree\" and \"Frost Waltz\" Kevin MacLeod (incompetech.com)\nLicensed under Creative Commons: By Attribution 4.0\ncreativecommons.org/licenses/by/4.0/", "Voice" to "Flower Fever original voice recordings (4 voices)", "Fonts" to "Pacifico, Baloo 2 and Nunito (SIL Open Font License)"))
                    box { p(10f, 12f); radius = 14f; bg = "#fff"; shadow = "inset 0 -2px 0 #f3d6e2,0 2px 6px rgba(160,40,90,.08)"
                        txt(t) { font = Css.Font(Css.BALOO, 16f, 800); color = Cards.INK; lineH = 20f }; txt(d) { font = Css.Font(Css.NUNITO, 13f, 700); color = "rgb(138, 94, 110)"; lineH = 18f; textAlign = "center" } }
            }
            add(Cards.btns { add(Cards.btn("Back") { back() }) })
        })
    }

    // ---------- diamond shop ----------
    class Pack(val id: String, val n: Int, val price: String, val tag: String, val lives: Int = 0, val starter: Boolean = false, val noAds: Boolean = false)
    val PACKS = listOf(Pack("starter30", 30, "$0.99", "Starter deal", 3, starter = true), Pack("gems10", 10, "$0.99", ""), Pack("gems25", 25, "$1.99", ""), Pack("gems60", 60, "$3.99", "Popular"),
        Pack("noads100", 100, "$5.99", "No ads", noAds = true), Pack("gems170", 170, "$9.99", ""), Pack("gems400", 400, "$19.99", "Best value"))
    private fun dailyAmount(): Pair<Int, Int> { val y = Calendar.getInstance(); y.add(Calendar.DAY_OF_MONTH, -1); val yk = "${y.get(Calendar.YEAR)}-${y.get(Calendar.MONTH) + 1}-${y.get(Calendar.DAY_OF_MONTH)}"
        val streak = if (save.s.optString("daily") == yk) save.s.optInt("streak") else 0; return (streak % 7) to intArrayOf(1, 1, 2, 2, 3, 3, 5)[streak % 7] }
    fun dailyGift(): Int { if (save.s.optString("daily") == save.todayKey() || !save.clockOK()) return 0; val (_, n) = dailyAmount()
        val y = Calendar.getInstance(); y.add(Calendar.DAY_OF_MONTH, -1); val yk = "${y.get(Calendar.YEAR)}-${y.get(Calendar.MONTH) + 1}-${y.get(Calendar.DAY_OF_MONTH)}"
        val streak = if (save.s.optString("daily") == yk) save.s.optInt("streak") else 0
        save.s.put("streak", streak + 1); save.s.put("daily", save.todayKey()); save.addGems(n); return n }
    private fun starterOpen() = !save.s.optBoolean("starterBought")
    fun gems(back: (Boolean) -> Unit, need: Int = 0) {
        val got = save.s.optString("daily") == save.todayKey(); val have = save.gems; val short = if (need > have) need - have else 0; val adLeft = save.adLeft("gems")
        fun done() { if (need > 0 && save.gems >= need) back(true) else gems(back, need) }
        show(Cards.card {
            add(Cards.ribbon("Diamond shop"))
            box { row = true; gap = 8f; justify = "center"; align = "center"; m(6f, 0f, 2f, 0f); add(Cards.iconBox(Cards.GEM, 44f)); txt(have.toString()) { font = Css.Font(Css.BALOO, 44f, 800); color = "rgb(26, 127, 176)"; lineH = 44f } }
            add(Cards.p(if (short > 0) "You need $short more diamond${if (short == 1) "" else "s"}. Get some here and you'll go right back." else "Lifelines cost 3, then 5, then 8 diamonds in the same level. Continuing with +7 moves costs 3, then 9, then 15, then 20 in the same level." + if (save.s.optBoolean("noAds")) " Forced ads are off. Thank you!" else ""))
            box { row = true; gap = 8f; m(8f, 0f, 8f, 0f)
                add(gemOpt("🎁", if (got) "Come back tomorrow" else "Day ${dailyAmount().first + 1} gift", if (got) "" else "+${dailyAmount().second}", got) { if (dailyGift() > 0) sound?.sfx("create"); done() })
                add(gemOpt("▶", if (adLeft > 0) "Watch ad ($adLeft left)" else "No more ads today", if (adLeft > 0) "+1" else "", adLeft <= 0) { watchAd?.invoke("gems") { ok -> if (ok) { save.adUsed("gems"); save.addGems(1); sound?.sfx("create") }; done() } })
            }
            box { gap = 12f; m(10f, 0f, 14f, 0f)
                val list = PACKS.filter { !(it.noAds && save.s.optBoolean("noAds")) && !(it.starter && !starterOpen()) }
                // like the current game: the starter deal across the top, then the packs three to a row
                list.firstOrNull { it.starter }?.let { p -> add(pack(p) { b -> buyPack(p, b) { done() } }) }
                list.filter { !it.starter }.chunked(3).forEach { ch -> box { row = true; gap = 8f
                    ch.forEach { p -> add(pack(p) { b -> buyPack(p, b) { done() } }) }; repeat(3 - ch.size) { box { grow = 1f } } } }
            }
            add(Cards.btns { add(Cards.btn(if (short > 0) "Not now" else "Back", "alt") { back(save.gems >= need) }) })
        })
    }
    private fun buyPack(p: Pack, @Suppress("UNUSED_PARAMETER") b: Box, then: () -> Unit) {
        val f = buy ?: return; f(p.id) { ok -> if (ok) { save.addGems(p.n); if (p.lives > 0) save.s.put("freeLife", save.freeLives() + p.lives); if (p.starter) save.s.put("starterBought", true); if (p.noAds) save.s.put("noAds", true); save.persist(); sound?.sfx("create") }; then() }
    }
    private fun gemOpt(icon: String, label: String, plus: String, off: Boolean, tap: () -> Unit) = Box {
        row = true; gap = 6f; align = "center"; p(10f, 12f); radius = 16f; bg = "#fff"; shadow = "rgb(243, 214, 226) 0px -1.7px 0px 0px inset, rgb(240, 191, 210) 0px 3px 0px 0px"; grow = 1f; if (off) opacity = .55f
        box { width = 22f; height = 22f; paintExtra = { ctx, r, _ -> Css.text(ctx, icon, r.centerX(), r.top, 22f, Css.Font("system", 20f, 400), PINK, "center") } }
        txt(label) { font = Css.Font(Css.BALOO, 14f, 900); color = PINK; lineH = 15.4f; grow = 1f }
        if (plus.isNotEmpty()) txt(plus) { font = Css.Font(Css.BALOO, 14f, 900); color = "rgb(31, 168, 224)"; lineH = 15.4f }
        if (!off) onTap = tap
    }
    private fun pack(p: Pack, tap: (Box) -> Unit): Box = Box {
        val ink = when { p.starter -> "rgb(122, 26, 69)"; p.noAds -> "rgb(106, 69, 0)"; else -> "rgb(22, 79, 112)" }
        radius = 18f; p(12f, 2f, 7f, 2f); grow = 1f; align = "center"
        if (p.starter) { row = true; gap = 10f; justify = "center"; bg = "linear-gradient(rgb(255, 234, 243), rgb(255, 201, 222))"; shadow = "rgb(255, 138, 180) 0px 0px 0px 2px, rgb(232, 70, 126) 0px 4px 0px 0px" }
        else if (p.noAds) { gap = 1f; bg = "linear-gradient(rgb(255, 246, 214), rgb(255, 227, 154))"; shadow = "rgb(242, 193, 78) 0px 0px 0px 2px, rgb(217, 165, 44) 0px 4px 0px 0px" }
        else { gap = 1f; bg = "linear-gradient(rgb(242, 251, 255), rgb(217, 241, 255))"; shadow = "rgb(169, 220, 245) 0px 0px 0px 2px, rgb(140, 203, 234) 0px 4px 0px 0px" }
        if (p.tag.isNotEmpty()) txt(p.tag) { font = Css.Font(Css.BALOO, 10f, 900); color = "rgb(90, 58, 0)"; lineH = 16f; p(2f, 8f); radius = 999f; bg = "rgb(255, 194, 26)"; absAt(t = -9f) }
        box { row = true; height = 30f; align = "center"; for (k in 0 until (if (p.n >= 150) 3 else if (p.n >= 50) 2 else 1)) add(Cards.iconBox(Cards.GEM, 24f).also { if (k > 0) it.m(0f, 0f, 0f, -8f) }) }
        txt(p.n.toString()) { font = Css.Font(Css.BALOO, 19f, 900); color = ink; lineH = 19f }
        txt("diamonds") { font = Css.Font(Css.BALOO, 11f, 700); color = ink; lineH = 18f; opacity = .8f }
        if (p.noAds) txt("+ No forced ads") { font = Css.Font(Css.BALOO, 10f, 900); color = "rgb(193, 29, 92)"; lineH = 11f }
        else if (p.lives > 0) txt("+ ${p.lives} free lifelines") { font = Css.Font(Css.BALOO, 10f, 900); color = "rgb(193, 29, 92)"; lineH = 11f }
        txt(pricesOf()[p.id] ?: p.price) { font = Css.Font(Css.BALOO, 14f, 900); color = "#fff"; lineH = 22f; p(3f, 10f); radius = 999f; bg = "rgb(232, 70, 126)"; if (!p.starter) m(5f, 0f, 0f, 0f) }
        val me = this; onTap = { tap(me) }
    }
}
