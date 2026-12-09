package com.example.backlogium.data.steamassets

import coil.intercept.Interceptor
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageResult
import com.example.backlogium.data.local.dao.SteamAssetDao
import com.example.backlogium.data.local.entity.SteamAssetManifest
import com.example.backlogium.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Process-local Room snapshot keeps normal image requests off the database hot path. */
@Singleton
class SteamAssetLocalResolver @Inject constructor(
    private val assetDao: SteamAssetDao,
    private val store: SteamAssetStore,
    @ApplicationScope scope: CoroutineScope,
) {
    @Volatile
    private var manifests: Map<String, SteamAssetManifest> = emptyMap()
    private val initialSnapshotReady = CompletableDeferred<Unit>()

    init {
        scope.launch {
            assetDao.observeAll().collect { rows ->
                manifests = rows
                    .asSequence()
                    .filter { it.state == SteamAssetManifestState.STORED.name }
                    .associateBy { it.normalizedUrl }
                initialSnapshotReady.complete(Unit)
            }
        }
    }

    suspend fun localData(url: String): Any? {
        val normalizedUrl = store.normalizedUrl(url)
        val manifest = if (initialSnapshotReady.isCompleted) {
            manifests[normalizedUrl]
        } else {
            // The Room observer is asynchronous on a cold process start. Fall back to the
            // durable row until its first emission so offline requests do not race an empty map.
            assetDao.get(normalizedUrl)?.takeIf { it.state == SteamAssetManifestState.STORED.name }
        } ?: return null
        if (!store.isValid(manifest)) {
            assetDao.invalidate(manifest.normalizedUrl)
            return null
        }
        return store.fileFor(manifest)
    }

    suspend fun invalidate(url: String) = assetDao.invalidate(store.normalizedUrl(url))
}

/** Local-first Coil component; remote loading, cache policy, placeholders, and fallback order stay unchanged. */
@Singleton
class SteamAssetInterceptor @Inject constructor(
    private val resolver: SteamAssetLocalResolver,
) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val url = chain.request.data as? String ?: return chain.proceed(chain.request)
        // The app uses DISABLED for cache-only/offline images; Coil's cache policy alone still fetches misses.
        val remoteAllowed = chain.request.networkCachePolicy != CachePolicy.DISABLED
        val local = resolver.localData(url) ?: return if (remoteAllowed) {
            chain.proceed(chain.request)
        } else {
            ErrorResult(null, chain.request, IllegalStateException("Image is not available locally"))
        }
        val localResult = chain.proceed(chain.request.newBuilder().data(local).build())
        return if (localResult is ErrorResult) {
            resolver.invalidate(url)
            if (remoteAllowed) chain.proceed(chain.request) else localResult
        } else {
            localResult
        }
    }
}
