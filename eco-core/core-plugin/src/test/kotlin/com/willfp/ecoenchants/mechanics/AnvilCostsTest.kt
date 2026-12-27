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

    @Test
    fun `displayed cost never passes the maximum when clamped`() {
        assertEquals(39, displayedCost(4095, true, 39))
        assertEquals(39, displayedCost(40, true, 39))
        assertEquals(12, displayedCost(12, true, 39))
        assertEquals(-1, displayedCost(-1, true, 39))
    }

    @Test
    fun `displayed cost never reaches what the client calls too expensive, whatever the maximum`() {
        assertEquals(39, displayedCost(4095, true, 60))
        assertEquals(20, displayedCost(4095, true, 20))
    }

    @Test
    fun `displayed cost is vanilla's without a clamp or a maximum`() {
        assertEquals(4095, displayedCost(4095, false, 39))
        assertEquals(4095, displayedCost(4095, true, -1))
    }

    @Test
    fun `capping the base cost first does not change what a merge is charged`() {
        for (base in listOf(-1, 0, 5, 38, 39, 40, 4095, Int.MAX_VALUE)) {
            for (price in listOf(0, 1, 7, 60)) {
                assertEquals(
                    mergeCost(base, price).coerceAtMost(39),
                    mergeCost(displayedCost(base, true, 39), price).coerceAtMost(39)
                )
            }
        }
    }
}
