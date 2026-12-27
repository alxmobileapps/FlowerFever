package com.alxmobileapps.flowerfever.game

import android.app.Activity
import com.android.billingclient.api.*
import org.json.JSONArray

/**
 * Google Play Billing, as the current app does it (native.js with cordova-plugin-purchase): the same product ids,
 * "Opening Google Play..." while the payment window comes up, and a paid-but-never-delivered purchase is given the
 * next time (transaction ids already delivered are kept in "ff.tx", which the old app's save also used).
 */
class Billing(val act: Activity, val save: Save, val wait: (String?) -> Unit, val grant: (String) -> Boolean) : PurchasesUpdatedListener {
    val consumable = listOf("starter30", "gems10", "gems25", "gems60", "gems170", "gems400"); val nonConsumable = listOf("noads100")
    val prices = HashMap<String, String>(); private val details = HashMap<String, ProductDetails>()
    private val waiting = HashMap<String, (Boolean) -> Unit>()
    private val client = BillingClient.newBuilder(act).setListener(this).enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).build()
    private val ui = android.os.Handler(android.os.Looper.getMainLooper())

    fun start() { client.startConnection(object : BillingClientStateListener {
        override fun onBillingSetupFinished(r: BillingResult) { if (r.responseCode != BillingClient.BillingResponseCode.OK) return; query(); sweep() }
        override fun onBillingServiceDisconnected() { ui.postDelayed({ start() }, 30000) } }) }
    private fun query() {
        val list = (consumable + nonConsumable).map { QueryProductDetailsParams.Product.newBuilder().setProductId(it).setProductType(BillingClient.ProductType.INAPP).build() }
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(list).build()) { _, res ->
            ui.post { for (d in res.productDetailsList) { details[d.productId] = d; d.oneTimePurchaseOfferDetails?.formattedPrice?.let { prices[d.productId] = it } } } }
    }
    private fun seen(id: String): Boolean { val a = try { JSONArray(save.getKv("ff.tx") ?: "[]") } catch (e: Exception) { JSONArray() }; return (0 until a.length()).any { a.optString(it) == id } }
    private fun markSeen(id: String) { val a = try { JSONArray(save.getKv("ff.tx") ?: "[]") } catch (e: Exception) { JSONArray() }; a.put(id); val b = JSONArray(); for (i in maxOf(0, a.length() - 200) until a.length()) b.put(a.get(i)); save.setKv("ff.tx", b.toString()) }
    /** purchases already paid: deliver anything never delivered, then finish (consume / acknowledge) them */
    private fun sweep() { client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { _, list -> ui.post { list.forEach { handle(it) } } } }
    private fun handle(p: Purchase) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) return
        val tx = p.orderId ?: p.purchaseToken
        for (id in p.products) {
            val cb = waiting.remove(id)
            if (cb != null) { markSeen(tx); cb(true) }
            else if (!seen(tx)) { if (grant(id)) markSeen(tx) }
        }
        if (p.products.any { it in consumable }) client.consumeAsync(ConsumeParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { _, _ -> }
        else if (!p.isAcknowledged) client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
    }
    override fun onPurchasesUpdated(r: BillingResult, list: MutableList<Purchase>?) { ui.post {
        if (r.responseCode == BillingClient.BillingResponseCode.OK && list != null) list.forEach { handle(it) }
        else { wait(null); val ks = waiting.keys.toList(); ks.forEach { waiting.remove(it)?.invoke(false) } } } }
    fun buy(id: String, done: (Boolean) -> Unit) {
        val d = details[id]; if (d == null || waiting.containsKey(id)) { done(false); return }
        wait("pay")
        waiting[id] = { ok -> wait(null); done(ok) }
        val r = client.launchBillingFlow(act, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d).build())).build())
        if (r.responseCode != BillingClient.BillingResponseCode.OK) { waiting.remove(id); wait(null); done(false) }
        ui.postDelayed({ waiting.remove(id)?.let { wait(null); it(false) } }, 10 * 60 * 1000L)
    }
    /** ids the player owns (no-ads), for "Restore purchases" */
    fun restore(done: (List<String>?) -> Unit) {
        if (!client.isReady) { done(null); return }
        client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { _, list ->
            ui.post { done(list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }.flatMap { it.products }) } }
    }
}
