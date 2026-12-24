package com.alxmobileapps.flowerfever.game

import android.app.Activity
import android.view.Gravity
import android.widget.FrameLayout
import com.alxmobileapps.flowerfever.BuildConfig
import com.google.android.gms.ads.*
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * AdMob, as the current app does it (native.js): consent form when required, a bottom banner during levels
 * (from level 11, never for "No ads" buyers), and rewarded videos loaded ahead of time. The debug test copy uses
 * Google's test ads. No interstitials (removed in Dec 2026).
 */
class Ads(val act: Activity, val frame: FrameLayout, val wait: (String?) -> Unit, val toast: (String) -> Unit, val quiet: (Boolean) -> Unit) {
    private val test = BuildConfig.TEST_ADS
    private val bannerId = if (test) "ca-app-pub-3940256099942544/6300978111" else "ca-app-pub-2452250229562082/2148540129"
    private val rewardId = if (test) "ca-app-pub-3940256099942544/5224354917" else "ca-app-pub-2452250229562082/9807538292"
    private var ready = false; private var reward: RewardedAd? = null; private var loadingReward = false; private var busy = false
    private var banner: AdView? = null; private var bannerWanted = false
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())

    fun start() {
        val ci = UserMessagingPlatform.getConsentInformation(act)
        ci.requestConsentInfoUpdate(act, ConsentRequestParameters.Builder().build(), {
            UserMessagingPlatform.loadAndShowConsentFormIfRequired(act) { init() } }, { init() })
    }
    private fun init() { if (ready) return; MobileAds.initialize(act) { ready = true; loadReward(); if (bannerWanted) setBanner(true, bannerBottom) } }

    // ---------- banner ----------
    private var bannerBottom = 0
    /** shows or hides the bottom banner; [bottomPx] = the space under it (system bar) */
    fun setBanner(want: Boolean, bottomPx: Int = bannerBottom) {
        bannerWanted = want; bannerBottom = bottomPx
        if (!ready) return
        if (want) {
            val b = banner ?: AdView(act).also { v -> v.adUnitId = bannerId; v.setAdSize(AdSize.BANNER)
                frame.addView(v, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)); v.loadAd(AdRequest.Builder().build()); banner = v }
            (b.layoutParams as FrameLayout.LayoutParams).bottomMargin = bottomPx + (3 * act.resources.displayMetrics.density).toInt(); b.requestLayout()
            b.visibility = android.view.View.VISIBLE; b.resume()
        } else banner?.let { it.visibility = android.view.View.GONE; it.pause() }
    }

    // ---------- rewarded ----------
    private fun loadReward(then: (() -> Unit)? = null) {
        if (!ready || loadingReward) { then?.let { ui.postDelayed({ it() }, 300) }; return }
        loadingReward = true
        RewardedAd.load(act, rewardId, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) { loadingReward = false; reward = ad; then?.invoke() }
            override fun onAdFailedToLoad(e: LoadAdError) { loadingReward = false; reward = null; if (then != null) then() else ui.postDelayed({ loadReward() }, 60000) }
        })
    }
    /** plays a rewarded video; done(true) when the reward was earned */
    fun showRewarded(done: (Boolean) -> Unit) {
        if (busy) { done(false); return }; busy = true; wait("ads")
        val timeout = Runnable { wait(null) }; ui.postDelayed(timeout, 30000)
        fun go() {
            val ad = reward
            if (ad == null) { ui.removeCallbacks(timeout); wait(null); busy = false; toast("No ad is ready right now. Please try again in a minute."); done(false); return }
            reward = null; var earned = false
            ad.fullScreenContentCallback = object : FullScreenContentCallback() {
                override fun onAdShowedFullScreenContent() { ui.removeCallbacks(timeout); wait(null) }
                override fun onAdDismissedFullScreenContent() { quiet(false); busy = false; loadReward(); done(earned) }
                override fun onAdFailedToShowFullScreenContent(e: AdError) { ui.removeCallbacks(timeout); wait(null); quiet(false); busy = false; loadReward(); done(false) }
            }
            quiet(true); ad.show(act) { earned = true }
        }
        if (reward != null) go() else loadReward { go() }
    }
}
