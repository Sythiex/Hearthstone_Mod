package com.sythiex.hearthstonemod.neoforge.compat;

import com.sythiex.hearthstonemod.compat.sable.SableCompatibility;

import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class HearthstoneCompatibility
{
    private HearthstoneCompatibility()
    {}

    public static void setup(FMLCommonSetupEvent event)
    {
        event.enqueueWork(() ->
        {
            if (!ModList.get().isLoaded("sable")) return;
            SableCompatibility.install();
            NeoForge.EVENT_BUS.addListener((ServerStartedEvent started) -> SableCompatibility.serverStarted(started.getServer()));
        });
    }
}
