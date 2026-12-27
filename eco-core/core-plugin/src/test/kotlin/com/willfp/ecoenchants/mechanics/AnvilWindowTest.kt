package com.willfp.ecoenchants.mechanics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnvilWindowTest {
    private val anvil = assertNotNull(AnvilWindow.opened(AnvilWindow.ANVIL, WINDOW) { displayedCost(it, true, 39) })

    @Test
    fun `only an anvil is watched`() {
        assertNull(AnvilWindow.opened(AnvilWindow.ANVIL + 1, WINDOW) { it })
    }

    @Test
    fun `no price the client calls too expensive is sent`() {
        assertEquals(39, anvil.sent(WINDOW, 0, 40))
        assertEquals(39, anvil.sent(WINDOW, 0, Int.MAX_VALUE))
        assertEquals(6, anvil.sent(WINDOW, 0, 6))
        assertEquals(-1, anvil.sent(WINDOW, 0, -1))
    }

    @Test
    fun `other windows and properties pass untouched`() {
        assertEquals(400, anvil.sent(WINDOW + 1, 0, 400))
        assertEquals(400, anvil.sent(WINDOW, 1, 400))
        assertNull(anvil.price)
    }

    @Test
    fun `an input is followed by the last price`() {
        anvil.sent(WINDOW, 0, 1033)
        anvil.sent(WINDOW, 0, 6)

        assertTrue(anvil.repriced(WINDOW, 0))
        assertTrue(anvil.repriced(WINDOW, 1))
        assertFalse(anvil.repriced(WINDOW, 2))
        assertFalse(anvil.repriced(WINDOW + 1, 0))
        assertEquals(6, anvil.price)
    }

    private companion object {
        const val WINDOW = 7
    }
}
