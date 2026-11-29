package com.cleanscore.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpressionTest {
    private fun type(input: String): List<String> {
        var t = emptyList<String>()
        input.forEach { c ->
            t = when (c) {
                '+' -> Expression.appendOperator(t, Expression.PLUS)
                '-' -> Expression.appendOperator(t, Expression.MINUS)
                'x' -> Expression.appendOperator(t, Expression.TIMES)
                '<' -> Expression.backspace(t)
                else -> Expression.appendDigit(t, c)
            }
        }
        return t
    }

    @Test fun simpleSum() {
        val t = type("12+8-5")
        assertEquals(15, Expression.evaluate(t))
        assertEquals("12 + 8 - 5 = 15", Expression.preview(t))
        assertEquals("12 + 8 - 5", Expression.serialize(t))
    }

    @Test fun multiplicationBindsTighter() {
        assertEquals(23, Expression.evaluate(type("3+4x5")))
        assertEquals(17, Expression.evaluate(type("2x3+11")))
    }

    @Test fun leadingMinusMakesNegativeNumber() {
        val t = type("-2+5")
        assertEquals(listOf("-2", "+", "5"), t)
        assertEquals(3, Expression.evaluate(t))
    }

    @Test fun trailingOperatorIgnored() {
        assertEquals(20, Expression.evaluate(type("20+")))
        assertEquals("20", Expression.serialize(type("20+")))
    }

    @Test fun operatorReplacesOperator() {
        assertEquals(listOf("5", "-"), type("5+-"))
    }

    @Test fun backspaceAcrossTokens() {
        assertEquals(listOf("12"), type("123<"))
        assertEquals(listOf("12"), type("12+<"))
        assertEquals(emptyList<String>(), type("-5<"))
    }

    @Test fun leadingZeroCollapses() {
        assertEquals(listOf("7"), type("07"))
    }

    @Test fun emptyIsNull() {
        assertNull(Expression.evaluate(emptyList()))
        assertNull(Expression.evaluate(listOf("-")))
    }

    @Test fun roundTripThroughStorage() {
        val stored = Expression.serialize(type("15+20-5"))
        assertEquals(30, Expression.evaluate(Expression.parse(stored)))
    }

    @Test fun quickChips() {
        assertEquals(listOf("5"), Expression.appendQuick(emptyList(), 5))
        assertEquals(listOf("10", "-", "2"), Expression.appendQuick(listOf("10"), -2))
        assertEquals(listOf("10", "+", "3"), Expression.appendQuick(listOf("10", "-"), 3))
    }
}
