package tessera.guardian

import android.app.Activity
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import tessera.guardian.ui.Unlock

/** The one-time unlock. Google Play takes the money, sets the price it shows and remembers who paid. */
class Shop(private val g: Guard) {
    private var product: ProductDetails? = null
    private val client: BillingClient by lazy { BillingClient.newBuilder(g.app).setListener { r, list -> if (r.responseCode == BillingClient.BillingResponseCode.OK) take(list.orEmpty(), false) else if (r.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) ask(false) else if (r.responseCode != BillingClient.BillingResponseCode.USER_CANCELED) g.say("Google Play couldn’t finish the payment") }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).enableAutoServiceReconnection().build() }

    fun connect(then: (Boolean) -> Unit = {}) {
        if (client.isReady) { ask(false); return then(true) }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) { val ok = r.responseCode == BillingClient.BillingResponseCode.OK; Log.i(Guard.TAG, "shop ${r.responseCode}"); if (ok) { details(); ask(false) }; then(ok) }
            override fun onBillingServiceDisconnected() {}
        })
    }
    private fun details() = client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(QueryProductDetailsParams.Product.newBuilder().setProductId(UNLOCK).setProductType(BillingClient.ProductType.INAPP).build())).build()) { _, found ->
        product = found.productDetailsList.firstOrNull(); val price = product?.oneTimePurchaseOfferDetails?.formattedPrice; g.onMain { g.state.price = price } }
    /** Asks Google Play what this person owns. [aloud] when they pressed "I already paid". */
    private fun ask(aloud: Boolean) = client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()) { r, list -> if (r.responseCode == BillingClient.BillingResponseCode.OK) take(list, true, aloud) else if (aloud) g.say("Google Play can’t be reached") }

    private fun take(list: List<Purchase>, whole: Boolean, aloud: Boolean = false) {
        val mine = list.filter { UNLOCK in it.products }; val paid = mine.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED }; val waits = mine.any { it.purchaseState == Purchase.PurchaseState.PENDING }
        // Google gives the money back after three days unless the app says that it handed over what was bought.
        if (paid != null && !paid.isAcknowledged) client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(paid.purchaseToken).build()) { Log.i(Guard.TAG, "acknowledged ${it.responseCode}") }
        if (paid != null) g.change { it.copy(unlocked = true) } else if (whole && !BuildConfig.FOR_TESTS) g.change { it.copy(unlocked = false) }
        g.onMain { if (paid == null && !g.book.unlocked) g.state.unlock = if (waits) Unlock.PENDING else Unlock.LOCKED }
        if (aloud) g.say(if (paid != null) "Unlocked" else if (waits) "Google Play is still waiting for your payment" else "This Google account hasn’t bought it")
    }
    fun buy(from: Activity) { val p = product ?: return g.say("Google Play doesn’t offer the unlock on this phone yet"); client.launchBillingFlow(from, BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(p).build())).build()) }
    fun restore() { if (client.isReady) ask(true) else connect { ok -> if (ok) ask(true) else g.say("Google Play can’t be reached") } }
    companion object { const val UNLOCK = "guardian_unlock" }
}
