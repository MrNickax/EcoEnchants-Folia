package com.willfp.ecoenchants.enchant

/**
 * The paging of the enchantments menu, zero-based.
 */
internal object EnchantMenuPages {
    /**
     * How many pages [total] cards take, never fewer than one.
     */
    fun count(total: Int, perPage: Int): Int =
        maxOf(1, (total + perPage - 1) / perPage)

    /**
     * The page an arrow leads to: the one beside [page], or, when [jump] (a right click), the
     * first or the last one.
     */
    fun target(page: Int, forward: Boolean, pages: Int, jump: Boolean): Int = when {
        jump -> if (forward) pages - 1 else 0
        forward -> page + 1
        else -> page - 1
    }.coerceIn(0, pages - 1)
}
