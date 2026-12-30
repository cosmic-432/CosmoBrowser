package com.ardia.android.extensions

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CosmoExtensionModelsTest {
    @Test
    fun matchesChromeAndUserscriptPatterns() {
        assertTrue(ExtensionUrlMatcher.matches("<all_urls>", "https://example.com/page"))
        assertFalse(ExtensionUrlMatcher.matches("<all_urls>", "file:///sdcard/test.html"))
        assertTrue(ExtensionUrlMatcher.matches("*://*.example.com/*", "https://sub.example.com/video"))
        assertTrue(ExtensionUrlMatcher.matches("*://*.example.com/*", "https://example.com/"))
        assertFalse(ExtensionUrlMatcher.matches("*://*.example.com/*", "https://other.org/"))
    }

    @Test
    fun parsesUserscriptMetadata() {
        val script = """
            // ==UserScript==
            // @name         Cosmo Helper
            // @version      2.1.0
            // @description  Enhances videos
            // @match        *://*.youtube.com/*
            // @run-at       document-start
            // @grant        GM_addStyle
            // ==/UserScript==
            console.log('hi');
        """.trimIndent()
        val ext = UserscriptParser.parse(script, "us-test")
        assertEquals("Cosmo Helper", ext.name)
        assertEquals("2.1.0", ext.version)
        assertEquals(ExtensionKind.Userscript, ext.kind)
        assertEquals(ExtensionRunAt.DocumentStart, ext.rules.first().runAt)
        assertEquals(listOf("*://*.youtube.com/*"), ext.rules.first().matches)
    }

    @Test
    fun parsesManifestV3Extension() {
        val manifest = """
            {
              "manifest_version": 3,
              "name": "Dark Boost",
              "version": "1.2.3",
              "description": "Dims bright sites",
              "content_scripts": [
                {
                  "matches": ["<all_urls>"],
                  "css": ["dark.css"],
                  "js": ["content.js"],
                  "run_at": "document_end"
                }
              ],
              "background": { "service_worker": "bg.js" }
            }
        """.trimIndent()
        val ext = ManifestExtensionParser.parse(manifest, "ext-test")
        assertEquals("Dark Boost", ext.name)
        assertEquals(ExtensionKind.ManifestV3, ext.kind)
        assertTrue(ext.hasBackgroundServiceWorker)
        assertEquals(listOf("content.js"), ext.rules.first().jsFiles)
        assertEquals(listOf("dark.css"), ext.rules.first().cssFiles)
    }
}
