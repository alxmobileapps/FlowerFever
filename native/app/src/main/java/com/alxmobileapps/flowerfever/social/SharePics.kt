package com.alxmobileapps.flowerfever.social

import android.graphics.Bitmap
import android.graphics.Canvas
import com.alxmobileapps.flowerfever.game.Save
import com.alxmobileapps.flowerfever.garden.Farm
import com.alxmobileapps.flowerfever.ui.Css
import com.alxmobileapps.flowerfever.ui.Ctx
import com.alxmobileapps.flowerfever.ui.circle
import kotlin.math.*

/** The pictures players share: a level win (winPng) and their garden (gardenPng), 1080 px wide like the current game. */
class SharePics(val save: Save, val img: (String) -> Bitmap?) {
    companion object { const val PLAY_URL = "https://play.google.com/store/apps/details?id=com.alxmobileapps.flowerfever" }
    private fun pid() = save.s.optString("pid")
    fun idText() = if (pid().isNotEmpty()) " Visit my garden with my Player ID ${Social.pidShow(pid())}." else ""
    private fun bf(px: Float) = Css.face(Css.BALOO, 800); private fun nf() = Css.face(Css.NUNITO, 700)
    private fun idLine(g: Ctx, S: Float, y: Float) { if (pid().isEmpty()) return; g.textAlign = "center"; g.fillStyle = "#7a3a55"; g.font(bf(40f), 40f); g.fillText("Visit my garden! Player ID: ${Social.pidShow(pid())}", S / 2, y) }
    private fun footer(g: Ctx, x: Float, y: Float, align: String) { g.textAlign = align; g.fillStyle = "rgba(232,70,126,.85)"; g.font(bf(34f), 34f); g.fillText("🌷 Flower Fever", x, y) }
    /** the game's title as on Home: "Flower" + rainbow flower + "Fever" */
    private fun logo(g: Ctx, cx: Float, base: Float, px: Float) {
        g.save(); g.font(Css.face("Pacifico", 400), px); g.textAlign = "left"; g.textBaseline = "alphabetic"
        val w1 = g.measureText("Flower"); val w2 = g.measureText("Fever"); val rs = .6f * px; val gap1 = .03f * px; val gap2 = .05f * px
        val total = w1 + gap1 + rs + gap2 + w2; val x1 = cx - total / 2; val xr = x1 + w1 + gap2; val x2 = xr + rs + gap1
        val words = listOf("Flower" to x1, "Fever" to x2)
        g.save(); g.shadowColor = "rgba(255,46,166,.6)"; g.shadowBlur = .26f * px; g.fillStyle = "#ff3fae"; words.forEach { (t, x) -> g.fillText(t, x, base) }; g.restore()
        g.fillStyle = "#5a0718"
        for ((dx, dy) in listOf(.068f to 0f, -.068f to 0f, 0f to .068f, 0f to -.068f, .054f to .054f, -.054f to .054f, .054f to -.054f, -.054f to -.054f, .041f to .081f, -.041f to .081f, .081f to .041f, -.081f to .041f, 0f to .095f)) words.forEach { (t, x) -> g.fillText(t, x + dx * px, base + dy * px) }
        g.lineJoin = "round"; g.strokeStyle = "#ff3fae"; g.lineWidth = .068f * px; words.forEach { (t, x) -> g.strokeText(t, x, base) }
        g.fillStyle = "#fff0fa"; words.forEach { (t, x) -> g.fillText(t, x, base) }
        img("art/sprite_src_rainbow.webp")?.let { g.save(); g.shadowColor = "rgba(255,200,40,.95)"; g.shadowBlur = .08f * px; g.drawImage(it, xr, base + .04f * px - rs, rs, rs); g.restore() }
        g.restore()
    }
    private fun star(g: Ctx, x: Float, y: Float, r: Float, on: Boolean) {
        g.beginPath(); for (i in 0 until 10) { val a = -PI / 2 + i * PI / 5; val rr = if (i % 2 == 1) r * .45f else r; g.lineTo(x + cos(a).toFloat() * rr, y + sin(a).toFloat() * rr) }; g.closePath()
        g.fillStyle = if (on) "#ffc83a" else "#f1dde6"; g.fill(); g.lineWidth = r * .1f; g.strokeStyle = if (on) "#e59a12" else "#e3c4d2"; g.stroke()
    }
    fun win(lv: Int, st: Int, sc: Int): Bitmap {
        val S = 1080f; val bm = Bitmap.createBitmap(1080, 1080, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bm))
        g.fillStyle = g.createLinearGradient(0, 0, 0, S).also { it.addColorStop(0, "#fff6fa"); it.addColorStop(1, "#fde3ee") }; g.fillRect(0, 0, S, S)
        g.fillStyle = "rgba(255,255,255,.8)"; g.circle(S / 2, 560f, 400f); g.fill()
        logo(g, S / 2, 190f, 150f)
        img("art/sprite_src_${(save.s.optString("avatar", "0").toIntOrNull() ?: 0).coerceIn(0, 5)}.webp")?.let { g.drawImage(it, 110, 600, 150, 150); g.drawImage(it, S - 260, 600, 150, 150) }
        g.textAlign = "center"; g.fillStyle = "#e8467e"; g.font(bf(64f), 64f); g.fillText("I finished", S / 2, 345f)
        g.fillStyle = "#5a2e44"; g.font(bf(170f), 170f); g.fillText("Level $lv", S / 2, 520f)
        for (i in 0..2) star(g, S / 2 + (i - 1) * 170, 650f - (if (i == 1) 20 else 0), 70f, i < st)
        g.fillStyle = "#a0607e"; g.font(nf(), 46f); g.fillText("Score ${String.format(java.util.Locale.US, "%,d", sc)}", S / 2, 800f)
        idLine(g, S, 930f); footer(g, S - 36, S - 34, "right")
        return bm
    }
    fun garden(): Bitmap {
        val f = Farm.farm(save); val W = 1080f; val H0 = Math.round(W * Farm.OV_H / Farm.OV_W).toFloat(); val band = 290f
        val bm = Bitmap.createBitmap(1080, (H0 + band).toInt(), Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bm))
        img("garden/overview.webp")?.let { g.drawImage(it, 0, 0, W, H0) }
        fun box(b: FloatArray) = floatArrayOf(b[0] / 100 * W, b[1] / 100 * H0, b[2] / 100 * W, b[3] / 100 * H0)
        img("art/farm_house_${f.optString("house")}.webp")?.let { val b = box(Farm.houseBox(f.optString("house"))); g.drawImage(it, b[0], b[1], b[2], b[3]) }
        fun plant(p: org.json.JSONObject, cell: FloatArray, kind: String) {
            val st = Farm.plotState(p); if (st == "empty") return; val im = img(Farm.plotImg(p, st) ?: return) ?: return; val (x, y, w, h) = box(cell).toList()
            if (kind == "bed") { val k = when (st) { "sprout" -> floatArrayOf(.12f, .76f, .14f, .8f); "bud" -> floatArrayOf(.08f, .84f, .10f, 1f); else -> floatArrayOf(.04f, .92f, .08f, 1.18f) }
                var dw = w * k[1]; var dh = dw * im.height / im.width; if (dh > h * k[3]) { dh = h * k[3]; dw = dh * im.width / im.height }
                g.drawImage(im, x + w * k[0] + (w * k[1] - dw) / 2, y + h * (1 - k[2]) - dh, dw, dh) }
            else { val sc = if (st == "sprout") (if (kind == "tree") .45f else .8f) else if (st == "bud" && kind == "tree") .65f else 1f
                var dw = w; var dh = dw * im.height / im.width; if (dh > h) { dh = h; dw = dh * im.width / im.height }; dw *= sc; dh *= sc
                g.drawImage(im, x + (w - dw) / 2, y + h - dh, dw, dh) }
        }
        val beds = f.getJSONArray("beds")
        Farm.BEDS.forEachIndexed { bi, b -> val s = beds.getJSONObject(bi); if (s.optInt("open") == 1) b.cells.forEachIndexed { i, c -> Farm.plot(s, i)?.let { plant(it, c, "bed") } } }
        for ((k, a) in Farm.XAREAS) { val s = f.getJSONObject("areas").optJSONObject(k) ?: continue; if (s.optInt("open") == 1) a.cells.forEachIndexed { i, c -> Farm.plot(s, i)?.let { plant(it, c, a.kind) } } }
        g.fillStyle = g.createLinearGradient(0, H0, 0, H0 + band).also { it.addColorStop(0, "#fff6fa"); it.addColorStop(1, "#fde3ee") }; g.fillRect(0, H0, W, band)
        g.textAlign = "center"; g.fillStyle = "#5a2e44"; g.font(bf(64f), 64f); val nick = save.s.optString("nick"); g.fillText(if (nick.isNotEmpty()) "$nick's garden" else "My garden", W / 2, H0 + 78)
        g.fillStyle = "#a0607e"; g.font(nf(), 40f); g.fillText("Garden Level ${Farm.level(f.optInt("xp")).lv} · Puzzle Level ${save.s.optInt("unlocked", 1)}", W / 2, H0 + 135)
        idLine(g, W, H0 + 196); footer(g, W / 2, H0 + band - 26, "center")
        return bm
    }
}
