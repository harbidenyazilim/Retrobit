package com.retrobit.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.retrobit.app.BuildConfig
import com.retrobit.app.data.external.ExternalImportRequest
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val DAY_MS = 86_400_000L
private const val WALLET_NAME = "retrobit_arcade_wallet"
private val Context.arcadeDataStore by preferencesDataStore(
    name = WALLET_NAME,
    // A corrupt file must never look like a fresh install.
    corruptionHandler = ReplaceFileCorruptionHandler { mutablePreferencesOf(Keys.tokens to 0) }
)

private object Keys {
    val tokens = intPreferencesKey("tokens")
    val maxDay = longPreferencesKey("maxSeenEpochDay")
    val refillDay = longPreferencesKey("lastRefillEpochDay")
    val bonus = booleanPreferencesKey("supporterBonusClaimed")
    val sub = booleanPreferencesKey("cloudPassActive")
    // Older wallets included this field in their integrity tag.
    val retiredCloudPurchase = booleanPreferencesKey("cloudLifetime")
    val sessions = intPreferencesKey("completedSessions")
    val prompt = longPreferencesKey("lastReviewPromptMs")
    val credits = stringSetPreferencesKey("purchaseHashes")
    val reserved = intPreferencesKey("reservedTokens")
    val tag = stringPreferencesKey("integrity")
}

private fun walletKey(): SecretKey {
    val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    (store.getKey(WALLET_NAME, null) as? SecretKey)?.let { return it }
    return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
        init(KeyGenParameterSpec.Builder(WALLET_NAME, KeyProperties.PURPOSE_SIGN).build())
        generateKey()
    }
}

data class ArcadeWalletState(
    val tokens: Int = ArcadeWalletRepository.WELCOME_TOKENS,
    val cloudPassActive: Boolean = false,
    val supporterBonusClaimed: Boolean = false,
    val nextRefillEpochMs: Long = 0L,
    val completedSessions: Int = 0,
    val loaded: Boolean = false
) {
    val hasUnlimitedPass: Boolean get() = cloudPassActive
}

