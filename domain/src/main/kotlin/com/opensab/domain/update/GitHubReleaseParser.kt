package com.opensab.domain.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Distinguishes a malformed response from a valid GitHub payload with no installable release. */
sealed interface GitHubReleaseParseResult {
    data class Release(val info: AppReleaseInfo) : GitHubReleaseParseResult
    data object NoEligibleRelease : GitHubReleaseParseResult
    data class MalformedPayload(val reason: String) : GitHubReleaseParseResult
}

/**
 * Parses GitHub's `/releases/latest` JSON payload into a validated [AppReleaseInfo].
 *
 * Security & filtering rules:
 * - Draft and pre-release entries (by flag or SemVer pre-release tag) are ignored.
 * - Non-production APK variants are rejected.
 * - Only HTTPS APK download URLs under [ALLOWED_APK_URL_PREFIX] without path traversal are accepted.
 * - Optional SHA-256 digest is extracted from the asset's `digest` metadata first, falling back to
 *   a release notes digest clearly attributed to the selected APK.
 */
object GitHubReleaseParser {

    const val RELEASES_LATEST_URL: String =
        "https://api.github.com/repos/subenoeva/OpenSAB/releases/latest"

    const val ALLOWED_APK_URL_PREFIX: String =
        "https://github.com/subenoeva/OpenSAB/releases/download/"

    const val RELEASES_HTML_URL: String =
        "https://github.com/subenoeva/OpenSAB/releases"

    private const val UTF8_BOM = "\uFEFF"
    private val json = Json { ignoreUnknownKeys = true }
    private val assetDigestRegex = Regex("^sha256:([0-9a-fA-F]{64})$", RegexOption.IGNORE_CASE)
    private val hex64Regex = Regex("\\b([0-9a-fA-F]{64})\\b")
    private val labeledShaRegex = Regex(
        "sha-?256[^0-9a-fA-F\\r\\n]{0,20}([0-9a-fA-F]{64})\\b",
        RegexOption.IGNORE_CASE,
    )
    private val fileNameTokenRegex = Regex("(?<![A-Za-z0-9._-])([A-Za-z0-9._-]+\\.[A-Za-z][A-Za-z0-9]{1,7})(?![A-Za-z0-9._-])")
    private val nonReleaseVariant = Regex(
        "debug|staging|alpha|beta|androidTest|(?:non|pre)[-_.]?release|" +
            "(?:^|[^a-z])(?:rc|test|dev|nightly|snapshot|preview)(?=release|[^a-z]|$)",
        RegexOption.IGNORE_CASE,
    )
    private val percentByteRegex = Regex("%([0-9a-fA-F]{2})")

    @Serializable
    private data class ReleaseDto(
        @SerialName("tag_name") val tagName: String = "",
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        @SerialName("html_url") val htmlUrl: String = "",
        val body: String? = null,
        val assets: List<AssetDto> = emptyList(),
    )

    @Serializable
    private data class AssetDto(
        val name: String = "",
        val size: Long = 0L,
        val digest: String? = null,
        @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    )

    fun parse(rawJson: String): AppReleaseInfo? =
        (parseResult(rawJson) as? GitHubReleaseParseResult.Release)?.info

    fun parseResult(rawJson: String): GitHubReleaseParseResult {
        if (rawJson.isBlank()) {
            return GitHubReleaseParseResult.MalformedPayload("Empty response body")
        }
        val dto = try {
            json.decodeFromString<ReleaseDto>(rawJson.removePrefix(UTF8_BOM))
        } catch (e: Exception) {
            return GitHubReleaseParseResult.MalformedPayload(e.javaClass.simpleName)
        }

        val tag = dto.tagName.trim()
        if (tag.isEmpty()) {
            return GitHubReleaseParseResult.MalformedPayload("Missing tag_name")
        }

        if (dto.draft || dto.prerelease) return GitHubReleaseParseResult.NoEligibleRelease

        val version = AppVersion.parse(tag) ?: return GitHubReleaseParseResult.NoEligibleRelease
        if (version.isPreRelease) return GitHubReleaseParseResult.NoEligibleRelease

        val totalApkAssets = dto.assets.count { it.name.endsWith(".apk", ignoreCase = true) }
        val exactTagName = "opensab-$tag.apk"
        val exactTagReleaseName = "opensab-$tag-release.apk"
        val releaseApkAssets = dto.assets.filter { asset ->
            asset.name.endsWith(".apk", ignoreCase = true) &&
                (asset.name.startsWith("opensab-", ignoreCase = true) || asset.name.equals("opensab.apk", ignoreCase = true)) &&
                !nonReleaseVariant.containsMatchIn(asset.name) &&
                asset.size > 0L &&
                isAllowedApkUrl(asset.browserDownloadUrl)
        }
        val chosen = releaseApkAssets.maxByOrNull { asset ->
            when {
                asset.name.equals(exactTagName, ignoreCase = true) -> 3
                asset.name.equals(exactTagReleaseName, ignoreCase = true) -> 2
                asset.name.contains("release", ignoreCase = true) -> 1
                else -> 0
            }
        } ?: return GitHubReleaseParseResult.NoEligibleRelease

        val notes = dto.body?.trim().orEmpty()
        val sha256 = extractAssetDigest(chosen.digest)
            ?: extractSha256FromBody(notes, chosen.name, totalApkAssets)
        val trimmedHtml = dto.htmlUrl.trim()
        val htmlUrl = trimmedHtml.takeIf {
            it == RELEASES_HTML_URL || it.startsWith("$RELEASES_HTML_URL/")
        } ?: RELEASES_HTML_URL

        return GitHubReleaseParseResult.Release(
            AppReleaseInfo(
                tagName = tag,
                version = version,
                releaseNotes = notes,
                apkUrl = chosen.browserDownloadUrl.trim(),
                apkSizeBytes = chosen.size,
                apkSha256 = sha256,
                htmlUrl = htmlUrl,
            )
        )
    }

