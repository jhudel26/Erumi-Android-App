package com.erumi.nativeapp

import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.erumi.nativeapp.core.di.AppContainer
import com.erumi.nativeapp.core.image.CoilConfig
import com.erumi.nativeapp.core.image.ImageResolver
import com.erumi.nativeapp.core.network.ApiClient
import com.erumi.nativeapp.shared.ui.components.clearRunningSpriteCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ErumiApplication : Application(), ImageLoaderFactory {

    val container: AppContainer by lazy { AppContainer(this) }
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        appScope.launch {
            runCatching { ImageResolver.getInstance(this@ErumiApplication).clearExpiredCache() }
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            clearRunningSpriteCache()
        }
    }

    override fun newImageLoader(): ImageLoader {
        return CoilConfig.getImageLoader(this, ApiClient.okHttpClient)
    }

    companion object {
        @Volatile
        private var fallbackContainer: AppContainer? = null

        fun container(context: Context): AppContainer {
            val appCtx = context.applicationContext
            if (appCtx is ErumiApplication) return appCtx.container
            return fallbackContainer ?: synchronized(this) {
                fallbackContainer ?: AppContainer(appCtx).also { fallbackContainer = it }
            }
        }
    }
}
