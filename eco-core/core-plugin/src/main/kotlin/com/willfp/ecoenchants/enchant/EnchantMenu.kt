package com.willfp.ecoenchants.enchant

import com.willfp.eco.core.fast.fast
import com.willfp.eco.core.items.Items
import com.willfp.eco.core.items.builder.ItemStackBuilder
import com.willfp.ecoenchants.display.getFormattedName
import com.willfp.ecoenchants.plugin
import com.willfp.ecoenchants.target.EnchantmentTargets.applicableEnchantments
import org.bukkit.Bukkit
import org.bukkit.ChatColor
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.Sound
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemStack
import java.text.Collator
import java.util.Locale

/**
 * The enchantments menu, two windows: the first asks for an item, clicked in the player's own
 * inventory or dropped from the cursor on the empty slot, and the second lists every enchantment
 * that item can still take.
 *
 * The item never leaves the player's inventory. Every click and drag is cancelled while either
 * window is open and the menu only keeps a copy, so closing it, dying or disconnecting has nothing
 * to give back.
 *
 * Everything runs on the player's own scheduler, so it is safe on Folia.
 */
object EnchantMenu : Listener {
    private const val ROWS = 6

    private const val INFO_SLOT = 13
    private const val ITEM_SLOT = 22
    private const val CENTRE_SLOT = 22
    private const val BACK_SLOT = 48
    private const val CLOSE_SLOT = 49
    private const val NEXT_SLOT = 50

    /** The frame's interior, four rows of seven. */
    private val CARD_SLOTS = (1..4).flatMap { row -> (1..7).map { column -> row * 9 + column } }

    /** How long the copy of the chosen item rests in its slot before the list opens. */
    private const val PLACE_TICKS = 10L

    private const val REVEAL_DELAY_TICKS = 2L
    private const val REVEAL_PERIOD_TICKS = 1L

    private val nameOrder = Collator.getInstance(Locale.of("es"))

    private abstract class Window : InventoryHolder {
        lateinit var content: Inventory

        override fun getInventory(): Inventory = content
    }

    private class SelectWindow : Window() {
        var chosen = false
    }

    private class ListWindow(
        val cards: List<EcoEnchant>,
        val page: Int
    ) : Window() {
        val pages = EnchantMenuPages.count(cards.size, CARD_SLOTS.size)
        val onPage = cards.drop(page * CARD_SLOTS.size).take(CARD_SLOTS.size)
    }

    /**
     * Open the item selection for a [player].
     */
    fun open(player: Player) {
        val window = SelectWindow()
        val inventory = window.create("select.title")

        inventory.setItem(ITEM_SLOT, null)
        inventory.setItem(INFO_SLOT, icon("select.info"))
        inventory.setItem(CLOSE_SLOT, icon("close"))

        player.openInventory(inventory)
    }

    /**
     * Open one page of the list. Only the first opening is [animated]: turning a page shows
     * every card at once.
     */
    private fun openList(player: Player, cards: List<EcoEnchant>, page: Int, animated: Boolean) {
        val window = ListWindow(cards, page)
        val inventory = window.create("list.title") {
            it.replace("%page%", (window.page + 1).toString())
                .replace("%max_page%", window.pages.toString())
        }

        CARD_SLOTS.forEach { inventory.setItem(it, null) }

        if (cards.isEmpty()) {
            inventory.setItem(CENTRE_SLOT, icon("list.nothing"))
        }

        inventory.setItem(BACK_SLOT, icon(if (page == 0) "back" else "previous-page"))
        inventory.setItem(CLOSE_SLOT, icon("close"))
        if (page + 1 < window.pages) {
            inventory.setItem(NEXT_SLOT, icon("next-page"))
        }

        if (!animated) {
            window.onPage.indices.forEach { window.drawCard(player, it) }
        }

        player.openInventory(inventory)

        if (animated) {
            reveal(player, window)
        }
    }

    /**
     * Play the enchanting table's sound and glyphs, then show the cards one by one.
     */
    private fun reveal(player: Player, window: ListWindow) {
        player.play(Sound.BLOCK_ENCHANTMENT_TABLE_USE)
        player.spawnParticle(Particle.ENCHANT, player.location.add(0.0, 1.2, 0.0), 60, 0.6, 0.6, 0.6, 1.0)

        var shown = 0
        player.scheduler.runAtFixedRate(plugin, { task ->
            if (shown >= window.onPage.size || !player.isViewing(window)) {
                task.cancel()
                return@runAtFixedRate
            }

            window.drawCard(player, shown)
            if (shown % 2 == 0) {
                player.play(Sound.ITEM_BOOK_PAGE_TURN)
            }
            shown++
        }, null, REVEAL_DELAY_TICKS, REVEAL_PERIOD_TICKS)
    }

