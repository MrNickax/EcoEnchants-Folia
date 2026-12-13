package com.willfp.ecoenchants.mechanics

import com.willfp.eco.core.drops.DropQueue
import com.willfp.eco.core.fast.fast
import com.willfp.ecoenchants.enchant.ActiveEnchants
import com.willfp.ecoenchants.enchant.EcoEnchants
import com.willfp.ecoenchants.enchant.wrap
import com.willfp.ecoenchants.plugin
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.Sound
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.PrepareAnvilEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.geysermc.cumulus.form.ModalForm
import org.geysermc.floodgate.api.FloodgateApi
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Consumer

/**
 * Bedrock-only anvil workaround.
 *
 * Bedrock (Geyser) clients render the anvil output client-side and ignore the server-authoritative
 * result, so custom EcoEnchants applied via the anvil never appear for them. We also can't show a
 * Floodgate form over the open anvil (it just queues) nor force the client anvil closed from the
 * server (the Bedrock anvil UI is client-authoritative).
 *
 * So: when a Bedrock player places a target item + an enchanted book with an applicable custom
 * enchantment in an anvil, we take the inputs into custody. A native confirmation form is then sent;
 * because Bedrock holds it behind the open anvil, it appears once the player closes the anvil. On
 * confirm the enchantment is applied (free, one book consumed) and the item handed back via
 * telekinesis; on cancel/dismiss the items are returned untouched.
 */
object BedrockBookApplySupport : Listener {
    // Ticks to wait after taking the items before sending the form (lets the anvil state settle).
    private const val FORM_DELAY_TICKS = 10L

    private val colorCodes = Regex("[§&][0-9A-Fa-fK-Ok-oRr]")

    // Items taken into custody while a confirmation form is open, keyed by player.
    private class Pending(
        val target: ItemStack,
        val book: ItemStack
    )

    private val pending = ConcurrentHashMap<UUID, Pending>()

    // Debounce so the form is only offered once per distinct item+book combination.
    private val promptedAnvilSignature = ConcurrentHashMap<UUID, Int>()

    private val floodgatePresent: Boolean by lazy {
        Bukkit.getPluginManager().getPlugin("floodgate") != null
    }

