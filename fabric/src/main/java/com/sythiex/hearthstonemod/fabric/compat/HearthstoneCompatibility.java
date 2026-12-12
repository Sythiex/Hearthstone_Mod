package com.sythiex.hearthstonemod.fabric.compat;

import com.sythiex.hearthstonemod.compat.sable.SableCompatibility;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;

public final class HearthstoneCompatibility
{
    private HearthstoneCompatibility()
    {}

    public static void setup()
    {
        if (FabricLoader.getInstance().isModLoaded("sable"))
        {
            SableCompatibility.install();
            ServerLifecycleEvents.SERVER_STARTED.register(SableCompatibility::serverStarted);
        }
    }
}