class ArcadeWalletRepository internal constructor(
    private val store: DataStore<Preferences>,
    keyProvider: () -> SecretKey
) {
    companion object {
        const val WELCOME_TOKENS = 15
        const val DAILY_REFILL_CAP = 5
        const val SUPPORTER_LAUNCH_BONUS_TOKENS = 50
        const val COST_CLOUD_PLAY = 1
        const val COST_CLOUD_SAVE = 3
        const val MAX_PACK_SAVE_COST = 10

        @Volatile private var instance: ArcadeWalletRepository? = null

        fun get(context: Context): ArcadeWalletRepository = instance ?: synchronized(this) {
            instance ?: ArcadeWalletRepository(context.applicationContext.arcadeDataStore, ::walletKey)
                .also { instance = it }
        }

        fun externalImportCost(request: ExternalImportRequest, hasUnlimited: Boolean): Int =
            if (hasUnlimited) 0 else when (request) {
                is ExternalImportRequest.Bios, is ExternalImportRequest.CatalogFeed -> 0
                is ExternalImportRequest.Rom -> COST_CLOUD_SAVE
                is ExternalImportRequest.Pack -> minOf(
                    MAX_PACK_SAVE_COST,
                    (request.manifest?.items?.size ?: 1).coerceIn(1, MAX_PACK_SAVE_COST) * COST_CLOUD_SAVE
                )
            }
    }

    fun externalImportCost(request: ExternalImportRequest, hasUnlimited: Boolean) =
        Companion.externalImportCost(request, hasUnlimited)

    private val key by lazy(keyProvider)
    private val mutex = Mutex()
    private val live = MutableStateFlow(ArcadeWalletState())
    val state: StateFlow<ArcadeWalletState> = live.asStateFlow()

    private fun tag(p: Preferences): String {
        val payload = listOf(
            p[Keys.tokens], p[Keys.maxDay], p[Keys.refillDay], p[Keys.bonus], p[Keys.sub],
            p[Keys.retiredCloudPurchase], p[Keys.sessions], p[Keys.prompt], p[Keys.reserved],
            p[Keys.credits].orEmpty().sorted().joinToString(",")
        ).joinToString("|")
        val mac = Mac.getInstance("HmacSHA256").apply { init(key) }
        return Base64.getEncoder().encodeToString(mac.doFinal(payload.toByteArray()))
    }

    private fun authentic(p: Preferences): Boolean = try {
        val stored = p[Keys.tag]
        stored != null && MessageDigest.isEqual(stored.toByteArray(), tag(p).toByteArray())
    } catch (_: ClassCastException) {
        // A preferences editor can replace a key with a value of another type.
        false
    }

    private fun MutablePreferences.initialize(day: Long, fresh: Boolean) {
        clear()
        this[Keys.tokens] = if (fresh) WELCOME_TOKENS else 0
        this[Keys.maxDay] = day
        this[Keys.refillDay] = day
        this[Keys.bonus] = !fresh
        this[Keys.sub] = false
        this[Keys.sessions] = 0
        this[Keys.prompt] = 0L
        this[Keys.reserved] = 0
    }

    private fun MutablePreferences.addTokens(amount: Int) {
        this[Keys.tokens] = (getValue(Keys.tokens).toLong() + amount).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
    }

    private fun <T : Any> Preferences.getValue(key: Preferences.Key<T>): T = checkNotNull(this[key])

    // Publish only committed snapshots, in commit order. A cancelled caller must still learn
    // whether its debit landed so that the matching finally block can settle it.
    private suspend fun <T> update(
        day: Long = System.currentTimeMillis() / DAY_MS,
        change: MutablePreferences.() -> T
    ): T = withContext(NonCancellable) {
        // Keep Keystore calls and purchase history hashing off the UI thread. The outer
        // non-cancellable context also protects the return dispatch after a successful write.
        withContext(Dispatchers.IO) { editWallet(day, change) }
    }

    private suspend fun <T> editWallet(day: Long, change: MutablePreferences.() -> T): T =
        mutex.withLock {
            var result: T? = null
            val saved = store.edit { p ->
                // Always authenticate the stored state. Re-sign only if this edit changes it.
                val fresh = p.asMap().isEmpty()
                val verified = if (!fresh && authentic(p)) p.toPreferences() else null
                if (fresh) {
                    p.initialize(day, fresh = true)
                } else if (verified == null) {
                    p.initialize(day, fresh = false)
                } else if (!live.value.loaded) {
                    // Only a new process can inherit reservations without live downloads.
                    p.addTokens(p.getValue(Keys.reserved))
                    p[Keys.reserved] = 0
                }
                result = p.change()
                if (verified != p) p[Keys.tag] = tag(p)
            }
            live.value = ArcadeWalletState(
                tokens = saved.getValue(Keys.tokens),
                cloudPassActive = saved.getValue(Keys.sub),
                supporterBonusClaimed = saved.getValue(Keys.bonus),
                nextRefillEpochMs = (saved.getValue(Keys.maxDay) + 1) * DAY_MS,
                completedSessions = saved.getValue(Keys.sessions),
                loaded = true
            )
            @Suppress("UNCHECKED_CAST")
            (result as T)
        }

    suspend fun refreshDailyRefill(nowMs: Long = System.currentTimeMillis()) {
        val today = nowMs / DAY_MS
        update(today) {
            if (today > getValue(Keys.maxDay)) {
                this[Keys.maxDay] = today
                if (getValue(Keys.tokens) < DAILY_REFILL_CAP) {
                    this[Keys.tokens] = DAILY_REFILL_CAP
                    this[Keys.refillDay] = today
                }
            }
        }
    }

    // null means insufficient funds. Zero means entitled, so a failure must not mint a refund.
    private suspend fun debit(cost: Int, reserve: Boolean): Int? {
        if (cost <= 0) return 0
        return update {
            when {
                getValue(Keys.sub) -> 0
                getValue(Keys.tokens) < cost -> null
                else -> {
                    addTokens(-cost)
                    if (reserve) this[Keys.reserved] = Math.addExact(getValue(Keys.reserved), cost)
                    cost
                }
            }
        }
    }

    suspend fun trySpend(cost: Int): Boolean = debit(cost, reserve = false) != null

    suspend fun refund(amount: Int) {
        if (amount > 0) update { addTokens(amount) }
    }

    /** Call commit at the first successful delivery, including the first item of a partial pack. */
    internal suspend fun withCharge(cost: Int, action: suspend (commit: suspend () -> Unit) -> Unit): Boolean {
        currentCoroutineContext().ensureActive()
        var held = debit(cost, reserve = true) ?: return false
        suspend fun settle(refund: Boolean) {
            if (held == 0) return
            update {
                val amount = minOf(held, getValue(Keys.reserved))
                this[Keys.reserved] = getValue(Keys.reserved) - amount
                if (refund) addTokens(amount)
            }
            held = 0
        }
        try {
            currentCoroutineContext().ensureActive()
            action { settle(refund = false) }
            return true
        } finally {
            settle(refund = true)
        }
    }

    suspend fun creditPurchasedTokens(amount: Int, purchaseToken: String): Boolean {
        if (amount <= 0 || purchaseToken.isBlank()) return false
        val hash = Base64.getEncoder().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(purchaseToken.toByteArray())
        )
        return update {
            val previous = this[Keys.credits].orEmpty()
            if (hash in previous) return@update false
            val balance = Math.addExact(getValue(Keys.tokens), amount)
            this[Keys.tokens] = balance
            this[Keys.credits] = previous + hash
            true
        }
    }

    suspend fun syncCloudPass(active: Boolean): Boolean =
        update {
            val newlyActive = active && !getValue(Keys.sub)
            this[Keys.sub] = active
            newlyActive
        }

    suspend fun claimSupporterCampaignBonusOnce(): Boolean = update {
        if (getValue(Keys.bonus)) return@update false
        this[Keys.bonus] = true
        addTokens(SUPPORTER_LAUNCH_BONUS_TOKENS)
        true
    }

    suspend fun recordCompletedSession(nowMs: Long = System.currentTimeMillis()): Boolean = update {
        val count = getValue(Keys.sessions) + 1
        this[Keys.sessions] = count
        val ready = count == 3 || (count > 3 && nowMs - getValue(Keys.prompt) >= 90L * DAY_MS)
        if (ready) this[Keys.prompt] = nowMs
        ready
    }

    suspend fun debugGrantTokens(delta: Int) {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        update { addTokens(delta) }
    }

    suspend fun debugSetTokens(value: Int) {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        update { this[Keys.tokens] = value.coerceAtLeast(0) }
    }

    suspend fun debugToggleUnlimited() {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        update {
            this[Keys.sub] = !getValue(Keys.sub)
        }
    }

    suspend fun debugResetWallet() {
        if (!BuildConfig.SUPPORTER_TEST_UNLOCK) return
        val day = System.currentTimeMillis() / DAY_MS
        update(day) { initialize(day, fresh = true) }
    }
}
