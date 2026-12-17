package com.retrobit.app.data

import android.content.Context
import com.retrobit.app.data.external.ExternalDownloadImporter
import okhttp3.ConnectionSpec
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val constrained = DeviceClass.isConstrained(appContext)

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .followSslRedirects(false)
        .apply {
            if (constrained) {
                dispatcher(Dispatcher().apply {
                    maxRequests = 8
                    maxRequestsPerHost = 4
                })
            }
        }
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    val wikiApi = WikiApi(httpClient)

    val gameRepository = GameRepository(appContext)
    val gameMetadataRepository = GameMetadataRepository(appContext, wikiApi, gameRepository)
    val settingsRepository = SettingsRepository(appContext)
    val libraryRepository = LibraryRepository(appContext)
    val coverRepository = CoverRepository(appContext, wikiApi, gameRepository)
    val cheatRepository = CheatRepository(appContext)
    val romImporter = RomImporter(appContext, libraryRepository, gameRepository, coverRepository)
    val coreManager = CoreManager(appContext)
    val externalDownloadImporter = ExternalDownloadImporter(appContext, romImporter, coreManager, httpClient)
    val saveBackupManager = SaveBackupManager(appContext, coreManager.savesDirectory)
}