    fun isAllowedApkUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (!trimmed.startsWith(ALLOWED_APK_URL_PREFIX)) return false
        if (trimmed.length <= ALLOWED_APK_URL_PREFIX.length) return false
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) return false
        if ('?' in trimmed || '#' in trimmed) return false

        val suffix = trimmed.substring(ALLOWED_APK_URL_PREFIX.length)
        if (containsUnsafeTraversal(suffix)) return false

        // Decode up to two passes to catch single- and double-encoded traversal sequences.
        var decoded = suffix
        repeat(2) {
            val next = percentDecode(decoded)
            if (containsUnsafeTraversal(next)) return false
            decoded = next
        }
        return true
    }

    private fun containsUnsafeTraversal(pathSuffix: String): Boolean {
        if (".." in pathSuffix || '\\' in pathSuffix) return true
        if (pathSuffix.contains("%2e", ignoreCase = true) ||
            pathSuffix.contains("%2f", ignoreCase = true) ||
            pathSuffix.contains("%5c", ignoreCase = true)
        ) {
            return true
        }
        val segments = pathSuffix.split('/')
        return segments.any { it.isEmpty() || it == "." || it == ".." }
    }

    private fun percentDecode(input: String): String =
        percentByteRegex.replace(input) { match ->
            match.groupValues[1].toInt(16).toChar().toString()
        }

    private fun extractAssetDigest(digest: String?): String? {
        val raw = digest?.trim() ?: return null
        val match = assetDigestRegex.matchEntire(raw) ?: return null
        return match.groupValues[1].lowercase()
    }

    private fun extractSha256FromBody(
        body: String,
        apkFileName: String,
        totalApkAssets: Int,
    ): String? {
        if (body.isBlank()) return null

        val exactFileRegex = Regex(
            "(?<![A-Za-z0-9._-])${Regex.escape(apkFileName)}(?![A-Za-z0-9._-])",
            RegexOption.IGNORE_CASE,
        )
        val attributed = mutableSetOf<String>()
        for (line in body.lineSequence()) {
            if (!exactFileRegex.containsMatchIn(line)) continue
            val hashes = hex64Regex.findAll(line).map { it.value.lowercase() }.toList()
            if (hashes.isEmpty()) continue
            val mentionsAnotherApk = fileNameTokenRegex.findAll(line).any {
                it.value.endsWith(".apk", ignoreCase = true) && !it.value.equals(apkFileName, ignoreCase = true)
            }
            if (mentionsAnotherApk) return null
            attributed.addAll(hashes)
            if (attributed.size > 1) return null
        }
        attributed.singleOrNull()?.let { return it }

        // Only accept an unattributed labeled SHA-256 when there is a single APK asset in the
        // release, a single distinct digest in the release notes, and the labeled line does not
        // reference a different filename.
        if (totalApkAssets != 1) return null
        val allHashes = hex64Regex.findAll(body).map { it.groupValues[1].lowercase() }.distinct().toList()
        if (allHashes.size != 1) return null

        for (line in body.lineSequence()) {
            val match = labeledShaRegex.find(line) ?: continue
            val mentionedFiles = fileNameTokenRegex.findAll(line).map { it.groupValues[1] }.toList()
            val mentionsOtherFile = mentionedFiles.any { !it.equals(apkFileName, ignoreCase = true) }
            if (!mentionsOtherFile) {
                return match.groupValues[1].lowercase()
            }
        }
        return null
    }
}
