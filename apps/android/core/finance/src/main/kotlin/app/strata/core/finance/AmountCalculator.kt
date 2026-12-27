package app.strata.core.finance

import kotlin.math.floor

/**
 * Pure-Kotlin 1:1 port of `@strata/finance-core` `calculator.ts`.
 * All money values are integer minor units (`Long`).
 */
object AmountCalculator {
    private val ALLOWED_CHARS_REGEX = Regex("^[0-9+\\-*/().]+$")

    /**
     * Evaluates a positive arithmetic expression into integer minor units (`> 0`), or `null` if invalid.
     */
    fun evaluateAmountExpression(rawInput: String): Long? {
        val result = evaluateExpressionNumber(rawInput) ?: return null
        if (result <= 0.0) return null
        val minor = jsRound(result * 100.0)
        return if (minor > 0L) minor else null
    }

    /**
     * Evaluates a signed arithmetic expression (supports `0` and negative values) into minor units.
     */
    fun evaluateSignedAmountExpression(rawInput: String): Long? {
        val result = evaluateExpressionNumber(rawInput) ?: return null
        val minor = jsRound(result * 100.0)
        return if (minor == 0L) 0L else minor
    }

    private fun evaluateExpressionNumber(rawInput: String): Double? {
        var expr = rawInput.trim()
        if (expr.isEmpty()) return null
        if (expr.startsWith("=")) {
            expr = expr.substring(1).trim()
        }
        if (expr.isEmpty()) return null

        val normalized = expr.replace(',', '.').replace(Regex("\\s+"), "")
        if (!ALLOWED_CHARS_REGEX.matches(normalized)) return null

        val parser = ExpressionParser(normalized)
        val result = parser.parseExpression()
        if (result == null || !parser.isAtEnd() || !result.isFinite()) return null
        return result
    }

    private class ExpressionParser(private val input: String) {
        private var pos = 0

        fun isAtEnd(): Boolean = pos == input.length

        private fun peek(): Char? = if (pos < input.length) input[pos] else null

        private fun consume(): Char? = if (pos < input.length) input[pos++] else null

        fun parseExpression(): Double? {
            var left = parseTerm() ?: return null
            while (peek() == '+' || peek() == '-') {
                val op = consume()
                val right = parseTerm() ?: return null
                left = if (op == '+') left + right else left - right
                if (!left.isFinite()) return null
            }
            return left
        }

        private fun parseTerm(): Double? {
            var left = parseFactor() ?: return null
            while (peek() == '*' || peek() == '/') {
                val op = consume()
                val right = parseFactor() ?: return null
                if (op == '/') {
                    if (right == 0.0) return null
                    left /= right
                } else {
                    left *= right
                }
                if (!left.isFinite()) return null
            }
            return left
        }

        private fun parseFactor(): Double? = when (val ch = peek()) {
            '+', '-' -> {
                consume()
                parseFactor()?.let { if (ch == '-') -it else it }
            }
            '(' -> {
                consume()
                val inner = parseExpression()
                if (inner != null && consume() == ')') inner else null
            }
            else -> parseNumber()
        }

        private fun parseNumber(): Double? {
            val start = pos
            var dotCount = 0
            while (pos < input.length) {
                val ch = input[pos]
                if (ch in '0'..'9') {
                    pos++
                } else if (ch == '.') {
                    dotCount++
                    if (dotCount > 1) return null
                    pos++
                } else {
                    break
                }
            }
            if (pos == start) return null
            val slice = input.substring(start, pos)
            if (slice == ".") return null
            val value = slice.toDoubleOrNull() ?: return null
            return if (value.isFinite()) value else null
        }
    }
}

internal fun jsRound(value: Double): Long = floor(value + 0.5).toLong().let { if (it == 0L) 0L else it }
