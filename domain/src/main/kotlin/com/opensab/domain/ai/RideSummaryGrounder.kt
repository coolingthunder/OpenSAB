package com.opensab.domain.ai

import kotlin.math.abs

internal object RideSummaryGrounder {
    private val flat = Regex("""\b(sin\s+desnivel|terreno\s+llano|flat|no\s+elevation)\b""")
    private val mountains = Regex("""\b(monta[ñn]as?|puertos?|mountains?|mountainous|alpine|alpino|alpina)\b""")
    private val quantity = Regex(
        """(?<![\p{L}\d])([+-]?\d+(?:[.,]\d+)?)\s*""" +
            """(?:(h|hours?|horas?)\s*(\d+)\s*min(?:utes?|utos?)?\b|""" +
            """(km\s*/\s*h|mph|km|mi|m|min(?:utes?|utos?)?|h|hours?|horas?|grados?|degrees?|""" +
            """curvas?|curves?|paradas?|stops?)\b|(°))""",
    )

    private class Label(words: String) {
        private val before = Regex("""\b($words)(?:\s+(?:de|of|máxima|max))?[\s:=]*$""")
        private val after = Regex("""^\s*(?:(?:de|of)\s+)?($words)\b""")

        fun matches(prefix: String, suffix: String) =
            before.containsMatchIn(prefix) || after.containsMatchIn(suffix)
    }

    private val altitude = Label("altitud|altitude|altura|cota|elevation(?!\\s+(gain|loss))|elevación")
    private val gain = Label("desnivel|ascenso|subida|ganancia|climb|ascent|gain|elevation gain")
    private val loss = Label("descenso|bajada|descent|loss|elevation loss")
    private val speed = Label("speed|velocidad|velocidad media|velocidad máxima")
    private val average = Label("media|promedio|average|average speed|avg")
    private val peak = Label("máxima|maxima|max|peak|maximum|max speed|maximum speed")
    private val left = Label("izquierda|left")
    private val right = Label("derecha|right")

    fun accepts(suggestion: RideSummarySuggestion, input: RideAiInput): Boolean =
        listOf(suggestion.title, suggestion.note).all { field ->
            val text = field.lowercase().replace('\u00a0', ' ')
            val climb = input.climbMeters ?: 0
            when {
                climb >= 40 && flat.containsMatchIn(text) -> false
                climb < 40 && (input.maxAltitudeMeters ?: 0) < 300 && mountains.containsMatchIn(text) -> false
                else -> quantity.findAll(text).all { input.supports(text, it) }
            }
        }

    private fun RideAiInput.supports(text: String, match: MatchResult): Boolean {
        val (number, hours, minutes, label, symbol) = match.destructured
        val value = number.replace(',', '.').toDoubleOrNull() ?: return false
        if (hours.isNotEmpty()) {
            return abs(value * 60 + minutes.toDouble() - movingMinutes) <= 1
        }
        val unit = (label + symbol).filterNot { it.isWhitespace() }
        val prefix = text.substring(0, match.range.first)
        val suffix = text.substring(match.range.last + 1)
        fun Label.applies() = matches(prefix, suffix)
        fun near(expected: Number?, minimum: Double = 0.5): Boolean {
            val actual = expected?.toDouble() ?: return false
            return abs(value - actual) <= maxOf(minimum, abs(actual) * 0.05)
        }

        return when {
            unit == "km" || unit == "mi" ->
                unit == distanceUnitLabel && near(distanceValue) &&
                    !speed.applies() && !altitude.applies() && !gain.applies() && !loss.applies()
            unit == "km/h" || unit == "mph" -> unit == speedUnitLabel && when {
                average.applies() -> near(averageSpeedValue, 3.0)
                peak.applies() -> near(maxSpeedValue, 3.0)
                else -> near(averageSpeedValue, 3.0) || near(maxSpeedValue, 3.0)
            }
            unit == "m" -> when {
                altitude.applies() -> near(maxAltitudeMeters)
                loss.applies() -> near(descentMeters)
                gain.applies() -> near(climbMeters)
                else -> near(climbMeters) || near(descentMeters) || near(maxAltitudeMeters)
            }
            unit.startsWith("min") -> abs(value - movingMinutes) <= 1
            unit.startsWith("h") -> abs(value * 60 - movingMinutes) <= 3
            unit.startsWith("curv") -> value == curveCount.toDouble()
            unit.startsWith("stop") || unit.startsWith("parada") -> value == stopCount.toDouble()
            left.applies() -> near(maxLeanLeftDegrees)
            right.applies() -> near(maxLeanRightDegrees)
            else -> near(maxLeanLeftDegrees) || near(maxLeanRightDegrees)
        }
    }
}
