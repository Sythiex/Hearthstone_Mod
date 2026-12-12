package com.sythiex.hearthstonemod.compat.sable;

import com.sythiex.hearthstonemod.HearthstoneCommon;

import net.minecraft.server.MinecraftServer;

/**
 * Loaded only after the platform confirms that Sable is installed.
 */
public final class SableCompatibility
{
    private SableCompatibility()
    {}

    public static void install()
    {
        SableDestinationResolver.registerTicketType();
        HearthstoneCommon.setDestinationBridge(new SableDestinationBridge());
    }

    /**
     * Discards temporary tickets persisted by an interrupted prior server session.
     */
    public static void serverStarted(MinecraftServer server)
    {
        server.getAllLevels().forEach(SableDestinationResolver::clearStaleTickets);
    }
}
