package com.galaxyrio.gracelauncher.data

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.math.pow

/**
 * A small arithmetic evaluator for search, so typing an expression like
 * "2 + 2" or "(12.5 * 3) - 4" shows its result as a search row.
 *
 * This is a hand-written tokenizer and recursive-descent parser, not a
 * script engine: the only things it can do are the arithmetic below, so a
 * query can never run code. Anything that is not a complete, valid
 * expression returns null and search behaves as if it was never typed.
 *
 * Arithmetic is BigDecimal, so basic results stay exact: 0.1 + 0.2 - 0.3
 * is 0, and 1000000000000 + 1 keeps its final digit. Only division that
 * does not terminate and non-integer powers are rounded, and those results
 * are shown to 12 significant digits.
 *
 * Supported: + - * / % (modulo) ^ (power), parentheses, unary minus,
 * decimals, scientific notation (1e3), and the × ÷ − symbols keyboards
 * offer as alternatives.
 */
object Calculator {

    /** Returns the formatted result, or null when [input] is not an arithmetic expression. */
    fun evaluate(input: String): String? {
        val normalized = input.trim()
            .replace('×', '*').replace('x', '*').replace('X', '*')
            .replace('÷', '/').replace('−', '-')
        // The parser recurses per parenthesis, unary minus and power, so
        // a pasted 10,000-deep nesting would overflow the stack on the
        // main thread. A real typed expression is far shorter than this.
        if (normalized.length > 200) return null
        // Only arithmetic characters, at least one digit and one operator,
        // and not just a bare number (typing "2048" is a search, not a sum).
        if (normalized.isEmpty() || !normalized.all { it in "0123456789.eE+-*/%^() " }) return null
        if (!normalized.any { it.isDigit() }) return null
        if (!normalized.any { it in "+-*/%^" }) return null
        if (normalized.all { it.isDigit() || it == '.' || it == ' ' }) return null
        // A hyphen or slash with no space on either side and no other
        // operator is a phone number or a date, not a sum: "555-1234",
        // "2026-12-01" and "12/25" must keep searching instead of showing
        // a bogus result in first place. "2 - 3", "10/2*3" and "(2-3)"
        // still calculate. A decimal point or an exponent rules a phone
        // number or date out, so "5.5/2" and "5.5-2" calculate too.
        val chars = normalized.toList()
        val hasOtherOperator = normalized.any { it in "+*%^()" }
        if (!hasOtherOperator) {
            val hasBareMinusOrSlash = chars.indices.any { i -> chars[i] == '-' || chars[i] == '/' }
            val hasSpacedMinusOrSlash = chars.indices.any { i ->
                (chars[i] == '-' || chars[i] == '/') &&
                    ((i > 0 && chars[i - 1] == ' ') || (i + 1 < chars.size && chars[i + 1] == ' '))
            }
            val looksLikePhoneOrDate = normalized.none { it == '.' || it == 'e' || it == 'E' }
            if (hasBareMinusOrSlash && !hasSpacedMinusOrSlash && looksLikePhoneOrDate) return null
        }
        val tokens = runCatching { tokenize(normalized) }.getOrNull() ?: return null
        val parsed = runCatching { Parser(tokens).parse() }.getOrNull() ?: return null
        return format(parsed.value, parsed.inexact)
    }

    private fun format(value: BigDecimal, inexact: Boolean): String {
        if (value.compareTo(BigDecimal.ZERO) == 0) return "0"
        // Exact results are shown in full, so 1000000000000 + 1 keeps its
        // final digit. Results from a rounded division or a non-integer
        // power are inexact, so they are shown to 12 significant digits:
        // 1/3 is 0.333333333333, and a tiny result still shows instead of 0.
        // BigDecimal rendering is locale-independent, so a comma-decimal
        // locale still shows 0.3, not 0,3.
        val shown = if (inexact) value.stripTrailingZeros().round(MathContext(12)) else value.stripTrailingZeros()
        return shown.stripTrailingZeros().toPlainString()
    }

    private data class Parsed(val value: BigDecimal, val inexact: Boolean)

    private sealed interface Token {
        data class Number(val value: BigDecimal) : Token
        data class Op(val char: Char) : Token
    }

    private fun tokenize(input: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var index = 0
        while (index < input.length) {
            val char = input[index]
            when {
                char == ' ' -> index++
                char.isDigit() || char == '.' -> {
                    var end = index
                    var dots = 0
                    while (end < input.length && (input[end].isDigit() || input[end] == '.')) {
                        if (input[end] == '.') dots++
                        end++
                    }
                    if (dots > 1) error("bad number")
                    // Scientific notation: 1e3, 2.5E-4. A bare "1e" or "1e+"
                    // is not a number. A literal exponent beyond ±10000 is
                    // rejected outright: 1e100000000 would expand into a
                    // ~100M-character string when rendered.
                    if (end < input.length && (input[end] == 'e' || input[end] == 'E')) {
                        var expEnd = end + 1
                        if (expEnd < input.length && (input[expEnd] == '+' || input[expEnd] == '-')) expEnd++
                        if (expEnd < input.length && input[expEnd].isDigit()) {
                            val expStart = expEnd
                            while (expEnd < input.length && input[expEnd].isDigit()) expEnd++
                            val expValue = input.substring(expStart, expEnd).toIntOrNull() ?: Int.MAX_VALUE
                            if (expValue > 10000) error("exponent too large")
                            end = expEnd
                        } else error("bad exponent")
                    }
                    tokens.add(Token.Number(BigDecimal(input.substring(index, end))))
                    index = end
                }
                char in "+-*/%^()" -> {
                    tokens.add(Token.Op(char))
                    index++
                }
                else -> error("unexpected character")
            }
        }
        return tokens
    }

