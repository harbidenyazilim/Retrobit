package com.retrobit.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import com.retrobit.app.billing.ArcadeProducts
import com.retrobit.app.data.external.CustomCatalogSource
import com.retrobit.app.data.external.ExternalImportHttp
import com.retrobit.app.data.external.ExternalImportRequest
import com.retrobit.app.data.external.ExternalImportValidator
import com.retrobit.app.data.external.RbPackItem
import com.retrobit.app.data.external.RbPackManifest
import com.retrobit.app.data.external.catalogSignature
import java.io.IOException
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArcadeWalletRepositoryTest {
    private class MemoryStore : DataStore<Preferences> {
        override val data = MutableStateFlow(emptyPreferences())
        private val lock = Mutex()
        var beforeCommit: suspend () -> Unit = {}
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
            lock.withLock {
                val result = transform(data.value)
                beforeCommit()
                data.value = result
                result
            }
    }

    private val store = MemoryStore()
    private fun reopen() = ArcadeWalletRepository(store) { SecretKeySpec(ByteArray(32) { 42 }, "HmacSHA256") }
    private val wallet = reopen()
    private val day = 86_400_000L
    private val now = 20_000L * day
    private val rom = RbPackItem("rom", "nes", filename = "game.nes", url = "https://example.org/game.nes")

    @Test fun welcomeIsOnceAndRefillOnlyTopsUpOnNewHighWaterDay() = runBlocking {
        assertFalse(wallet.state.value.loaded)
        wallet.refreshDailyRefill(now)
        assertTrue(wallet.state.value.loaded)
        assertEquals(15, wallet.state.value.tokens)
        assertEquals(now + day, wallet.state.value.nextRefillEpochMs)
        wallet.refreshDailyRefill(now + day)
        assertEquals(15, wallet.state.value.tokens)
        assertTrue(wallet.trySpend(13))
        wallet.refreshDailyRefill(now + day + 123)
        assertEquals(2, wallet.state.value.tokens)
        val next = reopen()
        next.refreshDailyRefill(now + 2 * day)
        assertEquals(5, next.state.value.tokens)
        assertTrue(next.trySpend(5))
        next.refreshDailyRefill(now)
        next.refreshDailyRefill(now + 2 * day)
        assertEquals(0, next.state.value.tokens)
        assertEquals(now + 3 * day, next.state.value.nextRefillEpochMs)
        next.refreshDailyRefill(now + 3 * day)
        assertEquals(5, next.state.value.tokens)
    }

    @Test fun campaignAndReceiptsAreIdempotentAcrossConcurrentCallbacksAndRestart() = runBlocking {
        wallet.refreshDailyRefill(now)
        val claims = List(10) { async(Dispatchers.Default) { wallet.claimSupporterCampaignBonusOnce() } }
        assertEquals(1, claims.awaitAll().count { it })
        assertEquals(65, wallet.state.value.tokens)
        val credits = List(10) { async(Dispatchers.Default) { wallet.creditPurchasedTokens(100, "receipt") } }
        assertEquals(1, credits.awaitAll().count { it })
        val next = reopen()
        assertFalse(next.creditPurchasedTokens(100, "receipt"))
        assertFalse(next.claimSupporterCampaignBonusOnce())
        assertFalse(next.creditPurchasedTokens(25, " "))
        assertFalse(next.creditPurchasedTokens(-10, "new"))
        assertTrue(next.creditPurchasedTokens(25, "new"))
        assertEquals(190, next.state.value.tokens)
    }

    @Test fun costsAndUnlimitedEntitlements() = runBlocking {
        assertEquals(1, ArcadeWalletRepository.COST_CLOUD_PLAY)
        assertEquals(3, ArcadeWalletRepository.COST_CLOUD_SAVE)
        fun pack(count: Int) = ExternalImportRequest.Pack(
            "pack", manifest = RbPackManifest("retrobit-pack/v1", "pack", items = List(count) { rom })
        )
        val costs = listOf(
            ExternalImportRequest.Rom(rom) to 3,
            ExternalImportRequest.Bios(rom.copy(type = "bios")) to 0,
            ExternalImportRequest.CatalogFeed(CustomCatalogSource("https://example.org/catalog")) to 0,
            ExternalImportRequest.Pack("remote") to 3,
            pack(0) to 3, pack(1) to 3, pack(2) to 6, pack(3) to 9, pack(4) to 10, pack(200) to 10
        )
        for ((request, cost) in costs) {
            assertEquals(cost, wallet.externalImportCost(request, false))
            assertEquals(0, wallet.externalImportCost(request, true))
        }
        wallet.refreshDailyRefill(now)
        assertTrue(wallet.syncCloudPass(true))
        assertFalse(wallet.syncCloudPass(true))
        assertTrue(wallet.state.value.hasUnlimitedPass)
        assertTrue(wallet.trySpend(300))
        assertTrue(wallet.withCharge(3) { /* A failed free operation cannot mint tokens. */ })
        assertEquals(15, wallet.state.value.tokens)
        wallet.syncCloudPass(false)
        assertFalse(wallet.trySpend(16))
        assertTrue(wallet.trySpend(-1))
        assertEquals(15, wallet.state.value.tokens)
    }

    @Test fun concurrentSpendsCannotOverdrawAndRefundCannotOverflow() = runBlocking {
        wallet.refreshDailyRefill(now)
        val spends = List(20) { async(Dispatchers.Default) { wallet.trySpend(3) } }
        assertEquals(5, spends.awaitAll().count { it })
        assertFalse(wallet.withCharge(1) { error("download must not start") })
        wallet.refund(3)
        wallet.refund(-3)
        assertEquals(3, wallet.state.value.tokens)
        wallet.refund(Int.MAX_VALUE)
        assertEquals(Int.MAX_VALUE, wallet.state.value.tokens)
    }

    @Test fun failedCancelledAndEmptyDownloadsRefundOnlyUncommittedCharges() = runBlocking {
        wallet.refreshDailyRefill(now)
        val failure = runCatching { wallet.withCharge(1) { throw IOException("offline") } }
        assertTrue(failure.exceptionOrNull() is IOException)
        assertEquals(15, wallet.state.value.tokens)
        assertTrue(wallet.withCharge(3) { /* All skipped, nothing imported. */ })
        assertEquals(15, wallet.state.value.tokens)
        for (partial in listOf(false, true)) {
            val starting = CompletableDeferred<Unit>()
            val job = launch {
                wallet.withCharge(10) { commit ->
                    if (partial) commit()
                    starting.complete(Unit)
                    awaitCancellation()
                }
            }
            starting.await()
            assertEquals(5, wallet.state.value.tokens)
            job.cancelAndJoin()
            assertEquals(if (partial) 5 else 15, wallet.state.value.tokens)
        }
    }

    @Test fun aNewProcessRecoversAnInterruptedReservationOnlyOnce() = runBlocking {
        wallet.refreshDailyRefill(now)
        wallet.withCharge(3) { _ ->
            assertEquals(12, wallet.state.value.tokens)
            val next = reopen()
            next.refreshDailyRefill(now)
            assertEquals(15, next.state.value.tokens)
            assertTrue(next.trySpend(1))
            next.refreshDailyRefill(now)
            assertEquals(14, next.state.value.tokens)
        }
        assertEquals(14, wallet.state.value.tokens)
    }

    @Test fun cancellationDuringDebitRefundsWithoutStartingDownload() = runBlocking {
        wallet.refreshDailyRefill(now)
        val writing = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        store.beforeCommit = {
            writing.complete(Unit)
            release.await()
        }
        var downloaded = false
        val job = launch { wallet.withCharge(3) { downloaded = true } }
        writing.await()
        job.cancel()
        release.complete(Unit)
        job.join()
        assertFalse(downloaded)
        assertEquals(15, wallet.state.value.tokens)
        val next = reopen()
        next.refreshDailyRefill(now)
        assertEquals(15, next.state.value.tokens)
    }

    @Test fun committedCostsPersistAndPassChangesCannotCreateRefunds() = runBlocking {
        wallet.refreshDailyRefill(now)
        assertTrue(wallet.withCharge(1) { commit -> commit() })
        assertTrue(wallet.withCharge(3) { commit -> commit() })
        assertEquals(11, wallet.state.value.tokens)
        assertTrue(wallet.withCharge(3) { wallet.syncCloudPass(true) })
        assertEquals(11, wallet.state.value.tokens)
        assertTrue(wallet.withCharge(3) { wallet.syncCloudPass(false) })
        val next = reopen()
        next.refreshDailyRefill(now)
        assertEquals(11, next.state.value.tokens)
        assertFalse(next.state.value.hasUnlimitedPass)
    }

    @Test fun editingUnsignedPreferencesDoesNotGrantCurrencyOrAccess() = runBlocking {
        wallet.refreshDailyRefill(now)
        store.edit {
            it[intPreferencesKey("tokens")] = 1_000_000
            it[booleanPreferencesKey("cloudPassActive")] = true
        }
        val next = reopen()
        next.refreshDailyRefill(now)
        assertEquals(0, next.state.value.tokens)
        assertFalse(next.state.value.hasUnlimitedPass)
        assertFalse(next.claimSupporterCampaignBonusOnce())
        assertFalse(next.trySpend(1))
    }

    @Test fun thirdSessionThenNinetyDayCooldownAcrossRestart() = runBlocking {
        wallet.refreshDailyRefill(now)
        assertFalse(wallet.recordCompletedSession(now))
        assertFalse(wallet.recordCompletedSession(now))
        assertTrue(wallet.recordCompletedSession(now))
        val next = reopen()
        assertFalse(next.recordCompletedSession(now - day))
        assertFalse(next.recordCompletedSession(now + 90 * day - 1))
        assertTrue(next.recordCompletedSession(now + 90 * day))
        assertFalse(next.recordCompletedSession(now + 91 * day))
        assertEquals(7, next.state.value.completedSessions)
    }

    @Test fun skuMappingsAndCatalogSignatureAreStable() {
        assertEquals(25, ArcadeProducts.tokenGrantFor("retrobit_tokens_25"))
        assertEquals(100, ArcadeProducts.tokenGrantFor("retrobit_tokens_100"))
        assertEquals(300, ArcadeProducts.tokenGrantFor("retrobit_tokens_300"))
        assertEquals(0, ArcadeProducts.tokenGrantFor("supporter_pack"))
        assertEquals("retrobit_cloud_pass:retrobit-cloud-monthly", ArcadeProducts.OFFER_MONTHLY)
        assertEquals("retrobit_cloud_pass:retrobit-cloud-yearly", ArcadeProducts.OFFER_YEARLY)
        assertEquals(
            "a5ab9a93955fd1583b52b658180093905a1555508e02d9ef8856d21c1a8c622b",
            catalogSignature(1_700_000_000L, "/catalog/ç oyun")
        )
    }

    @Test fun onlyTheOfficialCatalogGetsSignedEvenAcrossRedirects() = runBlocking {
        val requests = mutableListOf<Request>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            val builder = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .message("test").body("ok".toResponseBody())
            if (requests.size == 1) {
                builder.code(302).header("Location", "https://cdn.retrobit-rom.pages.dev/game%20one?version=2")
            } else builder.code(200)
            builder.build()
        }.build()
        val http = ExternalImportHttp(client)
        val validator = ExternalImportValidator(allowLocalNetwork = true)
        http.withResponse("https://retrobit-rom.pages.dev/api/feed?token=test", validator) { it.string() }
        http.withResponse("https://unit.invalid/feed", validator) { it.string() }
        http.withResponse("http://localhost/feed", validator) { it.string() }
        assertEquals(4, requests.size)
        val request = requests.first()
        assertEquals("retrobit-android/1", request.header("X-Retrobit-Client"))
        val ts = checkNotNull(request.header("X-Retrobit-Ts")).toLong()
        assertEquals(catalogSignature(ts, "/api/feed"), request.header("X-Retrobit-Sig"))
        requests.drop(1).forEach { other ->
            assertTrue(other.headers.names().none { it.startsWith("X-Retrobit-") })
        }
    }
}
