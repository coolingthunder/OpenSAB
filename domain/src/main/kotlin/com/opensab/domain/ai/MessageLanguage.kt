package com.opensab.domain.ai

/**
 * Decides which instruction language a message prompt is written in: Spanish when the message
 * reads as Spanish, English with a "reply in the message's language" rule for everything else.
 *
 * This is prompt routing, not language identification. A wrong guess costs little: the English
 * prompt already tells the model to answer in the message's own language, so the only thing at
 * stake is how strongly a small model is pushed. What must never happen is the opposite mistake,
 * a Spanish prompt on a Portuguese or French message, because Spanish instructions make a 0.5B
 * model answer in Spanish. That is why the markers of the closest neighbours count against Spanish.
 */
internal object MessageLanguage {

    fun looksSpanish(text: String): Boolean {
        val lower = text.lowercase()
        var spanish = SPANISH_MARKS.count { it in lower } * MARK_WEIGHT
        var other = OTHER_MARKS.count { it in lower } * MARK_WEIGHT
        for (word in WORD.findAll(lower).map { it.value }) {
            if (word in SPANISH_WORDS) spanish++
            if (word in ENGLISH_WORDS) other++
            if (word in NEIGHBOUR_WORDS) other += MARK_WEIGHT
        }
        return spanish > other && spanish > 0
    }

    private const val MARK_WEIGHT = 2

    private val WORD = Regex("\\p{L}+(?:'\\p{L}+)?")

    private val SPANISH_MARKS = listOf('ñ', '¿', '¡')

    private val OTHER_MARKS = listOf('ã', 'õ', 'ç', 'à', 'è', 'ù', 'ê', 'î', 'ô', 'û', 'ß', 'ä', 'ö', 'ü')

    private val SPANISH_WORDS = setOf(
        "que", "qué", "el", "la", "los", "las", "y", "en", "por", "para", "con", "es", "un", "una",
        "lo", "te", "se", "mi", "tu", "al", "del", "pero", "como", "cómo", "está", "estás", "estoy",
        "vale", "hola", "gracias", "cuándo", "dónde", "llegas", "vienes", "voy", "ya", "sí", "muy",
        "hoy", "mañana", "luego", "nos", "hay", "esperamos", "salimos", "siempre",
    )

    private val ENGLISH_WORDS = setOf(
        "the", "and", "you", "are", "is", "to", "of", "for", "with", "it", "that", "this", "what",
        "when", "where", "will", "can", "be", "have", "i", "i'm", "we", "at", "on", "my", "your",
        "coming", "ok", "okay", "thanks", "hey", "hi", "waiting",
    )

    private val NEIGHBOUR_WORDS = setOf(
        "não", "você", "obrigado", "obrigada", "tá", "ciao", "grazie", "sono", "che", "perché",
        "je", "vous", "pas", "merci", "oui", "ce", "soir", "ich", "und", "nicht", "danke",
    )
}
