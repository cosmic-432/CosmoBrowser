package com.ardia.android.extensions

import org.json.JSONArray
import org.json.JSONObject

enum class ExtensionKind(val wire: String, val badge: String) {
    Userscript("userscript", "Userscript"),
    ManifestV3("mv3", "MV3"),
    ManifestV2("mv2", "MV2"),
    BuiltIn("builtin", "Built-in"),
    ;

    companion object {
        fun fromWire(value: String?): ExtensionKind = entries.firstOrNull { it.wire == value } ?: Userscript
    }
}

enum class ExtensionRunAt(val wire: String) {
    DocumentStart("document_start"),
    DocumentEnd("document_end"),
    DocumentIdle("document_idle"),
    ;

    companion object {
        fun fromWire(value: String?): ExtensionRunAt = when (value?.lowercase()?.replace('-', '_')) {
            "document_start" -> DocumentStart
            "document_idle" -> DocumentIdle
            else -> DocumentEnd
        }
    }
}

data class ExtensionRule(
    val matches: List<String>,
    val excludes: List<String> = emptyList(),
    val jsFiles: List<String> = emptyList(),
    val cssFiles: List<String> = emptyList(),
    val inlineJs: String = "",
    val inlineCss: String = "",
    val runAt: ExtensionRunAt = ExtensionRunAt.DocumentEnd,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("matches", JSONArray(matches))
        put("excludes", JSONArray(excludes))
        put("jsFiles", JSONArray(jsFiles))
        put("cssFiles", JSONArray(cssFiles))
        put("inlineJs", inlineJs)
        put("inlineCss", inlineCss)
        put("runAt", runAt.wire)
    }

    companion object {
        fun fromJson(json: JSONObject): ExtensionRule = ExtensionRule(
            matches = json.optJSONArray("matches").toStringList(),
            excludes = json.optJSONArray("excludes").toStringList(),
            jsFiles = json.optJSONArray("jsFiles").toStringList(),
            cssFiles = json.optJSONArray("cssFiles").toStringList(),
            inlineJs = json.optString("inlineJs", ""),
            inlineCss = json.optString("inlineCss", ""),
            runAt = ExtensionRunAt.fromWire(json.optString("runAt")),
        )
    }
}

data class CosmoExtension(
    val id: String,
    val name: String,
    val version: String,
    val description: String,
    val kind: ExtensionKind,
    val enabled: Boolean,
    val rules: List<ExtensionRule>,
    val permissions: List<String> = emptyList(),
    val hasBackgroundServiceWorker: Boolean = false,
) {
    val patternCount: Int get() = rules.sumOf { it.matches.size }

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("version", version)
        put("description", description)
        put("kind", kind.wire)
        put("enabled", enabled)
        put("rules", JSONArray().apply { rules.forEach { put(it.toJson()) } })
        put("permissions", JSONArray(permissions))
        put("hasBackgroundServiceWorker", hasBackgroundServiceWorker)
    }

    companion object {
        fun fromJson(json: JSONObject): CosmoExtension {
            val rulesJson = json.optJSONArray("rules") ?: JSONArray()
            val rules = buildList {
                for (i in 0 until rulesJson.length()) {
                    rulesJson.optJSONObject(i)?.let { add(ExtensionRule.fromJson(it)) }
                }
            }
            return CosmoExtension(
                id = json.getString("id"),
                name = json.optString("name", "Extension"),
                version = json.optString("version", "1.0.0"),
                description = json.optString("description", ""),
                kind = ExtensionKind.fromWire(json.optString("kind")),
                enabled = json.optBoolean("enabled", true),
                rules = rules,
                permissions = json.optJSONArray("permissions").toStringList(),
                hasBackgroundServiceWorker = json.optBoolean("hasBackgroundServiceWorker", false),
            )
        }
    }
}

internal fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    return buildList {
        for (i in 0 until length()) {
            val value = optString(i)
            if (value.isNotBlank()) add(value)
        }
    }
}

/**
 * Matches Chrome match patterns (`<all_urls>` or scheme/host/path globs) and
 * Userscript `@match` / `@include` glob patterns against a page URL.
 */
object ExtensionUrlMatcher {
    fun matches(pattern: String, url: String): Boolean {
        val clean = pattern.trim()
        if (clean.isEmpty()) return false
        if (clean == "<all_urls>" || clean == "*") {
            return url.startsWith("http://") || url.startsWith("https://")
        }
        val regex = globToRegex(clean) ?: return false
        return regex.matches(url)
    }

