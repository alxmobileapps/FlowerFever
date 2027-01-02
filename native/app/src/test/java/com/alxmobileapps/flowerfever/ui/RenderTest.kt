package com.alxmobileapps.flowerfever.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.alxmobileapps.flowerfever.game.Game
import com.alxmobileapps.flowerfever.game.Piece
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/** Draws the board art with the real Android graphics code and saves pictures (build/screens) to compare with the current game. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class RenderTest {
    private val out = File("build/screens").apply { mkdirs() }
    private fun save(b: Bitmap, name: String) = File(out, name).outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }

    @Test fun spriteSheet() {
        val art = Art(ApplicationProvider.getApplicationContext()); art.CELL = 48f; art.DPR = 2f
        val N = 8; val S = 48f
        val bmp = Bitmap.createBitmap((N * S * 2).toInt(), (4 * S * 2).toInt(), Bitmap.Config.ARGB_8888)
        val g = Ctx(Canvas(bmp)); g.scale(2f, 2f); g.fillStyle = "#4aa7a5"; g.fillRect(0, 0, N * S, 4 * S)
        fun P(type: String, color: Int) = Piece(color, type)
        val cells = mutableListOf<Pair<String, Any>>()
        for (i in 0 until 6) cells.add("p" to P("normal", i))
        cells.add("p" to P("stripeH", 0)); cells.add("p" to P("stripeV", 3))
        cells.add("p" to P("wrap", 1)); cells.add("p" to P("bomb", -1)); cells.add("p" to P("bee", 2)); cells.add("ice" to P("normal", 4))
        cells.add("soil" to 'S'); cells.add("soil" to 'H'); cells.add("soilc" to 'H'); cells.add("iceblk" to 0)
        cells.add("swamp" to 3); cells.add("swamp" to 2); cells.add("swamp" to 1); cells.add("hive" to 0); cells.add("hive" to 2); cells.add("hive" to 3)
        cells.add("mush" to 3); cells.add("mush" to 1); cells.add("frog" to 0); cells.add("rock" to 0)
        cells.forEachIndexed { i, (k, v) ->
            val c = i % N; val r = i / N; val x = c * S; val y = r * S; val t = 0f
            when (k) {
                "p" -> { val p = v as Piece; p.r = r; p.c = c; art.drawPiece(g, p, x + S / 2, y + S / 2, S, t) }
                "ice" -> { art.drawPiece(g, v as Piece, x + S / 2, y + S / 2, S, t); g.save(); g.translate(x + S / 2, y + S / 2); g.scale(S, S); art.drawIce(g, t, 0); g.restore() }
                "soil", "soilc" -> g.drawImage(art.soilSprite(v as Char, k == "soilc", 96), x, y, S, S)
                "iceblk" -> { g.save(); g.translate(x + S / 2, y + S / 2); g.scale(S, S); g.fillStyle = "rgba(190,230,255,.55)"; g.rrect(-.46, -.46, .92, .92, .16); g.fill(); art.drawIce(g, t, 0); g.restore() }
                "swamp" -> g.drawImage(art.swampSprite(v as Int, 96), x, y, S, S)
                "hive" -> g.drawImage(art.hiveSprite(v as Int, 96), x, y, S, S)
                "mush" -> art.drawMush(g, r, c, S, 0f, 0f, v as Int)
                "frog" -> art.drawFrog(g, r, c, 9, S, 0f, 0f, null, 0)
                "rock" -> { g.save(); g.translate(x + S / 2, y + S / 2); g.scale(S, S); art.drawRock(g); g.restore() }
            }
        }
        save(bmp, "sheet_native.png")
    }

    @Test fun boards() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val levels = Game.fromJson(File("src/main/assets/levels.json").readText())
        val art = Art(ctx); art.CELL = 40f; art.DPR = 2f
        for (i in listOf(0, 15, 36, 88, 150, 420, 1003)) {
            val game = Game(levels, rng = Random(i)); val scene = BoardScene(art, game); game.fx = scene
            game.start(i); scene.reset()
            game.board.eachPiece { p, r, c -> p.falling = false; p.px = c.toFloat(); p.py = r.toFloat() }
            val W = (art.CELL * game.board.cols * 2 + 80).toInt(); val H = (art.CELL * game.board.rows * 2 + 80).toInt()
            val bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bmp))
            g.fillStyle = "#9fd3a8"; g.fillRect(0, 0, W, H); g.setTransform(2f, 0f, 0f, 2f, 40f, 40f)
            scene.draw(g, 100000L)
            save(bmp, "board_${i + 1}.png")
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ScreenRenderTest {
    @Test fun gameScreen() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Css.init(ctx.assets)
        val levels = Game.fromJson(File("src/main/assets/levels.json").readText())
        val art = Art(ctx); art.DPR = 2f
        val game = Game(levels, rng = Random(5)); val scene = BoardScene(art, game); game.fx = scene
        val screen = GameScreen(art, scene) { n -> try { ctx.assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }
        game.start(11); scene.reset(); game.board.eachPiece { p, r, c -> p.falling = false; p.px = c.toFloat(); p.py = r.toFloat() }
        screen.background(11); screen.layout(393f, 851f); screen.hudChanged(0)
        val bmp = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bmp)); g.setTransform(2f, 0f, 0f, 2f, 0f, 0f)
        screen.draw(g, 100000L)
        File("build/screens").mkdirs(); File("build/screens/game_12.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // with praise and a lit star, mid-animation
        game.score = 9999; screen.hudChanged(200000L); screen.showPraise("Gorgeous!", false, 200000L)
        val b2 = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val g2 = Ctx(Canvas(b2)); g2.setTransform(2f, 0f, 0f, 2f, 0f, 0f)
        screen.draw(g2, 200600L)
        File("build/screens/game_12_praise.png").outputStream().use { b2.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // a level with 4 goals: two rows in the HUD
        val i4 = (0 until 400).first { game.start(it); game.goals.size >= 4 }
        game.start(i4); scene.reset(); game.board.eachPiece { p, r, c -> p.falling = false; p.px = c.toFloat(); p.py = r.toFloat() }
        screen.background(i4); screen.layout(386f, 836f); screen.hudChanged(0)
        val b3 = Bitmap.createBitmap(772, 1672, Bitmap.Config.ARGB_8888); val g3 = Ctx(Canvas(b3)); g3.setTransform(2f, 0f, 0f, 2f, 0f, 0f)
        screen.draw(g3, 300000L); File("build/screens/game_4goals.png").outputStream().use { b3.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // Level 1 training: the forced swap glows and the hand shows it (first step: Striped bloom)
        game.start(0); scene.reset(); game.board.eachPiece { p, r, c -> p.falling = false; p.px = c.toFloat(); p.py = r.toFloat() }
        game.startTraining(); game.board.eachPiece { p, r, c -> p.falling = false; p.px = c.toFloat(); p.py = r.toFloat() }; kotlinx.coroutines.runBlocking { game.trainBegin() }; scene.busy = false; scene.hint = scene.forcedHint; scene.hintT = 400000L
        screen.background(0); screen.layout(386f, 836f); screen.hudChanged(0)
        for ((k, at) in listOf("a" to 400200L, "b" to 400900L)) { val b4 = Bitmap.createBitmap(772, 1672, Bitmap.Config.ARGB_8888); val g4 = Ctx(Canvas(b4)); g4.setTransform(2f, 0f, 0f, 2f, 0f, 0f)
            screen.draw(g4, at); File("build/screens/train_$k.png").outputStream().use { b4.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        // the speech bubble pointing at a new Striped bloom (only it lit)
        run { val f = game.forcedSwap!!; scene.trainHint(null, null, null)
            screen.showTeach("stripe", f[1][0], f[1][1], "Striped bloom", listOf("You matched 4 in a line!", "Match it with 2 more of its colour and it clears a whole row or column.")) {}
            val b5 = Bitmap.createBitmap(772, 1672, Bitmap.Config.ARGB_8888); val g5 = Ctx(Canvas(b5)); g5.setTransform(2f, 0f, 0f, 2f, 0f, 0f)
            screen.draw(g5, 401000L); File("build/screens/train_teach.png").outputStream().use { b5.compress(Bitmap.CompressFormat.PNG, 100, it) }; screen.teach = null }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CardRenderTest {
    @Test fun cards() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Css.init(ctx.assets)
        val levels = Game.fromJson(File("src/main/assets/levels.json").readText())
        val game = Game(levels, rng = Random(5)); game.start(0)
        fun shot(name: String, card: Box, t: Long = 1000) {
            val o = Overlay(); o.W = 393f; o.H = 851f; o.show(card, 0); val bmp = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888)
            val g = Ctx(Canvas(bmp)); g.setTransform(2f, 0f, 0f, 2f, 0f, 0f); o.draw(g, 1L); g.fillStyle = "#e8a"; g.fillRect(0, 0, 393, 851); o.draw(g, 1L + t)
            File("build/screens").mkdirs(); File("build/screens/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        for (rk in 1..3) shot("card_rank$rk", Cards.card { add(Box { width = 110f; height = 136f; absAt(l = -18f, t = -26f); paintExtra = { c, r, _ -> Cards.rosette(c, r, rk, 1000L) } }); add(Box { add(Cards.ribbon("In full bloom!", top = -40f)); add(Cards.h2("Perfect bloom!")); add(Cards.p("Score 29,144")) }) })
        run { val sv = com.alxmobileapps.flowerfever.game.Save(ctx); Menus({ b -> shot("card_shop", b) }, {}, sv, null).gems({ _ -> }) }
        val icon = { _: com.alxmobileapps.flowerfever.game.Goal -> try { ctx.assets.open("icons/flower0.png").use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }
        shot("card_start", Cards.card {
            add(Cards.ribbon("Level 1")); add(Cards.lifechip("❤ 5 / 5")); add(Cards.h2("10 moves to bloom")); add(Cards.p("Goal: collect 18 Roses.")); add(Cards.focus("Match Rose flowers to fill the order."))
            add(Cards.goals(game.goals, 0, icon))
            add(Box { m(6f, 0f, 0f, 0f); txt("🏆 Be the first in this level's Top 3!") { font = Css.Font(Css.NUNITO, 15f, 800); color = "rgb(122, 58, 85)"; lineH = 21.75f; textAlign = "center"; p(14f, 0f, 0f, 0f) } })
            add(Cards.btns { add(Cards.btn("Play") {}); add(Cards.btn("Power-ups guide", "alt") {}); add(Cards.btn("🏠 Home", "alt") {}) })
        })
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class HomeRenderTest {
    @Test fun home() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Css.init(ctx.assets)
        val save = com.alxmobileapps.flowerfever.game.Save(ctx); save.unlocked = 13; save.s.put("nick", "Rosa")
        val gardens = org.json.JSONArray(File("src/main/assets/gardens.json").readText())
        val h = HomeScreen(save, 2000, { n -> try { ctx.assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }, gardens)
        h.build(393f, 851f); h.stopIntro(); h.drag(0f)
        val bmp = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bmp)); g.setTransform(2f, 0f, 0f, 2f, 0f, 0f)
        h.draw(g, 1000L); h.draw(g, 1200L)
        File("build/screens").mkdirs(); File("build/screens/home.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // a new install: "Play Level 1 (Training)"
        run { val s2 = com.alxmobileapps.flowerfever.game.Save(ctx); s2.unlocked = 1; s2.s.put("nick", "Rosa")
            val h2 = HomeScreen(s2, 2000, { n -> try { ctx.assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }, gardens)
            h2.build(393f, 851f); h2.stopIntro(); h2.drag(0f); bmp.eraseColor(0); h2.draw(g, 1000L); h2.draw(g, 1200L)
            File("build/screens/home_training.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        // the user's phone (Dec 28): 1189 x 2576 px at 3x, Level 526, weekly challenge done → the last button must fit
        run { val s3 = com.alxmobileapps.flowerfever.game.Save(ctx); s3.unlocked = 526; s3.s.put("nick", "Old-but-Gold"); s3.s.put("weekly", s3.weekKey()); s3.s.put("daily", s3.todayKey())
            val h3 = HomeScreen(s3, 2000, { n -> try { ctx.assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } }, gardens)
            h3.build(396.33f, 858.67f); h3.stopIntro(); h3.drag(0f)
            val b3 = Bitmap.createBitmap(1189, 2576, Bitmap.Config.ARGB_8888); val g3 = Ctx(Canvas(b3)); g3.setTransform(3f, 0f, 0f, 3f, 0f, 0f)
            h3.draw(g3, 1000L); h3.draw(g3, 1200L)
            File("build/screens/home_tall.png").outputStream().use { b3.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val tall = h3.root.frame.bottom
            h3.build(396.33f, 760f); h3.stopIntro(); h3.drag(0f); b3.eraseColor(0); h3.draw(g3, 1000L); h3.draw(g3, 1200L)   // a shorter screen: Home shrinks to fit
            File("build/screens/home_short.png").outputStream().use { b3.compress(Bitmap.CompressFormat.PNG, 100, it) }
            File("build/screens/home_tall.txt").writeText("root bottom $tall of 858.67; short screen: ${h3.root.frame.bottom} of 760\n")
            org.junit.Assert.assertTrue(h3.root.frame.bottom <= 760f) }
        // long names get smaller letters inside the pill (12 = the new limit; 16 = a name made in the live apps)
        for ((k, n) in listOf("12" to "HariNgSabaw1", "16" to "WWWWWWWWWWWWWWWW")) {
            save.s.put("nick", n); h.build(393f, 851f); h.stopIntro(); h.drag(0f); bmp.eraseColor(0); h.draw(g, 1000L); h.draw(g, 1200L)
            File("build/screens/home_name$k.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class MapRenderTest {
    @Test fun map() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Css.init(ctx.assets)
        val save = com.alxmobileapps.flowerfever.game.Save(ctx); save.unlocked = 13
        for (i in 0 until 12) save.setStars(i, 2 + i % 2)
        val gardens = org.json.JSONArray(File("src/main/assets/gardens.json").readText())
        val m = MapScreen(save, 2000, Art(ctx).sprites, gardens, 2f); m.open(393f, 851f, 0)
        val bmp = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bmp)); g.setTransform(2f, 0f, 0f, 2f, 0f, 0f)
        m.draw(g, 1000L)
        File("build/screens").mkdirs(); File("build/screens/map.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        // leaderboard: the 🏆 button in the header and its card
        run { fun B(p: String, n: String, g: Int, sv: Int, b: Int, lv: Int, r: Int) = com.alxmobileapps.flowerfever.social.Social.BoardRow(p, n, g, sv, b, lv, r)
            save.s.put("pid", "FFME0001")
            val rows = listOf(B("FFAA0001", "Lola Rosa", 12, 4, 2, 310, 1), B("FFAA0002", "HariNgSabaw1", 9, 7, 1, 254, 2), B("FFAA0003", "Ben", 9, 7, 1, 198, 2),
                B("FFAA0004", "WWWWWWWWWWWWWWWW", 5, 2, 8, 120, 4)) + (5..24).map { B("FFBB00%02d".format(it), "Player $it", maxOf(0, 6 - it / 4), it % 3, 1, 300 - it * 8, it) }
            val mb = MapScreen(save, 2000, Art(ctx).sprites, gardens, 2f); mb.loadBoard = { cb -> cb(rows to B("FFME0001", "Rosa", 0, 1, 3, 41, 17)) }
            mb.open(393f, 851f, 0); bmp.eraseColor(0); mb.draw(g, 1000L)
            File("build/screens/map_board_btn.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            mb.tap(393f - 12f - 40f - 10f - 40f, 34f); bmp.eraseColor(0); mb.draw(g, 1300L)
            File("build/screens/map_board.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            mb.drag(-400f); bmp.eraseColor(0); mb.draw(g, 1500L)   // the list scrolls
            File("build/screens/map_board_scrolled.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        // where page 1 meets page 0 (levels 25/26)
        save.unlocked = 24; val m2 = MapScreen(save, 2000, Art(ctx).sprites, gardens, 2f); m2.open(393f, 851f, 0); m2.scrollTo(25)
        val b2 = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val g2 = Ctx(Canvas(b2)); g2.setTransform(2f, 0f, 0f, 2f, 0f, 0f); m2.draw(g2, 1000L)
        File("build/screens/map_seam.png").outputStream().use { b2.compress(Bitmap.CompressFormat.PNG, 100, it) }
        m2.drag(-1e6f); val b3 = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val g3 = Ctx(Canvas(b3)); g3.setTransform(2f, 0f, 0f, 2f, 0f, 0f); m2.draw(g3, 1000L)
        File("build/screens/map_bottom.png").outputStream().use { b3.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    @Test fun mapNight() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Css.init(ctx.assets)
        val save = com.alxmobileapps.flowerfever.game.Save(ctx); save.unlocked = 1263; save.s.put("nightSeen", 1)
        for (i in 0 until 1262) save.setStars(i, 3)
        NightArt.frog = ctx.assets.open("art/frog_img_0.webp").use { android.graphics.BitmapFactory.decodeStream(it) }
        val gardens = org.json.JSONArray(File("src/main/assets/gardens.json").readText())
        for (pg in listOf(40, 44, 52, 58, 70)) {
            val m = MapScreen(save, 2000, Art(ctx).sprites, gardens, 2f); m.open(393f, 851f, pg)
            val bmp = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bmp)); g.setTransform(2f, 0f, 0f, 2f, 0f, 0f)
            m.draw(g, 1000L); File("build/screens/mapnight_$pg.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }; m.release()
        }
    }
    @Test fun mapWin() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Css.init(ctx.assets)
        val save = com.alxmobileapps.flowerfever.game.Save(ctx); save.unlocked = 13
        for (i in 0 until 12) save.setStars(i, 2 + i % 2)
        save.s.put("title", org.json.JSONObject().put("11", 2))
        val gardens = org.json.JSONArray(File("src/main/assets/gardens.json").readText())
        val m = MapScreen(save, 2000, Art(ctx).sprites, gardens, 2f); m.open(393f, 851f, 0); m.playWin(11)
        val bmp = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val g = Ctx(Canvas(bmp))
        var t = 1000L
        for (at in listOf(1700L, 2900L, 3700L, 4600L, 5200L, 6600L)) {
            while (t < 1000L + at) { t += 16; g.reset(Canvas(bmp)); g.setTransform(2f, 0f, 0f, 2f, 0f, 0f); m.draw(g, t) }
            File("build/screens/mapwin_$at.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class GardenRenderTest {
    @Test fun garden() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>(); Css.init(ctx.assets)
        com.alxmobileapps.flowerfever.garden.Farm.load(ctx.assets); com.alxmobileapps.flowerfever.garden.Bouquets.load(ctx.assets)
        val save = com.alxmobileapps.flowerfever.game.Save(ctx); save.unlocked = 13
        val bm = HashMap<String, Bitmap?>()
        val host = object : com.alxmobileapps.flowerfever.garden.GardenScreen.Host { override fun play() {}; override fun home() {}; override fun gems(need: Int, done: (Boolean) -> Unit) {} }
        fun shot(g: com.alxmobileapps.flowerfever.garden.GardenScreen, name: String) {
            val bmp = Bitmap.createBitmap(786, 1702, Bitmap.Config.ARGB_8888); val c = Ctx(Canvas(bmp)); c.setTransform(2f, 0f, 0f, 2f, 0f, 0f); g.draw(c, 5000L)
            File("build/screens").mkdirs(); File("build/screens/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        val g = com.alxmobileapps.flowerfever.garden.GardenScreen(save, null, { n -> bm.getOrPut(n) { try { ctx.assets.open(n).use { android.graphics.BitmapFactory.decodeStream(it) } } catch (e: Exception) { null } } }, 80, host)
        g.now = 4000L; g.open(393f, 851f); shot(g, "garden_welcome")
        g.tut?.stop(); g.closeSheet(); shot(g, "garden")
        g.openBed(0); g.now = 3000L; g.tapPlot(0, Box()); shot(g, "garden_picker")
        g.closeSheet(); g.view = -1; g.render(); g.now = 3000L; g.houseSheet(); shot(g, "garden_house")
        g.closeSheet(); g.now = 3000L; g.storeSheet(); shot(g, "garden_store")
        g.closeSheet(); g.now = 3000L; g.bq.albumSheet(); shot(g, "garden_album")
        g.now = 3000L; g.bq.albumSheet(6); shot(g, "garden_album_festive")
        g.now = 3000L; g.bq.searchSheet(true); shot(g, "garden_find")
        fun tapText(t: String) { fun f(b: Box): Box? { if (b.text == t || (b as? RichBox)?.src == t) return b; for (k in b.kids) f(k)?.let { return it }; return null }; val b = f(g.sheet!!) ?: error("no $t"); var o: Box? = b; if (b.onTap == null) { fun up(p: Box): Box? { if (b in p.kids) return p; for (k in p.kids) up(k)?.let { return it }; return null }; o = up(g.sheet!!) }; o!!.onTap!!() }
        tapText("Grandma"); tapText("Birthday"); shot(g, "garden_find_grandma")
        tapText("Hundred Years"); shot(g, "garden_find_card")
        tapText("Back"); shot(g, "garden_find_back")
        g.bq.bouquetCard(com.alxmobileapps.flowerfever.garden.Bouquets.BQ.first { it.n == "Star Lantern" }); shot(g, "garden_bouquet_card")
    }
}
