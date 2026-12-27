package com.willfp.ecoenchants.mechanics

/**
 * The anvil one client has open, as its packets tell it, and the last price it was sent.
 *
 * The client prices the work itself every time an input changes, earlier works included, and writes
 * "Too Expensive!" from forty levels on. The server's price replaces its own only when a packet carries
 * it. So two things keep the text away: every price is held by [cap] as it leaves, and an input sent on
 * its own, which makes the client price again, is followed by the price once more.
 *
 * Knows no packet type, so its rules are tested without a server.
 */
internal class AnvilWindow private constructor(
    private val id: Int,
    private val cap: (Int) -> Int
) {
    /**
     * The last price sent, null before the first.
     */
    @Volatile
    var price: Int? = null
        private set

    /**
     * The value to send for a [property] of [window], remembered when it is this anvil's price.
     */
    fun sent(window: Int, property: Int, value: Int): Int {
        if (window != id || property != PRICE) {
            return value
        }

        return cap(value).also { price = it }
    }

    /**
     * Whether an item sent to [slot] of [window] makes the client price the work again.
     */
    fun repriced(window: Int, slot: Int): Boolean = window == id && slot in INPUTS

    companion object {
        /**
         * The anvil in the client's menu registry, the number an opening window carries.
         */
        const val ANVIL = 8

        private const val PRICE = 0

        private val INPUTS = 0..1

        /**
         * The window a client opens, or null when its [type] is not an anvil.
         */
        fun opened(type: Int, id: Int, cap: (Int) -> Int): AnvilWindow? =
            if (type == ANVIL) AnvilWindow(id, cap) else null
    }
}
