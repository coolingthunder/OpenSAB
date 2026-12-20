package com.opensab.domain.ai

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.text.Normalizer

/**
 * Tolerant JSON parser and cluster-safe sanitizer for local LLM outputs.
 *
 * Strips markdown fences or leading chatter, preserves full Unicode in quick replies for outbound
 * messaging while enforcing the cluster's 28-byte ASCII budget without mid-word truncation, and
 * returns `null` rather than malformed data so callers fall back cleanly.
 */
object AiResponseParser {

    private const val SUMMARY_COMPRESSION_RATIO = 0.85

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Serializable
    private data class SummaryDto(
        val summary: String? = null,
        val resumen: String? = null,
    )

    @Serializable
    private data class RepliesDto(
        val replies: List<String>? = null,
        val respuestas: List<String>? = null,
    )

    @Serializable
    private data class RideDto(
        val title: String? = null,
        val titulo: String? = null,
        @kotlinx.serialization.SerialName("título")
        val tituloAccented: String? = null,
        val note: String? = null,
        val nota: String? = null,
        val summary: String? = null,
        val resumen: String? = null,
    )

    fun parseMessageSummary(raw: String, originalLength: Int? = null): String? {
        val json = extractJsonObject(raw) ?: return null
        val dto = try {
            lenientJson.decodeFromString(SummaryDto.serializer(), json)
        } catch (_: Exception) {
            return null
        }
        val text = (dto.summary ?: dto.resumen)?.let(::collapseWhitespace)?.takeIf { it.isNotEmpty() }
            ?: return null
        val bounded = truncateAtSentenceOrWord(text, AiLimits.MAX_SUMMARY_CHARS)
            .takeIf { it.isNotEmpty() } ?: return null
        if (originalLength != null && originalLength > 0 && bounded.length >= (originalLength * SUMMARY_COMPRESSION_RATIO).toInt()) {
            return null
        }
        return bounded
    }

    fun parseQuickReplies(raw: String): List<String>? {
        val json = extractJsonObject(raw) ?: return null
        val dto = try {
            lenientJson.decodeFromString(RepliesDto.serializer(), json)
        } catch (_: Exception) {
            return null
        }
        val seen = LinkedHashSet<String>()
        val result = ArrayList<String>(AiLimits.MAX_QUICK_REPLIES)
        for (candidate in (dto.replies ?: dto.respuestas).orEmpty()) {
            val cleaned = sanitizeQuickReply(candidate) ?: continue
            val dedupeKey = foldToClusterAscii(cleaned).lowercase()
            if (dedupeKey.isNotEmpty() && seen.add(dedupeKey)) {
                result += cleaned
                if (result.size == AiLimits.MAX_QUICK_REPLIES) break
            }
        }
        return if (result.size >= AiLimits.MIN_QUICK_REPLIES) result else null
    }

    fun parseRideSummary(raw: String, input: RideAiInput): RideSummarySuggestion? =
        parseRideSummary(raw)?.takeIf { RideSummaryGrounder.accepts(it, input) }

    fun parseRideSummary(raw: String): RideSummarySuggestion? {
        val json = extractJsonObject(raw)
        if (json != null) {
            val dto = try {
                lenientJson.decodeFromString(RideDto.serializer(), json)
            } catch (_: Exception) {
                null
            }
            if (dto != null) {
                val rawTitle = dto.title ?: dto.titulo ?: dto.tituloAccented
                val rawNote = dto.note ?: dto.nota ?: dto.summary ?: dto.resumen
                val title = rawTitle?.let(::collapseWhitespace)?.let { truncateAtWord(it, AiLimits.MAX_RIDE_TITLE_CHARS) }.orEmpty()
                val note = rawNote?.let(::collapseWhitespace)?.let { truncateAtSentenceOrWord(it, AiLimits.MAX_RIDE_NOTE_CHARS) }.orEmpty()
                if (title.isNotEmpty() || note.isNotEmpty()) {
                    return RideSummarySuggestion(title = title, note = note)
                }
            }
        }
        return parseRideSummaryFallback(raw)
    }