    /** Precedence, lowest first: + - , then * / % , then unary minus, then ^ (right-associative). */
    private class Parser(private val tokens: List<Token>) {
        private var position = 0
        // Set when an operation had to round: a non-terminating division
        // or a non-integer power. Exact results are shown in full.
        private var inexact = false

        fun parse(): Parsed {
            val value = expression()
            if (position != tokens.size) error("trailing input")
            return Parsed(value, inexact)
        }

        private fun expression(): BigDecimal {
            var value = term()
            while (true) {
                when (peek()) {
                    '+' -> { consume(); value += term() }
                    '-' -> { consume(); value -= term() }
                    else -> return value
                }
            }
        }

        private fun term(): BigDecimal {
            var value = unary()
            while (true) {
                when (peek()) {
                    '*' -> { consume(); value *= unary() }
                    '/' -> { consume(); value = divide(value, unary()) }
                    '%' -> { consume(); value = remainder(value, unary()) }
                    else -> return value
                }
            }
        }

        private fun divide(numerator: BigDecimal, denominator: BigDecimal): BigDecimal {
            if (denominator.compareTo(BigDecimal.ZERO) == 0) error("division by zero")
            return try {
                numerator.divide(denominator)
            } catch (_: ArithmeticException) {
                inexact = true
                numerator.divide(denominator, MathContext.DECIMAL128)
            }
        }

        private fun remainder(numerator: BigDecimal, denominator: BigDecimal): BigDecimal {
            if (denominator.compareTo(BigDecimal.ZERO) == 0) error("division by zero")
            return numerator.remainder(denominator)
        }

        private fun factor(): BigDecimal {
            val base = primary()
            // Power binds tighter than unary minus, as in standard math:
            // -2^2 is -(2^2) = -4, while (-2)^2 is 4.
            return if (peek() == '^') {
                consume()
                // Right-associative: 2^3^2 is 2^(3^2).
                power(base, unary())
            } else base
        }

        private fun power(base: BigDecimal, exponent: BigDecimal): BigDecimal {
            val intExponent = runCatching { exponent.toBigIntegerExact() }.getOrNull()
            if (intExponent != null) {
                // Integer exponents stay exact. A negative exponent divides
                // by the positive power, so 3^-1 is marked inexact exactly
                // when its decimal does not terminate.
                if (intExponent.abs() > BigInteger.valueOf(1000)) error("exponent too large")
                if (intExponent.signum() < 0) {
                    if (base.compareTo(BigDecimal.ZERO) == 0) error("zero to a negative power")
                    val positive = checkedPow(base, intExponent.negate().intValueExact())
                    return divide(BigDecimal.ONE, positive)
                }
                return checkedPow(base, intExponent.intValueExact())
            }
            // A non-integer exponent has no exact decimal form, so it falls
            // back to double math and is marked inexact.
            inexact = true
            val result = base.toDouble().pow(exponent.toDouble())
            if (!result.isFinite()) error("power out of range")
            return BigDecimal.valueOf(result)
        }

        // Exact power with a size estimate up front, so a pasted 500-digit
        // number ^ 1000 does not build a ~500k-digit intermediate on the
        // main thread before being rejected. The estimate takes the larger
        // of the significand length and the integer-part length, so neither
        // a long fraction (1.999...9) nor trailing zeros (100) slips past
        // it; the post-check stays as a backstop.
        private fun checkedPow(base: BigDecimal, exponent: Int): BigDecimal {
            val stripped = base.stripTrailingZeros()
            val baseDigits = maxOf(stripped.precision(), stripped.precision() - stripped.scale())
            if (baseDigits * exponent > 2000) error("result too large")
            val result = base.pow(exponent)
            if (result.precision() > 2000) error("result too large")
            return result
        }

        private fun unary(): BigDecimal {
            return when (peek()) {
                '-' -> { consume(); -unary() }
                '+' -> { consume(); unary() }
                else -> factor()
            }
        }

        private fun primary(): BigDecimal {
            return when (val token = next()) {
                is Token.Number -> token.value
                Token.Op('(') -> {
                    val value = expression()
                    if (next() != Token.Op(')')) error("missing closing parenthesis")
                    value
                }
                else -> error("expected number")
            }
        }

        private fun peek(): Char? = (tokens.getOrNull(position) as? Token.Op)?.char
        private fun next(): Token? = tokens.getOrNull(position++)
        private fun consume() { position++ }
    }
}
