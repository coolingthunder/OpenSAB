package com.opensab.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ModelManifestParserTest {

    private val validSha = "8e054c680d17244d2036a82763482d1bd32b42e3a9529c4bcbf21f5d0ca6fe3e"

    private fun sampleJson(
        downloadUrl: String = "https://github.com/subenoeva/OpenSAB/releases/download/assist-model-v3/opensab-assist-0.5b-v3-int4.litertlm",
        sha256: String = validSha,
        minRuntime: Int = 20,
        maxRuntime: Int = 20,
        promptFormat: String = "ASSIST_V1",
    ): String = """
        {
          "schemaVersion": 1,
          "id": "opensab-assist-0.5b-v3",
          "displayName": "OpenSAB Assist 0.5B v3",
          "fileName": "opensab-assist-0.5b-v3-int4.litertlm",
          "sizeBytes": 275000000,
          "minRamGb": 4,
          "license": "Apache 2.0",
          "directDownloadUrl": "$downloadUrl",
          "sha256": "$sha256",
          "browserPageUrl": "https://github.com/subenoeva/OpenSAB/releases/tag/assist-model-v3",
          "promptFormat": "$promptFormat",
          "minRuntimeVersion": $minRuntime,
          "maxRuntimeVersion": $maxRuntime
        }
    """.trimIndent()

    @Test
    fun parsesValidManifestForCompatibleRuntime() {
        val parsed = ModelManifestParser.parse(sampleJson(), runtimeVersion = 20)
        assertNotNull(parsed)
        assertEquals("opensab-assist-0.5b-v3", parsed!!.id)
        assertEquals("OpenSAB Assist 0.5B v3", parsed.displayName)
        assertEquals(275_000_000L, parsed.sizeBytes)
        assertEquals(validSha, parsed.sha256)
        assertEquals(PromptFormat.ASSIST_V1, parsed.promptFormat)
    }

    @Test
    fun parsesManifestWithLeadingUtf8ByteOrderMark() {
        val parsed = ModelManifestParser.parse("﻿" + sampleJson(), runtimeVersion = 20)
        assertNotNull(parsed)
        assertEquals("opensab-assist-0.5b-v3", parsed!!.id)
    }

    @Test
    fun rejectsUntrustedDownloadOrigin() {
        val parsed = ModelManifestParser.parse(
            sampleJson(downloadUrl = "https://evil.example.com/model.litertlm"),
            runtimeVersion = 20,
        )
        assertNull(parsed)
    }

    @Test
    fun rejectsInvalidSha256OrIncompatibleRuntimeOrUnknownFormat() {
        assertNull(ModelManifestParser.parse(sampleJson(sha256 = "not-a-sha"), runtimeVersion = 20))
        assertNull(ModelManifestParser.parse(sampleJson(minRuntime = 21, maxRuntime = 25), runtimeVersion = 20))
        assertNull(ModelManifestParser.parse(sampleJson(minRuntime = 18, maxRuntime = 19), runtimeVersion = 20))
        assertNull(ModelManifestParser.parse(sampleJson(promptFormat = "ASSIST_V2"), runtimeVersion = 20))
        assertNull(ModelManifestParser.parse("{ broken json", runtimeVersion = 20))
    }
}
