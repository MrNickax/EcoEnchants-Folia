package com.willfp.ecoenchants.enchant

import kotlin.test.Test
import kotlin.test.assertEquals

class EnchantMenuPagesTest {
    @Test
    fun `an empty list is still one page`() {
        assertEquals(1, EnchantMenuPages.count(0, 28))
    }

    @Test
    fun `a page is only added once the last one is full`() {
        assertEquals(1, EnchantMenuPages.count(28, 28))
        assertEquals(2, EnchantMenuPages.count(29, 28))
    }

    @Test
    fun `a left click turns one page and a right click goes to the end`() {
        assertEquals(2, EnchantMenuPages.target(1, true, 5, false))
        assertEquals(0, EnchantMenuPages.target(1, false, 5, false))
        assertEquals(4, EnchantMenuPages.target(1, true, 5, true))
        assertEquals(0, EnchantMenuPages.target(3, false, 5, true))
    }
}
