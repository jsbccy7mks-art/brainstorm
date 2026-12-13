package com.brainstorm.tv

import com.brainstorm.engine.AgeBand
import com.brainstorm.engine.Challenge
import com.brainstorm.engine.Challenges
import com.brainstorm.tv.audio.Lines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LinesTest {
    private val lines = Lines()

    @Test
    fun thePresenterNeverReadsOutTheNumberBeingGuessed() {
        val jars = Challenges.all().filter { it.challenge == Challenge.CLOSEST }
        assertTrue(jars.isNotEmpty())
        for (jar in jars) assertEquals(jar.text, lines.question(jar, listOf(0), guessing = true))
    }

    @Test
    fun choicesAreReadInTheOrderShownAndPicturesAreNot() {
        val sum = Challenges.all().first { it.challenge == Challenge.NUMBERS && it.band == AgeBand.TINY }
        val order = listOf(2, 0, 3, 1)
        assertEquals(
            sum.text + " " + order.joinToString(". ") { sum.options[it] } + ".",
            lines.question(sum, order, guessing = false),
        )
        val pattern = Challenges.all().first { it.challenge == Challenge.PATTERN }
        assertEquals(pattern.text, lines.question(pattern, listOf(0, 1, 2, 3), guessing = false))
    }
}
