package com.retrobit.app.billing

import android.app.Activity
import android.content.Context

object ArcadeStoreFactory {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context, onResult: (ArcadeStoreResult) -> Unit): ArcadeStoreGateway =
        object : ArcadeStoreGateway {
            override fun start() = Unit
            override fun refresh() = Unit
            override fun purchase(activity: Activity, offerKey: String) = onResult(ArcadeStoreResult.StoreUnavailable)
            override fun restore() = onResult(ArcadeStoreResult.StoreUnavailable)
            override fun close() = Unit
        }
}
