package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.graphics.Typeface
import com.alxmobileapps.flowerfever.game.Save
import org.json.JSONArray
import kotlin.math.*

/**
 * The level map (showMap of the current game): pages of 25 levels painted by MapArt, stacked from the top page reached
 * down to the first, level buttons with stars and titles, the "Play!" pin, the header (garden name, level range, close)
 * and the legend. Pages are painted once into pictures and only kept near the screen.
 */
class MapScreen(val save: Save, val levelsCount: Int, val sprites: Map<String, Bitmap>, private val gardens: JSONArray, private val density: Float) {
    var onPick: ((Int) -> Unit)? = null; var onClose: (() -> Unit)? = null
    /** loads the leaderboard (top players + this player if lower), calls back on the main thread; null = no connection */
    var loadBoard: ((((Pair<List<com.alxmobileapps.flowerfever.social.Social.BoardRow>, com.alxmobileapps.flowerfever.social.Social.BoardRow?>)?) -> Unit) -> Unit)? = null
    var sound: Sound? = null
    /** friends and players near your level, with a badge at their level (mapPlayers) */
    class Player(val p: String, val name: String, val lv: Int, val glv: Int, val at: Long, val friend: Boolean)
    var players: List<Player> = emptyList(); set(v) { field = v; badges = null }
    var isFriend: (String) -> Boolean = { false }
    var onVisitPlayer: ((Player) -> Unit)? = null; var onAddPlayer: ((Player) -> Unit)? = null; var onReportPlayer: ((Player) -> Unit)? = null; var onBlockPlayer: ((Player) -> Unit)? = null
    private class Badge(val pl: Player, val i: Int, val k: Int, val ahead: Boolean)
    private var badges: List<Badge>? = null
    private val badgeR = ArrayList<Pair<RectF, Player>>()
    private var card: Box? = null; private var cardT0 = 0L
    var W = 393f; var H = 851f
    private val scene = RectF(); private var pageH = 0f; private var top = 0; private var cur = 0
    var scroll = 0f; private var maxScroll = 0f; private var vel = 0f
    private val pics = HashMap<Int, Bitmap>()
    private val MAP_K = 1.35f; private val SEAM = 56f
    private val serif = Typeface.create(Typeface.SERIF, Typeface.BOLD)

