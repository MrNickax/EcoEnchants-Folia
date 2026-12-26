package com.willfp.ecoenchants.mechanics

import kotlin.test.Test
import kotlin.test.assertEquals

class AnvilCostsTest {
    @Test
    fun `penalty doubles plus one like vanilla`() {
        assertEquals(1, increasedRepairCost(0))
        assertEquals(3, increasedRepairCost(1))
        assertEquals(7, increasedRepairCost(3))
        assertEquals(524287, increasedRepairCost(262143))
    }

    @Test
    fun `penalty stays at the maximum instead of turning negative`() {
        assertEquals(Int.MAX_VALUE, increasedRepairCost(1073741823))
        assertEquals(Int.MAX_VALUE, increasedRepairCost(1073741824))
        assertEquals(Int.MAX_VALUE, increasedRepairCost(Int.MAX_VALUE))
    }

    @Test
    fun `penalty is never negative`() {
        assertEquals(1, increasedRepairCost(-1))
    }

    @Test
    fun `merge cost adds the price to the base cost`() {
        assertEquals(12, mergeCost(7, 5))
        assertEquals(4, mergeCost(-1, 5))
    }

    @Test
    fun `merge cost falls back to the price when both cancel out`() {
        assertEquals(1, mergeCost(-1, 1))
    }

    @Test
    fun `merge cost stays at the maximum instead of turning negative`() {
        assertEquals(Int.MAX_VALUE, mergeCost(Int.MAX_VALUE, 1))
    }
}
