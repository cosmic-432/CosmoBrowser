package com.ardia.android.extensions

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * Persistent store & script injector for CosmoBrowser desktop-style content-script
 * extensions (.zip with manifest.json) and userscripts (.user.js).
 */
object CosmoExtensionStore {
    private const val REGISTRY_FILE = "extensions.json"
    private const val MAX_ENTRY_BYTES = 8L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 32L * 1024L * 1024L

    private var rootDir: File? = null
    private val itemsState = MutableStateFlow<List<CosmoExtension>>(emptyList())
    val extensions: StateFlow<List<CosmoExtension>> = itemsState.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        if (rootDir != null) return
        val dir = File(context.filesDir, "cosmo_extensions").apply { mkdirs() }
        rootDir = dir
        loadLocked(dir)
    }

    private fun loadLocked(dir: File) {
        val file = File(dir, REGISTRY_FILE)
        if (!file.isFile) {
            itemsState.value = emptyList()
            return
        }
        val loaded = runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let { add(CosmoExtension.fromJson(it)) }
                }
            }
        }.getOrDefault(emptyList())
        itemsState.value = loaded
    }

    @Synchronized
    private fun saveLocked() {
        val dir = rootDir ?: return
        val array = JSONArray().apply {
            itemsState.value.forEach { put(it.toJson()) }
        }
        val target = File(dir, REGISTRY_FILE)
        val tmp = File(dir, "$REGISTRY_FILE.tmp")
        tmp.writeText(array.toString(2))
        tmp.renameTo(target)
    }

    @Synchronized
    fun installUserscript(source: String, fallbackName: String = "Userscript"): Result<CosmoExtension> = runCatching {
        require(source.isNotBlank()) { "Script is empty" }
        val id = "us-${UUID.randomUUID().toString().take(8)}"
        val ext = UserscriptParser.parse(source, id, fallbackName)
        itemsState.value = itemsState.value + ext
        saveLocked()
        ext
    }

    fun installFromUri(context: Context, uri: Uri): Result<CosmoExtension> = runCatching {
        val displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "extension"
        val lower = displayName.lowercase()
        val input = context.contentResolver.openInputStream(uri)
            ?: error("Could not open selected file")
        input.use { stream ->
            if (lower.endsWith(".js") || lower.endsWith(".user.js")) {
                val text = stream.bufferedReader().readText()
                installUserscript(text, displayName.removeSuffix(".user.js").removeSuffix(".js")).getOrThrow()
            } else {
                installZipArchive(stream, displayName.removeSuffix(".zip").removeSuffix(".crx")).getOrThrow()
            }
        }
    }

    @Synchronized
    fun installZipArchive(input: InputStream, fallbackName: String = "Extension"): Result<CosmoExtension> = runCatching {
        val base = rootDir ?: error("Extension store not initialized")
        val id = "ext-${UUID.randomUUID().toString().take(8)}"
        val extDir = File(base, id).apply { mkdirs() }
        val canonicalBase = extDir.canonicalPath + File.separator
        var totalBytes = 0L

        try {
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val safeName = entry.name.replace('\\', '/').trimStart('/')
                        val outFile = File(extDir, safeName)
                        if (!outFile.canonicalPath.startsWith(canonicalBase)) {
                            error("Blocked unsafe archive path: $safeName")
                        }
                        outFile.parentFile?.mkdirs()
                        var entryBytes = 0L
                        outFile.outputStream().use { out ->
                            val buf = ByteArray(8192)
                            while (true) {
                                val read = zip.read(buf)
                                if (read <= 0) break
                                entryBytes += read
                                totalBytes += read
                                if (entryBytes > MAX_ENTRY_BYTES || totalBytes > MAX_TOTAL_BYTES) {
                                    error("Extension archive exceeds safety size limit")
                                }
                                out.write(buf, 0, read)
                            }
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
            val manifestFile = findManifest(extDir)
                ?: error("No manifest.json found in archive")
            val manifestRoot = manifestFile.parentFile ?: extDir
            val parsed = ManifestExtensionParser.parse(manifestFile.readText(), id, fallbackName)
            val resolvedRules = parsed.rules.map { rule ->
                rule.copy(
                    inlineJs = rule.jsFiles.joinToString("\n;\n") { rel ->
                        val f = File(manifestRoot, rel.trimStart('/'))
                        if (f.isFile && f.canonicalPath.startsWith(canonicalBase)) f.readText() else ""
                    },
                    inlineCss = rule.cssFiles.joinToString("\n") { rel ->
                        val f = File(manifestRoot, rel.trimStart('/'))
                        if (f.isFile && f.canonicalPath.startsWith(canonicalBase)) f.readText() else ""
                    },
                )
            }
            val stored = parsed.copy(rules = resolvedRules)
            itemsState.value = itemsState.value + stored
            saveLocked()
            stored
        } catch (error: Throwable) {
            extDir.deleteRecursively()
            throw error
        }
    }

    private fun findManifest(dir: File): File? {
        val direct = File(dir, "manifest.json")
        if (direct.isFile) return direct
        return dir.walkTopDown().maxDepth(3).firstOrNull { it.isFile && it.name == "manifest.json" }
    }

    @Synchronized
    fun setEnabled(id: String, enabled: Boolean) {
        itemsState.value = itemsState.value.map { if (it.id == id) it.copy(enabled = enabled) else it }
        saveLocked()
    }

    @Synchronized
    fun remove(id: String) {
        itemsState.value = itemsState.value.filterNot { it.id == id }
        rootDir?.let { File(it, id).deleteRecursively() }
        saveLocked()
    }

    @Synchronized
    fun installBuiltInPresets(): Int {
        val existingIds = itemsState.value.map { it.id }.toSet()
        val presets = builtInPresets().filter { it.id !in existingIds }
        if (presets.isEmpty()) return 0
        itemsState.value = itemsState.value + presets
        saveLocked()
        return presets.size
    }

    /**
     * Builds the JavaScript bundle (with lightweight `chrome.storage.local`,
     * `chrome.runtime`, and `GM_*` compatibility shims) for a given URL & timing.
     */
    fun buildInjectionScript(url: String, runAt: ExtensionRunAt): String? {
        val matching = itemsState.value.filter { it.enabled }.flatMap { ext ->
            ext.rules
                .filter { it.runAt == runAt && ExtensionUrlMatcher.ruleMatches(it, url) }
                .map { ext to it }
        }
        if (matching.isEmpty()) return null

        val sb = StringBuilder()
        sb.appendLine("(function(){")
        sb.appendLine("if(!window.__cosmoExtShim){window.__cosmoExtShim=true;")
        sb.appendLine("const _ls=(k)=>localStorage.getItem('__cosmo_ext_'+k);")
        sb.appendLine("window.GM_addStyle=window.GM_addStyle||function(css){const s=document.createElement('style');s.textContent=css;(document.head||document.documentElement).appendChild(s);return s;};")
        sb.appendLine("window.GM_getValue=window.GM_getValue||function(k,d){try{const v=_ls(k);return v===null?d:JSON.parse(v);}catch(e){return d;}};")
        sb.appendLine("window.GM_setValue=window.GM_setValue||function(k,v){try{localStorage.setItem('__cosmo_ext_'+k,JSON.stringify(v));}catch(e){}};")
        sb.appendLine("window.GM_deleteValue=window.GM_deleteValue||function(k){try{localStorage.removeItem('__cosmo_ext_'+k);}catch(e){}};")
        sb.appendLine("window.GM_log=window.GM_log||console.log.bind(console);")
        sb.appendLine("window.chrome=window.chrome||{};")
        sb.appendLine("window.chrome.runtime=window.chrome.runtime||{id:'cosmo-ext',getURL:(p)=>p};")
        sb.appendLine("window.chrome.storage=window.chrome.storage||{local:{get:(keys,cb)=>{const o={};if(Array.isArray(keys))keys.forEach(k=>o[k]=window.GM_getValue(k));if(cb)cb(o);return Promise.resolve(o);},set:(items,cb)=>{Object.keys(items||{}).forEach(k=>window.GM_setValue(k,items[k]));if(cb)cb();return Promise.resolve();},remove:(keys,cb)=>{(Array.isArray(keys)?keys:[keys]).forEach(k=>window.GM_deleteValue(k));if(cb)cb();return Promise.resolve();}}};")
        sb.appendLine("}")
        matching.forEach { (ext, rule) ->
            val guardKey = "${ext.id}:${runAt.wire}".replace("'", "")
            sb.appendLine("if(!window.__cosmoExtRan)window.__cosmoExtRan={};")
            sb.appendLine("if(!window.__cosmoExtRan['$guardKey']){window.__cosmoExtRan['$guardKey']=true;")
            if (rule.inlineCss.isNotBlank()) {
                sb.appendLine("try{window.GM_addStyle(${JSONObject.quote(rule.inlineCss)});}catch(e){console.warn('[CosmoExt CSS]',e);}")
            }
            if (rule.inlineJs.isNotBlank()) {
                val safeName = ext.name.replace("'", "").replace("\\", "").replace("\n", " ").replace("\r", " ")
                sb.appendLine("try{")
                sb.appendLine(rule.inlineJs)
                sb.appendLine("}catch(e){console.warn('[CosmoExt $safeName]',e);}")
            }
            sb.appendLine("}")
        }
        sb.appendLine("})();")
        return sb.toString()
    }

    private fun builtInPresets(): List<CosmoExtension> = listOf(
        CosmoExtension(
            id = "builtin-copy-unblock",
            name = "Enable Copy & Selection",
            version = "1.0.0",
            description = "Unblocks text selection, copy, and context menus on restrictive pages.",
            kind = ExtensionKind.BuiltIn,
            enabled = true,
            rules = listOf(
                ExtensionRule(
                    matches = listOf("<all_urls>"),
                    inlineCss = "* { -webkit-user-select: text !important; user-select: text !important; }",
                    inlineJs = """
                        ['copy','cut','selectstart','contextmenu'].forEach(ev =>
                          window.addEventListener(ev, e => e.stopPropagation(), true)
                        );
                    """.trimIndent(),
                    runAt = ExtensionRunAt.DocumentEnd,
                ),
            ),
        ),
        CosmoExtension(
            id = "builtin-cosmo-dark-dim",
            name = "Cosmo Night Dimmer",
            version = "1.0.0",
            description = "Adds a gentle midnight dimming layer to bright white pages at night.",
            kind = ExtensionKind.BuiltIn,
            enabled = false,
            rules = listOf(
                ExtensionRule(
                    matches = listOf("<all_urls>"),
                    inlineCss = "html { filter: brightness(0.88) contrast(1.03); }",
                    runAt = ExtensionRunAt.DocumentStart,
                ),
            ),
        ),
        CosmoExtension(
            id = "builtin-video-boost",
            name = "Video Speed Hotkeys",
            version = "1.0.0",
            description = "Unlocks smooth HTML5 video playback rates and inline controls on web videos.",
            kind = ExtensionKind.BuiltIn,
            enabled = true,
            rules = listOf(
                ExtensionRule(
                    matches = listOf("<all_urls>"),
                    inlineJs = """
                        document.querySelectorAll('video').forEach(v => {
                          v.setAttribute('playsinline', '');
                          v.setAttribute('webkit-playsinline', '');
                        });
                    """.trimIndent(),
                    runAt = ExtensionRunAt.DocumentEnd,
                ),
            ),
        ),
    )
}
