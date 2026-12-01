package com.merennevers.budget.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenAmountParserTest {

    @Test
    fun `parses digits with decimal comma`() {
        assertEquals(1250L, SpokenAmountParser.parseCents("12,50"))
        assertEquals(1250L, SpokenAmountParser.parseCents("12.50"))
        assertEquals(1250L, SpokenAmountParser.parseCents("12,5"))
    }

    @Test
    fun `parses plain digits as euros`() {
        assertEquals(10000L, SpokenAmountParser.parseCents("100"))
        assertEquals(500L, SpokenAmountParser.parseCents("5"))
    }

    @Test
    fun `parses spoken euros and cents`() {
        assertEquals(1250L, SpokenAmountParser.parseCents("12 euros 50"))
        assertEquals(1250L, SpokenAmountParser.parseCents("douze euros cinquante"))
        assertEquals(599L, SpokenAmountParser.parseCents("5 euros 99 centimes"))
        assertEquals(99L, SpokenAmountParser.parseCents("99 centimes"))
    }

    @Test
    fun `parses french number words`() {
        assertEquals(2000L, SpokenAmountParser.parseCents("vingt euros"))
        assertEquals(3500L, SpokenAmountParser.parseCents("trente-cinq"))
        assertEquals(9000L, SpokenAmountParser.parseCents("quatre-vingt-dix euros"))
        assertEquals(8000L, SpokenAmountParser.parseCents("quatre vingts"))
        assertEquals(10000L, SpokenAmountParser.parseCents("cent euros"))
        assertEquals(1250L, SpokenAmountParser.parseCents("12 € 50"))
    }

    @Test
    fun `rejects garbage`() {
        assertNull(SpokenAmountParser.parseCents(""))
        assertNull(SpokenAmountParser.parseCents("abc"))
        assertNull(SpokenAmountParser.parseCents("12 euros 150 centimes"))
    }

    @Test
    fun `phraseToLong handles compounds`() {
        assertEquals(90L, SpokenAmountParser.phraseToLong("quatre-vingt-dix"))
        assertEquals(80L, SpokenAmountParser.phraseToLong("quatre-vingts"))
        assertEquals(35L, SpokenAmountParser.phraseToLong("trente-cinq"))
        assertEquals(17L, SpokenAmountParser.phraseToLong("dix-sept"))
        assertEquals(200L, SpokenAmountParser.phraseToLong("deux cents"))
        assertNull(SpokenAmountParser.phraseToLong("patate"))
    }
}
