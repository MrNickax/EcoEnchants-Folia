package com.willfp.ecoenchants.mechanics

import com.willfp.eco.core.fast.fast
import com.willfp.eco.core.proxy.ProxyConstants
import com.willfp.eco.util.StringUtils
import com.willfp.ecoenchants.enchant.ActiveEnchants
import com.willfp.ecoenchants.enchant.EcoEnchants
import com.willfp.ecoenchants.enchant.wrap
import com.willfp.ecoenchants.plugin
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryCloseEvent
import org.bukkit.event.inventory.InventoryOpenEvent
import org.bukkit.event.inventory.PrepareAnvilEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.AnvilInventory
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.bukkit.inventory.meta.EnchantmentStorageMeta
import org.bukkit.inventory.meta.Repairable
import org.bukkit.inventory.view.AnvilView
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class AnvilResult(
    val result: ItemStack?,
    val xp: Int?
)

fun Int.infiniteIfNegative() = if (this < 1) Int.MAX_VALUE else this

private val FAIL = AnvilResult(null, null)

interface OpenInventoryProxy {
    fun getOpenInventory(player: Player): Any
}

private val repair = mutableMapOf<Collection<Material>, Collection<Material>>(
    Pair(
        Tag.PLANKS.values,
        listOf(
            Material.WOODEN_SWORD,
            Material.WOODEN_PICKAXE,
            Material.WOODEN_AXE,
            Material.WOODEN_SHOVEL,
            Material.WOODEN_HOE,
            Material.SHIELD
        )
    ),
    Pair(
        listOf(Material.LEATHER),
        listOf(
            Material.LEATHER_HELMET,
            Material.LEATHER_CHESTPLATE,
            Material.LEATHER_LEGGINGS,
            Material.LEATHER_BOOTS
        )
    ),
    Pair(
        listOf(
            Material.COBBLESTONE,
            Material.COBBLED_DEEPSLATE,
            Material.BLACKSTONE
        ),
        listOf(
            Material.STONE_SWORD,
            Material.STONE_PICKAXE,
            Material.STONE_AXE,
            Material.STONE_SHOVEL,
            Material.STONE_HOE
        )
    ),
    Pair(
        listOf(
            Material.IRON_INGOT
        ),
        listOf(
            Material.IRON_HELMET,
            Material.IRON_CHESTPLATE,
            Material.IRON_LEGGINGS,
            Material.IRON_BOOTS,
            Material.CHAINMAIL_HELMET,
            Material.CHAINMAIL_CHESTPLATE,
            Material.CHAINMAIL_LEGGINGS,
            Material.CHAINMAIL_BOOTS,
            Material.IRON_SWORD,
            Material.IRON_PICKAXE,
            Material.IRON_AXE,
            Material.IRON_SHOVEL,
            Material.IRON_HOE
        )
    ),
    Pair(
        listOf(
            Material.GOLD_INGOT
        ),
        listOf(
            Material.GOLDEN_HELMET,
            Material.GOLDEN_CHESTPLATE,
            Material.GOLDEN_LEGGINGS,
            Material.GOLDEN_BOOTS,
            Material.GOLDEN_SWORD,
            Material.GOLDEN_PICKAXE,
            Material.GOLDEN_AXE,
            Material.GOLDEN_SHOVEL,
            Material.GOLDEN_HOE
        )
    ),
    Pair(
        listOf(
            Material.DIAMOND
        ),
        listOf(
            Material.DIAMOND_HELMET,
            Material.DIAMOND_CHESTPLATE,
            Material.DIAMOND_LEGGINGS,
            Material.DIAMOND_BOOTS,
            Material.DIAMOND_SWORD,
            Material.DIAMOND_PICKAXE,
            Material.DIAMOND_AXE,
            Material.DIAMOND_SHOVEL,
            Material.DIAMOND_HOE
        )
    ),
    Pair(
        listOf(
            Material.NETHERITE_INGOT
        ),
        listOf(
            Material.NETHERITE_HELMET,
            Material.NETHERITE_CHESTPLATE,
            Material.NETHERITE_LEGGINGS,
            Material.NETHERITE_BOOTS,
            Material.NETHERITE_SWORD,
            Material.NETHERITE_PICKAXE,
            Material.NETHERITE_AXE,
            Material.NETHERITE_SHOVEL,
            Material.NETHERITE_HOE
        )
    ),
    Pair(
        listOf(
            Material.TURTLE_SCUTE
        ),
        listOf(
            Material.TURTLE_HELMET
        )
    ),
    Pair(
        listOf(
            Material.PHANTOM_MEMBRANE
        ),
        listOf(
            Material.ELYTRA
        )
    )
)

