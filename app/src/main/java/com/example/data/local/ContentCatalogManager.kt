package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.media.EffectsRegistry
import com.example.media.TemplatesRegistry
import com.example.media.TransitionsRegistry
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.io.File

private const val TAG = "ContentCatalogManager"
private const val CATALOG_FILE_NAME = "rk_davinci_catalog.json"
private const val MAX_MANIFEST_BYTES = 256 * 1024

data class CatalogValidationResult(
    val valid: Boolean,
    val effectsCount: Int = 0,
    val transitionsCount: Int = 0,
    val templatesCount: Int = 0,
    val error: String? = null
)

data class CatalogImportSummary(
    val effectsAdded: Int,
    val transitionsAdded: Int,
    val templatesAdded: Int
) {
    val totalAdded: Int get() = effectsAdded + transitionsAdded + templatesAdded
}

/**
 * Validated, persistent RK DaVinci Content & Catalog Manager.
 * Uses Moshi for strict, portable JSON parsing (Android & JVM) without platform stubs.
 * Allows adding/updating Effects, Transitions, Templates, featured flags, and offline
 * availability locally via validated JSON manifests without requiring an app update.
 */
object ContentCatalogManager {

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapAdapter = moshi.adapter<Map<String, Any?>>(
        Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
    )

    private val rawCustomEffects = mutableListOf<Map<String, Any?>>()
    private val rawCustomTransitions = mutableListOf<Map<String, Any?>>()
    private val rawCustomTemplates = mutableListOf<Map<String, Any?>>()

    @Suppress("UNCHECKED_CAST")
    private fun parseMapList(raw: Any?): List<Map<String, Any?>>? {
        if (raw == null) return null
        val list = raw as? List<*> ?: return emptyList()
        return list.mapNotNull { it as? Map<String, Any?> }
    }

    /**
     * Pure-JVM validation of a catalog JSON manifest before ingestion.
     * Rejects oversized inputs, malformed JSON, empty manifests, or non-HTTPS remote URLs.
     */
    fun validateManifestJson(jsonText: String): CatalogValidationResult {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) {
            return CatalogValidationResult(false, error = "Catalog JSON cannot be empty.")
        }
        if (trimmed.toByteArray(Charsets.UTF_8).size > MAX_MANIFEST_BYTES) {
            return CatalogValidationResult(false, error = "Catalog JSON exceeds maximum 256 KB limit.")
        }
        val root = runCatching { mapAdapter.fromJson(trimmed) }.getOrElse {
            return CatalogValidationResult(false, error = "Invalid JSON syntax: ${it.message}")
        } ?: return CatalogValidationResult(false, error = "Catalog root must be a JSON object.")

        val effectsRaw = root["effects"]
        val transitionsRaw = root["transitions"]
        val templatesRaw = root["templates"]

        if (effectsRaw != null && effectsRaw !is List<*>) {
            return CatalogValidationResult(false, error = "'effects' must be a JSON array.")
        }
        if (transitionsRaw != null && transitionsRaw !is List<*>) {
            return CatalogValidationResult(false, error = "'transitions' must be a JSON array.")
        }
        if (templatesRaw != null && templatesRaw !is List<*>) {
            return CatalogValidationResult(false, error = "'templates' must be a JSON array.")
        }

        val effectsList: List<*>? = effectsRaw
        val transitionsList: List<*>? = transitionsRaw
        val templatesList: List<*>? = templatesRaw

        val fxCount = effectsList?.size ?: 0
        val trCount = transitionsList?.size ?: 0
        val tplCount = templatesList?.size ?: 0

        if (fxCount + trCount + tplCount == 0) {
            return CatalogValidationResult(
                false,
                error = "Manifest must contain at least one item in 'effects', 'transitions', or 'templates'."
            )
        }

        val urlError = validateSectionEntries(effectsList, "effects")
            ?: validateSectionEntries(transitionsList, "transitions")
            ?: validateSectionEntries(templatesList, "templates")
        if (urlError != null) {
            return CatalogValidationResult(false, error = urlError)
        }

