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

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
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
    }

    val wikiApi by lazy { WikiApi(httpClient) }

    val gameRepository by lazy { GameRepository(appContext) }
    val gameMetadataRepository by lazy { GameMetadataRepository(appContext, wikiApi, gameRepository) }
    val settingsRepository = SettingsRepository(appContext)
    val libraryRepository = LibraryRepository(appContext)
    val coverRepository by lazy { CoverRepository(appContext, wikiApi, gameRepository) }
    val cheatRepository by lazy { CheatRepository(appContext) }
    val romImporter by lazy { RomImporter(appContext, libraryRepository, gameRepository, coverRepository) }
    val coreManager = CoreManager(appContext)
    val externalDownloadImporter by lazy { ExternalDownloadImporter(appContext, romImporter, coreManager, httpClient) }
    val saveBackupManager by lazy { SaveBackupManager(appContext, coreManager.savesDirectory) }
}