    fun open(w: Float, h: Float, page0: Int? = null, focus: Int? = null) {
        W = w; H = h
        cur = min(save.unlocked - 1, levelsCount - 1)
        val last = (if (save.nightOpen()) 40 else 20) * 2 - 1   // gardensShown()*2-1
        top = min(last, cur / 25 + 1)
        // header ~ 58.7 + padding 8; legend ~ 33
        scene.set(10f, 8f + 58.7f, W - 10f, H - 8f - 36f)
        pageH = scene.height() * MAP_K
        maxScroll = max(0f, (top + 1) * pageH + FOOT - scene.height())
        val want = focus ?: if (page0 != null) (if (page0 == cur / 25) cur else page0 * 25 + 12) else cur
        scrollTo(min(want, cur))
    }
    private fun pageTop(pg: Int) = (top - pg) * pageH            // content y of a page (top page first)
    /** the first page is drawn 104 dp taller: room under Level 1 for the Play button, filled with the garden itself (no plain strip) */
    private val FOOT = 104f
    private fun ph(pg: Int) = if (pg == 0) pageH + FOOT else pageH
    private fun nodeAt(i: Int): Pair<Float, Float> { val pg = i / 25; val (nodes, _) = MapArt.mapPoints(pg); val p = nodes[i % 25]; return (p[0] / 100f * scene.width()) to (pageTop(pg) + p[1] / 100f * ph(pg)) }
    fun scrollTo(i: Int) { val (_, y) = nodeAt(i); scroll = (y - scene.height() * .55f).coerceIn(0f, maxScroll) }
    private fun pic(pg: Int): Bitmap? {
        pics[pg]?.let { return it }
        val pad = if (pg < top) SEAM else 0f
        val bw = (scene.width() * density).roundToInt(); val bh = ((ph(pg) + pad) * density).roundToInt()
        if (bw <= 0 || bh <= 0) return null
        val b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(b)); g.setTransform(density, 0f, 0f, density, 0f, pad * density)
        MapArt.drawMapScene(g, scene.width(), ph(pg), pg, pad, sprites)
        if (pad > 0) {   // mask: the extra strip fades in from transparent over 56px
            val c = Canvas(b); val p = android.graphics.Paint(); p.shader = android.graphics.LinearGradient(0f, 0f, 0f, pad * density, 0, 0xFF000000.toInt(), android.graphics.Shader.TileMode.CLAMP)
            p.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN); c.drawRect(0f, 0f, bw.toFloat(), pad * density, p)
        }
        pics[pg] = b; return b
    }

    fun fling(v: Float) { if (card == null) vel = v }
    private var boardList: Box? = null; private var boardScrollTo = -1
    fun drag(dy: Float) { vel = 0f; if (card != null) { boardList?.scrollBy(dy); return }; scroll = (scroll - dy).coerceIn(0f, maxScroll) }
    private var lastT = 0L
    fun draw(ctx: Ctx, t: Long) {
        val dt = if (lastT == 0L) 16f else min(100L, t - lastT).toFloat(); lastT = t
        if (abs(vel) > .01f) { scroll = (scroll - vel * dt).coerceIn(0f, maxScroll); vel *= .95f.pow(dt / 16f) }
        ctx.fillStyle = "rgb(251, 243, 228)"; ctx.fillRect(0, -200, W, H + 400)
        drawHeader(ctx)
        Css.box(ctx, scene.left, scene.top, scene.width(), scene.height(), 20f, null, "0 0 0 3px #fff,0 8px 20px rgba(60,40,20,.18)")
        ctx.save(); Css.roundRect(ctx, scene.left, scene.top, scene.width(), scene.height(), 20f); ctx.clip()
        ctx.translate(scene.left, scene.top - scroll)
        // the top page first, then down to page 0: each page's 56 dp fade strip is painted over the page above it (like the page order of the current game)
        val visTop = scroll - pageH; val visBot = scroll + scene.height() + pageH
        for (pg in top downTo 0) { val y = pageTop(pg); if (y + ph(pg) < visTop || y > visBot) { pics.remove(pg)?.recycle(); continue }
            val pad = if (pg < top) SEAM else 0f; pic(pg)?.let { ctx.drawImage(it, 0, y - pad, scene.width(), ph(pg) + pad) } }
        // garden gates and level buttons
        for (pg in 0..top) { val y = pageTop(pg); if (y + pageH < scroll - 60 || y > scroll + scene.height() + 60) continue
            if (pg % 2 == 0 && pg > 0) drawGate(ctx, scene.width() / 2, y + pageH + 17f - 17f, gardens.getJSONArray(pg / 2).getString(0))
            for (j in 0 until 25) { val i = pg * 25 + j; if (i >= levelsCount) break; if (i != cur) drawNode(ctx, i, t) } }
        if (cur / 25 <= top) drawNode(ctx, cur, t)
        drawBadges(ctx, t)
        win?.let { drawHop(ctx, it, t) }
        ctx.restore()
        win?.let { drawZoom(ctx, it, t) }
        // "Play N" when the current level is off screen
        val (_, cy) = nodeAt(cur); val sy = cy - scroll
        if ((sy < 0 || sy > scene.height()) && win == null) { val f = Css.Font(Css.NUNITO, 15f, 800); val label = "Play ${cur + 1}"; val w = Css.measure(label, f) + 36f; val h = 35f
            jump.set(scene.centerX() - w / 2, scene.bottom - 12f - h, scene.centerX() + w / 2, scene.bottom - 12f)
            Css.box(ctx, jump.left, jump.top, w, h, 999f, "linear-gradient(#ff7fb4,#e8467e)", "0 4px 10px rgba(0,0,0,.22)"); Css.text(ctx, label, jump.centerX(), jump.top, h, f, "#fff", "center") } else jump.setEmpty()
        drawLegend(ctx)
        win?.let { drawWinBar(ctx, it, t) }
        card?.let { c -> ctx.fillStyle = "rgba(40,20,30,.45)"; ctx.fillRect(scene.left, scene.top, scene.width(), scene.height()); c.draw(ctx, t) }
    }
    private val SIL = listOf(Css.Shape("M7.7 8.6a4.3 4.3 0 1 0 8.6 0a4.3 4.3 0 1 0 -8.6 0z", fill = "#8b8b8b"), Css.Shape("M3.6 22c.3-5 3.9-8 8.4-8s8.1 3 8.4 8z", fill = "#8b8b8b"))
    private fun layoutBadges(): List<Badge> {
        val shownHi = min(levelsCount - 1, (top + 1) * 25 - 1); val per = HashMap<Int, Int>(); val out = ArrayList<Badge>()
        for (pl in players) { var i = (pl.lv - 1).coerceIn(0, levelsCount - 1); var ahead = false
            if (i > shownHi) { i = shownHi; ahead = true }
            val k = (per[i] ?: 0) + 1; per[i] = k; if (k > 3) continue; out.add(Badge(pl, i, k - 1, ahead)) }
        return out
    }
    private fun drawBadges(ctx: Ctx, t: Long) {
        if (players.isEmpty()) { badgeR.clear(); return }
        val bs = badges ?: layoutBadges().also { badges = it }; badgeR.clear()
        for (b in bs) { val (x, y0) = nodeAt(b.i); val y = y0 - NODE_SIZE * .06f; val pg = b.i / 25; val topPct = MapArt.mapPoints(pg).first[b.i % 25][1]
            // a tidy row with a small gap (no overlapping circles), centred on the level; under the current level it clears the big ring
            val n = bs.count { it.i == b.i }; val dn = topPct < 12 || b.i == cur
            val cx = x + (b.k - (n - 1) / 2f) * 25f; val cy = y + (if (b.i == cur) 64f else if (dn) 50f else -46f)
            if (cy - scroll < -30 || cy - scroll > scene.height() + 30) continue
            val fr = b.pl.friend || isFriend(b.pl.p)
            Css.box(ctx, cx - 13f, cy - 13f, 26f, 26f, 13f, if (fr) "radial-gradient(circle at 35% 30%,#fff,#ffd3e4 65%,#ff9cc1)" else "radial-gradient(circle at 35% 30%,#f1ebff,#b8a3ee 60%,#8a6cd8)", "0 2px 6px rgba(0,0,0,.35)", 2f, if (fr) "#ff5c9a" else "#fff")
            ctx.save(); Css.roundRect(ctx, cx - 11f, cy - 11f, 22f, 22f, 11f); ctx.clip(); Css.icon(ctx, SIL, cx - 10.1f, cy - 11f + 22f * .14f, 20.2f, 20.2f, 24f, 24f); ctx.restore()
            if (System.currentTimeMillis() - b.pl.at < 600000) Css.box(ctx, cx + 13f + 2f - 9f, cy + 13f + 2f - 9f, 9f, 9f, 4.5f, "#2ecc5f", null, 2f, "#fff")
            if (b.ahead) { val f = Css.Font(Css.NUNITO, 11f, 700); val txt = "↑${b.pl.lv}"; val w = Css.measure(txt, f) + 10f; Css.box(ctx, cx - w / 2, cy + 15f, w, 16f, 9f, "#fff", "0 1px 3px rgba(0,0,0,.25)"); Css.text(ctx, txt, cx, cy + 15f, 16f, f, "#6b2147", "center") }
            badgeR.add(RectF(cx - 15f + scene.left, cy - 15f + scene.top - scroll, cx + 15f + scene.left, cy + 15f + scene.top - scroll) to b.pl) }
    }
    private fun seenTxt(at: Long): String { if (at <= 0) return ""; val m = (System.currentTimeMillis() - at) / 60000.0
        return if (m < 10) " · 🟢 Playing now" else if (m < 60) " · played ${max(1, Math.round(m).toInt())} min ago" else if (m < 1440) " · played ${Math.round(m / 60)} h ago" else if (m < 2880) " · played yesterday" else "" }
    /** Leaderboard: gold, silver and bronze levels (1st, 2nd, 3rd in a level's Top 3), ranked like the Olympics, and max level */
    private fun boardCard(d: Pair<List<com.alxmobileapps.flowerfever.social.Social.BoardRow>, com.alxmobileapps.flowerfever.social.Social.BoardRow?>?, offline: Boolean = false) {
        boardList = null
        val ink = "#5a2e44"; val soft = "#8a5e6e"; val cw = min(360f, scene.width() - 24f)
        val nameW = cw - 28f - 16f - 26f - 3 * 38f - 50f - 5 * 4f
        /** a long name gets smaller letters (down to 12), past that it ends in "…" — names never wrap */
        fun fit(n: String, room: Float = nameW): Pair<String, Float> { val nameW = room; val w = Css.measure(n, Css.Font(Css.BALOO, 16f, 800)); if (w <= nameW) return n to 16f
            val fs = max(12f, 16f * nameW / w); var t = n
            while (t.length > 1 && Css.measure(if (t == n) t else "$t…", Css.Font(Css.BALOO, fs, 800)) > nameW) t = t.dropLast(1)
            return (if (t == n) t else t.trimEnd() + "…") to fs }
        val c = Box { maxW = 360f; bg = "#fff8f1"; radius = 24f; p(18f, 14f, 12f, 14f); shadow = "0 10px 30px rgba(0,0,0,.3)"; align = "center"
            txt("🏆 Leaderboard") { font = Css.Font(Css.BALOO, 24f, 800); color = "#6b2147"; lineH = 28f; textAlign = "center" }
            txt("Players at Level 100 and up · Medals = 1st, 2nd, 3rd places in level Top 3") { font = Css.Font(Css.NUNITO, 13f, 700); color = soft; lineH = 17f; textAlign = "center"; m(2f, 0f, 10f, 0f) }
            fun Box.row(rank: String, name: String, g: String, sv: String, b: String, lv: String, head: Boolean = false, me: Boolean = false, p: String = "") = box { row = true;
                // tapping another player's row (the whole row, so it is easy to hit) opens their garden
                if (!head && !me && p.isNotEmpty()) onTap = { card = null; onVisitPlayer?.invoke(Player(p, name, 0, 0, 0L, isFriend(p))) }; align = "center"; self = "stretch"; gap = 4f
                p(7f, 8f, 7f, 8f); m(0f, 0f, 5f, 0f); radius = 12f; if (me) bg = "#fde3ee" else if (!head) bg = "#fff"
                val f = Css.Font(if (head) Css.NUNITO else Css.BALOO, if (head) 13f else 17f, 800); val col = if (head) soft else ink
                txt(rank) { font = f; color = col; lineH = 20f; width = 26f; textAlign = "center" }
                val link = !head && !me && p.isNotEmpty(); val (nm, fs) = if (head) name to 13f else fit(name, if (link) nameW - 16f else nameW)
                txt(if (!head && !me && p.isNotEmpty()) "$nm ›" else nm) { font = Css.Font(if (head) Css.NUNITO else Css.BALOO, fs, 800); color = if (!head && !me && p.isNotEmpty()) "#c2185b" else col; lineH = 20f; grow = 1f; minW = 0f }
                for (v in listOf(g, sv, b)) txt(v) { font = if (head) Css.Font(Css.NUNITO, 18f, 800) else f; color = col; lineH = 20f; width = 38f; textAlign = "center" }
                txt(lv) { font = f; color = col; lineH = 20f; width = 50f; textAlign = "center" } }
            when {
                d == null -> txt("Loading…") { font = Css.Font(Css.NUNITO, 16f, 800); color = soft; lineH = 22f; m(16f, 0f, 16f, 0f) }
                offline -> txt("No connection. Try again later.") { font = Css.Font(Css.NUNITO, 16f, 800); color = soft; lineH = 22f; textAlign = "center"; m(16f, 0f, 16f, 0f) }
                else -> { val mine = save.s.optString("pid")
                    if (d.first.isEmpty()) txt("No players at Level 100 yet. Be the first!") { font = Css.Font(Css.NUNITO, 16f, 800); color = soft; lineH = 22f; textAlign = "center"; m(16f, 0f, 16f, 0f) }
                    else { row("#", "Player", "🥇", "🥈", "🥉", "Max Lv", head = true)
                        // everyone at Level 100 and up: the list scrolls (MapScreen.drag moves it while this card is open)
                        val list = box { self = "stretch"; maxH = max(160f, scene.height() * .5f)
                            for (r in d.first) row("${r.rank}", r.n, "${r.g}", "${r.s}", "${r.b}", if (r.lv > 0) "${r.lv}" else "–", me = r.p == mine, p = r.p) }
                        boardList = list
                        if (d.second == null) d.first.indexOfFirst { it.p == mine }.takeIf { it > 4 }?.let { boardScrollTo = it } }
                    d.second?.let { r -> txt("Reach Level 100 to join the Leaderboard") { font = Css.Font(Css.NUNITO, 14f, 800); color = "#c2185b"; lineH = 18f; textAlign = "center"; m(8f, 0f, 0f, 0f) }
                        txt("You are at Level ${r.lv}") { font = Css.Font(Css.NUNITO, 13f, 700); color = soft; lineH = 17f; textAlign = "center"; m(2f, 0f, 0f, 0f) } } }
            }
            add(Cards.btn("Close", "alt") { card = null }.also { it.self = "stretch"; it.m(12f, 0f, 0f, 0f) })
        }
        c.width = cw; val (_, h) = c.measure(cw); c.place(scene.centerX() - cw / 2, scene.centerY() - h / 2, cw, h); card = c
        // open with this player's own row in view
        boardList?.let { l -> if (boardScrollTo > 0 && l.kids.size > boardScrollTo) { l.scrollBy(-(l.kids[boardScrollTo].frame.top - l.frame.top - l.frame.height() / 2)) }; boardScrollTo = -1 }
    }
    private fun playerCard(pl: Player, reported: Boolean = false) {
        val fr = isFriend(pl.p); val name = if (fr) pl.name else pl.name.trim().split(Regex("\\s+")).firstOrNull() ?: ""
        val c = Box { maxW = 340f; bg = "#fff8f1"; radius = 24f; p(18f, 18f, 12f, 18f); shadow = "0 10px 30px rgba(0,0,0,.3)"; align = "center"
            if (reported) { txt("Thank you") { font = Css.Font(Css.BALOO, 22.4f, 800); color = "#6b2147"; lineH = 26f; m(6f, 0f, 2f, 0f) }; txt("We'll look at this player. You won't see them again.") { font = Css.Font(Css.NUNITO, 16f, 900); color = "#7a5566"; lineH = 21f; textAlign = "center"; m(4f, 0f, 10f, 0f) }
                add(Cards.btn("OK") { card = null }.also { it.self = "stretch" }); return@Box }
            box { width = 62f; height = 62f; radius = 31f; bg = if (fr) "#e0457b" else "#8a6cd8"; border = 4f; borderColor = "#fff"; shadow = "0 2px 8px rgba(0,0,0,.25)"; text = (name.ifEmpty { "?" }).take(1).uppercase(); font = Css.Font(Css.NUNITO, 30f, 900); color = "#fff"; lineH = 54f; textAlign = "center" }
            txt(name) { font = Css.Font(Css.BALOO, 22.4f, 800); color = "#6b2147"; lineH = 26f; textAlign = "center"; m(6f, 0f, 2f, 0f) }
            txt("Level ${pl.lv} · Garden Lv ${max(1, pl.glv)}${seenTxt(pl.at)}") { font = Css.Font(Css.NUNITO, 16f, 900); color = "#7a5566"; lineH = 21f; textAlign = "center"; m(4f, 0f, 10f, 0f) }
            box { gap = 10f; self = "stretch"
                add(Cards.btn("🌷 Visit garden") { card = null; onVisitPlayer?.invoke(pl) })
                if (!fr) add(Cards.btn("➕ Add friend", "alt") { onAddPlayer?.invoke(pl); playerCard(pl) })
                add(Cards.btn("Close", "alt") { card = null }) }
            if (!fr) box { row = true; justify = "center"; gap = 4f; m(10f, 0f, 0f, 0f)
                txt("🚩 Report") { font = Css.Font(Css.NUNITO, 13f, 800); color = "#7a3a55"; lineH = 15.6f; bg = "#fde3ee"; radius = 999f; p(3f, 10f, 3f, 10f); onTap = { onReportPlayer?.invoke(pl); players = players.filter { it.p != pl.p }; playerCard(pl, true) } }
                txt("·") { font = Css.Font(Css.NUNITO, 14f, 700); color = "#7a5566"; lineH = 20f }
                txt("🚫 Block") { font = Css.Font(Css.NUNITO, 13f, 800); color = "#7a3a55"; lineH = 15.6f; bg = "#fde3ee"; radius = 999f; p(3f, 10f, 3f, 10f); onTap = { onBlockPlayer?.invoke(pl); players = players.filter { it.p != pl.p }; card = null } } }
        }
        val cw = min(340f, scene.width() - 32f); c.width = cw; val (_, h) = c.measure(cw); c.place(scene.centerX() - cw / 2, scene.centerY() - h / 2, cw, h); card = c
    }
    private val jump = RectF(); private val closeR = RectF(); private val boardR = RectF()
    private fun drawHeader(ctx: Ctx) {
        val mid = scroll + scene.height() / 2; val k = (top - floor(mid / pageH).toInt()).coerceIn(0, top); val g = k / 2; val from = k * 25
        val x0 = 12f
        closeR.set(W - 12f - 40f, 14.3f, W - 12f, 54.3f)
        Css.box(ctx, closeR.left, closeR.top, 40f, 40f, 20f, "#fff", "0 3px 0 #e8d8bf,0 6px 12px rgba(0,0,0,.12)"); Css.text(ctx, "✕", closeR.centerX(), closeR.top + 11f, 18f, Css.Font(Css.NUNITO, 18f, 800), "#6b5240", "center")
        // right, next to ✕: the "🏆 Leaderboard" button
        var rightEdge = closeR.left
        if (loadBoard != null) { val bf = Css.Font(Css.BALOO, 16f, 800); val bw = Css.measure("🏆 Leaderboard", bf) + 26f
            boardR.set(closeR.left - 10f - bw, 16.3f, closeR.left - 10f, 52.3f); rightEdge = boardR.left
            Css.box(ctx, boardR.left, boardR.top, bw, 36f, 18f, "linear-gradient(180deg,#ffe891,#e3b22b)", "0 3px 0 #c9971c,0 5px 10px rgba(0,0,0,.12)")
            Css.text(ctx, "🏆 Leaderboard", boardR.centerX(), boardR.top + 9f, 17f, bf, "#6b3a10", "center") } else boardR.setEmpty()
        // left: the garden name (small serif), and under it the "Levels 1–25" chip
        val name = gardens.getJSONArray(g).getString(0); val maxW = rightEdge - 10f - x0
        var fs = 18f; ctx.font(serif, fs); while (fs > 12 && ctx.measureText(name) > maxW) { fs -= 1f; ctx.font(serif, fs) }
        ctx.textAlign = "left"; ctx.textBaseline = "alphabetic"; ctx.fillStyle = "#5a4636"; ctx.fillText(name, x0, 6f + fs)
        val chip = "Levels ${from + 1}–${min(levelsCount, from + 25)}"; val cf = Css.Font(Css.BALOO, 16f, 800); val cw = Css.measure(chip, cf) + 26f
        Css.box(ctx, x0, 29f, cw, 32f, 16f, "#fff", "0 3px 0 #e8d8bf"); Css.text(ctx, chip, x0 + cw / 2, 29f + 8f, 16f, cf, "#6b5240", "center")
    }
    private fun drawGate(ctx: Ctx, x: Float, y: Float, name: String) {
        val f = Css.Font(Css.NUNITO, 14f, 800); val w = Css.measure(name, f) + 32f; val h = 14f * 1.2f + 12f
        Css.box(ctx, x - w / 2, y - h / 2, w, h, 999f, "#fff8ec", "0 0 0 2.5px #f3b6cc,0 4px 10px rgba(60,40,20,.2)"); Css.text(ctx, name, x, y - h / 2 + 6f, 16.8f, f, "#7a3a52", "center")
    }
    private val NODE_SIZE get() = min(56f, max(40f, W * .122f))
    private val MAP_ICON = mapOf(
        "spr" to listOf(Css.Shape("M6 10h12a1.5 1.5 0 0 1 1.5 1.5v7a1.5 1.5 0 0 1-1.5 1.5h-12a1.5 1.5 0 0 1-1.5-1.5v-7a1.5 1.5 0 0 1 1.5-1.5z", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"), Css.Shape("M3.5 7.5h17v3h-17ZM12 7.5V20M12 7.5C9.5 3.5 6 4.5 7.8 7.5M12 7.5c2.5-4 6-3 4.2 0", stroke = "currentColor", width = 1.9f, cap = "round", join = "round")),
        "show" to listOf(Css.Shape("M8 4.5h8v4a4 4 0 0 1-8 0Z", stroke = "currentColor", width = 1.9f, cap = "round", join = "round"), Css.Shape("M8 6H5.2c0 2.6 1.3 4 3.2 4.3M16 6h2.8c0 2.6-1.3 4-3.2 4.3M12 12.5v3.5M8.5 19.5h7l-.8-3.5h-5.4Z", stroke = "currentColor", width = 1.9f, cap = "round", join = "round")))
    private fun drawNode(ctx: Ctx, i: Int, t: Long) {
        val (x, y) = nodeAt(i); val s = NODE_SIZE; val cls = if ((i + 1) % 25 == 0) "show" else if ((i + 1) % 5 == 0) "spr" else "lvl"
        val isCur = i == cur; val locked = i >= save.unlocked; val st = save.stars(i); val title = save.s.optJSONObject("title")?.optInt(i.toString(), 0) ?: 0
        val wa = win; val pre = wa != null && !wa.ready && i == wa.won + 1 && !wa.arrived
        val starK = if (wa != null && i == wa.won) wa.popK(t) else 1f; val stampK = if (wa != null && i == wa.won) wa.stampK(t) else 1f
        val arriveS = if (wa != null && i == wa.won + 1) wa.arriveScale(t) else 1f
        val (a, b, ic) = if (isCur) Triple("#fff59a", "#ffbf1f", "#c08f12") else when (cls) { "show" -> Triple("#ffe891", "#e3b22b", "#c08f12"); "spr" -> Triple("#ffc4d8", "#e8558a", "#c2346c"); else -> Triple("#ffc2d8", "#ee5b92", "#e8467e") }
        ctx.save(); ctx.translate(x, y - s * .06f)   // translate(-50%,-56%)
        if (isCur) ctx.scale(1.32f * arriveS, 1.32f * arriveS)
        if (locked) ctx.globalAlpha = .96f
        val r = s / 2
        Css.box(ctx, -r, -r, s, s, r, "linear-gradient(180deg,$a,$b)", if (isCur && pre) null else if (isCur) "0 0 0 4px #fff,0 0 0 8px #ff5f9e,0 6px 0 8px rgba(160,20,70,.25),0 0 30px 14px rgba(255,236,120,.95)" else "0 0 0 4px #fff6e4,0 5px 0 4px rgba(70,50,30,.22),0 10px 14px rgba(0,0,0,.18)")
        ctx.save(); ctx.beginPath(); ctx.arc(0, 0, r, 0, TAU); ctx.clip(); ctx.translate(-r + s * .38f, -r + s * .3f); ctx.fillStyle = ctx.rg(0, 0, s * .34f * 1.2f, 0 to "rgba(255,255,255,.533)", .35 to "rgba(255,255,255,.533)", 1 to "rgba(0,0,0,0)"); ctx.fillRect(-s, -s, 2 * s, 2 * s); ctx.restore()
        if (locked) { ctx.fillStyle = "rgba(128,128,128,.12)"; ctx.circle(0, 0, r); ctx.fill() }
        val fs = min(23f, max(17f, W * .05f)); val f = Css.Font(Css.BALOO, fs, 800); val by = -fs / 2 + 2f - (if (st > 0 && title > 0) 7f else 0f)
        if (cls == "lvl" && !isCur) Css.text(ctx, (i + 1).toString(), 0f, by, fs, f, "#fff", "center", null, 3f, "#b8235f", true)
        else Css.text(ctx, (i + 1).toString(), 0f, by, fs, f, if (isCur) "#5a3a00" else "rgb(36, 56, 74)", "center")
        if (cls != "lvl") { val bs = s * .44f; val bx = r + 7f - bs; val byy = -r - 7f
            Css.box(ctx, bx, byy, bs, bs, bs / 2, "#fff", "0 2px 4px rgba(0,0,0,.2)"); Css.icon(ctx, Cards.icon(MAP_ICON[cls]!!, ic), bx + bs * .14f, byy + bs * .14f, bs * .72f, bs * .72f, 24f, 24f) }
        if (st > 0 && starK > 0f) { val w = 13f * 1.0f * 3 + 2 + 10f + 2f; val h = 18f; val sy = r + 4f
            ctx.save(); ctx.translate(0f, sy + h / 2); ctx.globalAlpha = ctx.globalAlpha * starK.coerceIn(0f, 1f); ctx.scale(starK, starK); ctx.rotate(Math.toRadians(-40.0 * (1 - starK).coerceIn(0f, 1f)).toFloat()); ctx.translate(0f, -(sy + h / 2))
            Css.box(ctx, -w / 2, sy, w, h, 10f, "rgba(255,255,255,.95)", "0 2px 4px rgba(0,0,0,.2)")
            for (k in 0 until 3) { val on = k < st; val fsz = if (k == 1) 15f else 13f; val cx = -w / 2 + 5f + 6.5f + k * 14f
                Css.text(ctx, "★", cx, sy + 2f - (if (k == 1) 2f else 0f), fsz, Css.Font(Css.NUNITO, fsz, 900), if (on) "#ffc928" else "#d9cfd5", "center", null, if (on) .6f else 0f, "#b57d00") }
            ctx.restore() }
        if (st > 0 && title > 0 && stampK > 0f) { val tf = Css.Font("Pacifico", if (title == 2) 14f else 15f, 400); val lbl = listOf("", "Amazing", "Magnificent", "Phenomenal")[title]
            ctx.save(); ctx.translate(0f, -r + s * .58f + 8f); ctx.rotate(Math.toRadians(-4.0).toFloat()); if (stampK < 1f || stampK > 1f) { val k = 2.4f - 1.4f * stampK; ctx.scale(k, k); ctx.globalAlpha = ctx.globalAlpha * stampK.coerceIn(0f, 1f) }
            Css.text(ctx, lbl, 0f, -10f, 20f, tf, "#fff0fa", "center", "0 0 2px #fff,0 0 5px #ff3fae,1px 1px 0 #5a0718,-1px 1px 0 #5a0718,1px -1px 0 #5a0718,-1px -1px 0 #5a0718,0 2px 0 #5a0718,0 0 9px rgba(255,46,166,.7)", .5f, "#ff3fae", true); ctx.restore() }
        val pinK = if (wa != null && i == wa.won + 1) wa.pinK(t) else 1f
        if (isCur && pinK > 0f) { val pf = Css.Font(Css.BALOO, 13f, 800); val pw = Css.measure("Play!", pf) + 20f; val ph = 23f; val py = -r - 14f - ph + 10f * (1 - pinK); ctx.save(); ctx.globalAlpha = ctx.globalAlpha * pinK
            Css.box(ctx, -pw / 2, py, pw, ph, 12f, "linear-gradient(180deg,#ff8ab4,#e8467e)", "0 0 0 2px #fff,0 4px 8px rgba(160,20,70,.35)")
            ctx.fillStyle = "#e8467e"; ctx.beginPath(); ctx.moveTo(-6, py + ph); ctx.lineTo(6, py + ph); ctx.lineTo(0, py + ph + 6); ctx.closePath(); ctx.fill()
            Css.text(ctx, "Play!", 0f, py + 6f, 13f, pf, "#fff", "center"); ctx.restore() }
        ctx.restore()
    }
    private fun drawLegend(ctx: Ctx) {
        val f = Css.Font(Css.NUNITO, 13f, 700); val items = listOf("spr" to "Gift level", "show" to "Chapter finale 🎁")
        val widths = items.map { 24f + 6f + Css.measure(it.second, f) }; var x = W / 2 - (widths.sum() + 14f) / 2; val y = H - 8f - 26f + 10f
        items.forEachIndexed { i, (k, label) -> val (a, b) = if (k == "show") "#ffe891" to "#e3b22b" else "#ffc4d8" to "#e8558a"
            Css.box(ctx, x, y, 24f, 24f, 12f, "linear-gradient(180deg,$a,$b)", "0 0 0 2px #fff6e4"); Css.icon(ctx, Cards.icon(MAP_ICON[k]!!, "#fff"), x + 4.5f, y + 4.5f, 15f, 15f, 24f, 24f)
            Css.text(ctx, label, x + 30f, y, 24f, f, "#5a4636"); x += widths[i] + 14f }
    }
    fun tap(px: Float, py: Float) {
        card?.let { c -> if (!c.frame.contains(px, py)) { if (scene.contains(px, py)) card = null; return }; c.hit(px, py)?.onTap?.invoke(); return }
        // buttons drawn on top win over the player badges under them
        win?.let { wa -> if (!wa.ready) { if (skipR.contains(px, py)) wa.finish(); return }
            if (!playR.isEmpty && playR.contains(px, py)) { val nx = wa.won + 1; win = null; onPick?.invoke(nx); return } }
        if (closeR.contains(px, py)) { onClose?.invoke(); return }
        if (!boardR.isEmpty && boardR.contains(px, py)) { boardCard(null); loadBoard?.invoke { r -> boardCard(r ?: (emptyList<com.alxmobileapps.flowerfever.social.Social.BoardRow>() to null), r == null) }; return }
        if (!jump.isEmpty && jump.contains(px, py)) { scrollTo(cur); return }
        if (win == null || win?.ready == true) for ((r, pl) in badgeR.reversed()) if (r.contains(px, py)) { playerCard(pl); return }
        if (!scene.contains(px, py)) return
        val cx = px - scene.left; val cy = py - scene.top + scroll; val s = NODE_SIZE
        for (i in (0..min(levelsCount - 1, (top + 1) * 25 - 1)).reversed()) { val (x, y) = nodeAt(i); if (hypot(cx - x, cy - (y - s * .06f)) < s * .6f) { if (i < save.unlocked) onPick?.invoke(i); return } }
    }

    // ---------- after a win (mapWinAnim): a close-up of the level, the stars slam in, the title, it flies into the level, the pin hops on ----------
    inner class WinAnim(val won: Int, val stars: Int, val title: Int) {
        var t0 = 0L; var ready = false; var arrived = false; var readyAt = 0L
        val hasNext = won + 1 < levelsCount
        val starAt = LongArray(3) { 550L + it * 450L }
        val titleAt = if (title > 0) 550L + 3 * 450L + 200L else -1L
        val outAt = if (title > 0) titleAt + 1300L else 550L + 3 * 450L + 500L
        val popAt = outAt + 560L; val hopAt = popAt + 450L
        val parts = ArrayList<FloatArray>()   // x, y, dx, dy, born, kind(0 square,1 star), color index
        private val fired = BooleanArray(5)
        var scrollFrom = 0f; var scrollEnd = 0f
        fun el(t: Long) = if (t0 == 0L) 0L else t - t0
        fun popK(t: Long): Float { if (ready) return 1f; val e = el(t) - popAt; return if (e < 0) 0f else if (e >= 450) 1f else bez(.3f, 1.8f, .5f, 1f, e / 450f) }
        fun stampK(t: Long): Float { if (ready) return 1f; val e = el(t) - popAt; return if (e < 0) 0f else if (e >= 600) 1f else bez(.3f, 1.6f, .5f, 1f, e / 600f) }
        fun pinK(t: Long): Float { if (ready && readyAt > 0 && !arrived) return 1f; if (!hasNext) return 1f; val e = el(t) - (hopAt + 560L); if (ready && e < 0) return 1f; return if (e < 0) 0f else (e / 800f).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) } }
        fun arriveScale(t: Long): Float { if (!hasNext) return 1f; val e = el(t) - (hopAt + 560L); if (e < 0 || e > 800 || (ready && !arrived)) return 1f; val k = bez(.3f, 1.6f, .5f, 1f, e / 800f); return if (k < .6f) .8f + (1.18f - .8f) * k / .6f else 1.18f - .18f * ((k - .6f) / .4f) }
        fun finish() { ready = true; parts.clear(); if (hasNext) this@MapScreen.scrollTo(won + 1) }
        fun step(t: Long) {
            if (t0 == 0L) t0 = t
            val e = el(t)
            for (k in 0 until 3) if (!fired[k] && e >= starAt[k]) { fired[k] = true; if (k < stars) { burst(k, 9, true, t); sound?.sfx("create"); sound?.haptic("swap") } }
            if (titleAt > 0 && !fired[3] && e >= titleAt) { fired[3] = true; burst(3, 28, false, t); sound?.sfx("create"); sound?.haptic("swap") }
            if (!fired[4] && e >= hopAt) { fired[4] = true; if (!hasNext) finish() else { scrollFrom = scroll; val (_, y) = nodeAt(won + 1); scrollEnd = (y - scene.height() * .55f).coerceIn(0f, maxScroll) } }
            if (fired[4] && hasNext && !ready) { val k = ((e - hopAt) / 450f).coerceIn(0f, 1f); scroll = scrollFrom + (scrollEnd - scrollFrom) * ease(k) }
            if (hasNext && e >= hopAt + 560L) arrived = true
            if (hasNext && e >= hopAt + 1300L && !ready) { ready = true; readyAt = t }
            if (ready && readyAt == 0L) readyAt = t
            parts.removeAll { t - it[4] > 900 }
        }
        // zoom content positions (scene space), as laid out by the current game
        fun starC(k: Int): Pair<Float, Float> { val w = floatArrayOf(64.8f, 81.5f, 64.8f); var x = scene.width() / 2 - 223.1f / 2; for (j in 0 until k) x += w[j] + 6f; val top = scene.height() / 2 - zoomH() / 2
            return (x + w[k] / 2) to (top + if (k == 1) -14f + 39f else 16f + 31f) }
        fun zoomH() = if (title > 0) 286.5f else 210f
        fun discC() = (scene.width() / 2) to (scene.height() / 2 - zoomH() / 2 + 64f + 73f)
        fun titleC() = (scene.width() / 2) to (scene.height() / 2 - zoomH() / 2 + 224f + 31.25f)
        private fun burst(k: Int, n: Int, star: Boolean, t: Long) {
            val (cx, cy) = if (k < 3) starC(k) else titleC()
            repeat(n) { j -> val a = kotlin.random.Random.nextFloat() * 6.283f; val v = 60f + kotlin.random.Random.nextFloat() * (if (star) 70f else 150f)
                parts.add(floatArrayOf(cx, cy, cos(a) * v, sin(a) * v, t.toFloat(), if (star) 1f else 0f, (j % 5).toFloat())) }
        }
    }
    private fun bez(x1: Float, y1: Float, x2: Float, y2: Float, x: Float): Float { var lo = 0f; var hi = 1f; var u = x; repeat(24) { val bx = 3 * (1 - u) * (1 - u) * u * x1 + 3 * (1 - u) * u * u * x2 + u * u * u; if (bx < x) lo = u else hi = u; u = (lo + hi) / 2 }; return 3 * (1 - u) * (1 - u) * u * y1 + 3 * (1 - u) * u * u * y2 + u * u * u }
    private fun ease(k: Float) = bez(.42f, 0f, .58f, 1f, k)
    var win: WinAnim? = null; private set
    private val skipR = RectF(); private val playR = RectF()
    /** opens the map on the level just won and plays the close-up (mapAfterWin) */
    fun playWin(won: Int) { val title = save.s.optJSONObject("title")?.optInt(won.toString(), 0) ?: 0; win = WinAnim(won, save.stars(won), title); scrollTo(won) }
    private val PARTC = arrayOf("#ff5c9a", "#ffd23a", "#6fd3ff", "#8ee07a", "#b98cff")
    private fun drawZoom(ctx: Ctx, wa: WinAnim, t: Long) {
        wa.step(t); if (wa.ready) return
        val e = wa.el(t); if (e >= wa.popAt) return
        ctx.save(); Css.roundRect(ctx, scene.left, scene.top, scene.width(), scene.height(), 20f); ctx.clip(); ctx.translate(scene.left, scene.top)
        val fadeIn = (e / 350f).coerceIn(0f, 1f); val outK = if (e >= wa.outAt) ((e - wa.outAt) / 500f).coerceIn(0f, 1f) else 0f
        ctx.globalAlpha = fadeIn * (1 - outK)
        val (dx, dy) = wa.discC()
        ctx.fillStyle = ctx.rg2(scene.width() / 2, scene.height() * .45f, scene.width() / 2, scene.height() * .45f, hypot(scene.width() / 2, scene.height() * .55f), 0 to "rgba(255,240,250,.35)", 1 to "rgba(60,10,40,.62)"); ctx.fillRect(0, 0, scene.width(), scene.height())
        // the content: scale-in, then a flight into the level button
        val inK = bez(.3f, 1.5f, .5f, 1f, (e / 500f).coerceIn(0f, 1f)); var sc = .3f + .7f * inK; var alpha = (e / 500f).coerceIn(0f, 1f).let { min(1f, it * 1.6f) }
        var tx = 0f; var ty = 0f
        if (e >= wa.outAt) { val k = bez(.5f, 0f, .6f, 1f, ((e - wa.outAt) / 550f).coerceIn(0f, 1f)); val (nx, ny) = nodeAt(wa.won); val s = NODE_SIZE
            tx = (nx - (dx)) * k; ty = (ny - s * .06f - scroll - dy) * k; sc = 1f - .7f * k; alpha = 1 - k }
        ctx.globalAlpha = alpha
        ctx.save(); ctx.translate(scene.width() / 2 + tx, scene.height() / 2 + ty); ctx.scale(sc, sc); ctx.translate(-scene.width() / 2, -scene.height() / 2)
        // disc
        Css.box(ctx, dx - 73f, dy - 73f, 146f, 146f, 73f, null, "0 0 0 6px #ffd0e1,0 12px 30px rgba(0,0,0,.35)")
        ctx.fillStyle = "#fff"; ctx.circle(dx, dy, 73f); ctx.fill()
        ctx.fillStyle = ctx.rg(dx - 66f + 132f * .35f, dy - 66f + 132f * .3f, hypot(132f * .65f, 132f * .7f), 0 to "#ffb3d0", .6 to "#f05c95", 1 to "#c22f6c"); ctx.circle(dx, dy, 66f); ctx.fill()
        Css.text(ctx, "${wa.won + 1}", dx, dy - 29f, 58f, Css.Font(Css.NUNITO, 58f, 900), "#fff", "center", "0 3px 0 #a3265a")
        // stars
        for (k in 0 until 3) { val inAt = wa.starAt[k]; if (e < inAt) continue; val on = k < wa.stars; val fs = if (k == 1) 78f else 62f; val (cx, cy) = wa.starC(k)
            ctx.save(); ctx.translate(cx, cy)
            if (on) { val q = bez(.3f, 1.7f, .5f, 1f, ((e - inAt) / 500f).coerceIn(0f, 1f)); val s = 3.2f - 2.2f * q; ctx.scale(s, s); ctx.rotate(Math.toRadians((if (k == 1) 50.0 else -50.0) * (1 - q)).toFloat()); ctx.globalAlpha = alpha * ((e - inAt) / 500f).coerceIn(0f, 1f).let { min(1f, it * 3f) } }
            star3d(ctx, fs * .58f, on)
            ctx.restore() }
        // the title
        if (wa.titleAt > 0 && e >= wa.titleAt) { val lbl = listOf("", "Amazing", "Magnificent", "Phenomenal")[wa.title] + "!"; val (cx, cy) = wa.titleC(); val q = e - wa.titleAt
            val k = bez(.3f, 1.6f, .5f, 1f, (q / 700f).coerceIn(0f, 1f)); val s = 3f - 2f * k
            var rot = -5f; var sx = 0f
            if (q in 450..950) { val u = (q - 450) / 500f; val w = if (u < .25f) u / .25f else if (u < .75f) 1 - (u - .25f) / .25f else -1 + (u - .75f) / .25f
                rot = -5f - 3f * (if (u < .5f) w.coerceAtLeast(0f) else 0f) + (if (u >= .5f) 3f * (-w).coerceAtLeast(0f) else 0f); sx = (if (u < .5f) -6f else 6f) * abs(w) }
            ctx.save(); ctx.translate(cx + sx, cy); ctx.rotate(Math.toRadians(rot.toDouble()).toFloat()); ctx.scale(s, s); ctx.globalAlpha = alpha * (q / 700f).coerceIn(0f, 1f).let { min(1f, it * 3f) }
            val f = Css.Font("Pacifico", 50f, 400)
            if (wa.title == 3) { Css.text(ctx, lbl, 0f, -31.25f, 62.5f, f, "rgba(0,0,0,0)", "center", "0 0 22px rgba(255,90,180,.95),0 5px 0 #b51d6e", 2f, "#fff", true)
                val w = Css.measure(lbl, f); val g = ctx.createLinearGradient(-w / 2, 0, w / 2, 0); listOf("#ff5c5c", "#ffb13b", "#ffe94a", "#5fd36b", "#4fb6ff", "#b07cff").forEachIndexed { j, c -> g.addColorStop(j / 5f, c) }
                ctx.font(Css.face("Pacifico", 400), 50f); ctx.textAlign = "center"; ctx.textBaseline = "alphabetic"; ctx.fillStyle = g; ctx.fillText(lbl, 0f, Css.baseline(f, -31.25f, 62.5f)) }
            else Css.text(ctx, lbl, 0f, -31.25f, 62.5f, f, "#fff", "center", "0 0 22px rgba(255,90,180,.95),0 5px 0 #b51d6e", 2f, "#ff3fae", true)
            ctx.restore() }
        ctx.restore()
        // burst pieces
        ctx.globalAlpha = 1f
        for (p in wa.parts) { val q = ((t - p[4]) / 850f).coerceIn(0f, 1f); val k = bez(.2f, .7f, .4f, 1f, q); val x = p[0] + p[2] * k + tx; val y = p[1] + p[3] * k + ty; val s = 1 - .6f * k
            ctx.save(); ctx.translate(x, y); ctx.rotate(Math.toRadians(220.0 * k).toFloat()); ctx.scale(s, s); ctx.globalAlpha = 1 - k
            if (p[5] > 0f) Css.text(ctx, "★", 0f, -11f, 22f, Css.Font(Css.NUNITO, 22f, 900), "#ffc928", "center")
            else { Css.roundRect(ctx, -5f, -5f, 10f, 10f, 3f); ctx.fillStyle = PARTC[p[6].toInt()]; ctx.fill() }
            ctx.restore() }
        ctx.restore()
    }
    private val PIN = listOf(Css.Shape("M20 51C20 51 3 31 3 19a17 17 0 0 1 34 0c0 12-17 32-17 32z", fill = "#e8467e", stroke = "#fff", width = 3f),
        Css.Shape("M12.5 19a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0z", fill = "#fff"), Css.Shape("M16.4 19a3.6 3.6 0 1 0 7.2 0a3.6 3.6 0 1 0 -7.2 0z", fill = "#ffd23a"))
    private fun drawHop(ctx: Ctx, wa: WinAnim, t: Long) {
        if (wa.ready) return
        val e = wa.el(t); val s = NODE_SIZE
        val (ax, ay) = nodeAt(wa.won); var x = ax; var y = ay - s * .06f; var jy = 0f; var js = 1f; var alpha = 1f
        if (wa.hasNext && e >= wa.hopAt) { val (bx, by) = nodeAt(wa.won + 1); val q = ((e - wa.hopAt) / 460f).coerceIn(0f, 1f); val k = bez(.4f, 0f, .2f, 1f, q)
            x = ax + (bx - ax) * k; y = (ay - s * .06f) + (by - ay) * k
            if (q < .45f) { val u = 1 - (1 - q / .45f).pow(2); jy = -26f * u; js = 1 + .06f * u } else if (q < 1f) { val u = (q - .45f) / .55f; val v = 1 - (1 - u).pow(2); jy = -26f * (1 - v); js = 1 + .06f * (1 - v) }
            if (e >= wa.hopAt + 560L) alpha = (1 - (e - wa.hopAt - 560L) / 350f).coerceIn(0f, 1f) }
        if (alpha <= 0f) return
        ctx.save(); ctx.globalAlpha = alpha; ctx.translate(x, y - 64f + 26f + jy); ctx.scale(js, js); ctx.translate(-20f, -26f)
        ctx.save(); ctx.shadowColor = "rgba(0,0,0,.3)"; ctx.shadowBlur = 3f * ctx.scaleNow; ctx.shadowOffsetY = 3f * ctx.scaleNow; Css.icon(ctx, PIN.subList(0, 1), 0f, 0f, 40f, 52f, 40f, 52f); ctx.restore()
        Css.icon(ctx, PIN, 0f, 0f, 40f, 52f, 40f, 52f)
        ctx.restore()
    }
    private fun drawWinBar(ctx: Ctx, wa: WinAnim, t: Long) {
        skipR.setEmpty(); playR.setEmpty()
        if (!wa.ready) { val f = Css.Font(Css.NUNITO, 17f, 800); val w = Css.measure("Skip ⏭", f) + 36f; val h = 37f
            skipR.set(scene.right - 14f - w, scene.bottom - 16f - h, scene.right - 14f, scene.bottom - 16f)
            Css.box(ctx, skipR.left, skipR.top, w, h, 999f, "rgba(255,255,255,.92)", "0 3px 10px rgba(0,0,0,.22)"); Css.text(ctx, "Skip ⏭", skipR.centerX(), skipR.top + 10f, 17f, f, "#7a3a55", "center"); return }
        if (!wa.hasNext) return
        val f = Css.Font(Css.BALOO, 22f, 800); val label = "▶ Play Level ${wa.won + 2}"; val w = max(scene.width() * .68f, Css.measure(label, f) + 48f); val h = 22f + 26f
        val q = ((t - wa.readyAt) / 450f).coerceIn(0f, 1f); val k = bez(.3f, 1.6f, .5f, 1f, q)
        playR.set(scene.centerX() - w / 2, scene.bottom - 16f - h, scene.centerX() + w / 2, scene.bottom - 16f)
        ctx.save(); ctx.globalAlpha = q.let { min(1f, it * 2f) }; ctx.translate(playR.centerX(), playR.centerY() + 30f * (1 - k)); val sc = .9f + .1f * k; ctx.scale(sc, sc); ctx.translate(-playR.centerX(), -playR.centerY())
        Css.box(ctx, playR.left, playR.top, w, h, 18f, "linear-gradient(rgb(255, 138, 180), rgb(232, 70, 126))", "rgba(255, 255, 255, 0.45) 0px 2px 0px 0px inset, rgb(163, 19, 76) 0px 5px 0px 0px, rgba(200, 40, 100, 0.22) 0px 10px 18px 0px")
        Css.text(ctx, label, playR.centerX(), playR.top + 14f, 22f, f, "#fff", "center"); ctx.restore()
    }

    fun release() { pics.values.forEach { it.recycle() }; pics.clear() }
    /** a faceted, raised star (3D look): a darker extruded edge below, facets lit from the top-left, a dark rim and a shine */
    private fun star3d(ctx: Ctx, R: Float, gold: Boolean) {
        val r = R * .5f
        fun pt(k: Int, rad: Float): Pair<Float, Float> { val a = Math.toRadians(-90.0 + 36.0 * k); return (rad * cos(a)).toFloat() to (rad * sin(a)).toFloat() }
        fun starPath(dy: Float) { ctx.beginPath(); for (k in 0 until 10) { val (x, y) = pt(k, if (k % 2 == 0) R else r); if (k == 0) ctx.moveTo(x, y + dy) else ctx.lineTo(x, y + dy) }; ctx.closePath() }
        val light = if (gold) "#fff3a0" else "#fbf6f8"; val dark = if (gold) "#e08a00" else "#c9b3bf"; val edge = if (gold) "#a85f00" else "#a58c99"
        // glow + extruded side
        ctx.save(); if (gold) { ctx.shadowColor = "rgba(255,210,58,.9)"; ctx.shadowBlur = R * .5f }
        ctx.fillStyle = edge; starPath(R * .13f); ctx.fill(); ctx.restore()
        // facets: each point has a lit and a shaded half, shaded by which way it faces
        val lx = -.7071f; val ly = -.7071f
        for (o in 0 until 5) for (side in listOf(-1, 1)) {
            val (ox, oy) = pt(2 * o, R); val (ix, iy) = pt((2 * o + side + 10) % 10, r)
            val mx = (ox + ix) / 3f; val my = (oy + iy) / 3f; val len = max(.001f, hypot(mx, my))
            val b = ((mx / len * lx + my / len * ly) + 1f) / 2f + (if (side < 0) .12f else -.12f)
            ctx.fillStyle = MapArt.mix(dark, light, b.coerceIn(0f, 1f))
            ctx.beginPath(); ctx.moveTo(0, 0); ctx.lineTo(ox, oy); ctx.lineTo(ix, iy); ctx.closePath(); ctx.fill()
        }
        // rim
        ctx.strokeStyle = edge; ctx.lineWidth = R * .07f; ctx.lineJoin = "round"; starPath(0f); ctx.stroke()
        // shine on the top-left
        ctx.save(); ctx.globalAlpha = ctx.globalAlpha * .75f; ctx.fillStyle = "#ffffff"; ctx.beginPath(); ctx.ellipse(-R * .18f, -R * .38f, R * .09f, R * .2f, -0.5f, 0f, (2 * PI).toFloat()); ctx.fill(); ctx.restore()
    }
}
