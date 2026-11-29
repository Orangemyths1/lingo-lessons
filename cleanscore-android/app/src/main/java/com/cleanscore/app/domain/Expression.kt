package com.cleanscore.app.domain

/**
 * Tiny calculator used by the inline score keypad. Supports integers with `+`, `-`, `×`
 * (× binds tighter), and a leading unary minus. Tokens are kept as a list so the UI can
 * render "12 + 8 - 5" and the database stores the same readable string.
 */
object Expression {
    const val PLUS = "+"
    const val MINUS = "-"
    const val TIMES = "×"
    private val operators = setOf(PLUS, MINUS, TIMES)
    private const val MAX_DIGITS = 6

    fun isOperator(token: String) = token in operators

    fun appendDigit(tokens: List<String>, digit: Char): List<String> {
        val last = tokens.lastOrNull()
        return when {
            last == null -> listOf(digit.toString())
            last == MINUS && tokens.size == 1 -> listOf("-$digit")
            isOperator(last) -> tokens + digit.toString()
            last.trimStart('-').length >= MAX_DIGITS -> tokens
            last == "0" -> tokens.dropLast(1) + digit.toString()
            last == "-0" -> tokens.dropLast(1) + "-$digit"
            else -> tokens.dropLast(1) + (last + digit)
        }
    }

    fun appendOperator(tokens: List<String>, op: String): List<String> {
        val last = tokens.lastOrNull()
        return when {
            // A leading minus starts a negative number.
            last == null -> if (op == MINUS) listOf("-") else tokens
            tokens == listOf("-") -> tokens
            isOperator(last) -> tokens.dropLast(1) + op
            else -> tokens + op
        }
    }

    fun backspace(tokens: List<String>): List<String> {
        val last = tokens.lastOrNull() ?: return tokens
        return if (isOperator(last) || last.length <= 1 || (last.length == 2 && last.startsWith("-"))) {
            tokens.dropLast(1)
        } else {
            tokens.dropLast(1) + last.dropLast(1)
        }
    }

    /** Appends a signed quick value, e.g. "+ 5" or "- 2"; replaces the value if the entry is empty. */
    fun appendQuick(tokens: List<String>, value: Int): List<String> {
        val complete = complete(tokens)
        if (complete.isEmpty()) return listOf(value.toString())
        return complete + (if (value < 0) MINUS else PLUS) + kotlin.math.abs(value).toString()
    }

    private fun complete(tokens: List<String>): List<String> {
        var t = tokens
        while (t.isNotEmpty() && (isOperator(t.last()) || t.last() == "-")) t = t.dropLast(1)
        return t
    }

    /** Evaluates the tokens, ignoring a dangling trailing operator. Null if empty. */
    fun evaluate(tokens: List<String>): Int? {
        val t = complete(tokens)
        if (t.isEmpty()) return null
        // First pass: multiplication.
        val terms = mutableListOf<Long>()
        val ops = mutableListOf<String>()
        var current = t[0].toLongOrNull() ?: return null
        var i = 1
        while (i < t.size - 1) {
            val op = t[i]
            val num = t[i + 1].toLongOrNull() ?: return null
            if (op == TIMES) {
                current *= num
            } else {
                terms += current
                ops += op
                current = num
            }
            i += 2
        }
        terms += current
        var result = terms[0]
        ops.forEachIndexed { idx, op -> result = if (op == PLUS) result + terms[idx + 1] else result - terms[idx + 1] }
        return result.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt()
    }

    fun format(tokens: List<String>): String = tokens.joinToString(" ")

    /** Readable string stored in [com.cleanscore.app.data.ScoreEvent.expression]. */
    fun serialize(tokens: List<String>): String = format(complete(tokens))

    fun parse(expression: String?): List<String> =
        expression?.trim()?.split(" ")?.filter { it.isNotBlank() } ?: emptyList()

    /** e.g. "12 + 8 - 5 = 15" (only shows "= x" when there is an operator). */
    fun preview(tokens: List<String>): String {
        if (tokens.isEmpty()) return ""
        val value = evaluate(tokens)
        val hasOp = complete(tokens).any { isOperator(it) }
        return if (hasOp && value != null) "${format(tokens)} = $value" else format(tokens)
    }
}
