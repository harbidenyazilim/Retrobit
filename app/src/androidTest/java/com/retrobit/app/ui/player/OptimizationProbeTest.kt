package com.retrobit.app.ui.player

import android.content.ContextWrapper
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.data.ArcadeWalletRepository
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.ImportTitle
import com.retrobit.app.data.db.RetrobitDatabase
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in only. No commercial media, production DB, purchases or device settings needed. */
class OptimizationProbeTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RetrobitApplication
    private fun isolate() = assumeTrue(app.packageName == "com.retrobit.test.phonepadtouchqa")

    @Test fun prepare() {
        isolate()
        runBlocking {
            app.container.settingsRepository.apply {
                setOnboardingDone(true)
                setIntroShown(true)
            }
        }
    }

    @Test fun ignoredInsertDoesNotReserveTitle() {
        isolate()
        runBlocking {
            val library = app.container.libraryRepository
            check(library.awaitLoad())
            val id = java.util.UUID.randomUUID().toString()
            val game = LibraryGame(id, "Probe $id", "gb", "test/$id.gb", fileName = "$id.gb")
            val taken = library.library.value.first().id
            check(library.addLibraryGames(listOf(game.copy(id = taken))).isEmpty())
            check(library.addLibraryGames(listOf(game)) == listOf(game))
        }
    }

    @Test fun measureStorage() {
        isolate()
        val batch = List(1200) { i ->
            val name = "Probe collection ${i+1000}"
            LibraryGame("i$i", name, "gb", "test/$i.gb", fileName = "$name.gb")
        }
        repeat(3) {
            val t = SystemClock.elapsedRealtimeNanos()
            check(ImportTitle.newGames(emptyList(), batch) == batch)
            Log.i("RetroPerf", "unique_us=${(SystemClock.elapsedRealtimeNanos()-t)/1000}")
        }
        val source = List(2500) { i -> LibraryGame("i$i", "Entry $i", "gb", "test/$i.gb",
            addedAt = i.toLong(), fileName = "$i.gb", catalogId = if (i%2 == 0) "c$i" else null,
            playCount = i, playSeconds = i.toLong(), pendingEntry = "source-$i") }
        repeat(5) { round ->
            val scratch = File(app.cacheDir, "probe-${java.util.UUID.randomUUID()}.db")
            val context = object : ContextWrapper(app) {
                override fun getDatabasePath(name: String) = scratch
            }
            RetrobitDatabase(context).use { db ->
                check(db.writableDatabase.path == scratch.absolutePath)
                val t = SystemClock.elapsedRealtimeNanos()
                check(db.insertGames(source) == source)
                val inserted = SystemClock.elapsedRealtimeNanos()
                check(db.insertGames(source).isEmpty())
                val repeated = SystemClock.elapsedRealtimeNanos()
                val rows = db.getAllGames()
                val read = SystemClock.elapsedRealtimeNanos()
                check(rows == source.reversed())
                Log.i("RetroPerf", "round=$round insert_us=${(inserted-t)/1000} dup_us=${(repeated-inserted)/1000} read_us=${(read-repeated)/1000}")
            }
        }
        runBlocking {
            val wallet = ArcadeWalletRepository.get(app)
            wallet.refreshDailyRefill()
            val samples = List(21) {
                val start = SystemClock.elapsedRealtimeNanos()
                wallet.refreshDailyRefill()
                (SystemClock.elapsedRealtimeNanos()-start)/1000
            }.sorted()
            Log.i("RetroPerf", "wallet_us p50=${samples[10]} p95=${samples[19]}")
            val data = app.container
            data.libraryRepository.loaded.first { it }
            val probe = inputProbeCartridge()
            val archive = File(app.cacheDir, "optimize-input.zip")
            val base = InstrumentationRegistry.getArguments().getString("zipBase")?.toInt() ?: 1000
            repeat(4) { round ->
                ZipOutputStream(archive.outputStream()).use { zip ->
                    repeat(128) { i ->
                        zip.putNextEntry(ZipEntry("Probe cartridge ${i+base}.gb"))
                        zip.write(probe)
                        zip.closeEntry()
                    }
                }
                val t = SystemClock.elapsedRealtime()
                val result = data.romImporter.importExternalFile(archive, archive.name, "gb", "GameBoy", false)
                Log.i("RetroPerf", "zip=$round ms=${SystemClock.elapsedRealtime()-t} new=${result.imported} duplicate=${result.skipped} failed=${result.failed}")
                check(result.failed == 0 && result.imported + result.skipped == 128)
            }
        }
    }
}