    private fun isBedrock(player: Player): Boolean {
        if (!floodgatePresent) {
            return false
        }

        return try {
            FloodgateApi.getInstance().isFloodgatePlayer(player.uniqueId)
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * The custom (EcoEnchants) enchantments on [book] that [target] can receive and doesn't already have.
     */
    private fun applicableEnchants(target: ItemStack, book: ItemStack): Map<Enchantment, Int> {
        if (book.type != Material.ENCHANTED_BOOK) {
            return emptyMap()
        }

        if (target.type == Material.AIR || target.type == Material.ENCHANTED_BOOK || target.type == Material.BOOK) {
            return emptyMap()
        }

        if (AnvilSupport.isHelmetHead(target)) {
            return helmetHeadEnchants(target, book)
        }

        val existing = target.fast().getEnchants(true).keys
        return book.fast().getEnchants(true).filter { (enchant, _) ->
            EcoEnchants.getByID(enchant.key.key) != null &&     // only custom EcoEnchants
                    enchant !in existing &&                     // not already on the item
                    enchant.wrap().canEnchantItem(target)       // valid target, conflicts, limits
        }
    }

    /**
     * The enchantments on [book] that a helmet turned into a head by a cosmetic (ItemAspects) can
     * receive.
     *
     * No enchantment targets a player head, so the head is judged as the helmet it was: each
     * enchantment is checked against a helmet carrying the head's other enchantments, which keeps
     * the conflict, type-limit and enchant-limit rules. Vanilla enchantments are offered too, since
     * the Bedrock client shows no anvil result for a head at all; a vanilla one already on the head
     * is only offered at a higher level, capped at its maximum.
     */
    private fun helmetHeadEnchants(target: ItemStack, book: ItemStack): Map<Enchantment, Int> {
        val existing = target.fast().getEnchants(true)
        val applicable = mutableMapOf<Enchantment, Int>()

        for ((enchant, bookLevel) in book.fast().getEnchants(true)) {
            val custom = EcoEnchants.getByID(enchant.key.key) != null
            val level = if (custom) bookLevel else bookLevel.coerceAtMost(enchant.maxLevel)
            val current = existing[enchant] ?: 0

            if (level <= 0 || (custom && current > 0) || current >= level) {
                continue
            }

            val probe = ItemStack(Material.DIAMOND_HELMET)
            val probeMeta = probe.itemMeta ?: continue
            for ((other, otherLevel) in existing) {
                if (other != enchant) {
                    probeMeta.addEnchant(other, otherLevel, true)
                }
            }
            probe.itemMeta = probeMeta

            if (enchant.wrap().canEnchantItem(probe)) {
                applicable[enchant] = level
            }
        }

        return applicable
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onAnvilCombine(event: PrepareAnvilEvent) {
        val player = event.viewers.getOrNull(0) as? Player ?: return

        if (!isBedrock(player) || pending.containsKey(player.uniqueId)) {
            return
        }

        val item = event.inventory.getItem(0)
        val book = event.inventory.getItem(1)

        if (item == null || book == null) {
            promptedAnvilSignature.remove(player.uniqueId)
            return
        }

        if (applicableEnchants(item, book).isEmpty()) {
            promptedAnvilSignature.remove(player.uniqueId)
            return
        }

        // Only offer once per distinct input combination.
        val signature = 31 * item.hashCode() + book.hashCode()
        if (promptedAnvilSignature[player.uniqueId] == signature) {
            return
        }
        promptedAnvilSignature[player.uniqueId] = signature

        val inventory = event.inventory

        // Defer one tick so we can safely mutate the anvil, then take items + queue the form.
        player.scheduler.run {
            if (pending.containsKey(player.uniqueId)) {
                return@run
            }

            val curItem = inventory.getItem(0) ?: return@run
            val curBook = inventory.getItem(1) ?: return@run
            val applicable = applicableEnchants(curItem, curBook)
            if (applicable.isEmpty()) {
                return@run
            }

            val target = curItem.clone()
            val bookClone = curBook.clone().apply { amount = 1 }

            // Take the item and one book out of the anvil. Any remaining books are left in the anvil
            // and returned to the player when it closes.
            inventory.setItem(0, null)
            val remaining = curBook.amount - 1
            inventory.setItem(1, if (remaining <= 0) null else curBook.clone().apply { amount = remaining })

            pending[player.uniqueId] = Pending(target, bookClone)

            player.scheduler.runDelayed(
                plugin,
                {
                    if (pending.containsKey(player.uniqueId)) {
                        sendConfirmation(player, applicable)
                    }
                },
                {},
                FORM_DELAY_TICKS
            )
        }
    }

    private fun confirm(player: Player) {
        player.scheduler.run {
            val p = pending.remove(player.uniqueId) ?: return@run

            val valid = applicableEnchants(p.target, p.book)

            if (valid.isEmpty()) {
                // Shouldn't happen, but never eat the items.
                give(player, p.target, p.book)
                return@run
            }

            val meta = p.target.itemMeta
            if (meta == null) {
                give(player, p.target, p.book)
                return@run
            }

            // Same as the Java anvil: what the item already had active stays active.
            val activeBefore = ActiveEnchants.snapshot(p.target)

            for ((enchant, level) in valid) {
                meta.addEnchant(enchant, level, true)
            }
            p.target.itemMeta = meta

            ActiveEnchants.pin(p.target, activeBefore)

            // One book was consumed; hand back the enchanted item.
            give(player, p.target)
            player.playSound(player.location, Sound.BLOCK_ANVIL_USE, 1.0f, 1.0f)
        }
    }

    private fun returnItems(player: Player) {
        player.scheduler.run {
            val p = pending.remove(player.uniqueId) ?: return@run
            give(player, p.target, p.book)
        }
    }

    private fun give(player: Player, vararg items: ItemStack?) {
        val list = items.filterNotNull().filter { it.type != Material.AIR && it.amount > 0 }
        if (list.isEmpty()) {
            return
        }

        DropQueue(player)
            .addItems(list)
            .forceTelekinesis()
            .push()
    }

    private fun sendConfirmation(player: Player, applicable: Map<Enchantment, Int>) {
        val content = buildString {
            append("§7¿Aplicar los siguientes encantamientos a tu objeto?\n\n")
            for ((enchant, level) in applicable) {
                val name = colorCodes.replace(enchant.wrap().rawDisplayName, "").trim()
                append("§e$name §7Nivel: §e$level\n")
            }
            append("\n§8Se consumirá el libro.")
        }

        val form = ModalForm.builder()
            .title("§eAplicar encantamiento")
            .content(content)
            .button1("§aConfirmar")
            .button2("§cCancelar")
            .validResultHandler(Consumer { response ->
                if (response.clickedButtonId() == 0) {
                    confirm(player)
                } else {
                    returnItems(player)
                }
            })
            // If the player dismisses the form, hand the items back so nothing is lost.
            .closedOrInvalidResultHandler(Runnable { returnItems(player) })
            .build()

        FloodgateApi.getInstance().sendForm(player.uniqueId, form)
    }

    @EventHandler
    fun onClose(event: InventoryCloseEvent) {
        promptedAnvilSignature.remove(event.player.uniqueId)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        promptedAnvilSignature.remove(event.player.uniqueId)

        // Never lose items held in custody: put them back in the inventory (saved on quit), dropping
        // only what genuinely doesn't fit.
        val p = pending.remove(event.player.uniqueId) ?: return
        val player = event.player
        val leftover = player.inventory.addItem(p.target, p.book)
        if (leftover.isNotEmpty()) {
            val location = player.location
            location.world?.let { world ->
                for (item in leftover.values) {
                    world.dropItemNaturally(location, item)
                }
            }
        }
    }
}