object AnvilSupport : Listener {
    init {
        if (is_1_21_11() && repair[Tag.PLANKS.values]?.contains(Material.WOODEN_SPEAR) != true) {

            repair[Tag.PLANKS.values] = repair[Tag.PLANKS.values]!! + listOf(
                Material.WOODEN_SPEAR
            )

            repair[listOf(Material.COBBLESTONE, Material.COBBLED_DEEPSLATE, Material.BLACKSTONE)] =
                repair[listOf(Material.COBBLESTONE, Material.COBBLED_DEEPSLATE, Material.BLACKSTONE)]!! + listOf(
                    Material.STONE_SPEAR
                )

            repair[listOf(Material.COPPER_INGOT)] = listOf(
                Material.COPPER_HELMET,
                Material.COPPER_CHESTPLATE,
                Material.COPPER_LEGGINGS,
                Material.COPPER_BOOTS,
                Material.COPPER_SWORD,
                Material.COPPER_PICKAXE,
                Material.COPPER_AXE,
                Material.COPPER_SHOVEL,
                Material.COPPER_HOE,
                Material.COPPER_SPEAR
            )

            repair[listOf(Material.IRON_INGOT)] = repair[listOf(Material.IRON_INGOT)]!! + listOf(
                Material.IRON_SPEAR
            )

            repair[listOf(Material.GOLD_INGOT)] = repair[listOf(Material.GOLD_INGOT)]!! + listOf(
                Material.GOLDEN_SPEAR
            )

            repair[listOf(Material.DIAMOND)] = repair[listOf(Material.DIAMOND)]!! + listOf(
                Material.DIAMOND_SPEAR
            )

            repair[listOf(Material.NETHERITE_INGOT)] = repair[listOf(Material.NETHERITE_INGOT)]!! + listOf(
                Material.NETHERITE_SPEAR
            )
        }
    }

    private val latestPreviewGeneration = ConcurrentHashMap<UUID, Int>()

    private val renderedPreviewGeneration = ConcurrentHashMap<UUID, Int>()

    /**
     * Class for AnvilGUI wrappers to ignore them.
     */
    private val anvilGuiClass: Class<*>? = try {
        Class.forName(
            "net.wesjd.anvilgui.version.Wrapper" +
                    ProxyConstants.NMS_VERSION.substring(1) +
                    $$"$AnvilContainer"
        )
    } catch (_: ClassNotFoundException) {
        null
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    fun onAnvilResultClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        val inventory = event.view.topInventory as? AnvilInventory ?: return

        if (event.rawSlot != 2) {
            return
        }

        if (plugin.getProxy(OpenInventoryProxy::class.java)
                .getOpenInventory(player)::class.java == anvilGuiClass
        ) {
            return
        }

        val latestGeneration = latestPreviewGeneration[player.uniqueId] ?: return
        val renderedGeneration = renderedPreviewGeneration[player.uniqueId]

        if (latestGeneration == renderedGeneration) {
            return
        }

        event.isCancelled = true
        event.currentItem = null
        inventory.setItem(2, null)
    }

    /**
     * Prepares an anvil before the client sees it.
     *
     * The client prices the work itself as soon as an input changes, with the penalty its own copy of
     * the item carries, and only later gets the server's price. So without a rework penalty, whoever
     * opens an anvil has the penalties of earlier works taken off everything they carry.
     */
    @Suppress("UnstableApiUsage")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onAnvilOpen(event: InventoryOpenEvent) {
        val view = event.view as? AnvilView ?: return

        if (plugin.configYml.getBool("anvil.clamp-repair-cost")) {
            view.maximumRepairCost = Int.MAX_VALUE
        }

        if (!plugin.configYml.getBool("anvil.use-rework-penalty")) {
            val carried = view.player.inventory
            for (slot in 0 until carried.size) {
                clearReworkPenalty(carried, slot)
            }
        }
    }

    /**
     * Holds the price once more after every other plugin has had its say.
     */
    @Suppress("UnstableApiUsage")
    @EventHandler(priority = EventPriority.MONITOR)
    fun onAnvilPriced(event: PrepareAnvilEvent) {
        event.view.repairCost = shownCost(event.view.repairCost)
    }

    /**
     * Holds what is about to be charged: the server takes the price the anvil has when the result is
     * taken, and another plugin may have raised it since it was shown.
     */
    @Suppress("UnstableApiUsage")
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onAnvilTake(event: InventoryClickEvent) {
        val view = event.view as? AnvilView ?: return
        val held = shownCost(view.repairCost)

        if (held != view.repairCost) {
            view.repairCost = held
        }
    }

