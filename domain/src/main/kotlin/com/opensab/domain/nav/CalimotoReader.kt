package com.opensab.domain.nav

import com.opensab.domain.nav.ManeuverType.*

/**
 * Reads Calimoto guidance (`com.calimoto.calimoto`, English app language). Calimoto posts an ongoing
 * foreground-service notification with no `category` and no large icon, so the maneuver is read from
 * the instruction text instead of from an arrow, and [accepts] keys on the foreground-service flag
 * instead of `category=navigation`.
 *
 * Measured on a Calimoto dump (2026-12-21), the two shapes seen:
 *
 * ```
 * title             = "in 700 meters At the roundabout, take exit 2"
 * text              = "At the roundabout, take exit 2 onto Albert I-laan"
 * shortCriticalText = "75 km"
 * ```
 *
 * The title is `in <distance> <instruction>`, the text is `<instruction> onto <street>`. The status
 * chip (`shortCriticalText`) changed from "75 km" to "4 km" between two routes while the title distance
 * was 2 km, so it looks like the distance left to the destination: it is **not** used as the
 * maneuver distance, and no ETA is read (the notification carries none).
 *
 * Only "Turn right" and "At the roundabout, take exit N" are confirmed against real captures. The other
 * phrasings below are common navigation wording, not yet seen from Calimoto: an instruction that
 * matches none of them still reads as guidance, with [ManeuverType.UNKNOWN], as long as its title
 * has the `in <distance>` prefix. Text that is neither is not guidance (`null`).
 */
object CalimotoReader : NavigationReader {

    override val packageName: String = "com.calimoto.calimoto"

    /** Calimoto's guidance is the ongoing foreground-service notification; it carries no category. */
    override fun accepts(category: String?, isForegroundService: Boolean): Boolean = isForegroundService

    private val DISTANCE_PREFIX = Regex("""^in\s+(\d[\d.,]*)\s+(\p{L}+)\s+(.+)$""", RegexOption.IGNORE_CASE)

    /** The words that introduce a street name; what comes before them is the maneuver. */
    private val STREET_CONNECTOR = Regex("""\s(?:onto|towards?)\s""", RegexOption.IGNORE_CASE)

    private val UNITS = mapOf(
        "meter" to "m", "meters" to "m", "metre" to "m", "metres" to "m", "m" to "m",
        "kilometer" to "km", "kilometers" to "km", "kilometre" to "km", "kilometres" to "km", "km" to "km",
        "mile" to "mi", "miles" to "mi", "mi" to "mi",
        "foot" to "ft", "feet" to "ft", "ft" to "ft",
        "yard" to "yd", "yards" to "yd", "yd" to "yd"
    )

    private val EXIT_NUMBER = Regex("""\bexit\s+(\d+)|\b(\d+)(?:st|nd|rd|th)\s+exit""")
    private val EXIT_WORD = Regex("""\b(first|second|third|fourth|fifth|sixth|seventh|eighth)\s+exit""")
    private val ORDINALS = listOf("first", "second", "third", "fourth", "fifth", "sixth", "seventh", "eighth")

    override fun read(notification: NavigationNotification): NavInstruction? {
        val title = notification.title?.trim().orEmpty()
        if (title.isEmpty()) return null
        val text = notification.text?.trim().orEmpty()

        val prefix = DISTANCE_PREFIX.find(title)
        val phrase = prefix?.groupValues?.get(3)?.trim() ?: title
        val distance = prefix?.let { unitised(it.groupValues[1], it.groupValues[2]) }.orEmpty()

        val maneuver = maneuverOf(phrase) ?: maneuverOf(text)
        if (maneuver == null && prefix == null) return null

        return NavInstruction(
            title = phrase,
            streetName = streetOf(text).ifEmpty { phrase },
            distanceFormatted = distance,
            maneuver = maneuver ?: UNKNOWN
        )
    }

    private fun unitised(number: String, unit: String): String = "$number ${UNITS[unit.lowercase()] ?: unit}"

    /** What follows the connector in [text]; the whole text when it has none (as Maps does). */
    private fun streetOf(text: String): String {
        val connector = STREET_CONNECTOR.find(text) ?: return text
        return text.substring(connector.range.last + 1).trim()
    }

    /** The maneuver of an instruction, or `null` when no known wording is in it. */
    private fun maneuverOf(instruction: String): ManeuverType? {
        if (instruction.isEmpty()) return null
        val words = STREET_CONNECTOR.split(instruction, 2).first().lowercase()
        val left = "left" in words
        val right = "right" in words
        return when {
            "roundabout" in words || "traffic circle" in words || "rotary" in words -> roundabout(words, left, right)
            "u-turn" in words || "u turn" in words -> if (right) UTURN_RIGHT else UTURN
            "arrive" in words || "destination" in words -> when {
                left -> DESTINATION_LEFT
                right -> DESTINATION_RIGHT
                else -> DESTINATION
            }
            "merge" in words -> MERGE
            "keep" in words || "stay" in words || "fork" in words -> side(words, FORK_LEFT, FORK_RIGHT)
            "ramp" in words || "exit" in words -> side(words, RAMP_LEFT, RAMP_RIGHT)
            "sharp" in words -> side(words, TURN_SHARP_LEFT, TURN_SHARP_RIGHT)
            "slight" in words || "bear" in words -> side(words, TURN_SLIGHT_LEFT, TURN_SLIGHT_RIGHT)
            "turn" in words -> side(words, TURN_LEFT, TURN_RIGHT)
            "head" in words || "start" in words || "depart" in words -> DEPART
            "continue" in words || "straight" in words || "proceed" in words -> STRAIGHT
            else -> null
        }
    }

    /** The left or right variant when the words name a side, otherwise `null` (not guessed). */
    private fun side(words: String, left: ManeuverType, right: ManeuverType): ManeuverType? = when {
        "left" in words -> left
        "right" in words -> right
        else -> null
    }

    /**
     * Calimoto names the exit, not its angle, so the exit number stands in for it on a roundabout
     * driven on the right: 1 right, 2 straight on, 3 left, 4 and up back the way you came. A real
     * roundabout can differ; this is the usual four-arm case.
     */
    private fun roundabout(words: String, left: Boolean, right: Boolean): ManeuverType {
        val exit = EXIT_NUMBER.find(words)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }?.toIntOrNull()
            ?: EXIT_WORD.find(words)?.groupValues?.get(1)?.let { ORDINALS.indexOf(it) + 1 }
        return when {
            exit == 1 -> ROUNDABOUT_RIGHT
            exit == 2 -> ROUNDABOUT_STRAIGHT
            exit == 3 -> ROUNDABOUT_LEFT
            exit != null && exit >= 4 -> ROUNDABOUT_UTURN
            left -> ROUNDABOUT_LEFT
            right -> ROUNDABOUT_RIGHT
            "straight" in words -> ROUNDABOUT_STRAIGHT
            else -> ROUNDABOUT
        }
    }
}
