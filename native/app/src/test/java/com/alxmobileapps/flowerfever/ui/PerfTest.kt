package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.alxmobileapps.flowerfever.game.Game
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs
import org.json.JSONObject
import kotlin.random.Random

/** Speed check: how long one frame takes to draw with each big effect (software drawing, so only the relative numbers matter). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PerfTest {
    @Test fun effects() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Css.init(ctx.assets)
        val levels = Game.fromJson(File("src/main/assets/levels.json").readText())
        val art = Art(ctx); art.DPR = 2.8f
        val game = Game(levels, rng = Random(5)); val scene = BoardScene(art, game); game.fx = scene
        val screen = GameScreen(art, scene) { n -> try { ctx.assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }
        game.start(2); scene.reset(); game.board.eachPiece { p, r, c -> p.falling = false; p.px = c.toFloat(); p.py = r.toFloat() }
        screen.background(2); screen.layout(386f, 836f); screen.hudChanged(0)
        val bmp = Bitmap.createBitmap(1080, 2340, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bmp))
        val out = StringBuilder(); screen.perfOn = true
        val names = listOf("cover", "rays", "glow", "board", "praise", "hud", "party", "flies", "btns")
        fun run(name: String, frames: Int = 50, setup: () -> Unit) {
            setup(); screen.perf.fill(0); var tot = 0L; var upd = 0L; var mx = 0L
            repeat(frames) { i ->
                val t = scene.now(); val a = System.nanoTime(); scene.update(t, 16f); val b = System.nanoTime()
                g.setTransform(2.8f, 0f, 0f, 2.8f, 0f, 0f); screen.draw(g, t); val c = System.nanoTime()
                tot += c - a; upd += b - a; mx = maxOf(mx, c - a)
                if (i == frames / 3) File("build/screens/perf_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                Thread.sleep(16)
            }
            fun ms(v: Long) = "%.1f".format(v / 1e6 / frames)
            out.append("%-10s avg=%sms max=%.1f update=%s ".format(name, ms(tot), mx / 1e6, ms(upd)) + names.indices.joinToString(" ") { "${names[it]}=${ms(screen.perf[it])}" } + "\n")
        }
        File("build/screens").mkdirs()
        // a tablet first (MatePad-like: 1600 x 2560 px at 2x = 800 x 1280 dp), then the phone
        run { val tb = Bitmap.createBitmap(1600, 2560, Bitmap.Config.ARGB_8888); val tg = Ctx(Canvas(tb)); art.DPR = 2f; screen.layout(800f, 1280f); screen.hudChanged(0)
            fun trun(name: String, setup: () -> Unit) { setup(); screen.perf.fill(0); var tot = 0L; repeat(30) { val t = scene.now(); val a = System.nanoTime(); scene.update(t, 16f); tg.setTransform(2f, 0f, 0f, 2f, 0f, 0f); screen.draw(tg, t); tot += System.nanoTime() - a; Thread.sleep(16) }
                out.append("TABLET %-10s avg=%.1fms ".format(name, tot / 1e6 / 30) + names.indices.joinToString(" ") { "${names[it]}=${"%.1f".format(screen.perf[it] / 1e6 / 30)}" } + "\n") }
            trun("idle") {}; trun("stripewrap") { val c = 4; val r = 4; for (d in -1..1) { scene.beam('h', r + d, 1, 1); scene.beam('v', c + d, 2, 1) }; scene.shake(10) }
            File("build/screens/perf_tablet.png").outputStream().use { tb.compress(Bitmap.CompressFormat.PNG, 100, it) }
            art.DPR = 2.8f; screen.layout(386f, 836f); screen.hudChanged(0) }
        run("idle") {}
        run("praise") { screen.showPraise("Gorgeous!", false, scene.now()) }
        run("bigpraise") { screen.showPraise("Magnificent!", true, scene.now()) }
        run("tornado") { scene.tornado(4.5f, 4.5f, 6.0, 2500) }
        run("beams") { for (i in 0 until 9) { scene.beam('h', i, 1, 1); scene.beam('v', i, 0, 1) }; for (i in 0 until 12) scene.popup(i % 9f, i % 7f, 144, 1) }
        run("bursts") { for (i in 0 until 30) scene.burst(i % 9f, i % 7f, i % 4, 7, 1f); scene.boardPetals(4f, 4f, 40) }
        run("celebrate") { screen.celebrate(6, scene.now()); screen.popBurst(190f, 300f, 12, .25f, .2f, .12f, 16f, 12f, 1300f) }
        run("shower") { scene.showerStart(); scene.showerEffect() }
        // Striped bloom + Bouquet: 6 beams (3 rows + 3 columns), ~45 flowers popping at once, shake, praise
        run("stripewrap") { val c = 4; val r = 4
            for (d in -1..1) { scene.beam('h', r + d, 1, 1); scene.beam('v', c + d, 2, 1) }
            game.board.eachPiece { p, pr, pc -> if (abs(pr - r) <= 1 || abs(pc - c) <= 1) { scene.dying(p); scene.burst(pr.toFloat(), pc.toFloat(), p.color, 7, 1f) } }
            scene.shake(10); screen.showPraise("Gorgeous!", false, scene.now()) }
        // a rich friend's garden (top house, every visitor), with and without the image-shadow cache
        com.alxmobileapps.flowerfever.garden.Farm.load(ctx.assets); com.alxmobileapps.flowerfever.garden.Bouquets.load(ctx.assets)
        val save = com.alxmobileapps.flowerfever.game.Save(ctx); val F = com.alxmobileapps.flowerfever.garden.Farm
        val farm = JSONObject(F.farm(save).toString()); farm.put("house", F.HOUSES.last().k); farm.put("xp", 999999)
        val pets = JSONObject(); for (p in F.PETS) pets.put(p.k, p.max); farm.put("pets", pets)
        val host = object : com.alxmobileapps.flowerfever.garden.GardenScreen.Host { override fun play() {}; override fun home() {}; override fun gems(need: Int, done: (Boolean) -> Unit) {} }
        val bm = HashMap<String, Bitmap?>()
        for (cache in listOf(false, true)) {
            Ctx.shadowCacheOn = cache
            val gs = com.alxmobileapps.flowerfever.garden.GardenScreen(save, null, { n -> bm.getOrPut(n) { try { ctx.assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } }, 80, host,
                com.alxmobileapps.flowerfever.garden.GardenScreen.Visit("FFAA0001", "Gg", 472, farm, true))
            gs.now = 4000L; gs.open(386f, 836f)
            var tot = 0L; var mx = 0L; val frames = 40
            repeat(frames) { i -> val t = 5000L + i * 16L; gs.now = t; val a0 = System.nanoTime(); g.setTransform(2.8f, 0f, 0f, 2.8f, 0f, 0f); gs.draw(g, t); val d = System.nanoTime() - a0; tot += d; mx = maxOf(mx, d)
                if (i == frames / 2) File("build/screens/perf_garden_$cache.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
            out.append("garden cache=$cache avg=%.1fms max=%.1f\n".format(tot / 1e6 / frames, mx / 1e6))
        }
        Ctx.shadowCacheOn = true
        File("build/screens/perf.txt").writeText(out.toString())
        println(out)
    }
}
