package com.sythiex.hearthstonemod.fabric;

import com.sythiex.hearthstonemod.HearthstoneCommon;
import com.sythiex.hearthstonemod.fabric.compat.HearthstoneCompatibility;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Fabric bootstrap for the shared Hearthstone mod code.
 */
public final class HearthstoneFabricMod implements ModInitializer
{
    @Override
    public void onInitialize()
    {
        HearthstoneCommon.bootstrap(FabricLoader.getInstance().getConfigDir(), HearthstoneFabricNetworking.createBridge());
        HearthstoneFabricRegistries.register();
        HearthstoneFabricEvents.registerCommon();
        HearthstoneFabricNetworking.registerCommon();
        HearthstoneCompatibility.setup();
    }
}
