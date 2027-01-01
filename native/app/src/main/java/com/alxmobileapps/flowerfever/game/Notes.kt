package com.alxmobileapps.flowerfever.game

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar

/**
 * The 3 reminders of the current app (scheduleNotes): daily gift at 10:07, lives full, and "your flowers miss you"
 * after 3 days. Set again every time the player leaves the game.
 */
object Notes {
    private const val CH = "flowerfever"
    fun schedule(act: Activity, save: Save) {
        if (Build.VERSION.SDK_INT >= 33 && act.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            if (save.getKv("ff.notifAsked") == null) { save.setKv("ff.notifAsked", "1"); act.requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7) }
        }
        val list = ArrayList<Triple<Int, Pair<String, String>, Long>>()
        val t = Calendar.getInstance(); if (save.s.optString("daily") == save.todayKey()) t.add(Calendar.DAY_OF_MONTH, 1); t.set(Calendar.HOUR_OF_DAY, 10); t.set(Calendar.MINUTE, 7); t.set(Calendar.SECOND, 0); t.set(Calendar.MILLISECOND, 0)
        if (t.timeInMillis > System.currentTimeMillis()) { val y = Calendar.getInstance(); y.add(Calendar.DAY_OF_MONTH, -1); val yk = "${y.get(Calendar.YEAR)}-${y.get(Calendar.MONTH) + 1}-${y.get(Calendar.DAY_OF_MONTH)}"
            val streak = if (save.s.optString("daily") == yk || save.s.optString("daily") == save.todayKey()) save.s.optInt("streak") else 0
            list.add(Triple(1, "Your daily gift is ready 🎁" to "Day ${streak % 7 + 1}: free diamonds are waiting in your garden.", t.timeInMillis)) }
        val n = save.lives(); if (n < save.MAX_LIVES) list.add(Triple(2, "Your lives are full ❤" to "Come back and keep your garden blooming!", System.currentTimeMillis() + save.nextLifeMs() + (save.MAX_LIVES - n - 1) * save.LIFE_MS))
        list.add(Triple(3, "Your flowers miss you 🌷" to "A new level is waiting. Tap to play!", System.currentTimeMillis() + 3 * 86400000L))
        // garden (Jan 2027): flowers ready / about to wilt, animals getting restless / leaving / last chance (ids 5..49)
        try { val f = save.farm(); com.alxmobileapps.flowerfever.garden.Care.tick(f); save.persist()
            for (n in com.alxmobileapps.flowerfever.garden.Care.notes(f)) list.add(Triple(n.id, n.title to n.body, n.at)) } catch (_: Exception) {}
        val am = act.getSystemService(AlarmManager::class.java)
        for (id in (1..3) + (5..49)) am.cancel(pi(act, id, "", ""))
        for ((id, tb, at) in list) am.set(AlarmManager.RTC_WAKEUP, at, pi(act, id, tb.first, tb.second))
        valentine(act, save)
    }
    /** February: every morning at 9:07, a free Valentine bouquet to send, until the player picks it (once a year) */
    fun valentine(c: Context, save: Save) {
        val am = c.getSystemService(AlarmManager::class.java)
        val p = pi(c, 4, "A free Valentine bouquet 💝", "Pick a free bouquet, add a sweet message, and send it to someone you care about.", "valentine")
        am.cancel(p)
        // test copy only: the first time the app is closed, the notification comes a minute later so it can be tried now
        if (com.alxmobileapps.flowerfever.BuildConfig.DEBUG && save.getKv("ff.valTest") == null) { save.setKv("ff.valTest", "1"); am.set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60000L, p); return }
        val now = System.currentTimeMillis(); val t = Calendar.getInstance(); t.set(Calendar.HOUR_OF_DAY, 9); t.set(Calendar.MINUTE, 7); t.set(Calendar.SECOND, 0); t.set(Calendar.MILLISECOND, 0)
        if (t.get(Calendar.MONTH) == Calendar.FEBRUARY) { if (t.timeInMillis <= now) t.add(Calendar.DAY_OF_MONTH, 1) }   // next morning
        if (t.get(Calendar.MONTH) != Calendar.FEBRUARY) {   // next February 1
            if (t.get(Calendar.MONTH) > Calendar.FEBRUARY) t.add(Calendar.YEAR, 1); t.set(Calendar.MONTH, Calendar.FEBRUARY); t.set(Calendar.DAY_OF_MONTH, 1) }
        if (save.farm().optInt("valYear") != t.get(Calendar.YEAR)) am.set(AlarmManager.RTC_WAKEUP, t.timeInMillis, p)
    }
    private fun pi(c: Context, id: Int, title: String, body: String, go: String = "") = PendingIntent.getBroadcast(c, id, Intent(c, NoteReceiver::class.java).putExtra("id", id).putExtra("t", title).putExtra("b", body).putExtra("go", go), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun post(c: Context, id: Int, title: String, body: String, go: String = "") {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(CH, "Reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(c, id, Intent(c, MainActivity::class.java).putExtra("go", go).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, CH) else @Suppress("DEPRECATION") Notification.Builder(c))
            .setSmallIcon(c.resources.getIdentifier("ic_stat_flower", "drawable", c.packageName).takeIf { it != 0 } ?: c.applicationInfo.icon).setContentTitle(title).setContentText(body).setContentIntent(open).setAutoCancel(true)
        try { nm.notify(id, b.build()) } catch (_: Exception) {}
    }
}
class NoteReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) { try { Notes.valentine(c, Save(c)) } catch (_: Exception) {}; return }   // alarms are lost when the phone restarts
        val t = i.getStringExtra("t") ?: return; Notes.post(c, i.getIntExtra("id", 1), t, i.getStringExtra("b") ?: "", i.getStringExtra("go") ?: "")
        if (i.getIntExtra("id", 1) == 4) try { Notes.valentine(c, Save(c)) } catch (_: Exception) {} }   // and again tomorrow until the bouquet is picked
}
