package com.retrobit.app.ui.player

import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.net.TrafficStats
import com.retrobit.app.data.external.CustomCatalogSource
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import com.retrobit.app.data.external.safeImportUri
import android.util.Log
import androidx.core.content.FileProvider
import androidx.datastore.preferences.core.preferencesOf
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.data.ArcadeWalletRepository
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.ImportTitle
import com.retrobit.app.data.SupporterSeal
import com.retrobit.app.data.SaveRestoreTransaction
import java.nio.file.Files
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

    /** Sends only the generated input cartridge to the separate minified QA package. */
    @Test fun shareProbeWithMinifiedBuild() {
        isolate()
        assumeTrue(InstrumentationRegistry.getArguments().getString("releaseProbe") == "true")
        val folder = File(app.cacheDir, "showcase").apply { mkdirs() }
        val cartridge = File(folder, "Retrobit Pad Probe.gb").apply { writeBytes(inputProbeCartridge()) }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", cartridge)
        app.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setClassName("com.retrobit.test.optverified", "com.retrobit.app.MainActivity")
            setDataAndType(uri, "application/octet-stream")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        })
        // Finishing instrumentation kills the provider process and any client still
        // reading from it. Keep it alive until the imported game is visible.
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun showsGame(node: AccessibilityNodeInfo): Boolean {
            // A duplicate import keeps the current selection, so GBC can be off screen.
            if (node.text?.toString() == "1 oyun · 1 sistem") return true
            return (0 until node.childCount).any { node.getChild(it)?.let(::showsGame) == true }
        }
        // A second run may already be showing the previous import.
        SystemClock.sleep(1500)
        val deadline = SystemClock.uptimeMillis() + 15_000L
        while (SystemClock.uptimeMillis() < deadline) {
            val root = ui.rootInActiveWindow
            if (root?.packageName?.toString() == "com.retrobit.test.optverified" &&
                showsGame(root)
            ) return
            SystemClock.sleep(250)
        }
        error("Minified QA launcher did not show the imported game")
    }

    @Test fun importBoundary() {
        isolate()
        val name = app.packageName
        for (uri in listOf("content://$name.files/rom", "content://0@$name.files/x",
            "https://example.invalid/file", "file:///proc/self/maps", "file:///storage/../proc/self/maps",
            "file://${app.filesDir}/private", "content:///no-authority")) {
            check(safeImportUri(Uri.parse(uri), name) == null)
        }
        val document = Uri.parse("content://com.android.externalstorage.documents/document/42")
        check(safeImportUri(document, name) == document)
    }

    @Test fun verifyLocalProof() {
        isolate()
        val name = app.packageName
        val expected = SupporterSeal.issue(name)
        check(!SupporterSeal.matches(null, expected))
        check(!SupporterSeal.matches("invalid", expected))
        check(!SupporterSeal.matches(SupporterSeal.issue("$name.other"), expected))
        val samples = List(21) {
            val start = SystemClock.elapsedRealtimeNanos()
            check(SupporterSeal.matches(SupporterSeal.issue(name), expected))
            (SystemClock.elapsedRealtimeNanos() - start) / 1000
        }.sorted()
        Log.i("RetroPerf", "seal_us p50=${samples[10]} p95=${samples[19]}")
    }

    @Test fun interruptedSealMigrationRetriesOnUpgrade() {
        isolate()
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        assumeTrue(info.lastUpdateTime > info.firstInstallTime)
        val root = Files.createTempDirectory(app.cacheDir.toPath(), "proof-probe").toFile()
        val context = object : ContextWrapper(app) {
            override fun getNoBackupFilesDir() = root
        }
        try {
            runBlocking {
                val old = preferencesOf(SupporterSeal.unlocked to true, SupporterSeal.source to "play")
                val failed = SupporterSeal.migration(context) { throw java.security.KeyStoreException() }
                check(failed.shouldMigrate(old))
                check(failed.migrate(old) == old)
                failed.cleanUp()
                check(root.list().orEmpty().isEmpty())
                val retry = SupporterSeal.migration(context)
                check(retry.shouldMigrate(old))
                val saved = retry.migrate(old)
                check(SupporterSeal.matches(saved[SupporterSeal.proof], SupporterSeal.issue(app.packageName)))
                retry.cleanUp()
                check(!retry.shouldMigrate(saved))
                // An old unsealed snapshot must not be signed again after success.
                check(!SupporterSeal.migration(context).migrate(old).contains(SupporterSeal.proof))
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun catalogMetadataOnly() {
        isolate()
        val args = InstrumentationRegistry.getArguments()
        val url = args.getString("feedProbe")
        assumeTrue(url != null)
        runBlocking {
            val source = CustomCatalogSource(requireNotNull(url))
            val uid = android.os.Process.myUid()
            repeat(3) { index ->
                val rx = TrafficStats.getUidRxBytes(uid)
                val start = SystemClock.elapsedRealtime()
                val page = app.container.externalDownloadImporter.fetchCatalog(
                    source, false, "genesis", limit = 30, includeBios = false, includePacks = false
                )
                val elapsed = SystemClock.elapsedRealtime() - start
                check(page.items.isNotEmpty() && page.items.size <= 30)
                val bytes = TrafficStats.getUidRxBytes(uid)
                val delta = if (rx >= 0 && bytes >= rx) bytes - rx else -1
                Log.i("RetroPerf", "feed=$index rows=${page.items.size} ms=$elapsed uid_rx=$delta")
            }
        }
    }

    // Windows may skip the JVM case if link creation requires privileges. Use a
    // fresh cache subdirectory on Android, never the application's real save tree.
    @Test fun restoreRejectsSymlink() {
        isolate()
        val root = Files.createTempDirectory(app.cacheDir.toPath(), "restore-probe").toFile()
        val live = File(root, "saves").apply { mkdir() }
        val outside = File(root, "outside").apply { mkdir() }
        val sentinel = File(outside, "game.state").apply { writeText("outside") }
        val original = File(live, "game.state").apply { writeText("original") }
        val link = Files.createSymbolicLink(File(live, "linked").toPath(), outside.toPath())
        try {
            val zip = java.io.ByteArrayOutputStream()
            ZipOutputStream(zip).use {
                it.putNextEntry(ZipEntry("linked/game.state"))
                it.write(1)
                it.closeEntry()
            }
            check(SaveRestoreTransaction.restore(live, zip.toByteArray().inputStream()) == 0)
            check(original.readText() == "original" && sentinel.readText() == "outside")
            check(Files.isSymbolicLink(link))
        } finally {
            Files.deleteIfExists(link)
            root.deleteRecursively()
        }
    }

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
