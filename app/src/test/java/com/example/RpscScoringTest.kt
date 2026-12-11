package com.example

import org.junit.Assert.assertEquals
import org.junit.Test

class RpscScoringTest {

    private fun calculateScore(correct: Int, incorrect: Int, skipped: Int, total: Int): Triple<Double, Double, Double> {
        val positive = correct * 2.0
        val negative = incorrect * (2.0 / 3.0)
        val net = positive - negative
        val max = total * 2.0
        return Triple(positive, negative, net)
    }

    @Test
    fun testAllCorrect() {
        val (pos, neg, net) = calculateScore(correct = 20, incorrect = 0, skipped = 0, total = 20)
        assertEquals(40.0, pos, 0.001)
        assertEquals(0.0, neg, 0.001)
        assertEquals(40.0, net, 0.001)
    }

    @Test
    fun testAllWrong() {
        val (pos, neg, net) = calculateScore(correct = 0, incorrect = 15, skipped = 0, total = 15)
        assertEquals(0.0, pos, 0.001)
        assertEquals(10.0, neg, 0.001) // 15 * (2/3) = 10.0
        assertEquals(-10.0, net, 0.001)
    }

    @Test
    fun testAllSkipped() {
        val (pos, neg, net) = calculateScore(correct = 0, incorrect = 0, skipped = 10, total = 10)
        assertEquals(0.0, pos, 0.001)
        assertEquals(0.0, neg, 0.001)
        assertEquals(0.0, net, 0.001)
    }

    @Test
    fun testMixedCounts() {
        // 10 right, 3 wrong, 2 skipped (total 15)
        // positive = 20.0, negative = 3 * (2/3) = 2.0 -> net = 18.0
        val (pos1, neg1, net1) = calculateScore(correct = 10, incorrect = 3, skipped = 2, total = 15)
        assertEquals(20.0, pos1, 0.001)
        assertEquals(2.0, neg1, 0.001)
        assertEquals(18.0, net1, 0.001)

        // 10 right, 2 wrong (total 12)
        // positive = 20.0, negative = 2 * (2/3) = 1.3333 -> net = 18.6667
        val (pos2, neg2, net2) = calculateScore(correct = 10, incorrect = 2, skipped = 0, total = 12)
        assertEquals(20.0, pos2, 0.001)
        assertEquals(1.3333, neg2, 0.001)
        assertEquals(18.6667, net2, 0.001)
    }
}
