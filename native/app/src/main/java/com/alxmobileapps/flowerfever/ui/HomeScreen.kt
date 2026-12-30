package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.RectF
import com.alxmobileapps.flowerfever.game.Save
import org.json.JSONArray
import java.util.Calendar
import kotlin.math.*

/**
 * The Home screen of the current game (showHome + the polish/alive patches), drawn natively. The page is designed in
 * units u = min(width/911, (height - nav bar)/1940, .56px) like the original, so it scales the same way on every phone.
 */
class HomeScreen(val save: Save, val levelsCount: Int, private val bmp: (String) -> Bitmap?, private val gardens: JSONArray) {
    interface Actions { fun play(level: Int); fun weekly(level: Int); fun map(); fun garden(); fun friends(); fun gems(); fun settings(); fun profile(); fun collect(from: RectF): Boolean; fun adGems(); fun shop() }
    var actions: Actions? = null
    var W = 393f; var H = 851f; var u = .43f
    var root = Box(); private set
    private val map = RectF()
    private var scroll = 0f; private var scrollMax = 0f; private var center = 0f; private var artW = 0f; private var leftPad = 0f
    private var introT0 = -1L; private var stopped = false
    private var NP = 4; private var KX = 17124f / 8580f; private val PANEL_STEP = 12.47372f
    /** just back from the night film: the intro runs across to the night gardens (revealNight) */
    /** the note on the Friends' Gardens row (socBadge) */
    var friendsBadge = ""
    /** "🟢 N playing now" under Friends' Gardens (empty below 50) */
    var playingNow = ""
    var reveal = false; var onRevealDone: (() -> Unit)? = null
    private var fromX = 0f; private var dayEnd = 0f
    private val alive = HomeAlive()

