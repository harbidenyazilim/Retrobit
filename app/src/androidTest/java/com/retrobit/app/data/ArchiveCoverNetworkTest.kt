package com.retrobit.app.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.RetrobitApplication
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ArchiveCoverNetworkTest {
    @Test fun ps1AndPspOriginalArchiveNamesResolveCovers() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("coverNetworkTest") == "true")
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RetrobitApplication
        val games = listOf(
            LibraryGame(java.util.UUID.randomUUID().toString(), "Crash Bandicoot", "ps1", "content://archive#ps1",
                fileName = "Crash Bandicoot (USA).cue", pendingEntry = "PS1/Crash Bandicoot (USA).cue"),
            LibraryGame(java.util.UUID.randomUUID().toString(), "Need for Speed - Most Wanted - 5-1-0", "psp", "content://archive#psp",
                fileName = "Need for Speed - Most Wanted - 5-1-0 (USA).iso", pendingEntry = "PSP/Need for Speed - Most Wanted - 5-1-0 (USA).iso")
        )
        games.forEach { game ->
            val url = app.container.coverRepository.coverForLibrary(game)
            assertNotNull("Cover lookup failed for ${game.consoleId}: ${game.fileName}", url)
        }
    }
}
