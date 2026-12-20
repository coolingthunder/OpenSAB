package com.opensab.domain.update

/**
 * Semantic version (`major.minor.patch` with optional pre-release suffix) following SemVer 2.0.0
 * precedence rules. Build metadata (`+...`) is accepted by [parse] and ignored for ordering.
 */
data class AppVersion(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<AppVersion> {

    init {
        require(major >= 0) { "major must be non-negative: $major" }
        require(minor >= 0) { "minor must be non-negative: $minor" }
        require(patch >= 0) { "patch must be non-negative: $patch" }
        if (preRelease != null) {
            require(preRelease.isNotBlank()) { "preRelease must not be blank" }
        }
    }

    val isPreRelease: Boolean
        get() = preRelease != null

    val tagName: String
        get() = "v${toString()}"

    override fun toString(): String =
        if (preRelease != null) "$major.$minor.$patch-$preRelease" else "$major.$minor.$patch"

    override fun compareTo(other: AppVersion): Int {
        compareValues(major, other.major).let { if (it != 0) return it }
        compareValues(minor, other.minor).let { if (it != 0) return it }
        compareValues(patch, other.patch).let { if (it != 0) return it }

        val left = preRelease
        val right = other.preRelease
        return when {
            left == null && right == null -> 0
            left == null -> 1
            right == null -> -1
            else -> comparePreRelease(left, right)
        }
    }

    companion object {
        private val DIGITS_ONLY = Regex("^[0-9]+$")
        private val PRERELEASE_IDENT = Regex("^[0-9A-Za-z-]+$")
        private val BUILD_IDENT = Regex("^[0-9A-Za-z-]+$")

        /**
         * Parses `major.minor.patch[-preRelease][+build]` with an optional leading `v` or `V`.
         * Returns `null` when [raw] is malformed.
         */
        fun parse(raw: String): AppVersion? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return null

            val withoutPrefix = when (trimmed[0]) {
                'v', 'V' -> trimmed.substring(1)
                else -> trimmed
            }
            if (withoutPrefix.isEmpty()) return null

            val plusIndex = withoutPrefix.indexOf('+')
            val beforeBuild = if (plusIndex >= 0) {
                val build = withoutPrefix.substring(plusIndex + 1)
                if (!isValidDotSegments(build, BUILD_IDENT)) return null
                withoutPrefix.substring(0, plusIndex)
            } else {
                withoutPrefix
            }

            val dashIndex = beforeBuild.indexOf('-')
            val corePart: String
            val preReleasePart: String?
            if (dashIndex >= 0) {
                corePart = beforeBuild.substring(0, dashIndex)
                val pre = beforeBuild.substring(dashIndex + 1)
                if (!isValidPreReleaseSegments(pre)) return null
                preReleasePart = pre
            } else {
                corePart = beforeBuild
                preReleasePart = null
            }

            val segments = corePart.split('.')
            if (segments.size != 3) return null
            val numbers = segments.map { segment ->
                if (!isValidNumericIdentifier(segment)) return null
                segment.toIntOrNull() ?: return null
            }
            return AppVersion(
                major = numbers[0],
                minor = numbers[1],
                patch = numbers[2],
                preRelease = preReleasePart,
            )
        }

        private fun isValidNumericIdentifier(segment: String): Boolean =
            DIGITS_ONLY.matches(segment) && (segment.length == 1 || segment[0] != '0')

        private fun isValidPreReleaseSegments(value: String): Boolean {
            if (value.isEmpty()) return false
            return value.split('.').all { segment ->
                segment.isNotEmpty() &&
                    PRERELEASE_IDENT.matches(segment) &&
                    (!DIGITS_ONLY.matches(segment) || segment.length == 1 || segment[0] != '0')
            }
        }

        private fun isValidDotSegments(value: String, pattern: Regex): Boolean {
            if (value.isEmpty()) return false
            return value.split('.').all { segment -> segment.isNotEmpty() && pattern.matches(segment) }
        }

        private fun comparePreRelease(left: String, right: String): Int {
            val leftParts = left.split('.')
            val rightParts = right.split('.')
            val limit = minOf(leftParts.size, rightParts.size)
            for (i in 0 until limit) {
                val a = leftParts[i]
                val b = rightParts[i]
                if (a == b) continue
                val aNum = if (DIGITS_ONLY.matches(a)) a.toBigInteger() else null
                val bNum = if (DIGITS_ONLY.matches(b)) b.toBigInteger() else null
                val cmp = when {
                    aNum != null && bNum != null -> aNum.compareTo(bNum)
                    aNum != null -> -1
                    bNum != null -> 1
                    else -> a.compareTo(b)
                }
                if (cmp != 0) return cmp
            }
            return leftParts.size.compareTo(rightParts.size)
        }
    }
}