    /**
     * [cost] as the configuration lets it be shown and charged, see [displayedCost].
     */
    internal fun shownCost(cost: Int): Int = displayedCost(
        cost,
        plugin.configYml.getBool("anvil.clamp-repair-cost"),
        plugin.configYml.getInt("anvil.max-repair-cost")
    )

    /**
     * Takes the penalty of earlier works off the item in [slot].
     *
     * @return whether the slot was rewritten; in an anvil's input, vanilla has then already recomputed
     * its result and fired a fresh [PrepareAnvilEvent] for it.
     */
    private fun clearReworkPenalty(inventory: Inventory, slot: Int): Boolean {
        val item = inventory.getItem(slot) ?: return false
        val meta = item.itemMeta as? Repairable ?: return false

        if (meta.repairCost <= 0) {
            return false
        }

        meta.repairCost = 0
        item.itemMeta = meta
        inventory.setItem(slot, item)

        return true
    }

    @EventHandler
    fun onAnvilClose(event: InventoryCloseEvent) {
        val player = event.player as? Player ?: return

        latestPreviewGeneration.remove(player.uniqueId)
        renderedPreviewGeneration.remove(player.uniqueId)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        latestPreviewGeneration.remove(event.player.uniqueId)
        renderedPreviewGeneration.remove(event.player.uniqueId)
    }

    @Suppress("UnstableApiUsage")
    @EventHandler(priority = EventPriority.HIGHEST)
    fun onAnvilPrepare(event: PrepareAnvilEvent) {
        val player = event.viewers.getOrNull(0) as? Player ?: return
        val generation = (latestPreviewGeneration[player.uniqueId] ?: 0) + 1
        latestPreviewGeneration[player.uniqueId] = generation
        renderedPreviewGeneration.remove(player.uniqueId)

        event.view.repairCost = shownCost(event.view.repairCost)

        val permanenceCurse = EcoEnchants.getByID("permanence_curse")
        val leftItem = event.inventory.getItem(0)
        val rightItem = event.inventory.getItem(1)
        if (permanenceCurse != null) {
            if ((leftItem != null && leftItem.fast().getEnchants(true).containsKey(permanenceCurse.enchantment)) ||
                (rightItem != null && rightItem.fast().getEnchants(true).containsKey(permanenceCurse.enchantment))
            ) {
                event.result = null
                event.inventory.setItem(2, null)
                return
            }
        }

        if (plugin.getProxy(OpenInventoryProxy::class.java)
                .getOpenInventory(player)::class.java == anvilGuiClass
        ) {
            return
        }

        // A helmet turned into a head by a cosmetic is enchanted as a helmet by ItemAspects, which
        // builds that result itself: doMerge cannot put helmet enchantments on a head, so clearing
        // the result here and rebuilding it a tick later wiped the enchanted head, leaving the bare
        // head or nothing at all. The generation is marked as rendered so the result click guard
        // lets the take through.
        if (isHelmetHeadWithBook(leftItem, rightItem)) {
            renderedPreviewGeneration[player.uniqueId] = generation
            return
        }

        val baseRepairCost = event.view.repairCost

        event.result = null
        event.inventory.setItem(2, null)

        player.scheduler.run {
            if (latestPreviewGeneration[player.uniqueId] != generation) {
                return@run
            }

            // Rewriting a slot re-runs vanilla's result computation, which fires a fresh
            // PrepareAnvilEvent whose generation takes over from this one. `or` on purpose:
            // both slots get rewritten in the same pass.
            if (storeLegacyEnchants(event.inventory, 0) or storeLegacyEnchants(event.inventory, 1)) {
                return@run
            }

            // Same for an item that reached the anvil after it was opened.
            if (!plugin.configYml.getBool("anvil.use-rework-penalty") &&
                (clearReworkPenalty(event.inventory, 0) or clearReworkPenalty(event.inventory, 1))
            ) {
                return@run
            }

            val left = event.inventory.getItem(0)?.clone()
            val old = left?.clone()
            val right = event.inventory.getItem(1)?.clone()

            val result = doMerge(
                left,
                right,
                @Suppress("REMOVAL", "DEPRECATION")
                event.inventory.renameText ?: "",
                player
            )

            if (result == FAIL) {
                return@run
            }

            event.result = null
            event.inventory.setItem(2, null)

            val price = result.xp ?: 0
            val outItem = result.result ?: ItemStack(Material.AIR)

            val oldLeft = event.inventory.getItem(0)

            if (oldLeft == null || oldLeft.type != outItem.type) {
                return@run
            }

            if (left == old) {
                return@run
            }

            val cost = mergeCost(baseRepairCost, price)

            // Cost could be less than zero at times, so I include that here.
            if (cost <= 0) {
                return@run
            }

            /*
            Transplanted anti-dupe bodge from pre-recode.
             */
            val leftEnchants = left?.fast()?.getEnchants(true) ?: emptyMap()
            val outEnchants = outItem.fast().getEnchants(true)

            if (event.inventory.getItem(1) == null && leftEnchants != outEnchants) {
                return@run
            }

            if (plugin.configYml.getBool("anvil.use-rework-penalty")) {
                outItem.fast().repairCost = increasedRepairCost(outItem.fast().repairCost)
            }

            val clampRepairCost = plugin.configYml.getBool("anvil.clamp-repair-cost")
            val maxRepairCost = plugin.configYml.getInt("anvil.max-repair-cost")

            if (latestPreviewGeneration[player.uniqueId] != generation) {
                return@run
            }

            event.view.maximumRepairCost = if (clampRepairCost) Int.MAX_VALUE else maxRepairCost
            event.view.repairCost = shownCost(cost)

            if (!clampRepairCost && maxRepairCost > 0 && cost >= maxRepairCost) {
                return@run
            }

            if (latestPreviewGeneration[player.uniqueId] != generation) {
                return@run
            }

            event.result = outItem
            event.inventory.setItem(2, outItem)
            renderedPreviewGeneration[player.uniqueId] = generation
        }
    }

