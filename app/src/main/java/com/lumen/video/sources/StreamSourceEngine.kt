package com.lumen.video.sources

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.lumen.video.data.db.StreamDao
import com.lumen.video.data.prefs.AppPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates TMDB metadata + user-configured pluggable providers.
 * Enforces Hindi-Dubbed Priority sorting and Smart 4K mobile-data filtering.
 */
@Singleton
class StreamSourceEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val streamDao: StreamDao,
    private val appPreferences: AppPreferences
) {
    private val tmdbProvider = TmdbMetadataProvider(
        okHttpClient = okHttpClient,
        json = json,
        apiKeyProvider = { appPreferences.settingsFlow.first().tmdbApiKey }
    )

    private suspend fun activeProviders(): List<StreamSourceProvider> {
        val configs = streamDao.getEnabledSources().map {
            SourceConfig(
                id = it.id,
                name = it.name,
                type = runCatching { SourceType.valueOf(it.type) }.getOrDefault(SourceType.DIRECT_M3U8),
                baseUrl = it.baseUrl,
                username = it.username,
                password = it.password,
                enabled = it.enabled
            )
        }
        return configs.map { cfg ->
            when (cfg.type) {
                SourceType.MANIFEST_ADDON -> ManifestAddonProvider(okHttpClient, json, cfg)
                SourceType.DIRECT_M3U8, SourceType.WEBDAV -> DirectAndWebDavProvider(okHttpClient, cfg)
            }
        }
    }

    suspend fun loadCategory(category: StreamCategory): List<StreamMediaItem> = coroutineScope {
        val settings = appPreferences.settingsFlow.first()
        val providers = buildList {
            if (settings.tmdbApiKey.isNotBlank()) add(tmdbProvider)
            addAll(activeProviders())
        }
        if (providers.isEmpty()) return@coroutineScope emptyList()

        val items = providers.map { provider ->
            async { runCatching { provider.fetchCatalog(category) }.getOrDefault(emptyList()) }
        }.awaitAll().flatten().distinctBy { it.id }

        if (settings.hindiDubbedPriority) {
            items.sortedByDescending { it.hasHindiHint }
        } else items
    }

    suspend fun search(query: String): List<StreamMediaItem> = coroutineScope {
        val settings = appPreferences.settingsFlow.first()
        val providers = buildList {
            if (settings.tmdbApiKey.isNotBlank()) add(tmdbProvider)
            addAll(activeProviders())
        }
        providers.map { provider ->
            async { runCatching { provider.search(query) }.getOrDefault(emptyList()) }
        }.awaitAll().flatten().distinctBy { it.id }
    }

    suspend fun loadDetails(item: StreamMediaItem): StreamMediaItem {
        if (item.sourceId == "tmdb") return tmdbProvider.fetchDetails(item)
        val provider = activeProviders().firstOrNull { it.providerId == item.sourceId }
            ?: return item
        return runCatching { provider.fetchDetails(item) }.getOrDefault(item)
    }

    suspend fun loadTmdbEpisodes(tmdbId: Int, seasonNumber: Int): List<StreamEpisode> =
        tmdbProvider.fetchEpisodes(tmdbId, seasonNumber)

    suspend fun resolveStreams(
        item: StreamMediaItem,
        season: Int? = null,
        episode: Int? = null
    ): List<StreamOption> = coroutineScope {
        val settings = appPreferences.settingsFlow.first()
        val providers = activeProviders()
        val directFallback = item.directUrl?.let { url ->
            listOf(
                StreamFormatParser.inferStreamOptionFromTitle(
                    id = "item_direct_${item.id}",
                    providerName = "Direct",
                    title = item.title,
                    url = url
                )
            )
        }.orEmpty()

        val fetched = providers.map { provider ->
            async {
                runCatching { provider.resolveStreams(item, season, episode) }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()

        val combined = (directFallback + fetched).distinctBy { it.url }

        val filtered = if (settings.filter4kOnMobileData && isOnMobileData()) {
            val non4k = combined.filterNot { it.is4kOrLarger }
            non4k.ifEmpty { combined } // Keep options if *only* 4K exists, with badge clear
        } else combined

        filtered.sortedWith(
            compareByDescending<StreamOption> { if (settings.hindiDubbedPriority) it.isHindiDubbed else false }
                .thenByDescending { it.heightPx }
                .thenByDescending { it.hdrLabel != null }
        )
    }

    fun isOnMobileData(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
            !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /**
     * Public-domain Blender Open Movies sample streams for instant legal verification
     * only when the user explicitly clicks "Load Open Movies Sample".
     */
    fun openMovieSamples(): List<StreamMediaItem> = listOf(
        StreamMediaItem(
            id = "open_big_buck_bunny",
            title = "Big Buck Bunny",
            type = StreamMediaType.MOVIE,
            overview = "Blender Foundation open-source animated short film — ideal for testing 120Hz playback and software audio.",
            year = 2008,
            rating = 7.4,
            runtimeMinutes = 10,
            genres = listOf("Animation", "Open Movie"),
            sourceId = "open_demo",
            directUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4"
        ),
        StreamMediaItem(
            id = "open_sintel",
            title = "Sintel",
            type = StreamMediaType.MOVIE,
            overview = "Blender Institute's acclaimed fantasy short film about a lone warrior searching for her lost dragon.",
            year = 2010,
            rating = 7.9,
            runtimeMinutes = 15,
            genres = listOf("Fantasy", "Open Movie"),
            sourceId = "open_demo",
            directUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/Sintel.mp4"
        ),
        StreamMediaItem(
            id = "open_tears_of_steel",
            title = "Tears of Steel",
            type = StreamMediaType.MOVIE,
            overview = "Open sci-fi short combining live-action footage and VFX produced by Blender Institute in Amsterdam.",
            year = 2012,
            rating = 7.1,
            runtimeMinutes = 12,
            genres = listOf("Sci-Fi", "Open Movie"),
            sourceId = "open_demo",
            directUrl = "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/TearsOfSteel.mp4"
        )
    )
}
