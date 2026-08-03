package com.autosphere.app.data.local.asset

import android.content.Context
import com.autosphere.app.core.common.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/** Bundled theme definition — see `assets/themes/catalog.json`. */
@Serializable
data class ThemeAssetDto(
    val id: String,
    val name: String,
    val description: String,
    val styleSuffix: String,
    val captionTone: String,
    val defaultHashtags: List<String> = emptyList(),
)

@Serializable
private data class ThemeCatalogDto(
    val version: Int = 1,
    val themes: List<ThemeAssetDto> = emptyList(),
)

/** One theme's prompt pack — see `assets/themes/<id>.json`. */
@Serializable
private data class ThemePackDto(
    val version: Int = 1,
    val id: String = "",
    val prompts: List<String> = emptyList(),
)

/**
 * Reads the APK-bundled theme catalog and prompt packs.
 *
 * The catalogue holds metadata only; each theme's several-hundred-prompt pack
 * lives in its own `themes/<id>.json` and is read on demand. Keeping them apart
 * means opening the theme screen parses three small metadata records instead of
 * ~1,300 prompt strings that are only needed once the user actually seeds a
 * queue.
 *
 * Both layers are cached after first read — theme seeding runs on every cold
 * start, and a pack is re-read whenever the user adds another batch.
 */
@Singleton
class ThemeAssetSource @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var cache: List<ThemeAssetDto>? = null

    /** Prompt packs by theme id, populated lazily by [loadPrompts]. */
    private val packCache = java.util.concurrent.ConcurrentHashMap<String, List<String>>()

    suspend fun loadThemes(): List<ThemeAssetDto> = cache ?: withContext(io) {
        val parsed = runCatching {
            val raw = context.assets.open(CATALOG_PATH).bufferedReader().use { it.readText() }
            json.decodeFromString(ThemeCatalogDto.serializer(), raw).themes
        }.getOrDefault(emptyList())
        cache = parsed
        parsed
    }

    suspend fun findTheme(id: String): ThemeAssetDto? = loadThemes().firstOrNull { it.id == id }

    /**
     * The prompt pack for [themeId], curated entries first.
     *
     * Order is meaningful and must be preserved: the generator emits the
     * hand-written prompts ahead of the combinatorial long tail, and the caller
     * consumes the pack in order so users see the best prompts first.
     *
     * Returns empty if the pack is missing or unreadable — the caller turns that
     * into a message rather than seeding a queue with nothing.
     */
    suspend fun loadPrompts(themeId: String): List<String> =
        packCache[themeId] ?: withContext(io) {
            val parsed = runCatching {
                val raw = context.assets
                    .open("$THEMES_DIR/$themeId.json")
                    .bufferedReader()
                    .use { it.readText() }
                json.decodeFromString(ThemePackDto.serializer(), raw).prompts
            }.getOrDefault(emptyList())

            packCache[themeId] = parsed
            parsed
        }

    private companion object {
        const val THEMES_DIR = "themes"
        const val CATALOG_PATH = "$THEMES_DIR/catalog.json"
    }
}
