package com.cleanscore.app.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.cleanscore.app.BuildConfig
import com.cleanscore.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Every gated capability, used for upgrade-sheet copy and analytics-free gating. */
enum class ProFeature(val title: String) {
    MORE_PLAYERS("7–20 players per table"),
    ROSTERS_PRESETS("Saved rosters & game presets"),
    STATS("All-time leaderboard & rivalry stats"),
    SECRET_BIDS("Secret / blind-bid rounds"),
    THEMES("4 tabletop themes"),
    PRO_TOOLS("Dice roller & chess clocks"),
    CLEAN_EXPORTS("Watermark-free PNG & CSV exports"),
}

/**
 * One-time, non-consumable "Pro" unlock via Google Play Billing v7.
 *
 * - The entitlement is cached locally so Pro works fully offline after the first purchase / restore.
 * - Purchases are acknowledged (required within 3 days or Play refunds them).
 * - In debug builds, [SettingsStore] exposes an override toggle to test every Pro feature.
 */
class ProManager(
    context: Context,
    private val settings: SettingsStore,
    private val scope: CoroutineScope,
) : PurchasesUpdatedListener {

    companion object {
        const val PRODUCT_ID = "cleanscore_pro_unlock"
        const val FALLBACK_PRICE = "$3.99"
        const val FREE_PLAYER_LIMIT = 6
        const val MAX_PLAYERS = 20
        private const val PREFS = "cleanscore_entitlements"
        private const val KEY_PRO = "pro_unlocked"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _purchased = MutableStateFlow(prefs.getBoolean(KEY_PRO, false))

    /** True when Pro is unlocked (purchase, restore, or the debug override in debug builds). */
    val isPro: StateFlow<Boolean> = combine(_purchased, settings.settings) { purchased, s ->
        purchased || (BuildConfig.DEBUG && s.debugProOverride)
    }.stateIn(scope, SharingStarted.Eagerly, _purchased.value || (BuildConfig.DEBUG && settings.settings.value.debugProOverride))

    private val _price = MutableStateFlow(FALLBACK_PRICE)
    val price: StateFlow<String> = _price.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var productDetails: ProductDetails? = null
    private var retryDelayMs = 1_000L

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    fun start() = connect()

    private fun connect() {
        if (billingClient.isReady) return
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    retryDelayMs = 1_000L
                    queryProduct()
                    refreshPurchases(userInitiated = false)
                }
            }

            override fun onBillingServiceDisconnected() {
                // Exponential backoff; Play Store may be updating or unavailable (fine — Pro is cached).
                scope.launch {
                    delay(retryDelayMs)
                    retryDelayMs = (retryDelayMs * 2).coerceAtMost(60_000L)
                    connect()
                }
            }
        })
    }

    private fun queryProduct() {
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build(),
                ),
            )
            .build()
        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val details = detailsList.firstOrNull { it.productId == PRODUCT_ID }
                productDetails = details
                details?.oneTimePurchaseOfferDetails?.formattedPrice?.let { _price.value = it }
            }
        }
    }

    /** Launches the Play purchase sheet. Never called mid-game without the user tapping "Unlock". */
    fun launchPurchase(activity: Activity) {
        val details = productDetails
        if (!billingClient.isReady || details == null) {
            _messages.tryEmit("Google Play isn't available right now. Please try again in a moment.")
            connect()
            if (billingClient.isReady) queryProduct()
            return
        }
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).build()),
            )
            .build()
        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            refreshPurchases(userInitiated = true)
        }
    }

    fun restorePurchases() = refreshPurchases(userInitiated = true)

    private fun refreshPurchases(userInitiated: Boolean) {
        if (!billingClient.isReady) {
            if (userInitiated) _messages.tryEmit("Connecting to Google Play… try Restore again in a moment.")
            connect()
            return
        }
        _busy.value = true
        billingClient.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
        ) { result, purchases ->
            _busy.value = false
            if (result.responseCode != BillingClient.BillingResponseCode.OK) {
                if (userInitiated) _messages.tryEmit("Couldn't reach Google Play (${result.debugMessage}).")
                return@queryPurchasesAsync
            }
            val pro = purchases.filter { PRODUCT_ID in it.products }
            pro.forEach(::handlePurchase)
            val owned = pro.any { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            // Play is the source of truth: also clears a refunded / revoked entitlement.
            setEntitlement(owned)
            if (userInitiated) {
                _messages.tryEmit(if (owned) "Pro restored — thank you!" else "No previous Pro purchase found on this Google account.")
            }
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> purchases.orEmpty().forEach(::handlePurchase)
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> refreshPurchases(userInitiated = true)
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            else -> _messages.tryEmit("Purchase didn't complete (${result.debugMessage.ifBlank { "code ${result.responseCode}" }}).")
        }
    }

    private fun handlePurchase(purchase: Purchase) {
        if (PRODUCT_ID !in purchase.products) return
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PURCHASED -> {
                setEntitlement(true)
                if (!purchase.isAcknowledged) {
                    val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(purchase.purchaseToken).build()
                    billingClient.acknowledgePurchase(params) { ack ->
                        if (ack.responseCode != BillingClient.BillingResponseCode.OK) {
                            // Will be retried on next launch via refreshPurchases().
                            _messages.tryEmit("Pro unlocked. Confirmation with Google Play will finish next launch.")
                        }
                    }
                }
            }
            Purchase.PurchaseState.PENDING ->
                _messages.tryEmit("Purchase pending — Pro unlocks automatically once payment completes.")
            else -> Unit
        }
    }

    private fun setEntitlement(owned: Boolean) {
        _purchased.value = owned
        prefs.edit().putBoolean(KEY_PRO, owned).apply()
    }

    fun end() {
        if (billingClient.isReady) billingClient.endConnection()
    }
}