    private fun ListWindow.drawCard(player: Player, index: Int) {
        content.setItem(CARD_SLOTS[index], onPage[index].getInformationItem(player))
    }

    /**
     * Every enchantment an [item] can still take, by name. A plain book takes them all.
     */
    private fun cardsFor(player: Player, item: ItemStack): List<EcoEnchant> {
        val canSeeHidden = player.hasPermission("ecoenchants.seehidden")

        val candidates = if (item.type == Material.BOOK) {
            EcoEnchants.values()
        } else {
            val carried = item.fast().getEnchants(true).keys
            item.applicableEnchantments.filterNot { it.enchantment in carried }
        }

        @Suppress("DEPRECATION")
        return candidates
            .filter { !it.isHiddenFromGui || canSeeHidden }
            .sortedWith(compareBy(nameOrder) { ChatColor.stripColor(it.getFormattedName(0)).orEmpty() })
    }

    private fun choose(player: Player, window: SelectWindow, item: ItemStack?) {
        if (window.chosen || item == null || item.type.isAir) {
            return
        }

        window.chosen = true
        val copy = item.asOne()
        window.content.setItem(ITEM_SLOT, copy)
        player.play(Sound.ENTITY_ITEM_FRAME_ADD_ITEM)

        player.scheduler.runDelayed(plugin, {
            if (player.isViewing(window)) {
                openList(player, cardsFor(player, copy), 0, animated = true)
            }
        }, null, PLACE_TICKS)
    }

    @EventHandler(priority = EventPriority.LOW)
    fun onClick(event: InventoryClickEvent) {
        val window = event.view.topInventory.getHolder(false) as? Window ?: return
        val player = event.whoClicked as? Player ?: return

        // Cancelled whatever the click was, so nothing ever enters or leaves the menu
        event.isCancelled = true

        if (event.rawSlot == CLOSE_SLOT) {
            player.play(Sound.BLOCK_LEVER_CLICK)
            player.later(window) { player.closeInventory() }
            return
        }

        when (window) {
            is SelectWindow -> {
                val clicked = event.clickedInventory ?: return
                if (clicked != event.view.topInventory) {
                    choose(player, window, clicked.getItem(event.slot))
                } else if (event.rawSlot == ITEM_SLOT) {
                    choose(player, window, event.view.cursor)
                }
            }

            is ListWindow -> onListClick(player, window, event)
        }
    }

    private fun onListClick(player: Player, window: ListWindow, event: InventoryClickEvent) {
        val forward = when (event.rawSlot) {
            BACK_SLOT -> false
            NEXT_SLOT -> true
            else -> return
        }

        if (forward && window.page + 1 >= window.pages) {
            return
        }

        player.play(Sound.BLOCK_LEVER_CLICK)

        if (!forward && window.page == 0) {
            player.later(window) { open(player) }
            return
        }

        val target = EnchantMenuPages.target(window.page, forward, window.pages, event.isRightClick)
        player.later(window) { openList(player, window.cards, target, animated = false) }
    }

    @EventHandler(priority = EventPriority.LOW)
    fun onDrag(event: InventoryDragEvent) {
        val window = event.view.topInventory.getHolder(false) as? Window ?: return
        val player = event.whoClicked as? Player ?: return

        event.isCancelled = true

        if (window is SelectWindow && ITEM_SLOT in event.rawSlots) {
            choose(player, window, event.oldCursor)
        }
    }

    /**
     * Run an [action] once the click is over, as a window cannot be swapped from inside its own
     * click event. Skipped if the player is no longer looking at [window].
     */
    private fun Player.later(window: Window, action: () -> Unit) {
        this.scheduler.run(plugin, {
            if (this.isViewing(window)) {
                action()
            }
        }, null)
    }

    private fun Player.isViewing(window: Window): Boolean =
        this.openInventory.topInventory.getHolder(false) === window

    private fun Player.play(sound: Sound) =
        this.playSound(this, sound, 1f, 1f)

    @Suppress("DEPRECATION")
    private fun Window.create(titleKey: String, title: (String) -> String = { it }): Inventory {
        content = Bukkit.createInventory(
            this,
            ROWS * 9,
            title(plugin.configYml.getFormattedString("enchant-menu.$titleKey"))
        )

        val filler = Items.lookup(plugin.configYml.getString("enchant-menu.filler")).item
        for (slot in 0 until content.size) {
            content.setItem(slot, filler)
        }

        return content
    }

    private fun icon(key: String): ItemStack {
        val path = "enchant-menu.$key"
        return ItemStackBuilder(Items.lookup(plugin.configYml.getString("$path.item")))
            .setDisplayName(plugin.configYml.getFormattedString("$path.name"))
            .addLoreLines(plugin.configYml.getFormattedStrings("$path.lore"))
            .build()
    }
}