    /**
     * Whether [left] is a helmet that a cosmetic turned into a head and [right] an enchanted book.
     *
     * A head is told apart by the armour it carries for the head slot: ItemAspects copies the
     * helmet's armour onto the head it becomes, and no decorative or player head has any. Any other
     * head, and any other item, stays EcoEnchants' as before.
     */
    private fun isHelmetHeadWithBook(left: ItemStack?, right: ItemStack?): Boolean {
        if (right == null || right.type != Material.ENCHANTED_BOOK) {
            return false
        }

        return isHelmetHead(left)
    }

    /**
     * Whether [item] is a helmet that a cosmetic turned into a head, see [isHelmetHeadWithBook].
     */
    internal fun isHelmetHead(item: ItemStack?): Boolean {
        if (item == null || item.type != Material.PLAYER_HEAD) {
            return false
        }

        val modifiers = item.itemMeta?.getAttributeModifiers(EquipmentSlot.HEAD) ?: return false

        return modifiers.entries().any { (attribute, modifier) ->
            attribute == Attribute.ARMOR && modifier.amount > 0
        }
    }

    /**
     * Moves the enchantments of a book that carries them in the active `enchantments` component
     * into `stored_enchantments`, where vanilla expects them on a book.
     *
     * Such books come from `ItemMeta#addEnchant` being used on an enchanted book instead of
     * `EnchantmentStorageMeta#addStoredEnchant`. Vanilla only reads the stored component off a
     * book, so `AnvilMenu.createResult` sees an empty sacrifice: with a name typed it prices the
     * merge as a plain rename, flags it as rename-only, and `onTake` then leaves the book in its
     * slot. [doMerge] reads both components and still applies the enchantments, which hands the
     * player the enchantment for free and the book back. Rewriting the book first makes vanilla
     * price and consume it like any other.
     *
     * @return whether the slot was rewritten; if so vanilla has already recomputed its result and
     * fired a fresh [PrepareAnvilEvent] for it.
     */
    private fun storeLegacyEnchants(inventory: AnvilInventory, slot: Int): Boolean {
        val book = inventory.getItem(slot) ?: return false

        if (book.type != Material.ENCHANTED_BOOK) {
            return false
        }

        val active = book.enchantments

        if (active.isEmpty()) {
            return false
        }

        val meta = book.itemMeta as? EnchantmentStorageMeta ?: return false

        for ((enchant, level) in active) {
            meta.addStoredEnchant(enchant, max(level, meta.getStoredEnchantLevel(enchant)), true)
            meta.removeEnchant(enchant)
        }

        book.itemMeta = meta
        inventory.setItem(slot, book)

        return true
    }