    fun ruleMatches(rule: ExtensionRule, url: String): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        if (rule.matches.isEmpty()) return false
        if (rule.excludes.any { matches(it, url) }) return false
        return rule.matches.any { matches(it, url) }
    }

    private fun globToRegex(pattern: String): Regex? {
        val out = StringBuilder("^")
        var i = 0
        while (i < pattern.length) {
            val ch = pattern[i]
            when (ch) {
                '*' -> {
                    // Special Chrome subdomain wildcard `*://*.domain.com/*`
                    if (i + 1 < pattern.length && pattern[i + 1] == '.' && i >= 4 && pattern.substring(i - 3, i) == "://") {
                        out.append("(?:[^/]+\\.)?")
                        i += 1
                    } else {
                        out.append(".*")
                    }
                }
                '?' -> out.append('.')
                '.', '+', '(', ')', '[', ']', '{', '}', '^', '$', '|', '\\' -> {
                    out.append('\\').append(ch)
                }
                else -> out.append(ch)
            }
            i += 1
        }
        out.append('$')
        return runCatching { Regex(out.toString(), RegexOption.IGNORE_CASE) }.getOrNull()
    }
}

/**
 * Parses `==UserScript==` metadata blocks into a [CosmoExtension].
 */
object UserscriptParser {
    private val headerBlock = Regex("""//\s*==UserScript==(.*?)//\s*==/UserScript==""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val metaLine = Regex("""//\s*@([\w-]+)\s+(.+)""")

    fun parse(source: String, id: String, fallbackName: String = "Userscript"): CosmoExtension {
        val block = headerBlock.find(source)?.groupValues?.getOrNull(1).orEmpty()
        var name = fallbackName
        var version = "1.0.0"
        var description = ""
        var runAt = ExtensionRunAt.DocumentEnd
        val matches = mutableListOf<String>()
        val excludes = mutableListOf<String>()
        val grants = mutableListOf<String>()

        block.lineSequence().forEach { line ->
            val match = metaLine.find(line.trim()) ?: return@forEach
            val key = match.groupValues[1].lowercase()
            val value = match.groupValues[2].trim()
            when (key) {
                "name" -> if (value.isNotBlank()) name = value
                "version" -> if (value.isNotBlank()) version = value
                "description" -> if (value.isNotBlank()) description = value
                "match", "include" -> if (value.isNotBlank()) matches += value
                "exclude", "exclude-match" -> if (value.isNotBlank()) excludes += value
                "run-at" -> runAt = ExtensionRunAt.fromWire(value)
                "grant" -> if (value.isNotBlank() && value != "none") grants += value
            }
        }

        val rule = ExtensionRule(
            matches = matches.ifEmpty { listOf("<all_urls>") },
            excludes = excludes,
            inlineJs = source,
            runAt = runAt,
        )
        return CosmoExtension(
            id = id,
            name = name,
            version = version,
            description = description.ifBlank { "Custom userscript running on matching pages." },
            kind = ExtensionKind.Userscript,
            enabled = true,
            rules = listOf(rule),
            permissions = grants.distinct(),
        )
    }
}

/**
 * Parses Chrome Manifest V2/V3 `manifest.json` content scripts into a [CosmoExtension].
 */
object ManifestExtensionParser {
    fun parse(manifestText: String, id: String, fallbackName: String = "Extension"): CosmoExtension {
        val json = JSONObject(manifestText)
        val manifestVersion = json.optInt("manifest_version", 3)
        val name = json.optString("name", fallbackName).ifBlank { fallbackName }
        val version = json.optString("version", "1.0.0").ifBlank { "1.0.0" }
        val description = json.optString("description", "")
        val hasBg = json.has("background")
        val permissions = json.optJSONArray("permissions").toStringList() +
            json.optJSONArray("host_permissions").toStringList()

        val scriptsJson = json.optJSONArray("content_scripts") ?: JSONArray()
        val rules = buildList {
            for (i in 0 until scriptsJson.length()) {
                val entry = scriptsJson.optJSONObject(i) ?: continue
                add(
                    ExtensionRule(
                        matches = entry.optJSONArray("matches").toStringList(),
                        excludes = entry.optJSONArray("exclude_matches").toStringList(),
                        jsFiles = entry.optJSONArray("js").toStringList(),
                        cssFiles = entry.optJSONArray("css").toStringList(),
                        runAt = ExtensionRunAt.fromWire(entry.optString("run_at")),
                    ),
                )
            }
        }
        return CosmoExtension(
            id = id,
            name = name,
            version = version,
            description = description,
            kind = if (manifestVersion >= 3) ExtensionKind.ManifestV3 else ExtensionKind.ManifestV2,
            enabled = true,
            rules = rules,
            permissions = permissions.distinct(),
            hasBackgroundServiceWorker = hasBg,
        )
    }
}
