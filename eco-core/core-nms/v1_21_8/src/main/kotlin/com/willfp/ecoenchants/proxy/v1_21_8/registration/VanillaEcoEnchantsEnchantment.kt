package com.willfp.ecoenchants.proxy.v1_21_8.registration

import com.willfp.ecoenchants.enchant.EcoEnchant
import net.minecraft.core.HolderSet
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.item.enchantment.Enchantment

/**
 * Build the registry entry the client gets for [enchant].
 *
 * Its description is the configured name as plain text. The one [Enchantment.Builder.build] makes is a
 * translation key no client has, so an item that reaches the client without EcoEnchants' lore (sent by
 * another plugin straight through a packet library, for one) read `enchantment.minecraft.<id>`.
 */
fun vanillaEcoEnchantsEnchantment(enchant: EcoEnchant): Enchantment {
    val enchantment = Enchantment.enchantment(
        Enchantment.definition(
            HolderSet.empty(),
            1, // 1.21 hardcodes a minimum weight of 1
            enchant.maximumLevel,
            Enchantment.constantCost(1),
            Enchantment.constantCost(1),
            0
        )
    )

    val built = enchantment.build(ResourceLocation.withDefaultNamespace(enchant.id))

    return Enchantment(
        Component.literal(enchant.rawDisplayName.ifBlank { enchant.id }),
        built.definition(),
        built.exclusiveSet(),
        built.effects()
    )
}