    fun weeklyLevel(): Int {
        val top = max(1, min(save.unlocked - 1, levelsCount - 1)); if (top < 10) return -1
        val seed = save.weekKey().fold(7) { a, ch -> a * 31 + ch.code }; val rr = com.alxmobileapps.flowerfever.ui.mulberry(seed)
        return floor(5 + rr() * (top - 5)).toInt()
    }
    private fun dailyAmount(): Pair<Int, Int> {
        val y = Calendar.getInstance(); y.add(Calendar.DAY_OF_MONTH, -1); val yk = "${y.get(Calendar.YEAR)}-${y.get(Calendar.MONTH) + 1}-${y.get(Calendar.DAY_OF_MONTH)}"
        val streak = if (save.s.optString("daily") == yk) save.s.optInt("streak") else 0; val steps = intArrayOf(1, 1, 2, 2, 3, 3, 5)
        return (streak % 7) to steps[streak % 7]
    }
    private fun farmLevel(xp0: Int): Int { var xp = xp0; var lv = 1; var need = 15; while (xp >= need) { xp -= need; lv++; need = 10 + 5 * lv }; return lv }
    private fun msToTomorrow(): Long { val n = Calendar.getInstance(); val m = Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }; return m.timeInMillis - n.timeInMillis }
    private fun fmtWait(ms: Long): String { val h = ms / 3600000; val m = (ms / 60000) % 60; return if (h > 0) "${h}h ${m}m" else "${m}m" }
    private fun profName(): String { val n = save.s.optString("nick", ""); return if (n.isNotEmpty() && !Regex("^Gardener [A-Z0-9]{4}$").matches(n)) n else "Profile" }

    private val PINK_INK = "rgb(122, 58, 85)"
    private val WHITE_BTN = "rgb(255, 255, 255)"
    private fun btnShadow() = "rgb(243, 214, 226) 0px ${-4 * u}px 0px 0px inset, rgb(240, 191, 210) 0px ${9 * u}px 0px 0px"

    private var squeeze = 1f
    fun build(w: Float, h: Float, navb: Float = 0f) {
        W = w; H = h; u = min(min(W / 911f, (H - navb) / 1940f), .56f) * squeeze
        val next = min(save.unlocked - 1, levelsCount - 1); val gi = next / 50
        val full = save.nightOpen(); NP = if (full) 8 else 4; KX = if (full) 1f else 17124f / 8580f
        val b0 = next / 5 * 5; val left = b0 + 5 - next; val finale = (b0 + 5) % 25 == 0
        val daily = save.s.optString("daily") != save.todayKey(); val wk = weeklyLevel()
        val U = u
        root = Box {
            width = 911 * U; align = "center"
            // logo
            box { height = 144 * U; m(0f, 0f, 14 * U, 0f); width = 911 * U; paintExtra = { ctx, r, t -> drawLogo(ctx, r, t) } }   // 80% of the first logo (Dec 28: so the last button is not cut)
            // pills
            box { row = true; gap = 25 * U; m(8 * U, 0f, 0f, 0f)
                add(pill(274 * U, "start") { box { width = 100 * U; height = 100 * U; radius = 50 * U; bg = "rgb(253, 232, 238)"; shadow = "rgb(255, 255, 255) 0px 0px 0px ${5 * U}px"; p(11 * U); img = bmp("art/sprite_src_${save.s.optInt("avatar", 0)}.webp"); imgFit = "contain" }
                    val (nm, fs) = fitName(profName(), 122 * U, 36 * U, 18 * U)
                    txt(nm) { font = Css.Font(Css.BALOO, fs, 800); color = PINK_INK; lineH = 58 * U; maxW = 122 * U } }.also { it.onTap = { actions?.profile() } })
                add(pill(235 * U, "center") { id = "hGems"; add(Cards.iconBox(Cards.GEM, 60 * U)); txt(save.gems.toString()) { font = Css.Font(Css.BALOO, 46 * U, 800); color = PINK_INK; lineH = 72 * U }
                    box { width = 56 * U; height = 56 * U; radius = 28 * U; bg = "#e8467e"; paintExtra = { ctx, r, _ -> Css.text(ctx, "+", r.centerX(), r.top, r.height(), Css.Font(Css.NUNITO, 46 * U, 800), "#fff", "center") } } }.also { it.onTap = { actions?.gems() } })
                add(pill(274 * U, "center") { add(Cards.iconBox(Cards.icon(SETTINGS, PINK_INK), 64 * U)); txt("Settings") { font = Css.Font(Css.BALOO, 36 * U, 800); color = PINK_INK; lineH = 58 * U } }.also { it.onTap = { actions?.settings() } })
            }
            // panorama
            box { width = 875 * U; height = 532 * U; m(21 * U, 0f, 0f, 0f); radius = 46 * U; shadow = "rgba(40, 60, 20, 0.15) 0px ${4 * U}px ${10 * U}px 0px"; id = "map"
                paintExtra = { ctx, r, t -> drawMap(ctx, r, t, gi) } }
            // dots
            box { row = true; align = "center"; m(24 * U, 0f, 0f, 0f)
                for (i in 0 until 5) {
                    if (i > 0) box { width = 22 * U; height = 9 * U; radius = 5 * U; bg = "#f3c6d6" }
                    val ok = b0 + i < next; val now = b0 + i == next
                    box { width = 100 * U; height = 100 * U; radius = 50 * U
                        bg = if (ok) "linear-gradient(180deg,#5fd36a,#2f9a3e)" else if (now) "linear-gradient(180deg,#ff6fa3,#e8467e)" else "#ffe9f1"
                        if (now) shadow = "0 0 0 ${6 * U}px #ffd0e1,0 ${5 * U}px ${12 * U}px rgba(232,70,126,.4)"
                        val label = if (ok) "✓" else (b0 + i + 1).toString(); val col = if (ok || now) "#fff" else PINK_INK
                        paintExtra = { ctx, r, _ -> Css.text(ctx, label, r.centerX(), r.top, r.height(), Css.Font(Css.BALOO, 36 * U, 800), col, "center") } }
                }
                box { width = 22 * U; height = 9 * U; radius = 5 * U; bg = "#f3c6d6" }
                box { width = 110 * U; m(0f, 0f, 0f, 4 * U); img = bmp("art/home_img_gift.webp") }
            }
            // next gift line
            box { m(6 * U, 0f, 0f, 0f); height = 52 * U; val win = "$left win${if (left == 1) "" else "s"}"; val rest = if (finale) " to finish the chapter 🎁" else " to your next gift: "
                paintExtra = { ctx, r, _ -> val f = Css.Font(Css.BALOO, 40 * U, 800); val w1 = Css.measure(win, f); val w2 = Css.measure(rest, f); val tail = if (finale) 0f else Css.measure("+20 💧", f) + 44 * U
                    var x = r.centerX() - (w1 + w2 + tail) / 2
                    Css.text(ctx, win, x, r.top, r.height(), f, "#e8467e"); x += w1; Css.text(ctx, rest, x, r.top, r.height(), f, "#5a2e44"); x += w2
                    if (!finale) { Cards.drawCoin(ctx, x, r.top + (r.height() - 40 * U) / 2, 40 * U); x += 44 * U; Css.text(ctx, "+20 💧", x, r.top, r.height(), f, "#5a2e44") } }
                width = 911 * U }
            // play
            box { width = 871 * U; height = 140 * U; m(26 * U, 0f, 0f, 0f); radius = 70 * U; bg = "linear-gradient(180deg,#ff8ab4,#e8467e)"
                shadow = "inset 0 ${4 * U}px 0 rgba(255,255,255,.45),0 ${10 * U}px 0 #a3134c,0 ${18 * U}px ${30 * U}px rgba(200,40,100,.22)"
                val lives = save.lives()
                paintExtra = { ctx, r, _ ->
                    // a new install plays Level 1 as a training
                    val train = next == 0 && save.unlocked <= 1 && save.stars(0) <= 0 && !(save.s.optBoolean("trained") || save.s.optInt("trained") != 0)
                    val label = if (train) "Play Level 1 (Training)" else "Play Level ${next + 1}"
                    val room = r.width() - 2 * 30 * U - 108 * U - 200 * U   // the play icon on the left, the lives on the right
                    var fsz = 68 * U; while (fsz > 36 * U && Css.measure(label, Css.Font(Css.BALOO, fsz, 800)) > room) fsz -= 2 * U
                    val f = Css.Font(Css.BALOO, fsz, 800); val tw = Css.measure(label, f); val total = 62 * U + 46 * U + tw; var x = min(r.centerX() - total / 2, r.right - 200 * U - total)
                    Css.icon(ctx, listOf(Css.Shape("M6 3.8v16.4a1 1 0 0 0 1.5.86l13.6-8.2a1 1 0 0 0 0-1.72L7.5 2.94A1 1 0 0 0 6 3.8Z", fill = "#fff")), x, r.centerY() - 31 * U, 62 * U, 62 * U, 24f, 24f)
                    Css.text(ctx, label, x + 108 * U, r.top, r.height(), f, "#fff")
                    val lf = Css.Font(Css.BALOO, 34 * U, 800); val lw = Css.measure("❤", lf) + 6 * U + Css.measure(lives.toString(), lf) + 36 * U; val lh = 34 * U + 16 * U
                    val lx = r.right - 26 * U - lw; val ly = r.centerY() - lh / 2
                    Css.box(ctx, lx, ly, lw, lh, 999f, "rgba(255,255,255,.95)")
                    Css.text(ctx, "❤", lx + 18 * U, ly, lh, lf, "#e23a5a"); Css.text(ctx, lives.toString(), lx + lw - 18 * U, ly, lh, lf, PINK_INK, "right") }
                onTap = { actions?.play(next) } }
            // daily gift + weekly
            if (wk >= 0) box { row = true; gap = 22 * U; width = 871 * U; m(26 * U, 0f, 0f, 0f)
                add(half(true) {
                    box { row = true; gap = 14 * U; align = "center"; grow = 1f; box { width = 92 * U; img = bmp("art/home_img_gift.webp") }
                        box { grow = 1f; txt("Daily Gift") { font = Css.Font(Css.BALOO, 40 * U, 800); color = PINK_INK; lineH = 42 * U }
                            val (d, n) = dailyAmount(); txt(if (daily) "Day ${d + 1}: +$n 💎" else "Next in ${fmtWait(msToTomorrow())}") { font = Css.Font(Css.BALOO, 35 * U, 600); color = "#8a5e6e"; lineH = 38.5f * U } } }
                    add(gold(if (daily) "Collect" else if (save.adLeft("gems") > 0) "▶ +1 💎" else "Shop") { if (daily) collectTap() else if (save.adLeft("gems") > 0) actions?.adGems() else actions?.shop() })
                })
                val done = save.s.optString("weekly") == save.weekKey()
                add(half(false, done) {
                    box { row = true; gap = 14 * U; align = "center"; grow = 1f; box { width = 92 * U; height = 92 * U; paintExtra = { ctx, r, _ -> Css.text(ctx, "🏆", r.centerX(), r.top, r.height(), Css.Font("system", 70 * U, 400), "#000", "center") } }
                        box { grow = 1f; txt("Weekly Challenge") { font = Css.Font(Css.BALOO, 40 * U, 800); color = PINK_INK; lineH = 42 * U }
                            txt(if (done) "Done this week ✓" else "Win +10 💎") { font = Css.Font(Css.BALOO, 35 * U, if (done) 800 else 600); color = if (done) "#2f8a3e" else "#8a5e6e"; lineH = 38.5f * U } } }
                    add(gold(if (done) "Play again" else "Play ›", if (done) "green" else "weekly") { actions?.weekly(wk) })
                }.also { it.onTap = { actions?.weekly(wk) } })
            } else box { row = true; align = "center"; width = 871 * U; height = 130 * U; m(26 * U, 0f, 0f, 0f); p(0f, 22 * U, 0f, 28 * U); radius = 48 * U
                bg = "radial-gradient(120% 140% at 50% 0%,#fff,#fff4d6)"; shadow = "0 0 0 ${4 * U}px #fff,0 ${8 * U}px 0 ${4 * U}px #f2c94c"
                box { width = 158 * U; img = bmp("art/home_img_gift.webp") }; box { width = 3 * U; height = 90 * U; bg = "#f3c6d6"; m(0f, 22 * U, 0f, 22 * U) }
                box { grow = 1f; txt("Daily Gift") { font = Css.Font(Css.BALOO, 46 * U, 800); color = PINK_INK; lineH = 50 * U }
                    val (d, n) = dailyAmount(); txt(if (daily) "Day ${d + 1}: $n free diamond${if (n > 1) "s" else ""}" else "Next gift in ${fmtWait(msToTomorrow())}") { font = Css.Font(Css.BALOO, 35 * U, 600); color = "#8a5e6e"; lineH = 38.5f * U } }
                add(gold(if (daily) "Collect" else if (save.adLeft("gems") > 0) "▶ +1 💎" else "Shop") { if (daily) collectTap() else if (save.adLeft("gems") > 0) actions?.adGems() else actions?.shop() }.also { it.width = null; it.minW = 236 * U; it.height = 76 * U })
            }
            add(navRow("art/home_img_mapicon.webp", "Choose a Level", null, "#3a8be0") { actions?.map() })
            add(navRow("art/home_img_sproutpot.webp", "View My Garden", "Lv ${farmLevel(save.farm().optInt("xp"))}", "#35a64a") { actions?.garden() })
            add(navRow("ui/friends.webp", "Friends' Gardens", friendsBadge.ifEmpty { null }, "#8a5ad8", true, playingNow.ifEmpty { null }) { actions?.friends() }.also { r -> if (friendsBadge.isNotEmpty()) r.kids.lastOrNull { it.text == friendsBadge }?.let { it.bg = "#d8eefc"; it.color = "#1d5f8a" } })
        }
        val (_, rh) = root.measure(911 * U)
        // a phone whose letters run wider (a line wraps) can make Home taller than the screen: shrink it just enough
        if (rh > H - navb - 4 && squeeze == 1f) { squeeze = (H - navb - 4) / rh; try { build(w, h, navb) } finally { squeeze = 1f }; return }
        root.place((W - 911 * U) / 2, max(0f, (H - rh) / 2), 911 * U, rh)   // in the middle when the screen is taller than Home
        root.find("map")?.let { map.set(it.frame) }
        layoutMap(gi)
    }
    /** a long name gets smaller letters so it stays inside its pill (down to `min`; past that it ends in "…") */
    private fun fitName(n: String, avail: Float, size: Float, min: Float): Pair<String, Float> {
        val w = Css.measure(n, Css.Font(Css.BALOO, size, 800)); if (w <= avail) return n to size
        val fs = max(min, size * avail / w); var t = n
        while (t.length > 1 && Css.measure(if (t == n) t else "$t…", Css.Font(Css.BALOO, fs, 800)) > avail) t = t.dropLast(1)
        return (if (t == n) t else t.trimEnd() + "…") to fs
    }
    private fun pill(w: Float, justify: String, init: Box.() -> Unit) = Box { row = true; width = w; height = 104 * u; radius = 52 * u; bg = WHITE_BTN; shadow = btnShadow(); gap = 14 * u; align = "center"; this.justify = justify; p(0f, 20 * u, 0f, if (justify == "start") 18 * u else 20 * u); init() }
    private fun half(gift: Boolean, done: Boolean = false, init: Box.() -> Unit) = Box { grow = 1f; width = null; minH = 242 * u; p(18 * u, 20 * u, 18 * u, 20 * u); gap = 12 * u; justify = "between"
        radius = 48 * u
        if (gift) { bg = "radial-gradient(120% 140% at 50% 0%,#fff,#fff4d6)"; shadow = "0 0 0 ${4 * u}px #fff,0 ${8 * u}px 0 ${4 * u}px #f2c94c" }
        else { bg = WHITE_BTN; radius = 40 * u; shadow = if (done) "inset 0 ${-4 * u}px 0 #cdeccf,0 ${9 * u}px 0 #8fd39a" else btnShadow() }
        init() }
    private fun gold(label: String, kind: String = "gold", onTap: () -> Unit) = Box { height = 72 * u; radius = 40 * u
        when (kind) { "green" -> { bg = "linear-gradient(180deg,#6ad879,#2f9a3e)"; shadow = "0 ${4 * u}px 0 #c27a12" }; "weekly" -> { bg = "linear-gradient(180deg,#ffd77a,#f3a72a)"; shadow = "0 ${4 * u}px 0 #c27a12" }
            else -> { bg = "linear-gradient(180deg,#ffd970,#f0a92b)"; shadow = "inset 0 ${3 * u}px 0 rgba(255,255,255,.55),0 ${7 * u}px 0 #b87412" } }
        val col = if (kind == "green") "#fff" else if (kind == "weekly") "#5a3a10" else "#5a3400"; val fs = if (kind == "gold") 40 * u else 36 * u
        paintExtra = { ctx, r, _ -> Css.text(ctx, label, r.centerX(), r.top, r.height(), Css.Font(Css.BALOO, fs, 800), col, "center") }
        this.onTap = onTap }
    private fun navRow(icon: String, label: String, badge: String?, arrow: String, last: Boolean = false, sub: String? = null, onTap: () -> Unit) = Box {
        val (c1, c2) = when (arrow) { "#3a8be0" -> "rgb(214, 236, 251)" to "rgb(159, 208, 245)"; "#35a64a" -> "rgb(216, 240, 211)" to "rgb(163, 217, 156)"; else -> "rgb(233, 224, 251)" to "rgb(201, 182, 242)" }
        row = true; align = "center"; width = 873 * u; height = if (last) 148 * u else 120 * u; m(26 * u, 0f, 0f, 0f); p(0f, 36 * u, 0f, 40 * u); gap = 36 * u; radius = 40 * u; bg = WHITE_BTN; shadow = "$c1 0px ${-4 * u}px 0px 0px inset, $c2 0px ${9 * u}px 0px 0px"
        box { width = 104 * u; height = 104 * u; img = bmp(icon); imgFit = "contain" }
        if (sub == null) txt(label) { font = Css.Font(Css.BALOO, 52 * u, 800); color = PINK_INK; lineH = 70 * u; grow = 1f }
        else box { grow = 1f; txt(label) { font = Css.Font(Css.BALOO, 52 * u, 800); color = PINK_INK; lineH = 70 * u }
            txt(sub) { font = Css.Font(Css.BALOO, 52 * .72f * u, 800); color = "#2f8f4e"; lineH = 51 * u; m(1 * u, 0f, 0f, 0f) } }
        if (badge != null) txt(badge) { font = Css.Font(Css.BALOO, 36 * u, 800); color = "rgb(47, 122, 51)"; lineH = 58 * u; p(4 * u, 22 * u); radius = 30 * u; bg = "rgb(226, 245, 222)" }
        box { width = 30 * u; height = 70 * u; paintExtra = { ctx, r, _ -> Css.text(ctx, "›", r.centerX(), r.top - 8 * u, 70 * u, Css.Font(Css.BALOO, 70 * u, 800), arrow, "center") } }
        this.onTap = onTap
    }
    private val SETTINGS = listOf(Css.Shape("M10.3 2.8h3.4l.5 2.6c.6.2 1.2.5 1.7.9l2.5-.9 1.7 2.9-2 1.8a6.9 6.9 0 0 1 0 2l2 1.8-1.7 2.9-2.5-.9c-.5.4-1.1.7-1.7.9l-.5 2.6h-3.4l-.5-2.6a6.6 6.6 0 0 1-1.7-.9l-2.5.9-1.7-2.9 2-1.8a6.9 6.9 0 0 1 0-2l-2-1.8 1.7-2.9 2.5.9c.5-.4 1.1-.7 1.7-.9Z", stroke = "currentColor", width = 1.8f, join = "round"),
        Css.Shape("M15.2 12A3.2 3.2 0 1 1 8.8 12A3.2 3.2 0 1 1 15.2 12", stroke = "currentColor", width = 1.8f))

    // ---------- logo: "Flower ✿ Fever" ----------
    private fun drawLogo(ctx: Ctx, r: RectF, t: Long) {
        val fs = 104 * u; val lh = fs * 1.25f; val f = Css.Font("Pacifico", fs, 400); val em = fs
        val w1 = Css.measure("Flower", f); val rb = .6f * em; val w2 = Css.measure("Fever", f); val gapL = .05f * em; val gapR = .03f * em
        val total = w1 + gapL + rb + gapR + w2; var x = r.centerX() - total / 2; val top = r.bottom - lh
        val sh = "0 0 ${.041f * em}px #fff,0 0 ${.081f * em}px #ff3fae,0 0 ${.135f * em}px #ff3fae," + listOf(".068 0", "-.068 0", "0 .068", "0 -.068", ".054 .054", "-.054 .054", ".054 -.054", "-.054 -.054", ".041 .081", "-.041 .081", ".081 .041", "-.081 .041", "0 .095").joinToString(",") { val (a, b) = it.split(" "); "${a.toFloat() * em}px ${b.toFloat() * em}px 0 #5a0718" } + ",0 0 ${.14f * em}px rgba(255,79,191,.75),0 0 ${.26f * em}px rgba(255,46,166,.4)"
        Css.text(ctx, "Flower", x, top, lh, f, "#fff0fa", "left", sh, .034f * em, "#ff3fae", true); x += w1 + gapL
        val img = bmp("art/sprite_src_rainbow.webp")
        if (img != null) { val baseline = Css.baseline(f, top, lh); val cy = baseline + .04f * em - rb / 2
            // a soft halo that stays still behind the turning flower (no shadow on the turning picture, so it never flickers)
            val hr = rb * .66f; ctx.save(); ctx.translate(x + rb / 2, cy)
            ctx.fillStyle = ctx.rg(0, 0, hr, 0 to "rgba(255,206,60,.8)", .52 to "rgba(255,206,60,.8)", .74 to "rgba(255,206,60,.3)", 1 to "rgba(255,206,60,0)"); ctx.circle(0f, 0f, hr); ctx.fill()
            ctx.rotate((t % 10000) / 10000f * TAU); ctx.drawImage(img, -rb / 2, -rb / 2, rb, rb); ctx.restore() }
        x += rb + gapR
        Css.text(ctx, "Fever", x, top, lh, f, "#fff0fa", "left", sh, .034f * em, "#ff3fae", true)
    }

    // ---------- panorama ----------
    private fun layoutMap(gi: Int) {
        val vw = map.width(); val base = map.height()
        artW = vw * 14.380378f / KX
        val pin = PANO_X[gi] * KX / 100f * artW
        leftPad = max(0f, vw / 2 - pin); val rightPad = max(0f, vw / 2 - (artW - pin))
        center = leftPad + pin - vw / 2; scrollMax = max(0f, leftPad + artW + rightPad - vw); fromX = 0f
        if (gi >= 20) { fromX = min(scrollMax, leftPad + artW * 8590f / 17124f); center = max(center, fromX); dayEnd = leftPad + PANO_X[19] / 100f * artW - vw / 2 }   // night players rest on the night side
        if (introT0 < 0 && !stopped) scroll = if (reveal) dayEnd else fromX else scroll = scroll.coerceIn(0f, scrollMax)
        alive.size(vw, base)
    }
    private fun rightEdgePad(): Float { val vw = map.width(); val gi = min(save.unlocked - 1, levelsCount - 1) / 50; val pin = PANO_X[gi] * KX / 100f * artW; return max(0f, vw / 2 - (artW - pin)) }
    fun stopIntro() { if (!stopped && reveal) { reveal = false; onRevealDone?.invoke() }; stopped = true }
    fun drag(dx: Float) { stopped = true; scroll = (scroll - dx).coerceIn(0f, scrollMax) }
    fun arrow(dir: Int) { stopped = true; scroll = (scroll + dir * map.width() * .8f).coerceIn(0f, scrollMax) }
    val PANO_X = floatArrayOf(1.2684f,3.80519f,6.34198f,8.87877f,11.41556f,13.74212f,16.27891f,18.8157f,21.35249f,23.88928f,26.21584f,28.75263f,31.28942f,33.82621f,36.363f,38.68956f,41.22635f,43.76314f,46.29993f,48.83672f,51.16328f,53.70007f,56.23686f,58.77365f,61.31044f,63.637f,66.17379f,68.71058f,71.24737f,73.78416f,76.11072f,78.64751f,81.1843f,83.72109f,86.25788f,88.58444f,91.12123f,93.65802f,96.19481f,98.7316f)
    private fun drawMap(ctx: Ctx, r: RectF, t: Long, gi: Int) {
        // the intro: across the gardens and back to "You are here"
        val lead = if (reveal) 4600f else 0f; val outbound = if (reveal) 20000f else 9000f / (.75f * .75f * .5f); val pause = if (reveal) 700f else 250f; val inbound = if (reveal) 7500f else 6500f / (.75f * .75f * .5f)
        fun ease(k0: Float): Float { val k = k0.coerceIn(0f, 1f); return k * k * (3 - 2 * k) }
        if (!stopped) { if (introT0 < 0) introT0 = t; val e = (t - introT0).toFloat() - lead
            scroll = if (e < 0) dayEnd + (fromX - dayEnd) * ease((e + lead - 900) / 2900) else if (e < outbound) fromX + (scrollMax - fromX) * (if (reveal) ease(e / outbound) else e / outbound) else { val k = ((e - outbound - pause) / inbound).coerceIn(0f, 1f); scrollMax + (center - scrollMax) * (k * k * (3 - 2 * k)) }
            if (e > outbound + pause + inbound) { stopped = true; scroll = center; if (reveal) { reveal = false; onRevealDone?.invoke() } } }
        ctx.save(); Css.roundRect(ctx, r.left, r.top, r.width(), r.height(), 46 * u); ctx.clip()
        val sx = r.left - scroll + leftPad
        // mirrored edge on the left if the first pin needs more artwork
        val panelW = artW * .12683952f * KX
        if (leftPad > 0) bmp("art/home_panels_0.webp")?.let { b -> ctx.save(); ctx.translate(sx, r.top); ctx.scale(-1f, 1f); ctx.drawImage(b, 0, 0, panelW, r.height()); ctx.restore() }
        for (i in 0 until NP) {
            val b = bmp(if (i < 4) "art/home_panels_$i.webp" else "map/map${i + 1}.webp") ?: continue
            val x = sx + artW * i * PANEL_STEP * KX / 100f
            if (i == 0) ctx.drawImage(b, x, r.top, panelW, r.height())
            else { // mask: the first 1.657% fades in over the previous panel
                val fadeW = panelW * .0165745856f
                ctx.save(); ctx.beginPath(); ctx.rect(x + fadeW, r.top, panelW - fadeW, r.height()); ctx.clip(); ctx.drawImage(b, x, r.top, panelW, r.height()); ctx.restore()
                val steps = 8; for (k in 0 until steps) { val x0 = x + fadeW * k / steps; ctx.save(); ctx.globalAlpha = (k + .5f) / steps; ctx.beginPath(); ctx.rect(x0, r.top, fadeW / steps + .5f, r.height()); ctx.clip(); ctx.drawImage(b, x, r.top, panelW, r.height()); ctx.restore() }
            }
        }
        // labels + pin
        if (rightEdgePad() > 0) bmp(if (NP <= 4) "art/home_panels_${NP - 1}.webp" else "map/map$NP.webp")?.let { b -> val ex = sx + artW; ctx.save(); ctx.translate(ex + panelW, r.top); ctx.scale(-1f, 1f); ctx.drawImage(b, 0, 0, panelW, r.height()); ctx.restore() }
        for (g2 in 0 until min(if (save.nightOpen()) 40 else 20, gardens.length())) {
            val name = (if (g2 < gi) "✓ " else "") + gardens.getJSONArray(g2).getString(0)
            val lx = sx + PANO_X[g2] * KX / 100f * artW; val ly = r.top + .9f * r.height()
            val f = Css.Font(Css.BALOO, 32 * u, 800, .32f * u); val maxw = 270 * u
            val words = name.split(" "); val lines = ArrayList<String>(); var cur = ""
            for (w in words) { val tryS = if (cur.isEmpty()) w else "$cur $w"; if (Css.measure(tryS, f) + 32 * u + 12 * u > maxw && cur.isNotEmpty()) { lines.add(cur); cur = w } else cur = tryS }; lines.add(cur)
            val lw = min(maxw, lines.maxOf { Css.measure(it, f) } + 32 * u + (if (g2 == gi) 12 * u else 8 * u)); val lhh = 32 * u * 1.08f; val lh = lines.size * lhh + 8 * u + (if (g2 == gi) 12 * u else 8 * u)
            if (lx + lw / 2 < r.left || lx - lw / 2 > r.right) continue
            ctx.save(); if (g2 > gi) ctx.globalAlpha = .82f
            val bw = if (g2 == gi) 6 * u else 4 * u
            Css.box(ctx, lx - lw / 2, ly - lh / 2, lw, lh, 40 * u, if (g2 == gi) "#fffdf7" else "#fdf9e8", "0 ${3 * u}px ${6 * u}px rgba(0,0,0,.15)", bw, if (g2 == gi) "#b5163f" else "#e9dcb8")
            lines.forEachIndexed { i, s -> Css.text(ctx, s, lx, ly - lh / 2 + bw + 4 * u + i * lhh, lhh, f, "#1d2a16", "center") }
            ctx.restore()
        }
        run { val px = sx + PANO_X[gi] * KX / 100f * artW; val py = r.top + .77f * r.height(); val bob = sin((t % 1400) / 1400f * TAU) * 4 * u
            val ef = Css.Font(Css.BALOO, 30 * u, 800); val ew = Css.measure("You are here", ef) + 36 * u; val eh = 30 * u * 1.36f + 8 * u
            val ph = 66 * u; val top = py - ph - 6 * u - eh + bob
            Css.box(ctx, px - ew / 2, top, ew, eh, 30 * u, "#fff", "0 ${3 * u}px ${8 * u}px rgba(0,0,0,.18)"); Css.text(ctx, "You are here", px, top + 4 * u, eh - 8 * u, ef, "rgb(20, 48, 28)", "center")
            Css.icon(ctx, listOf(Css.Shape("M12 31C6 22 2 17 2 11a10 10 0 0 1 20 0c0 6-4 11-10 20Z", fill = "#c4164c", stroke = "#fff", width = 2f), Css.Shape("M16 11A4 4 0 1 1 8 11A4 4 0 1 1 16 11", fill = "#fff")), px - 25 * u, py - ph + bob, 50 * u, ph, 24f, 32f) }
        alive.draw(ctx, r, t, scroll, if (save.nightOpen()) leftPad + artW / 2 else Float.MAX_VALUE)
        // inner side shadows
        ctx.save(); val g1 = ctx.createLinearGradient(r.left, 0, r.left + 18, 0); g1.addColorStop(0, "rgba(0,0,0,.18)"); g1.addColorStop(1, "rgba(0,0,0,0)"); ctx.fillStyle = g1; ctx.fillRect(r.left, r.top, 18, r.height())
        val g2 = ctx.createLinearGradient(r.right, 0, r.right - 18, 0); g2.addColorStop(0, "rgba(0,0,0,.18)"); g2.addColorStop(1, "rgba(0,0,0,0)"); ctx.fillStyle = g2; ctx.fillRect(r.right - 18, r.top, 18, r.height()); ctx.restore()
        // arrows
        for ((side, glyph) in listOf(-1 to "‹", 1 to "›")) { val s = 78 * u; val ax = if (side < 0) r.left + 14 * u else r.right - 14 * u - s; val ay = r.centerY() - s / 2
            Css.box(ctx, ax, ay, s, s, s / 2, "rgba(255,255,255,.82)", "0 ${3 * u}px ${10 * u}px rgba(0,0,0,.18)"); Css.text(ctx, glyph, ax + s / 2, ay - 4 * u, s, Css.Font("system", 60 * u, 800), "#c11d5c", "center") }
        ctx.restore()
    }
    fun mapRect() = map
    fun draw(ctx: Ctx, t: Long) {
        ctx.fillStyle = "#fdf6eb"; ctx.fillRect(0, -200, W, H + 400)
        root.draw(ctx, t)
        fly?.let { (a, b, t0) -> if (t0 == 0L) fly = Triple(a, b, t) else { val q = ((t - t0) / 650f).coerceIn(0f, 1f); val e = q * q
            val p0x = a.centerX() - 16; val p0y = a.top; val p1x = (a.left + b.left) / 2; val p1y = min(a.top, b.top) - 60; val p2x = b.left + 4; val p2y = b.top + 4
            val (x, y, sc) = if (e < .5f) { val k = e * 2; Triple(p0x + (p1x - p0x) * k, p0y + (p1y - p0y) * k, 1.4f + (1.2f - 1.4f) * k) } else { val k = (e - .5f) * 2; Triple(p1x + (p2x - p1x) * k, p1y + (p2y - p1y) * k, 1.2f + (.7f - 1.2f) * k) }
            ctx.save(); ctx.translate(x + 16, y + 16); ctx.scale(sc, sc); Css.icon(ctx, Cards.GEM, -16f, -16f, 32f, 32f, 24f, 24f); ctx.restore()
            if (q >= 1f) { fly = null; flyDone?.invoke(); flyDone = null } } }
    }
    private var fly: Triple<RectF, RectF, Long>? = null; private var flyDone: (() -> Unit)? = null
    /** a diamond flies from the button into the balance pill (flyGem) */
    fun flyGem(from: RectF, then: () -> Unit) { val pill = root.find("hGems")?.frame ?: run { then(); return }; fly = Triple(RectF(from), RectF(pill), 0L); flyDone = then }
    private var tapX = 0f; private var tapY = 0f
    private fun collectTap() { actions?.collect(RectF(tapX - 40f, tapY - 20f, tapX + 40f, tapY + 20f)) }
    fun tap(x: Float, y: Float): Boolean {
        tapX = x; tapY = y
        if (map.contains(x, y)) { val s = 78 * u; if (x < map.left + 14 * u + s && abs(y - map.centerY()) < s / 2) { arrow(-1); return true }; if (x > map.right - 14 * u - s && abs(y - map.centerY()) < s / 2) { arrow(1); return true }; stopIntro(); return true }
        root.hit(x, y)?.onTap?.invoke(); return true
    }

    /** ALIVE_PATCH: butterflies, clouds, sparkles and petals over the garden picture (day) */
    class HomeAlive {
        private var W = 0f; private var H = 0f; private var t = 0f; private var last = 0L
        private class It(val k: String, var wx: Float, var y: Float, var vx: Float, var vy: Float, val p: Float, val c: List<String>?, var life: Float, val max: Float, val s: Float, var rot: Float = 0f, val vr: Float = 0f, val col: String = "")
        private val items = ArrayList<It>(); private val clouds = ArrayList<FloatArray>(); private val stars = ArrayList<FloatArray>(); private var nx = Float.MAX_VALUE
        private val R = { kotlin.random.Random.nextFloat() }
        private val BF = listOf(listOf("#ff7eb6", "#ffc1dc"), listOf("#ffd23a", "#fff0a8"), listOf("#6fb8ff", "#c8e6ff"), listOf("#ff9a4a", "#ffd2a8"), listOf("#b98cff", "#e2d2ff"))
        private var spawnAcc = 0f
        fun size(w: Float, h: Float) { if (W == w && H == h) return; W = w; H = h; clouds.clear(); repeat(4) { clouds.add(floatArrayOf(R() * W * 1.4f - W * .2f, H * (.05f + R() * .14f), .7f + R() * .6f, 4 + R() * 5)) }; stars.clear(); repeat(40) { stars.add(floatArrayOf(R(), H * (.03f + R() * .22f), R() * 6.3f, .6f + R() * .9f)) } }
        private fun spawn(x0: Float) {
            val wx = x0 + R() * W; fun n(k: String) = items.count { it.k == k }
            if (wx >= nx) { if (n("fly") < 12) items.add(It("fly", wx, H * (.35f + R() * .55f), (R() - .5f) * 10, (R() - .5f) * 8, R() * 6.3f, null, 0f, 5 + R() * 5, 1f)); return }
            val r = R()
            if (r < .38f && n("bf") < 3) { val left = R() < .5f; items.add(It("bf", x0 + (if (left) -12f else W + 12), H * (.35f + R() * .45f), (if (left) 1 else -1) * (14 + R() * 14), 0f, R() * 6.3f, BF[(R() * BF.size).toInt().coerceAtMost(4)], 0f, 14f, .8f + R() * .5f)) }
            else if (r < .7f && n("sp") < 6) items.add(It("sp", wx, H * (.08f + R() * .6f), 0f, 0f, 0f, null, 0f, 1.1f + R() * .6f, 3 + R() * 4))
            else if (n("pe") < 4) items.add(It("pe", wx, -6f, 6 + R() * 8, 10 + R() * 8, 0f, null, 0f, 30f, 1f, R() * 6.3f, (R() - .5f) * 3, if (R() < .5f) "#ffb3cf" else "#fff3f7"))
        }
        fun draw(ctx: Ctx, r: RectF, now: Long, x0: Float, nightX: Float = Float.MAX_VALUE) {
            val dt = if (last == 0L) .016f else min(.1f, (now - last) / 1000f); last = now; t += dt; nx = nightX
            spawnAcc += dt; if (spawnAcc > .7f) { spawnAcc = 0f; spawn(x0) }
            ctx.save(); ctx.translate(r.left, r.top)
            if (nx - x0 < W) for (st in stars) { val x = st[0] * W; if (x0 + x < nx) continue; ctx.save(); ctx.globalAlpha = .35f + .65f * abs(sin(t * 1.4f + st[2])); ctx.fillStyle = "#fffbe0"; ctx.beginPath(); ctx.arc(x, st[1], st[3], 0, 6.3f); ctx.fill(); ctx.restore() }
            for (c in clouds) { if (c[0] - x0 * .5f + x0 > nx - 30) continue; c[0] += c[3] * dt; var x = c[0] - x0 * .5f; if (x > W + 60) { c[0] -= W + 120 }; x = c[0] - x0 * .5f
                ctx.fillStyle = "rgba(255,255,255,.55)"; for ((dx, dy, rr) in listOf(Triple(0f, 0f, 13f), Triple(14f, -6f, 12f), Triple(27f, 0f, 11f), Triple(12f, 5f, 12f), Triple(-12f, 3f, 9f))) { ctx.beginPath(); ctx.arc(x + dx * c[2], c[1] + dy * c[2], rr * c[2], 0, 6.3f); ctx.fill() } }
            val it = items.iterator()
            while (it.hasNext()) { val i = it.next(); i.life += dt; if (i.life > i.max) { it.remove(); continue }
                i.wx += i.vx * dt; i.y += i.vy * dt; val x = i.wx - x0
                when (i.k) {
                    "bf" -> { val flap = .25f + .75f * abs(sin(t * 11 + i.p)); val s = 9 * i.s; val dir = if (i.vx > 0) 1f else -1f
                        ctx.save(); ctx.translate(x, i.y + sin(t * 2 + i.p) * 6); ctx.scale(dir, 1f); ctx.rotate(sin(t * 3 + i.p) * .15f)
                        for (side in listOf(-1f, 1f)) { ctx.save(); ctx.scale(1f, side); ctx.scale(1f, flap); ctx.fillStyle = i.c!![0]; ctx.beginPath(); ctx.ellipse(-s * .2f, -s * .85f, s * .75f, s * .95f, -.5, 0, 6.3f); ctx.fill(); ctx.fillStyle = i.c[1]; ctx.beginPath(); ctx.ellipse(-s * .55f, -s * .45f, s * .5f, s * .55f, -.9, 0, 6.3f); ctx.fill(); ctx.restore() }
                        ctx.fillStyle = "#4a2a3a"; ctx.beginPath(); ctx.ellipse(0, 0, s * .95f, s * .2f, 0, 0, 6.3f); ctx.fill(); ctx.restore() }
                    "sp" -> { val k = i.life / i.max; val a = sin(k * PI.toFloat()); ctx.save(); ctx.globalAlpha = a; ctx.translate(x, i.y); ctx.rotate(t); ctx.fillStyle = "#fff"; ctx.beginPath(); for (q in 0 until 8) { val l = if (q % 2 == 1) i.s * .25f else i.s; val w = q / 8f * TAU; ctx.lineTo(cos(w) * l, sin(w) * l) }; ctx.closePath(); ctx.fill(); ctx.restore() }
                    "fly" -> { i.vx += (R() - .5f) * 30 * dt; i.vy += (R() - .5f) * 30 * dt; i.vx *= .98f; i.vy *= .98f; val fade = min(1f, min(i.life / .6f, (i.max - i.life) / .6f))
                        val glow = fade * (.45f + .55f * max(0f, sin(t * 2.2f + i.p))); ctx.save(); ctx.globalAlpha = glow.coerceIn(0f, 1f)
                        val gr = ctx.createRadialGradient(x, i.y, 0, x, i.y, 9); gr.addColorStop(0, "rgba(240,255,150,1)"); gr.addColorStop(.3, "rgba(200,255,90,.55)"); gr.addColorStop(1, "rgba(200,255,90,0)"); ctx.fillStyle = gr; ctx.beginPath(); ctx.arc(x, i.y, 9, 0, 6.3f); ctx.fill(); ctx.restore() }
                    "pe" -> { i.rot += i.vr * dt; if (i.y > H + 10) { it.remove(); continue }; ctx.save(); ctx.translate(x, i.y); ctx.rotate(i.rot); ctx.fillStyle = i.col; ctx.beginPath(); ctx.ellipse(0, 0, 5, 2.5, 0, 0, 6.3f); ctx.fill(); ctx.restore() }
                }
            }
            ctx.restore()
        }
    }
}