    private fun doMerge(
        left: ItemStack?,
        right: ItemStack?,
        itemName: String,
        player: Player
    ): AnvilResult {
        if (left == null || left.type == Material.AIR) {
            return FAIL
        }

        val formattedItemName = if (player.hasPermission("ecoenchants.anvil.color")) {
            StringUtils.format(itemName)
        } else {
            @Suppress("DEPRECATION")
            org.bukkit.ChatColor.stripColor(itemName)
        }.let { if (it.isNullOrEmpty()) left.fast().displayName else it }

        if (right == null || right.type == Material.AIR) {
            if (left.fast().displayName == formattedItemName) {
                return FAIL
            }

            left.fast().displayName =
                formattedItemName.let { "§o$it" } // Not a great way to make it italic, but it works

            return AnvilResult(left, 0)
        }

        val leftMeta = left.itemMeta
        val rightMeta = right.itemMeta

        var unitRepairCost = 0

        // Unit repair
        if (left.type != right.type) {
            if (right.type.canUnitRepair(left.type) && leftMeta is Damageable) {
                val perUnit = ceil(left.type.maxDurability / 4.0).toInt()

                val max = ceil(leftMeta.damage.toDouble() / perUnit).toInt()
                val toDeduct = min(max, right.amount)

                unitRepairCost = toDeduct

                if (toDeduct <= 0) {
                    return FAIL
                } else {
                    val newDamage = leftMeta.damage - toDeduct * perUnit
                    leftMeta.damage = newDamage.coerceAtLeast(0) // Prevent negative damage

                    right.amount -= toDeduct
                }
            } else {
                if (right.type != Material.ENCHANTED_BOOK) {
                    return FAIL
                }
            }
        }

        left.fast().displayName = formattedItemName.let { "§o$it" } // Same again, it works though

        // Taken before the merge: the item being worked on keeps its active selection, whatever
        // the sacrifice brings in or how the new ids sort.
        val activeBefore = ActiveEnchants.snapshot(left)

        val leftEnchants = left.fast().getEnchants(true)
        val rightEnchants = right.fast().getEnchants(true)

        val outEnchants = leftEnchants.toMutableMap()

        for ((enchant, level) in rightEnchants) {
            if (outEnchants.containsKey(enchant)) {
                val currentLevel = outEnchants[enchant]!!
                outEnchants[enchant] = if (level == currentLevel) {
                    min(enchant.maxLevel, level + 1)
                } else {
                    max(level, currentLevel)
                }
            } else {
                // Running .wrap() to use EcoEnchantLike canEnchantItem logic
                if (enchant.wrap().canEnchantItem(left, outEnchants.keys)) {
                    if (outEnchants.size < plugin.configYml.getInt("anvil.enchant-limit").infiniteIfNegative()) {
                        outEnchants[enchant] = level
                    }
                }
            }
        }

        // Item repair - extra check for unit repair cost to prevent weird damage
        // Enchanted books seem to be damageable? Not quite sure why. Anyway, there's an extra check.
        if (leftMeta is Damageable && rightMeta is Damageable && unitRepairCost == 0 && rightMeta !is EnchantmentStorageMeta) {
            val maxDamage = left.type.maxDurability.toInt()
            val leftDurability = maxDamage - leftMeta.damage
            val rightDurability = maxDamage - rightMeta.damage
            val damage = maxDamage - min(maxDamage, leftDurability + rightDurability)

            leftMeta.damage = damage.coerceAtLeast(0) // Prevent negative damage
        }

        if (leftMeta is EnchantmentStorageMeta) {
            for (storedEnchant in leftMeta.storedEnchants.keys.toSet()) {
                leftMeta.removeStoredEnchant(storedEnchant)
            }

            for ((enchant, level) in outEnchants) {
                leftMeta.addStoredEnchant(enchant, level, true)
            }
        } else {
            for (storedEnchant in leftMeta.enchants.keys.toSet()) {
                leftMeta.removeEnchant(storedEnchant)
            }

            for ((enchant, level) in outEnchants) {
                leftMeta.addEnchant(enchant, level, true)
            }
        }

        left.itemMeta = leftMeta

        // Only when something was added: a pin alone would make `left != old` and turn a no-op
        // merge into one that eats the sacrifice.
        if (outEnchants.keys != leftEnchants.keys) {
            ActiveEnchants.pin(left, activeBefore)
        }

        val enchantLevelDiff = abs(leftEnchants.values.sum() - outEnchants.values.sum())
        val xpCost =
            enchantLevelDiff.toDouble().pow(plugin.configYml.getDouble("anvil.cost-exponent")) + unitRepairCost

        return AnvilResult(left, xpCost.roundToInt())
    }
}

private fun is_1_21_11(): Boolean {
    return try {
        Material.IRON_SPEAR
        true
    } catch (_: NoSuchFieldError) {
        false
    }
}

fun Material.canUnitRepair(other: Material): Boolean {
    for ((units, repairable) in repair) {
        if (this in units) {
            return other in repairable
        }
    }

    return false
}