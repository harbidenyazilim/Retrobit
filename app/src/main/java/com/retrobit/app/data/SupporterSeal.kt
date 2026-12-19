package com.retrobit.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** Local cache only. Ownership continues to come from Play's verified inventory. */
internal object SupporterSeal {
    val unlocked = booleanPreferencesKey("supporter_unlocked")
    val source = stringPreferencesKey("supporter_source")
    val proof = stringPreferencesKey("supporter_proof_v1")
    private val migrated = booleanPreferencesKey("supporter_migrated_v1")
    private const val ALIAS = "retrobit.supporter.v1"

    private val key by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)
            ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN).build())
                generateKey()
            }
    }

    // No user-controlled fields, purchase tokens or wallet keys are included.
    fun issue(packageName: String): String {
        val mac = Mac.getInstance("HmacSHA256").apply { init(key) }
        return Base64.getEncoder().encodeToString(mac.doFinal("v1|$packageName|play|supporter_pack".toByteArray()))
    }

    fun matches(stored: String?, expected: String): Boolean =
        stored != null && MessageDigest.isEqual(stored.toByteArray(), expected.toByteArray())

    fun migration(context: Context, createSeal: (String) -> String = ::issue) = object : DataMigration<Preferences> {
        private var readyForMarker = false

        override suspend fun shouldMigrate(currentData: Preferences) = currentData.asMap()[migrated] != true

        override suspend fun migrate(currentData: Preferences): Preferences {
            readyForMarker = false
            val prefs = currentData.toMutablePreferences()
            // Preserve existing offline purchases on upgrade only. A missing proof after
            // migration is never repaired from a Boolean. Play can re-issue on restore.
            val marker = File(context.noBackupFilesDir, "supporter-migrated-v1")
            val legacy = currentData.asMap()[unlocked] == true &&
                currentData.asMap()[source] == SettingsData.SUPPORTER_SOURCE_PLAY
            if (legacy && !prefs.contains(proof) && !marker.exists()) {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                if (info.lastUpdateTime > info.firstInstallTime) {
                    // DataStore can still invoke cleanUp when migrate returns the input
                    // unchanged. Keep both markers absent so the next launch can retry.
                    val seal = try {
                        createSeal(context.packageName)
                    } catch (_: java.security.GeneralSecurityException) {
                        return currentData
                    } catch (_: java.security.ProviderException) {
                        return currentData
                    } catch (_: java.io.IOException) {
                        return currentData
                    }
                    prefs[proof] = seal
                }
            }
            prefs[migrated] = true
            readyForMarker = true
            return prefs.toPreferences()
        }

        override suspend fun cleanUp() {
            if (!readyForMarker) return
            // DataStore calls cleanUp only after the preferences transaction commits.
            runCatching { File(context.noBackupFilesDir, "supporter-migrated-v1").createNewFile() }
        }
    }
}
