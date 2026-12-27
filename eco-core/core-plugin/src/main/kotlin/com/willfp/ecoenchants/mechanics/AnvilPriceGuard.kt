package com.willfp.ecoenchants.mechanics

import com.github.retrooper.packetevents.PacketEvents
import com.github.retrooper.packetevents.event.PacketListenerAbstract
import com.github.retrooper.packetevents.event.PacketListenerPriority
import com.github.retrooper.packetevents.event.PacketSendEvent
import com.github.retrooper.packetevents.event.UserDisconnectEvent
import com.github.retrooper.packetevents.protocol.packettype.PacketType
import com.github.retrooper.packetevents.protocol.player.User
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerOpenWindow
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSetSlot
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerWindowProperty
import java.util.concurrent.ConcurrentHashMap

/**
 * The last word on the price an anvil shows: every price is held as it leaves the server.
 *
 * [AnvilSupport] sets the price, but the server sends vanilla's own before it asks any listener, and
 * another plugin can raise it later. See [AnvilWindow] for the rules.
 *
 * The only class that names PacketEvents, an optional plugin: only reach it once that plugin is known
 * to be enabled. Without it [AnvilSupport] alone prices the anvil.
 */
internal class AnvilPriceGuard private constructor() : PacketListenerAbstract(PacketListenerPriority.HIGHEST) {
    private val anvils = ConcurrentHashMap<User, AnvilWindow>()

    override fun onPacketSend(event: PacketSendEvent) {
        when (event.packetType) {
            PacketType.Play.Server.OPEN_WINDOW -> opened(event)
            PacketType.Play.Server.CLOSE_WINDOW -> anvils.remove(event.user)
            PacketType.Play.Server.WINDOW_PROPERTY -> priced(event)
            PacketType.Play.Server.SET_SLOT -> repriced(event)
            else -> {}
        }
    }

    override fun onUserDisconnect(event: UserDisconnectEvent) {
        anvils.remove(event.user)
    }

    private fun opened(event: PacketSendEvent) {
        val packet = WrapperPlayServerOpenWindow(event)
        val anvil = AnvilWindow.opened(packet.type, packet.containerId, AnvilSupport::shownCost)

        if (anvil == null) {
            anvils.remove(event.user)
        } else {
            anvils[event.user] = anvil
        }
    }

    private fun priced(event: PacketSendEvent) {
        val anvil = anvils[event.user] ?: return
        val packet = WrapperPlayServerWindowProperty(event)
        val sent = anvil.sent(packet.containerId, packet.id, packet.value)

        if (sent != packet.value) {
            packet.value = sent
            event.markForReEncode(true)
        }
    }

    private fun repriced(event: PacketSendEvent) {
        val user = event.user
        val anvil = anvils[user] ?: return
        val packet = WrapperPlayServerSetSlot(event)
        val window = packet.windowId

        if (!anvil.repriced(window, packet.slot)) {
            return
        }

        event.tasksAfterSend.add {
            anvil.price?.let { user.sendPacketSilently(WrapperPlayServerWindowProperty(window, 0, it)) }
        }
    }

    companion object {
        /**
         * Starts watching the packets.
         *
         * @return what stops it on disable.
         */
        fun register(): () -> Unit {
            val guard = AnvilPriceGuard()
            PacketEvents.getAPI().eventManager.registerListener(guard)
            return { PacketEvents.getAPI().eventManager.unregisterListener(guard) }
        }
    }
}
