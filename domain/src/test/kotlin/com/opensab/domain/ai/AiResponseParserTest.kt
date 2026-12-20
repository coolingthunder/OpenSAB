package com.opensab.domain.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiResponseParserTest {

    @Test
    fun parsesQuickRepliesFromMarkdownFencedJsonPreservesUnicodeAndRejectsOverBudget() {
        val raw = """
            Sure! Here is the JSON:
            ```json
            {"replies": ["Sí, llego en 10 min…", "Voy en moto 🏍️", "si, llego en 10 min...", "Llamo luego", "Esta respuesta es demasiado larga para caber en 28 bytes", "En camino", "Extra 5th option"]}
            ```
        """.trimIndent()

        val replies = AiResponseParser.parseQuickReplies(raw)!!
        assertEquals(4, replies.size)
        assertEquals("Sí, llego en 10 min…", replies[0])
        assertEquals("Voy en moto", replies[1])
        assertEquals("Llamo luego", replies[2])
        assertEquals("En camino", replies[3])
        replies.forEach { reply ->
            val foldedBytes = AiResponseParser.foldToClusterAscii(reply).toByteArray(Charsets.UTF_8).size
            assertTrue("Folded reply exceeds 28 UTF-8 bytes: $reply", foldedBytes <= AiLimits.MAX_QUICK_REPLY_BYTES)
        }
    }

    @Test
    fun measuresQuickReplyBudgetOnTheUnfoldedTextThatTftClustersReceive() {
        val accented = "¿Mañana a qué hora salís?"
        assertTrue(accented.toByteArray(Charsets.UTF_8).size > AiLimits.MAX_QUICK_REPLY_BYTES)
        assertTrue(AiResponseParser.foldToClusterAscii(accented).toByteArray(Charsets.UTF_8).size <= AiLimits.MAX_QUICK_REPLY_BYTES)

        val replies = AiResponseParser.parseQuickReplies("""{"replies":["$accented","Sí, voy","Llamo luego"]}""")!!

        assertEquals(listOf("Sí, voy", "Llamo luego"), replies)
        replies.forEach { assertTrue(it.toByteArray(Charsets.UTF_8).size <= AiLimits.MAX_QUICK_REPLY_BYTES) }
    }

    @Test
    fun discardsSummaryThatDoesNotShortenOriginalMessage() {
        val original = "Hola, salgo ahora mismo hacia el punto de encuentro."
        assertNull(AiResponseParser.parseMessageSummary("""{"summary":"$original"}""", originalLength = original.length))
    }

    @Test
    fun rejectsQuickRepliesBatchWhenFewerThanTwoValidOptionsSurvive() {
        assertNull(AiResponseParser.parseQuickReplies("""{"replies":["🏍️🔥","Ok"]}"""))
        assertNull(AiResponseParser.parseQuickReplies("not json at all"))
    }

    @Test
    fun enforcesHardCharacterLimitOnMessageSummary() {
        val longSummary = "A".repeat(250)
        val parsed = AiResponseParser.parseMessageSummary("""{"summary":"$longSummary"}""")!!
        assertEquals(AiLimits.MAX_SUMMARY_CHARS, parsed.length)
    }

    @Test
    fun parsesRideSummaryAndEnforcesLimits() {
        val raw = """{"title":"Ruta revirada por la tarde","note":"Salida fluida de 75 km con más de cien curvas."}"""
        val parsed = AiResponseParser.parseRideSummary(raw)!!
        assertEquals("Ruta revirada por la tarde", parsed.title)
        assertEquals("Salida fluida de 75 km con más de cien curvas.", parsed.note)
    }

    @Test
    fun parsesRideSummaryWithSpanishJsonKeys() {
        val raw = """{"titulo":"Curvas por el Sil","nota":"Ruta revirada de tarde con buen ritmo."}"""
        val parsed = AiResponseParser.parseRideSummary(raw)!!
        assertEquals("Curvas por el Sil", parsed.title)
        assertEquals("Ruta revirada de tarde con buen ritmo.", parsed.note)
    }

    @Test
    fun parsesRideSummaryFromKeyValueFallback() {
        val raw = "Título: Mañana de puertos\nNota: 120 km con fuerte desnivel positivo."
        val parsed = AiResponseParser.parseRideSummary(raw)!!
        assertEquals("Mañana de puertos", parsed.title)
        assertEquals("120 km con fuerte desnivel positivo.", parsed.note)
    }

    @Test
    fun returnsNullForMalformedOrEmptyRideSummary() {
        assertNull(AiResponseParser.parseRideSummary("""{"title":"  ","note":""}"""))
        assertNull(AiResponseParser.parseRideSummary("invalid"))
    }
}
