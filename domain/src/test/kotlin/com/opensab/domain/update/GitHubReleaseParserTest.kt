package com.opensab.domain.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubReleaseParserTest {

    private val validSha = "a1b2c3d4e5f60718293a4b5c6d7e8f90123456789abcdef0123456789abcdef0"
    private val validApkUrl = "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/OpenSAB-v1.0.3.apk"
    private fun parseAssets(vararg names: String, notes: String = ""): AppReleaseInfo? {
        val assets = names.joinToString { name ->
            val url = validApkUrl.substringBeforeLast('/') + "/" + name
            """{"name":"$name","size":100,"browser_download_url":"$url"}"""
        }
        return GitHubReleaseParser.parse("""{"tag_name":"v1.0.3","body":"$notes","assets":[$assets]}""")
    }

    @Test
    fun rejectsNonReleaseVariants() {
        for (variant in listOf("staging", "test", "alpha2", "beta", "rc.1", "debug", "non-release", "prerelease", "androidTest")) {
            assertNull(variant, parseAssets("OpenSAB-v1.0.3-$variant.apk"))
        }
        for (concat in listOf("OpenSAB-devRelease.apk", "OpenSAB-rcRelease.apk", "helper-release.apk", "helper.apk")) {
            assertNull(concat, parseAssets(concat))
        }
    }

    @Test
    fun prefersExactPublishedTagApkOverVariantsAndUnrelatedReleaseApks() {
        val official = "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/opensab-v1.0.3.apk"
        assertEquals(
            official,
            parseAssets("OpenSAB-devRelease.apk", "OpenSAB-rcRelease.apk", "helper-release.apk", "opensab-v1.0.3.apk")?.apkUrl,
        )
        assertEquals(
            official,
            parseAssets("OpenSAB-v1.0.3-release.apk", "opensab-v1.0.3.apk")?.apkUrl,
        )
    }

    @Test
    fun prefersStandardReleaseToUnrelatedAsset() {
        assertEquals(validApkUrl, parseAssets("helper.apk", "OpenSAB-v1.0.3.apk")?.apkUrl)
    }

    @Test
    fun rejectsContradictoryChecksumsForSameFile() {
        val name = "OpenSAB-v1.0.3.apk"
        assertNull(parseAssets(name, notes = "$validSha $name\\n${"b".repeat(64)} $name")!!.apkSha256)
    }

    @Test
    fun rejectsChecksumSharedAcrossFileNames() {
        val name = "OpenSAB-v1.0.3.apk"
        assertNull(parseAssets(name, notes = "SHA256: $validSha $name other.apk")!!.apkSha256)
    }

    private val validHtmlUrl = "https://github.com/subenoeva/OpenSAB/releases/tag/v1.0.3"

    @Test
    fun parsesValidReleaseWithAssetDigest() {
        val json = """
            {
              "tag_name": "v1.0.3",
              "draft": false,
              "prerelease": false,
              "html_url": "$validHtmlUrl",
              "body": "## What's New\n- Built-in self-updater",
              "assets": [
                {
                  "name": "OpenSAB-v1.0.3.apk.sha256",
                  "size": 90,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/OpenSAB-v1.0.3.apk.sha256"
                },
                {
                  "name": "OpenSAB-v1.0.3.apk",
                  "size": 18432000,
                  "digest": "sha256:${validSha.uppercase()}",
                  "browser_download_url": "$validApkUrl"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertEquals(
            AppReleaseInfo(
                tagName = "v1.0.3",
                version = AppVersion(1, 0, 3),
                releaseNotes = "## What's New\n- Built-in self-updater",
                apkUrl = validApkUrl,
                apkSizeBytes = 18_432_000L,
                apkSha256 = validSha,
                htmlUrl = validHtmlUrl,
            ),
            info,
        )
    }

    @Test
    fun extractsSha256FromReleaseBodyWhenAssetHasNoDigest() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/subenoeva/OpenSAB/releases/tag/v1.1.0",
              "body": "### Checksums\n`$validSha`  OpenSAB-v1.1.0.apk",
              "assets": [
                {
                  "name": "OpenSAB-v1.1.0.apk",
                  "size": 20000000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertEquals(validSha, info?.apkSha256)
    }

    @Test
    fun extractsLabeledSha256FromReleaseBody() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "body": "Fixes crash on reconnect.\n\nSHA-256: $validSha",
              "assets": [
                {
                  "name": "OpenSAB-v1.1.0.apk",
                  "size": 20000000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertEquals(validSha, info?.apkSha256)
        assertEquals(GitHubReleaseParser.RELEASES_HTML_URL, info?.htmlUrl)
    }

    @Test
    fun allowsNullSha256WhenNotProvided() {
        val json = """
            {
              "tag_name": "v1.0.4",
              "draft": false,
              "prerelease": false,
              "html_url": "$validHtmlUrl",
              "body": "Minor bug fixes.",
              "assets": [
                {
                  "name": "OpenSAB-v1.0.4.apk",
                  "size": 1234567,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.4/OpenSAB-v1.0.4.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertEquals(AppVersion(1, 0, 4), info?.version)
        assertNull(info?.apkSha256)
    }

    @Test
    fun ignoresDraftReleases() {
        val json = """
            {
              "tag_name": "v1.0.3",
              "draft": true,
              "prerelease": false,
              "assets": [
                {
                  "name": "OpenSAB-v1.0.3.apk",
                  "size": 1000,
                  "browser_download_url": "$validApkUrl"
                }
              ]
            }
        """.trimIndent()

        assertNull(GitHubReleaseParser.parse(json))
    }

    @Test
    fun ignoresPreReleasesByFlagOrTagSuffix() {
        val flagged = """
            {
              "tag_name": "v1.0.3",
              "draft": false,
              "prerelease": true,
              "assets": [
                {
                  "name": "OpenSAB-v1.0.3.apk",
                  "size": 1000,
                  "browser_download_url": "$validApkUrl"
                }
              ]
            }
        """.trimIndent()
        val tagged = """
            {
              "tag_name": "v1.0.3-rc.1",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "OpenSAB-v1.0.3-rc.1.apk",
                  "size": 1000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3-rc.1/OpenSAB-v1.0.3-rc.1.apk"
                }
              ]
            }
        """.trimIndent()

        assertNull(GitHubReleaseParser.parse(flagged))
        assertNull(GitHubReleaseParser.parse(tagged))
    }

    @Test
    fun rejectsApkOutsideAllowedHttpsOrigin() {
        val badOrigins = listOf(
            "http://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/OpenSAB.apk",
            "https://evil.example/subenoeva/OpenSAB/releases/download/v1.0.3/OpenSAB.apk",
            "https://github.com/other/OpenSAB/releases/download/v1.0.3/OpenSAB.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/../evil.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/%2e%2e/evil.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/%2E%2E/evil.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/.%2e/evil.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/%2e./evil.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3%2f..%2fevil.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3%2FOpenSAB.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3%5cevil.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3%5Cevil.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/./OpenSAB.apk",
            "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3\\evil.apk",
        )
        for (url in badOrigins) {
            val json = """
                {
                  "tag_name": "v1.0.3",
                  "draft": false,
                  "prerelease": false,
                  "assets": [
                    {
                      "name": "OpenSAB-v1.0.3.apk",
                      "size": 1000,
                      "browser_download_url": "$url"
                    }
                  ]
                }
            """.trimIndent()
            assertNull("Expected rejection for $url", GitHubReleaseParser.parse(json))
        }
    }

    @Test
    fun fallsBackToReleasesHtmlUrlWhenPrefixMatchesLookalikePath() {
        val json = """
            {
              "tag_name": "v1.0.3",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/subenoeva/OpenSAB/releases-evil/tag/v1.0.3",
              "assets": [
                {
                  "name": "OpenSAB-v1.0.3.apk",
                  "size": 1000,
                  "browser_download_url": "$validApkUrl"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertEquals(GitHubReleaseParser.RELEASES_HTML_URL, info?.htmlUrl)
    }

    @Test
    fun prefersNonDebugApkWhenMultipleAssetsExist() {
        val json = """
            {
              "tag_name": "v1.0.3",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "OpenSAB-v1.0.3-debug.apk",
                  "size": 1000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/OpenSAB-v1.0.3-debug.apk"
                },
                {
                  "name": "OpenSAB-v1.0.3-release.apk",
                  "size": 2000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/OpenSAB-v1.0.3-release.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertEquals(
            "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/OpenSAB-v1.0.3-release.apk",
            info?.apkUrl,
        )
        assertEquals(2000L, info?.apkSizeBytes)
    }

    @Test
    fun rejectsReleaseWithoutApkOrWithMalformedJson() {
        val noApk = """
            {
              "tag_name": "v1.0.3",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "checksums.txt",
                  "size": 128,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/checksums.txt"
                }
              ]
            }
        """.trimIndent()

        assertNull(GitHubReleaseParser.parse(noApk))
        assertNull(GitHubReleaseParser.parse("{not valid json"))
        assertNull(GitHubReleaseParser.parse(""))
    }

    @Test
    fun rejectsReleaseWhenOnlyDebugApkExists() {
        val debugOnly = """
            {
              "tag_name": "v1.0.3",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "OpenSAB-v1.0.3-DEBUG.apk",
                  "size": 1000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.0.3/OpenSAB-v1.0.3-DEBUG.apk"
                }
              ]
            }
        """.trimIndent()

        assertNull(GitHubReleaseParser.parse(debugOnly))
    }

    @Test
    fun ignoresBodySha256LabeledForDifferentFilename() {
        val bodies = listOf(
            "SHA-256 (OpenSAB-v1.1.0-other.apk): $validSha",
            "SHA-256: $validSha  OpenSAB-v1.1.0-other.apk",
            "SHA-256 (checksums.zip): $validSha",
        )
        for (body in bodies) {
            val json = """
                {
                  "tag_name": "v1.1.0",
                  "draft": false,
                  "prerelease": false,
                  "body": "$body",
                  "assets": [
                    {
                      "name": "OpenSAB-v1.1.0.apk",
                      "size": 20000000,
                      "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0.apk"
                    }
                  ]
                }
            """.trimIndent()

            val info = GitHubReleaseParser.parse(json)

            assertNull("Expected null SHA-256 for body '$body'", info?.apkSha256)
        }
    }

    @Test
    fun parseResultDistinguishesMalformedPayloadFromNoEligibleRelease() {
        val draft = """
            {
              "tag_name": "v1.0.3",
              "draft": true,
              "prerelease": false,
              "assets": []
            }
        """.trimIndent()

        assertEquals(GitHubReleaseParseResult.NoEligibleRelease, GitHubReleaseParser.parseResult(draft))
        assertEquals(
            true,
            GitHubReleaseParser.parseResult("{not valid json") is GitHubReleaseParseResult.MalformedPayload,
        )
        assertEquals(
            true,
            GitHubReleaseParser.parseResult("") is GitHubReleaseParseResult.MalformedPayload,
        )
        assertEquals(
            true,
            GitHubReleaseParser.parseResult("{}") is GitHubReleaseParseResult.MalformedPayload,
        )
        assertEquals(
            true,
            GitHubReleaseParser.parseResult("<html>captive portal</html>") is GitHubReleaseParseResult.MalformedPayload,
        )
    }

    @Test
    fun ignoresUnattributedBodySha256WhenMultipleApkAssetsExist() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "body": "SHA-256: $validSha",
              "assets": [
                {
                  "name": "OpenSAB-v1.1.0-debug.apk",
                  "size": 10000000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0-debug.apk"
                },
                {
                  "name": "OpenSAB-v1.1.0-release.apk",
                  "size": 20000000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertNull(info?.apkSha256)
    }

    @Test
    fun ignoresAmbiguousMultipleSha256HashesInBodyWithoutFilenameMatch() {
        val otherSha = "b".repeat(64)
        val json = """
            {
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "body": "SHA-256: $validSha\nSHA-256: $otherSha",
              "assets": [
                {
                  "name": "OpenSAB-v1.1.0.apk",
                  "size": 20000000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertNull(info?.apkSha256)
    }

    @Test
    fun doesNotMatchApkFilenameSubstringLikeSha256SidecarFile() {
        val json = """
            {
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "body": "$validSha  OpenSAB-v1.1.0.apk.sha256",
              "assets": [
                {
                  "name": "OpenSAB-v1.1.0.apk",
                  "size": 20000000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertNull(info?.apkSha256)
    }

    @Test
    fun extractsBodySha256MatchingSelectedApkWhenMultipleApksExist() {
        val debugSha = "1".repeat(64)
        val releaseSha = "2".repeat(64)
        val json = """
            {
              "tag_name": "v1.1.0",
              "draft": false,
              "prerelease": false,
              "body": "$debugSha  OpenSAB-v1.1.0-debug.apk\n$releaseSha  OpenSAB-v1.1.0-release.apk",
              "assets": [
                {
                  "name": "OpenSAB-v1.1.0-debug.apk",
                  "size": 10000000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0-debug.apk"
                },
                {
                  "name": "OpenSAB-v1.1.0-release.apk",
                  "size": 20000000,
                  "browser_download_url": "https://github.com/subenoeva/OpenSAB/releases/download/v1.1.0/OpenSAB-v1.1.0-release.apk"
                }
              ]
            }
        """.trimIndent()

        val info = GitHubReleaseParser.parse(json)

        assertEquals(releaseSha, info?.apkSha256)
    }
}
