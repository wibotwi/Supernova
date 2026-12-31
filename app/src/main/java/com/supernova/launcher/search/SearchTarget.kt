package com.supernova.launcher.search

import com.supernova.launcher.data.LauncherPrefs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.decodeFromJsonElement
import java.net.URI

sealed interface SearchTarget {
    val targetPackage: String? get() = null
    fun url(query: String): String
    fun fallbackUrl(query: String): String? = null

    companion object {
        fun configured(
            prefs: LauncherPrefs?,
            stores: List<StoreSearchChip> = emptyList()
        ): List<SearchTarget> {
            val presets = SearchChip.decode(prefs?.searchChips.orEmpty())
            val custom = CustomSearchChip.decode(prefs?.customSearchChips.orEmpty())
            val merged = if (stores.isEmpty()) {
                presets
            } else {
                val playIndex = presets.indexOf(SearchChip.PLAY_STORE)
                if (playIndex >= 0) {
                    presets.take(playIndex + 1) + stores + presets.drop(playIndex + 1)
                } else {
                    stores + presets
                }
            }
            return merged + custom.filter { it.enabled }
        }
    }
}

// An installed app store (F-Droid, Galaxy Store, Aurora, etc.) enabled as a
// "Search with" provider, targeting its own package directly.
data class StoreSearchChip(
    val packageName: String,
    val label: String,
    val template: String = MARKET_SEARCH_TEMPLATE
) : SearchTarget {
    override val targetPackage: String?
        get() = packageName.takeUnless { template.startsWith(HTTPS_SCHEME) }

    override fun url(query: String): String {
        val encoded = encodeQuery(query)
        val value = if (template.startsWith(MARKET_SCHEME)) encoded else encoded.replace("+", "%20")
        return template.replace(WebEngine.QUERY_MARK, value)
    }

    companion object {
        private const val HTTPS_SCHEME = "https://"
        private const val MARKET_SCHEME = "market:"
        const val MARKET_SEARCH_TEMPLATE = "market://search?q=%s"

        fun decode(raw: String): List<String> =
            raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

        fun encode(packages: List<String>): String =
            packages.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(",")
    }
}

@Serializable
data class CustomSearchChip(val name: String, val template: String, val enabled: Boolean = true) : SearchTarget {
    init {
        require(name.isNotBlank() && isValidTemplate(template))
    }

    // A path segment needs %20 for a space. This also works in a query string.
    override fun url(query: String): String =
        template.replace(WebEngine.QUERY_MARK, encodeQuery(query).replace("+", "%20"))

    companion object {
        private const val MAX_PORT = 65535
        private val json = Json { ignoreUnknownKeys = true }

        fun isValidTemplate(template: String): Boolean {
            // Only the path, query or fragment can vary. Never put a search in the host.
            val mark = template.indexOf(WebEngine.QUERY_MARK)
            val uri = runCatching { URI(template.replace(WebEngine.QUERY_MARK, "q")) }.getOrNull()
            return uri != null && uri.scheme == "https" && !uri.host.isNullOrEmpty() &&
                uri.userInfo == null && uri.port in -1..MAX_PORT &&
                mark >= "https://".length + uri.rawAuthority.length
        }

        fun encode(chips: List<CustomSearchChip>): String =
            if (chips.isEmpty()) "" else json.encodeToString(chips)

        // Results and their icons read the same list on every keystroke.
        @Volatile private var cached: Pair<String, List<CustomSearchChip>>? = null

        fun decode(raw: String): List<CustomSearchChip> {
            if (raw.isBlank()) return emptyList()
            return cached?.takeIf { it.first == raw }?.second ?: parse(raw).also { cached = raw to it }
        }

        private fun parse(raw: String): List<CustomSearchChip> {
            val items = runCatching { json.parseToJsonElement(raw) as? JsonArray }.getOrNull()
            // An invalid entry in a backup must not discard the others.
            return items.orEmpty().mapNotNull {
                runCatching { json.decodeFromJsonElement<CustomSearchChip>(it) }.getOrNull()
            }
        }
    }
}
