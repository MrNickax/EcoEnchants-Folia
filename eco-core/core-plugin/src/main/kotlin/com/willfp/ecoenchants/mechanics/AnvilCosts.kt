package com.willfp.ecoenchants.mechanics

/**
 * The prior-work penalty an anvil result carries, by vanilla's rule: double plus one, capped.
 *
 * The cap is not cosmetic. The penalty doubles on every merge, so an item merged about 31 times
 * reaches [Int.MAX_VALUE], and one more merge used to wrap around to -1. The game only encodes
 * non-negative penalties: with -1 the client fails to hash the result when it is clicked and never
 * sends the click. The player sees the item taken with its new enchantment while the server still
 * holds both inputs, and gets them back untouched on closing the anvil.
 */
internal fun increasedRepairCost(repairCost: Int): Int =
    (repairCost.coerceAtLeast(0) * 2L + 1L).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

/**
 * The level cost of a merge: vanilla's [baseCost] plus the [price] of what was merged, capped so
 * that an item at the penalty limit does not wrap around to a negative cost and lose its preview.
 *
 * Vanilla reports a base of -1 when it would refuse the merge itself; if that cancels the price
 * out, the price alone is charged.
 */
internal fun mergeCost(baseCost: Int, price: Int): Int {
    val total = baseCost.toLong() + price
    return if (total == 0L) price else total.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}