        return CatalogValidationResult(
            valid = true,
            effectsCount = fxCount,
            transitionsCount = trCount,
            templatesCount = tplCount
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun validateSectionEntries(list: List<*>?, section: String): String? {
        if (list == null) return null
        list.forEachIndexed { i, entry ->
            val item = entry as? Map<String, Any?>
                ?: return "Invalid object at $section[$i]."
            val id = (item["id"] as? String).orEmpty().trim()
            val nameOrTitle = ((item["name"] as? String) ?: (item["title"] as? String)).orEmpty().trim()
            if (nameOrTitle.isEmpty()) {
                return "Missing required name/title at $section[$i]."
            }
            if (id.isNotEmpty() && id.length > 64) {
                return "Asset id too long at $section[$i]."
            }
            for (urlKey in listOf("previewVideoUrl", "thumbnailUrl")) {
                val url = (item[urlKey] as? String).orEmpty().trim()
                if (url.isNotEmpty() && !isSafeHttpsUrl(url)) {
                    return "Blocked unsafe URL in $section[$i].$urlKey (must use https://)."
                }
            }
        }
        return null
    }

    fun isSafeHttpsUrl(url: String): Boolean {
        val u = url.trim()
        if (!u.startsWith("https://", ignoreCase = true)) return false
        val lower = u.lowercase()
        if (lower.contains("javascript:") || lower.contains("file://") || lower.contains(" ")) return false
        val hostPart = u.substringAfter("://").substringBefore("/")
        return hostPart.contains(".") && hostPart.length >= 4
    }

    /**
     * Validates and ingests a JSON manifest into the live registries, then persists it locally.
     */
    fun importManifestJson(context: Context, jsonText: String): Result<CatalogImportSummary> {
        val validation = validateManifestJson(jsonText)
        if (!validation.valid) {
            return Result.failure(IllegalArgumentException(validation.error ?: "Invalid catalog manifest"))
        }
        val summary = ingestValidatedManifest(jsonText)
        persistCatalogState(context)
        return Result.success(summary)
    }

    /**
     * Pure-JVM ingestion helper for already-validated manifests.
     */
    fun ingestValidatedManifest(jsonText: String): CatalogImportSummary {
        val root = mapAdapter.fromJson(jsonText.trim()) ?: return CatalogImportSummary(0, 0, 0)
        var fxAdded = 0
        var trAdded = 0
        var tplAdded = 0

        parseMapList(root["effects"]).orEmpty().forEach { obj ->
            val str = mapAdapter.toJson(obj)
            if (EffectsRegistry.importCustomEffectJson(str) != null) {
                rawCustomEffects.add(obj)
                fxAdded++
            }
        }

        parseMapList(root["transitions"]).orEmpty().forEach { obj ->
            val str = mapAdapter.toJson(obj)
            if (TransitionsRegistry.importCustomTransitionJson(str) != null) {
                rawCustomTransitions.add(obj)
                trAdded++
            }
        }

        parseMapList(root["templates"]).orEmpty().forEach { obj ->
            val str = mapAdapter.toJson(obj)
            if (TemplatesRegistry.importCustomTemplateJson(str).isSuccess) {
                rawCustomTemplates.add(obj)
                tplAdded++
            }
        }

        return CatalogImportSummary(fxAdded, trAdded, tplAdded)
    }

    fun persistCatalogState(context: Context) {
        runCatching {
            val payload = linkedMapOf<String, Any?>(
                "version" to 1,
                "effects" to rawCustomEffects.distinctBy { it["id"] },
                "transitions" to rawCustomTransitions.distinctBy { it["id"] },
                "templates" to rawCustomTemplates.distinctBy { it["id"] },
                "effectFeatured" to EffectsRegistry.effects.value.associate { it.id to it.featured },
                "effectOffline" to EffectsRegistry.effects.value.associate { it.id to it.worksOffline },
                "templateFeatured" to TemplatesRegistry.featuredOverridesSnapshot(),
                "templateOffline" to TemplatesRegistry.offlineOverridesSnapshot()
            )
            File(context.filesDir, CATALOG_FILE_NAME).writeText(mapAdapter.toJson(payload))
        }.onFailure {
            Log.w(TAG, "Failed persisting RK DaVinci catalog", it)
        }
    }

    @Suppress("UNCHECKED_CAST")
    fun loadPersistedCatalog(context: Context) {
        runCatching {
            val file = File(context.filesDir, CATALOG_FILE_NAME)
            if (!file.exists()) return
            val text = file.readText()
            if (text.isBlank()) return
            val root = mapAdapter.fromJson(text) ?: return

            parseMapList(root["effects"]).orEmpty().forEach { obj ->
                val str = mapAdapter.toJson(obj)
                if (EffectsRegistry.importCustomEffectJson(str) != null) {
                    rawCustomEffects.add(obj)
                }
            }
            parseMapList(root["transitions"]).orEmpty().forEach { obj ->
                val str = mapAdapter.toJson(obj)
                if (TransitionsRegistry.importCustomTransitionJson(str) != null) {
                    rawCustomTransitions.add(obj)
                }
            }
            parseMapList(root["templates"]).orEmpty().forEach { obj ->
                val str = mapAdapter.toJson(obj)
                if (TemplatesRegistry.importCustomTemplateJson(str).isSuccess) {
                    rawCustomTemplates.add(obj)
                }
            }

            val tplFeat = (root["templateFeatured"] as? Map<String, Any?>)
                ?.mapNotNull { (k, v) -> (v as? Boolean)?.let { k to it } }
                ?.toMap().orEmpty()
            val tplOff = (root["templateOffline"] as? Map<String, Any?>)
                ?.mapNotNull { (k, v) -> (v as? Boolean)?.let { k to it } }
                ?.toMap().orEmpty()
            TemplatesRegistry.applyPersistedOverrides(tplFeat, tplOff)
        }.onFailure {
            Log.w(TAG, "Failed hydrating persisted RK DaVinci catalog", it)
        }
    }

    fun sampleManifestJson(): String = """
{
  "effects": [
    {
      "id": "rkb_crimson_bloom",
      "name": "RKB Crimson Bloom",
      "category": "CINEMATIC",
      "kernel": "CINEMATIC_GLOW",
      "intensity": 0.78,
      "description": "Custom red-tinted theatrical highlight bloom.",
      "worksOffline": true,
      "featured": true
    }
  ],
  "transitions": [
    {
      "id": "rkb_hyper_whip",
      "name": "RKB Hyper Whip",
      "category": "CAMERA_MOVEMENT",
      "kernel": "WHIP_PAN",
      "defaultDurationMs": 520,
      "description": "Fast directional cinema whip pan.",
      "worksOffline": true,
      "featured": true
    }
  ],
  "templates": [
    {
      "id": "rkb_custom_reel",
      "title": "RKB Signature Reel",
      "category": "INSTAGRAM_REELS",
      "aspectRatio": "PORTRAIT_9_16",
      "slotCount": 3,
      "slotDurationSec": 2,
      "headline": "RK DAVINCI",
      "transitionId": "smooth_zoom",
      "effectId": "film_halation",
      "worksOffline": true,
      "featured": true
    }
  ]
}
    """.trimIndent()
}