    private fun parseRideSummaryFallback(raw: String): RideSummarySuggestion? {
        val lines = raw.lines().map { it.trim().trim('*', '-', '•', '"', '\'') }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return null
        var title = ""
        var note = ""
        for (line in lines) {
            val lower = line.lowercase()
            when {
                lower.startsWith("title:") || lower.startsWith("título:") || lower.startsWith("titulo:") ->
                    title = line.substringAfter(':').trim().trim('"')
                lower.startsWith("note:") || lower.startsWith("nota:") || lower.startsWith("summary:") || lower.startsWith("resumen:") ->
                    note = line.substringAfter(':').trim().trim('"')
            }
        }
        val cleanTitle = truncateAtWord(collapseWhitespace(title), AiLimits.MAX_RIDE_TITLE_CHARS)
        val cleanNote = truncateAtSentenceOrWord(collapseWhitespace(note), AiLimits.MAX_RIDE_NOTE_CHARS)
        return if (cleanTitle.isEmpty() && cleanNote.isEmpty()) null else RideSummarySuggestion(cleanTitle, cleanNote)
    }

    private fun extractJsonObject(raw: String): String? {
        val start = raw.indexOf('{')
        if (start < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in start until raw.length) {
            val c = raw[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
            } else {
                when (c) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) return raw.substring(start, i + 1)
                    }
                }
            }
        }
        return null
    }

    /**
     * Preserves original Unicode letters/punctuation for outbound replies, removes emojis/symbols,
     * and rejects any candidate whose UTF-8 form exceeds 28 bytes instead of truncating mid-word.
     */
    private fun sanitizeQuickReply(raw: String): String? {
        val stripped = stripEmojisAndUnsupportedSymbols(collapseWhitespace(raw))
            .trim('"', '\'', '«', '»', '“', '”')
            .trim()
        if (stripped.isEmpty()) return null
        // Nothing left in ASCII means a segment cluster would draw only `?`.
        if (foldToClusterAscii(stripped).isEmpty()) return null
        // A TFT cluster receives the text unfolded, and the cluster's ASCII folding never makes a
        // string longer, so the unfolded UTF-8 length is the budget that holds for both displays.
        if (stripped.toByteArray(Charsets.UTF_8).size > AiLimits.MAX_QUICK_REPLY_BYTES) return null
        return stripped
    }

    private fun stripEmojisAndUnsupportedSymbols(text: String): String {
        val out = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            val type = Character.getType(cp)
            val keep = type != Character.OTHER_SYMBOL.toInt() &&
                type != Character.SURROGATE.toInt() &&
                type != Character.FORMAT.toInt() &&
                type != Character.CONTROL.toInt() &&
                cp != 0xFE0F &&
                cp != 0x200D
            if (keep) {
                out.appendCodePoint(cp)
            }
            i += charCount
        }
        return collapseWhitespace(out.toString())
    }

    internal fun foldToClusterAscii(text: String): String {
        val expanded = text
            .replace("…", "...")
            .replace('\u2013', '-')
            .replace('\u2014', '-')
            .replace('\u2018', '\'')
            .replace('\u2019', '\'')
            .replace('\u201C', '"')
            .replace('\u201D', '"')
            .replace("¡", "")
            .replace("¿", "")
        val decomposed = Normalizer.normalize(expanded, Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            val type = Character.getType(ch)
            if (type == Character.NON_SPACING_MARK.toInt()) continue
            if (ch.code in 0x20..0x7E) {
                out.append(ch)
            }
        }
        return collapseWhitespace(out.toString())
    }

    private fun collapseWhitespace(text: String): String =
        text.replace(Regex("[\\r\\n\\t\\p{Cntrl}]+"), " ")
            .replace(Regex(" {2,}"), " ")
            .trim()

    private fun truncateAtSentenceOrWord(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val window = text.substring(0, maxChars)
        val sentenceEnd = maxOf(window.lastIndexOf('.'), window.lastIndexOf('!'), window.lastIndexOf('?'))
        if (sentenceEnd >= maxChars / 2) {
            return window.substring(0, sentenceEnd + 1).trimEnd()
        }
        return truncateAtWord(text, maxChars)
    }

    private fun truncateAtWord(text: String, maxChars: Int): String {
        if (text.length <= maxChars) return text
        val window = text.substring(0, maxChars)
        val lastSpace = window.lastIndexOf(' ')
        return if (lastSpace > 0) window.substring(0, lastSpace).trimEnd() else window.trimEnd()
    }
}
